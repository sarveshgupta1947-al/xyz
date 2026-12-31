package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SoilType(val label: String) {
    LOAM("Loam"),
    CLAY("Clay"),
    SANDY("Sandy"),
    SILT("Silt"),
    PEAT("Peat");

    companion object {
        fun fromRaw(raw: String): SoilType =
            entries.firstOrNull { it.name == raw } ?: LOAM
    }
}

enum class TaskCategory(val label: String) {
    IRRIGATION("Irrigation"),
    FERTILIZE("Fertilize"),
    PEST_CONTROL("Pest Control"),
    HARVEST("Harvest"),
    PLANTING("Planting"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): TaskCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class DiseaseSeverity(val label: String) {
    HEALTHY("Healthy"),
    LOW("Low"),
    MODERATE("Moderate"),
    SEVERE("Severe"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String): DiseaseSeverity =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

enum class AudioSourceType(val label: String) {
    LIVE_MIC("Live Mic"),
    UPLOADED_AUDIO("Audio File");

    companion object {
        fun fromRaw(raw: String): AudioSourceType =
            entries.firstOrNull { it.name == raw } ?: LIVE_MIC
    }
}

@Keep
@IgnoreExtraProperties
data class FarmPlot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val cropType: String = "",
    val areaAcres: Double = 1.0,
    val soilType: String = SoilType.LOAM.name,
    val moisturePercent: Long = 50L,
    val growthStage: String = "Vegetative",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FarmTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = TaskCategory.OTHER.name,
    val plotName: String = "",
    val dueDateLabel: String = "",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CropDiagnosis(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cropName: String = "",
    val conditionName: String = "",
    val severity: String = DiseaseSeverity.MODERATE.name,
    val confidencePercent: Long = 0L,
    val summary: String = "",
    val symptoms: List<String> = emptyList(),
    val organicTreatments: List<String> = emptyList(),
    val chemicalTreatments: List<String> = emptyList(),
    val preventionTips: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoiceFieldNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val transcript: String = "",
    val sourceType: String = AudioSourceType.LIVE_MIC.name,
    val durationSeconds: Long = 0L,
    val cropTag: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class IrrigationRecommendation(
    val decision: String, // WATER_NOW, DELAY_FOR_RAIN, LIGHT_MIST, HOLD_OFF
    val headline: String,
    val waterAmountLitersPerSqM: Double,
    val durationMinutes: Int,
    val bestTimeWindow: String,
    val reasoning: String,
    val nextCheckHours: Int,
    val soilTips: List<String>
)

data class ChatMessage(
    val id: String,
    val role: String, // "user" or "model"
    val text: String,
    val isStreaming: Boolean = false
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
