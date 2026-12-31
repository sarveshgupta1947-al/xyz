package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FarmRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireAuthorizedUser(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before saving farm records.")
        check(uid == expectedUid) { "Active account changed. Please refresh and try again." }
        return uid
    }

    // ---- Plots ----
    fun observePlots(userId: String): Flow<List<FarmPlot>> {
        val path = "users/$userId/plots"
        return db.collection("users").document(userId).collection("plots")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmPlot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val unwrapped = error.unwrapFirestoreError()
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
    }

    suspend fun addPlot(
        userId: String,
        name: String,
        cropType: String,
        areaAcres: Double,
        soilType: SoilType,
        moisturePercent: Int,
        growthStage: String,
        notes: String = ""
    ): Result<Unit> {
        var docPath = "users/$userId/plots"
        return try {
            val uid = requireAuthorizedUser(userId)
            val cleanName = name.trim().take(80)
            val cleanCrop = cropType.trim().take(60)
            val cleanStage = growthStage.trim().ifBlank { "Vegetative" }.take(50)
            val cleanNotes = notes.trim().take(500)
            require(cleanName.isNotEmpty()) { "Plot name is required." }
            require(cleanCrop.isNotEmpty()) { "Crop type is required." }
            val safeArea = areaAcres.coerceIn(0.01, 100000.0)
            val safeMoisture = moisturePercent.coerceIn(0, 100).toLong()

            val docRef = db.collection("users").document(uid).collection("plots").document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("name", cleanName)
                put("cropType", cleanCrop)
                put("areaAcres", safeArea)
                put("soilType", soilType.name)
                put("moisturePercent", safeMoisture)
                put("growthStage", cleanStage)
                if (cleanNotes.isNotEmpty()) put("notes", cleanNotes)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePlotMoisture(userId: String, plotId: String, moisturePercent: Int): Result<Unit> {
        val docPath = "users/$userId/plots/$plotId"
        return try {
            requireAuthorizedUser(userId)
            require(plotId.isNotBlank()) { "Plot ID missing." }
            val safeMoisture = moisturePercent.coerceIn(0, 100).toLong()
            db.document(docPath).update(
                mapOf(
                    "moisturePercent" to safeMoisture,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlot(userId: String, plotId: String): Result<Unit> {
        val docPath = "users/$userId/plots/$plotId"
        return try {
            requireAuthorizedUser(userId)
            require(plotId.isNotBlank()) { "Plot ID missing." }
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Tasks ----
    fun observeTasks(userId: String): Flow<List<FarmTask>> {
        val path = "users/$userId/tasks"
        return db.collection("users").document(userId).collection("tasks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<FarmTask> { it.completed }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
            }
            .catch { error ->
                val unwrapped = error.unwrapFirestoreError()
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
    }

    suspend fun addTask(
        userId: String,
        title: String,
        category: TaskCategory,
        plotName: String = "",
        dueDateLabel: String = "Today"
    ): Result<Unit> {
        var docPath = "users/$userId/tasks"
        return try {
            val uid = requireAuthorizedUser(userId)
            val cleanTitle = title.trim().take(120)
            val cleanPlot = plotName.trim().take(80)
            val cleanDue = dueDateLabel.trim().take(40)
            require(cleanTitle.isNotEmpty()) { "Task title is required." }

            val docRef = db.collection("users").document(uid).collection("tasks").document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("title", cleanTitle)
                put("category", category.name)
                if (cleanPlot.isNotEmpty()) put("plotName", cleanPlot)
                if (cleanDue.isNotEmpty()) put("dueDateLabel", cleanDue)
                put("completed", false)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        val docPath = "users/$userId/tasks/$taskId"
        return try {
            requireAuthorizedUser(userId)
            require(taskId.isNotBlank()) { "Task ID missing." }
            db.document(docPath).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val docPath = "users/$userId/tasks/$taskId"
        return try {
            requireAuthorizedUser(userId)
            require(taskId.isNotBlank()) { "Task ID missing." }
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Crop Diagnoses ----
    fun observeDiagnoses(userId: String): Flow<List<CropDiagnosis>> {
        val path = "users/$userId/diagnoses"
        return db.collection("users").document(userId).collection("diagnoses")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(CropDiagnosis::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val unwrapped = error.unwrapFirestoreError()
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
    }

    suspend fun saveDiagnosis(userId: String, diagnosis: CropDiagnosis): Result<Unit> {
        var docPath = "users/$userId/diagnoses"
        return try {
            val uid = requireAuthorizedUser(userId)
            val docRef = db.collection("users").document(uid).collection("diagnoses").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "cropName" to diagnosis.cropName.trim().ifBlank { "Unknown Crop" }.take(80),
                "conditionName" to diagnosis.conditionName.trim().ifBlank { "Unknown Condition" }.take(120),
                "severity" to DiseaseSeverity.fromRaw(diagnosis.severity).name,
                "confidencePercent" to diagnosis.confidencePercent.coerceIn(0L, 100L),
                "summary" to diagnosis.summary.trim().ifBlank { "Plant assessment completed." }.take(600),
                "symptoms" to diagnosis.symptoms.take(12).map { it.trim().take(480) }.filter { it.isNotEmpty() },
                "organicTreatments" to diagnosis.organicTreatments.take(12).map { it.trim().take(480) }.filter { it.isNotEmpty() },
                "chemicalTreatments" to diagnosis.chemicalTreatments.take(12).map { it.trim().take(480) }.filter { it.isNotEmpty() },
                "preventionTips" to diagnosis.preventionTips.take(12).map { it.trim().take(480) }.filter { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDiagnosis(userId: String, diagnosisId: String): Result<Unit> {
        val docPath = "users/$userId/diagnoses/$diagnosisId"
        return try {
            requireAuthorizedUser(userId)
            require(diagnosisId.isNotBlank()) { "Diagnosis ID missing." }
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Voice Field Notes ----
    fun observeVoiceNotes(userId: String): Flow<List<VoiceFieldNote>> {
        val path = "users/$userId/voiceNotes"
        return db.collection("users").document(userId).collection("voiceNotes")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(VoiceFieldNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val unwrapped = error.unwrapFirestoreError()
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
    }

    suspend fun saveVoiceNote(
        userId: String,
        title: String,
        transcript: String,
        sourceType: AudioSourceType,
        durationSeconds: Long,
        cropTag: String = ""
    ): Result<Unit> {
        var docPath = "users/$userId/voiceNotes"
        return try {
            val uid = requireAuthorizedUser(userId)
            val cleanTitle = title.trim().ifBlank { "Field Note" }.take(120)
            val cleanTranscript = transcript.trim().take(10000)
            val cleanTag = cropTag.trim().take(60)
            require(cleanTranscript.isNotEmpty()) { "Transcript cannot be empty." }

            val docRef = db.collection("users").document(uid).collection("voiceNotes").document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("title", cleanTitle)
                put("transcript", cleanTranscript)
                put("sourceType", sourceType.name)
                put("durationSeconds", durationSeconds.coerceIn(0L, 14400L))
                if (cleanTag.isNotEmpty()) put("cropTag", cleanTag)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVoiceNote(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/voiceNotes/$noteId"
        return try {
            requireAuthorizedUser(userId)
            require(noteId.isNotBlank()) { "Voice note ID missing." }
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
