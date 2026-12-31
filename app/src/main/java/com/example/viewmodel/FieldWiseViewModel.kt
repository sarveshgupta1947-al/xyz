package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AudioSourceType
import com.example.data.ChatMessage
import com.example.data.CropDiagnosis
import com.example.data.FarmPlot
import com.example.data.FarmRepository
import com.example.data.FarmTask
import com.example.data.FieldWiseAiService
import com.example.data.IrrigationRecommendation
import com.example.data.LocationResult
import com.example.data.NoSpeechDetectedException
import com.example.data.SoilType
import com.example.data.TaskCategory
import com.example.data.UiState
import com.example.data.VoiceFieldNote
import com.example.data.WeatherRepository
import com.example.data.WeatherSnapshot
import com.example.data.unwrapFirestoreError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "FieldWiseVM"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface ActionState<out T> {
    data object Idle : ActionState<Nothing>
    data object Loading : ActionState<Nothing>
    data class Success<T>(val data: T) : ActionState<T>
    data class Error(val message: String) : ActionState<Nothing>
}

class FieldWiseViewModel(
    private val farmRepository: FarmRepository,
    private val weatherRepository: WeatherRepository,
    private val aiService: FieldWiseAiService,
    private val currentUserId: String
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    // ---- Firestore Live Streams ----
    val plotsState: StateFlow<UiState<List<FarmPlot>>> =
        farmRepository.observePlots(currentUserId)
            .map<List<FarmPlot>, UiState<List<FarmPlot>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                Log.w(TAG, "Error observing plots", root)
                emit(UiState.Error(root.message ?: "Failed to load farm plots."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val tasksState: StateFlow<UiState<List<FarmTask>>> =
        farmRepository.observeTasks(currentUserId)
            .map<List<FarmTask>, UiState<List<FarmTask>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                Log.w(TAG, "Error observing tasks", root)
                emit(UiState.Error(root.message ?: "Failed to load tasks."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val diagnosesState: StateFlow<UiState<List<CropDiagnosis>>> =
        farmRepository.observeDiagnoses(currentUserId)
            .map<List<CropDiagnosis>, UiState<List<CropDiagnosis>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                Log.w(TAG, "Error observing diagnoses", root)
                emit(UiState.Error(root.message ?: "Failed to load diagnoses."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val voiceNotesState: StateFlow<UiState<List<VoiceFieldNote>>> =
        farmRepository.observeVoiceNotes(currentUserId)
            .map<List<VoiceFieldNote>, UiState<List<VoiceFieldNote>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                Log.w(TAG, "Error observing voice notes", root)
                emit(UiState.Error(root.message ?: "Failed to load voice notes."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    // ---- Crop Doctor ----
    private val _diagnosisResult = MutableStateFlow<ActionState<CropDiagnosis>>(ActionState.Idle)
    val diagnosisResult: StateFlow<ActionState<CropDiagnosis>> = _diagnosisResult.asStateFlow()

    private val _diagnosisSaved = MutableStateFlow(false)
    val diagnosisSaved: StateFlow<Boolean> = _diagnosisSaved.asStateFlow()

    fun analyzePlantImage(bitmap: Bitmap, cropHint: String) {
        viewModelScope.launch {
            _diagnosisResult.value = ActionState.Loading
            _diagnosisSaved.value = false
            try {
                val result = aiService.diagnosePlant(bitmap, cropHint, currentUserId)
                _diagnosisResult.value = ActionState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Plant diagnosis timed out", e)
                _diagnosisResult.value = ActionState.Error("Analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Plant diagnosis failed: ${FieldWiseAiService.describeAiError(e)}", e)
                _diagnosisResult.value = ActionState.Error(
                    FieldWiseAiService.describeAiError(e, "Could not analyze image. Please try again.")
                )
            }
        }
    }

    fun clearDiagnosisResult() {
        _diagnosisResult.value = ActionState.Idle
        _diagnosisSaved.value = false
    }

    fun saveCurrentDiagnosis(diagnosis: CropDiagnosis) {
        viewModelScope.launch {
            val result = farmRepository.saveDiagnosis(currentUserId, diagnosis)
            if (result.isSuccess) {
                _diagnosisSaved.value = true
                _events.tryEmit("Diagnosis saved to your farm log.")
            } else {
                _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Failed to save diagnosis.")
            }
        }
    }

    fun deleteDiagnosis(id: String) {
        viewModelScope.launch {
            val result = farmRepository.deleteDiagnosis(currentUserId, id)
            if (result.isFailure) {
                _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Could not delete scan.")
            }
        }
    }

    // ---- Weather & Irrigation ----
    private val _weatherState = MutableStateFlow<ActionState<WeatherSnapshot>>(ActionState.Idle)
    val weatherState: StateFlow<ActionState<WeatherSnapshot>> = _weatherState.asStateFlow()

    private val _locationResults = MutableStateFlow<List<LocationResult>>(emptyList())
    val locationResults: StateFlow<List<LocationResult>> = _locationResults.asStateFlow()

    private val _searchingLocations = MutableStateFlow(false)
    val searchingLocations: StateFlow<Boolean> = _searchingLocations.asStateFlow()

    private val _irrigationPlanState = MutableStateFlow<ActionState<IrrigationRecommendation>>(ActionState.Idle)
    val irrigationPlanState: StateFlow<ActionState<IrrigationRecommendation>> = _irrigationPlanState.asStateFlow()

    fun fetchWeatherForCoordinates(lat: Double, lon: Double, locationName: String) {
        viewModelScope.launch {
            _weatherState.value = ActionState.Loading
            val res = weatherRepository.fetchWeather(lat, lon, locationName)
            _weatherState.value = res.fold(
                onSuccess = { ActionState.Success(it) },
                onFailure = {
                    ActionState.Error(it.localizedMessage ?: "Unable to fetch weather data.")
                }
            )
        }
    }

    fun fetchWeatherFromDeviceGps(context: Context) {
        viewModelScope.launch {
            _weatherState.value = ActionState.Loading
            val locResult = weatherRepository.getCurrentDeviceLocation(context.applicationContext)
            locResult.fold(
                onSuccess = { loc ->
                    fetchWeatherForCoordinates(loc.latitude, loc.longitude, loc.displayName)
                },
                onFailure = { err ->
                    _weatherState.value = ActionState.Error(
                        err.localizedMessage ?: "Could not get device location. Search a city instead."
                    )
                }
            )
        }
    }

    fun searchLocations(query: String) {
        viewModelScope.launch {
            if (query.trim().length < 2) {
                _locationResults.value = emptyList()
                return@launch
            }
            _searchingLocations.value = true
            val res = weatherRepository.searchLocations(query)
            _locationResults.value = res.getOrDefault(emptyList())
            _searchingLocations.value = false
        }
    }

    fun clearLocationResults() {
        _locationResults.value = emptyList()
    }

    fun generateIrrigationPlan(
        cropType: String,
        soilType: SoilType,
        moisturePercent: Int,
        growthStage: String
    ) {
        val weather = (_weatherState.value as? ActionState.Success)?.data
        if (weather == null) {
            _irrigationPlanState.value = ActionState.Error("Fetch local weather first to build your watering plan.")
            return
        }
        viewModelScope.launch {
            _irrigationPlanState.value = ActionState.Loading
            try {
                val plan = aiService.generateIrrigationPlan(
                    cropType = cropType.ifBlank { "General Crops" },
                    soilType = soilType,
                    moisturePercent = moisturePercent.coerceIn(0, 100),
                    growthStage = growthStage.ifBlank { "Vegetative" },
                    weather = weather
                )
                _irrigationPlanState.value = ActionState.Success(plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Irrigation plan timed out", e)
                _irrigationPlanState.value = ActionState.Error("Plan request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Irrigation plan failed: ${FieldWiseAiService.describeAiError(e)}", e)
                _irrigationPlanState.value = ActionState.Error(
                    FieldWiseAiService.describeAiError(e, "Could not generate irrigation plan.")
                )
            }
        }
    }

    // ---- Voice Transcription (Gemini 3.5 Transcribe) ----
    private val _transcriptionState = MutableStateFlow<ActionState<String>>(ActionState.Idle)
    val transcriptionState: StateFlow<ActionState<String>> = _transcriptionState.asStateFlow()

    private val _lastSourceType = MutableStateFlow(AudioSourceType.LIVE_MIC)
    val lastSourceType: StateFlow<AudioSourceType> = _lastSourceType.asStateFlow()

    private val _lastDurationSeconds = MutableStateFlow(0L)
    val lastDurationSeconds: StateFlow<Long> = _lastDurationSeconds.asStateFlow()

    fun transcribeRecordedFile(
        file: File,
        durationSeconds: Long,
        cropContext: String,
        peakAmplitude: Int = -1
    ) {
        viewModelScope.launch {
            _transcriptionState.value = ActionState.Loading
            _lastSourceType.value = AudioSourceType.LIVE_MIC
            _lastDurationSeconds.value = durationSeconds
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                if (bytes.size < 512) {
                    _transcriptionState.value = ActionState.Error(
                        "Recording was too short or empty. Speak for at least a second and try again."
                    )
                    return@launch
                }
                val transcript = aiService.transcribeAudio(
                    audioBytes = bytes,
                    mimeType = "audio/mp4",
                    cropContext = cropContext,
                    isSilentMicLikely = (peakAmplitude == 0)
                )
                _transcriptionState.value = ActionState.Success(transcript)
            } catch (e: NoSpeechDetectedException) {
                Log.w(TAG, "No speech detected in recorded audio (duration=${durationSeconds}s, peak=$peakAmplitude)")
                _transcriptionState.value = ActionState.Error(
                    e.message ?: "No speech was detected in this recording."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio transcription timed out", e)
                _transcriptionState.value = ActionState.Error("Transcription timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed: ${FieldWiseAiService.describeAiError(e)}", e)
                _transcriptionState.value = ActionState.Error(
                    FieldWiseAiService.describeAiError(e, "Transcription failed. Check your connection and try again.")
                )
            } finally {
                withContext(Dispatchers.IO) { runCatching { file.delete() } }
            }
        }
    }

    fun transcribeUploadedUri(context: Context, uri: Uri, cropContext: String) {
        viewModelScope.launch {
            _transcriptionState.value = ActionState.Loading
            _lastSourceType.value = AudioSourceType.UPLOADED_AUDIO
            _lastDurationSeconds.value = 0L
            try {
                val appContext = context.applicationContext
                val (bytes, mime) = withContext(Dispatchers.IO) {
                    val mimeType = appContext.contentResolver.getType(uri)
                        ?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
                    val data = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read selected audio file.")
                    data to mimeType
                }
                val transcript = aiService.transcribeAudio(bytes, mime, cropContext)
                _transcriptionState.value = ActionState.Success(transcript)
            } catch (e: NoSpeechDetectedException) {
                Log.w(TAG, "No speech detected in uploaded audio")
                _transcriptionState.value = ActionState.Error(
                    e.message ?: "No speech was detected in the selected audio file."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Uploaded audio transcription timed out", e)
                _transcriptionState.value = ActionState.Error("Transcription timed out. Try a shorter clip.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Uploaded audio transcription failed: ${FieldWiseAiService.describeAiError(e)}", e)
                _transcriptionState.value = ActionState.Error(
                    FieldWiseAiService.describeAiError(e, "Could not transcribe this audio file.")
                )
            }
        }
    }

    fun saveVoiceNote(title: String, transcript: String, cropTag: String) {
        viewModelScope.launch {
            val res = farmRepository.saveVoiceNote(
                userId = currentUserId,
                title = title,
                transcript = transcript,
                sourceType = _lastSourceType.value,
                durationSeconds = _lastDurationSeconds.value,
                cropTag = cropTag
            )
            if (res.isSuccess) {
                _transcriptionState.value = ActionState.Idle
                _events.tryEmit("Voice field note saved.")
            } else {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Failed to save note.")
            }
        }
    }

    fun clearTranscription() {
        _transcriptionState.value = ActionState.Idle
    }

    fun deleteVoiceNote(noteId: String) {
        viewModelScope.launch {
            val res = farmRepository.deleteVoiceNote(currentUserId, noteId)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Could not delete note.")
            }
        }
    }

    // ---- Farm Plots & Tasks ----
    fun addPlot(
        name: String,
        cropType: String,
        areaAcres: Double,
        soilType: SoilType,
        moisturePercent: Int,
        growthStage: String,
        notes: String
    ) {
        viewModelScope.launch {
            val res = farmRepository.addPlot(
                currentUserId, name, cropType, areaAcres, soilType, moisturePercent, growthStage, notes
            )
            _events.tryEmit(
                if (res.isSuccess) "Plot added to your farm."
                else res.exceptionOrNull()?.localizedMessage ?: "Could not add plot."
            )
        }
    }

    fun updatePlotMoisture(plotId: String, moisturePercent: Int) {
        viewModelScope.launch {
            val res = farmRepository.updatePlotMoisture(currentUserId, plotId, moisturePercent)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Could not update moisture.")
            }
        }
    }

    fun deletePlot(plotId: String) {
        viewModelScope.launch {
            val res = farmRepository.deletePlot(currentUserId, plotId)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Could not delete plot.")
            }
        }
    }

    fun addTask(title: String, category: TaskCategory, plotName: String, dueDateLabel: String) {
        viewModelScope.launch {
            val res = farmRepository.addTask(currentUserId, title, category, plotName, dueDateLabel)
            _events.tryEmit(
                if (res.isSuccess) "Task added."
                else res.exceptionOrNull()?.localizedMessage ?: "Could not add task."
            )
        }
    }

    fun toggleTaskCompleted(taskId: String, completed: Boolean) {
        viewModelScope.launch {
            val res = farmRepository.toggleTaskCompleted(currentUserId, taskId, completed)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Could not update task.")
            }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            val res = farmRepository.deleteTask(currentUserId, taskId)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Could not delete task.")
            }
        }
    }

    // ---- AI Agronomist Chat ----
    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = "welcome",
                role = "model",
                text = "Hello! I'm FieldWise AI, your agronomist assistant. Ask me about pests, fertilizer timing, soil pH, crop rotation, or share a field note to get tailored advice."
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isChatSending.value) return

        val historySnapshot = _chatMessages.value.filter { it.id != "welcome" }
        val userMsg = ChatMessage(id = UUID.randomUUID().toString(), role = "user", text = trimmed)
        val modelId = UUID.randomUUID().toString()
        val placeholderMsg = ChatMessage(id = modelId, role = "model", text = "", isStreaming = true)

        _chatMessages.value = _chatMessages.value + userMsg + placeholderMsg
        _isChatSending.value = true
        _chatError.value = null

        val farmContext = buildFarmContextSummary()

        viewModelScope.launch {
            try {
                val reply = aiService.streamAgronomistReply(
                    historyMessages = historySnapshot,
                    userMessage = trimmed,
                    farmContextSummary = farmContext
                ) { partial ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == modelId) msg.copy(text = partial, isStreaming = true) else msg
                    }
                }
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == modelId) {
                        msg.copy(
                            text = reply.ifBlank { "I didn't receive a response. Please try again." },
                            isStreaming = false
                        )
                    } else msg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == modelId && it.text.isEmpty() }
                _chatError.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = FieldWiseAiService.describeAiError(e, "Failed to reach FieldWise AI.")
                Log.e(TAG, "Chat failed: $detail", e)
                _chatMessages.value = _chatMessages.value.filterNot {
                    (it.id == modelId && it.text.isEmpty()) || it.id == userMsg.id
                }
                _chatError.value = detail
            } finally {
                _isChatSending.value = false
            }
        }
    }

    fun clearChat() {
        _chatError.value = null
        _chatMessages.value = listOf(
            ChatMessage(
                id = "welcome",
                role = "model",
                text = "Fresh field session started. What crop or field question can I help with today?"
            )
        )
    }

    private fun buildFarmContextSummary(): String {
        val plots = (plotsState.value as? UiState.Success)?.data.orEmpty()
        val weather = (weatherState.value as? ActionState.Success)?.data
        val plotsPart = if (plots.isEmpty()) {
            "No plots logged yet."
        } else {
            plots.take(6).joinToString("; ") {
                "${it.name}: ${it.cropType}, ${it.areaAcres}ac, ${SoilType.fromRaw(it.soilType).label} soil, ${it.moisturePercent}% moisture, stage ${it.growthStage}"
            }
        }
        val weatherPart = if (weather == null) {
            "No location weather loaded."
        } else {
            "${weather.locationName}: ${weather.temperatureC}C, ${weather.conditionLabel}, humidity ${weather.humidityPercent}%, rain today ${weather.todayRainMm}mm (${weather.todayRainChancePercent}%), ET0 ${weather.todayEt0Mm}mm"
        }
        return "Plots: $plotsPart Weather: $weatherPart"
    }
}
