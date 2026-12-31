package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SerializationException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FieldWiseAi"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class NoSpeechDetectedException(message: String) : Exception(message)

class FieldWiseAiService {

    // ---- Schemas ----
    private val diagnosisSchema = Schema.obj(
        properties = mapOf(
            "cropName" to Schema.string(description = "Identified plant or crop name"),
            "conditionName" to Schema.string(description = "Specific disease, pest, nutrient deficiency, or Healthy"),
            "severity" to Schema.enumeration(
                values = listOf("HEALTHY", "LOW", "MODERATE", "SEVERE", "CRITICAL"),
                description = "Severity level of the condition"
            ),
            "confidencePercent" to Schema.integer(description = "Confidence percentage from 0 to 100"),
            "summary" to Schema.string(description = "Concise 2-sentence diagnostic overview"),
            "symptoms" to Schema.array(items = Schema.string(), description = "Visible plant symptoms observed"),
            "organicTreatments" to Schema.array(items = Schema.string(), description = "Actionable organic/biological treatments"),
            "chemicalTreatments" to Schema.array(items = Schema.string(), description = "Actionable chemical treatments with dosage or safety cautions"),
            "preventionTips" to Schema.array(items = Schema.string(), description = "Practical prevention practices")
        )
    )

    private val irrigationSchema = Schema.obj(
        properties = mapOf(
            "decision" to Schema.enumeration(
                values = listOf("WATER_NOW", "DELAY_FOR_RAIN", "LIGHT_MIST", "HOLD_OFF"),
                description = "Action decision for today"
            ),
            "headline" to Schema.string(description = "Short action headline under 8 words"),
            "waterAmountLitersPerSqM" to Schema.double(description = "Recommended liters per square meter today (0 if hold off)"),
            "durationMinutes" to Schema.integer(description = "Recommended drip/sprinkler run time in minutes (0 if hold off)"),
            "bestTimeWindow" to Schema.string(description = "Best time of day to water (e.g. 5:30 AM - 7:30 AM)"),
            "reasoning" to Schema.string(description = "Clear explanation referencing temperature, rain forecast, ET0, crop type, soil type, and soil moisture"),
            "nextCheckHours" to Schema.integer(description = "Hours until farmer should re-check soil moisture"),
            "soilTips" to Schema.array(items = Schema.string(), description = "3 practical moisture-retention or irrigation tips")
        )
    )

    // ---- Lazy Models with Explicit ThinkingConfig ----
    private fun diagnosisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = diagnosisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryDiagnosisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = diagnosisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackDiagnosisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = diagnosisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun irrigationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = irrigationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryIrrigationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = irrigationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackIrrigationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = irrigationConfig(ThinkingLevel.MINIMAL)
        )
    }

    // Dedicated Gemini 3.5 Transcribe model for audio transcription
    private val transcribeModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.5-transcribe")
    }

    private val fallbackTranscribeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private fun chatModel(
        modelName: String,
        level: ThinkingLevel,
        systemContext: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
        systemInstruction = content {
            text(systemContext)
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        val combinedMessage = buildString {
            append(e.message.orEmpty())
            var next = e.cause
            var depth = 0
            while (next != null && depth < 4) {
                append(' ')
                append(next.message.orEmpty())
                next = next.cause
                depth++
            }
        }.lowercase()

        if ("app check" in combinedMessage ||
            "attestation" in combinedMessage ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage)
        ) {
            return false
        }

        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMessage }
        }

        if (e is UnknownException || e is SerializationException) {
            return true
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit recoverable error (${describeAiError(e)}); falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun collectStreamOrUnary(
        model: GenerativeModel,
        prompt: Content,
        onChunk: ((String) -> Unit)? = null
    ): String {
        return try {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk?.invoke(buffer.toString())
                }
            }
            buffer.toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is UnknownException || e is SerializationException) {
                Log.w(TAG, "Stream failed (${describeAiError(e)}); retrying unary generateContent", e)
                val reply = model.generateContent(prompt).text.orEmpty()
                if (reply.isNotBlank()) onChunk?.invoke(reply)
                reply
            } else {
                throw e
            }
        }
    }

    suspend fun diagnosePlant(
        bitmap: Bitmap,
        cropHint: String,
        userId: String
    ): CropDiagnosis {
        val hintLine = if (cropHint.isNotBlank()) "Farmer hint: this crop may be $cropHint." else "No crop hint provided."
        val prompt = content {
            image(bitmap)
            text(
                """
                You are an expert agricultural plant pathologist. Carefully inspect this plant photo.
                $hintLine
                Identify the plant/crop and any disease, pest damage, nutrient deficiency, or healthy state.
                Provide practical organic treatments, chemical treatments (with label/safety guidance), visible symptoms, and prevention tips.
                Be accurate, cautious, and practical for field use. Return structured JSON matching the schema.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(primaryDiagnosisModel, fallbackDiagnosisModel) { model ->
            collectStreamOrUnary(model, prompt)
        }
        check(jsonString.isNotBlank()) { "AI returned an empty diagnosis response." }

        val json = JSONObject(jsonString)
        return CropDiagnosis(
            userId = userId,
            cropName = json.optString("cropName", cropHint.ifBlank { "Unknown Crop" }),
            conditionName = json.optString("conditionName", "Unidentified Condition"),
            severity = DiseaseSeverity.fromRaw(json.optString("severity", "MODERATE")).name,
            confidencePercent = json.optInt("confidencePercent", 75).coerceIn(0, 100).toLong(),
            summary = json.optString("summary", "Assessment completed."),
            symptoms = json.readStringList("symptoms"),
            organicTreatments = json.readStringList("organicTreatments"),
            chemicalTreatments = json.readStringList("chemicalTreatments"),
            preventionTips = json.readStringList("preventionTips")
        )
    }

    suspend fun generateIrrigationPlan(
        cropType: String,
        soilType: SoilType,
        moisturePercent: Int,
        growthStage: String,
        weather: WeatherSnapshot
    ): IrrigationRecommendation {
        val forecastSummary = weather.forecast.take(5).joinToString("; ") { day ->
            "${day.date}: ${day.conditionLabel}, ${day.minTempC}-${day.maxTempC}C, rain ${day.rainMm}mm (${day.rainChancePercent}%), ET0 ${day.et0Mm}mm"
        }
        val prompt = content {
            text(
                """
                You are a precision irrigation agronomist. Produce today's watering recommendation.
                Location: ${weather.locationName}
                Crop: $cropType (growth stage: $growthStage)
                Soil texture: ${soilType.label}
                Current soil moisture: $moisturePercent%
                Current weather: ${weather.temperatureC}C (feels ${weather.feelsLikeC}C), ${weather.conditionLabel}, humidity ${weather.humidityPercent}%, wind ${weather.windKmh} km/h, current rain ${weather.precipitationMm} mm
                Today's expected rain: ${weather.todayRainMm} mm (${weather.todayRainChancePercent}% probability), ET0 evapotranspiration: ${weather.todayEt0Mm} mm/day
                5-day forecast: $forecastSummary
                Provide a realistic, water-saving daily recommendation as structured JSON matching the schema.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(primaryIrrigationModel, fallbackIrrigationModel) { model ->
            collectStreamOrUnary(model, prompt)
        }
        check(jsonString.isNotBlank()) { "AI returned an empty irrigation plan." }

        val json = JSONObject(jsonString)
        return IrrigationRecommendation(
            decision = json.optString("decision", "WATER_NOW"),
            headline = json.optString("headline", "Check soil and irrigate"),
            waterAmountLitersPerSqM = json.optDouble("waterAmountLitersPerSqM", 0.0).coerceAtLeast(0.0),
            durationMinutes = json.optInt("durationMinutes", 0).coerceAtLeast(0),
            bestTimeWindow = json.optString("bestTimeWindow", "Early morning (6:00 AM)"),
            reasoning = json.optString("reasoning", ""),
            nextCheckHours = json.optInt("nextCheckHours", 24).coerceAtLeast(1),
            soilTips = json.readStringList("soilTips")
        )
    }

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        cropContext: String = "",
        isSilentMicLikely: Boolean = false
    ): String {
        require(audioBytes.isNotEmpty()) { "Audio recording is empty." }
        require(audioBytes.size <= 18 * 1024 * 1024) {
            "Audio file exceeds 18 MB limit. Please select a shorter recording."
        }
        val normalizedMime = normalizeAudioMimeType(mimeType)
        val contextHint = if (cropContext.isNotBlank()) {
            " Likely farm/crop terminology: $cropContext."
        } else {
            ""
        }
        // Dedicated gemini-3.5-transcribe handles audio-only payloads cleanly without prompt conflicts.
        val transcribeOnlyPrompt = content {
            inlineData(audioBytes, normalizedMime)
        }
        val fallbackPrompt = content {
            inlineData(audioBytes, normalizedMime)
            text(
                "Transcribe this agricultural field audio accurately and cleanly with proper punctuation. Remove filler words like um and uh, preserve numbers, crop names, pest names, dosages, and measurements verbatim.$contextHint Return only the transcript text. If the audio contains only silence or no intelligible speech, return an empty string."
            )
        }

        Log.d(
            TAG,
            "Starting audio transcription mime=$normalizedMime bytes=${audioBytes.size} silentMic=$isSilentMicLikely"
        )

        val primaryText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                transcribeWithUnaryRetry("gemini-3.5-transcribe", transcribeModel, transcribeOnlyPrompt)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary transcribe model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
            ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary transcribe model hit recoverable error (${describeAiError(e)}); falling back", e)
            ""
        }

        if (primaryText.isNotBlank()) {
            return primaryText
        }

        Log.w(TAG, "Primary transcribe model returned blank text; retrying with gemini-3.5-flash-lite")
        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) {
            transcribeWithUnaryRetry("gemini-3.5-flash-lite", fallbackTranscribeModel, fallbackPrompt)
        }

        if (fallbackText.isBlank()) {
            val friendlyMessage = if (isSilentMicLikely) {
                "No speech was detected because the microphone picked up little or no sound. Check your microphone input or upload a saved audio file."
            } else {
                "No speech was detected in this recording. Speak closer to the microphone, record a little longer, or upload an audio clip."
            }
            throw NoSpeechDetectedException(friendlyMessage)
        }
        return fallbackText
    }

    private suspend fun transcribeWithUnaryRetry(
        modelLabel: String,
        model: GenerativeModel,
        prompt: Content
    ): String {
        val streamedText = try {
            val buffer = StringBuilder()
            var chunkCount = 0
            var lastFinishReason: String? = null
            var lastBlockReason: String? = null
            model.generateContentStream(prompt).collect { chunk ->
                chunkCount++
                lastFinishReason = chunk.candidates.firstOrNull()?.finishReason?.toString() ?: lastFinishReason
                lastBlockReason = chunk.promptFeedback?.blockReason?.toString() ?: lastBlockReason
                val delta = extractResponseText(chunk)
                if (delta.isNotEmpty()) {
                    buffer.append(delta)
                }
            }
            val result = buffer.toString().trim()
            if (result.isBlank()) {
                Log.w(
                    TAG,
                    "$modelLabel stream returned blank text (chunks=$chunkCount, finishReason=$lastFinishReason, blockReason=$lastBlockReason); retrying unary generateContent"
                )
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is UnknownException || e is SerializationException) {
                Log.w(TAG, "$modelLabel stream failed (${describeAiError(e)}); retrying unary generateContent", e)
                ""
            } else {
                throw e
            }
        }

        if (streamedText.isNotBlank()) return streamedText

        val unaryResponse = model.generateContent(prompt)
        val unaryText = extractResponseText(unaryResponse).trim()
        if (unaryText.isBlank()) {
            val finishReason = unaryResponse.candidates.firstOrNull()?.finishReason
            val blockReason = unaryResponse.promptFeedback?.blockReason
            Log.w(
                TAG,
                "$modelLabel unary returned blank text (finishReason=$finishReason, blockReason=$blockReason)"
            )
        }
        return unaryText
    }

    private fun extractResponseText(response: GenerateContentResponse): String {
        val direct = response.text
        if (!direct.isNullOrEmpty()) return direct
        return response.candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?.filterIsInstance<TextPart>()
            ?.joinToString("") { it.text }
            .orEmpty()
    }

    private fun normalizeAudioMimeType(rawMime: String): String {
        val cleaned = rawMime.trim().lowercase().substringBefore(';')
        return when (cleaned) {
            "audio/x-m4a", "audio/m4a" -> "audio/m4a"
            "audio/mp4", "audio/x-mp4", "video/mp4" -> "audio/mp4"
            "audio/mp3", "audio/mpeg", "audio/mpga" -> "audio/mpeg"
            "audio/x-wav", "audio/wave", "audio/wav" -> "audio/wav"
            "audio/x-aac", "audio/aac" -> "audio/aac"
            "audio/ogg", "application/ogg" -> "audio/ogg"
            "audio/webm" -> "audio/webm"
            "audio/flac", "audio/x-flac" -> "audio/flac"
            else -> if (cleaned.startsWith("audio/")) cleaned else "audio/mp4"
        }
    }

    suspend fun streamAgronomistReply(
        historyMessages: List<ChatMessage>,
        userMessage: String,
        farmContextSummary: String,
        onChunk: (String) -> Unit
    ): String {
        val systemPrompt = """
            You are FieldWise AI, a seasoned, practical agronomist helping a farmer in the field.
            Give clear, concise, actionable guidance with headings or bullet points when helpful.
            Mention organic and conventional options when relevant, plus basic safety notes for sprays.
            Current farmer context: $farmContextSummary
        """.trimIndent()

        val priorHistory = sanitizeChatHistory(historyMessages)
        val primary = chatModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallback = chatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = priorHistory)
            try {
                val accumulated = StringBuilder()
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
                accumulated.toString()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Retry once with unary sendMessage if SSE stream parsing throws UnknownException/SerializationException.
                if (e is UnknownException || e is SerializationException) {
                    Log.w(TAG, "Stream failed (${describeAiError(e)}); retrying unary sendMessage", e)
                    val unaryReply = model.startChat(history = priorHistory)
                        .sendMessage(userMessage)
                        .text
                        .orEmpty()
                    if (unaryReply.isNotBlank()) onChunk(unaryReply)
                    unaryReply
                } else {
                    throw e
                }
            }
        }
    }

    private fun sanitizeChatHistory(messages: List<ChatMessage>): List<Content> {
        val cleaned = mutableListOf<ChatMessage>()
        for (msg in messages) {
            if (msg.isStreaming || msg.text.isBlank()) continue
            if (msg.role != "user" && msg.role != "model") continue
            // Gemini chat history must begin with a user turn and alternate user/model.
            if (cleaned.isEmpty() && msg.role != "user") continue
            if (cleaned.isNotEmpty() && cleaned.last().role == msg.role) {
                cleaned[cleaned.lastIndex] = msg
            } else {
                cleaned.add(msg)
            }
        }
        // Drop any trailing user turn before appending the new user message.
        while (cleaned.isNotEmpty() && cleaned.last().role == "user") {
            cleaned.removeAt(cleaned.lastIndex)
        }
        return cleaned.map { msg -> content(msg.role) { text(msg.text) } }
    }

    private fun JSONObject.readStringList(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }
    }

    companion object {
        fun describeAiError(e: Throwable, defaultMessage: String = "AI request failed."): String {
            val causes = generateSequence(e) { it.cause }
                .take(5)
                .mapNotNull { t ->
                    val msg = t.message?.trim().orEmpty()
                    if (msg.isBlank() || msg == "Something unexpected happened.") null
                    else "${t.javaClass.simpleName}: $msg"
                }
                .toList()
            return causes.firstOrNull() ?: e.localizedMessage?.takeIf { it.isNotBlank() } ?: defaultMessage
        }
    }
}
