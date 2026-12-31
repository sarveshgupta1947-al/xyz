package com.example.core

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class FieldAudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    var lastPeakAmplitude: Int = 0
        private set

    val isRecording: Boolean
        get() = recorder != null

    fun startRecording(): File {
        stopRecordingQuietly()
        lastPeakAmplitude = 0
        val file = File(context.cacheDir, "field_note_${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1)
            setAudioEncodingBitRate(64_000)
            setAudioSamplingRate(16_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mediaRecorder
        outputFile = file
        return file
    }

    fun getNormalizedAmplitude(): Float {
        return try {
            val raw = recorder?.maxAmplitude ?: 0
            if (raw > lastPeakAmplitude) lastPeakAmplitude = raw
            (raw / 24_000f).coerceIn(0.06f, 1f)
        } catch (_: Exception) {
            0.06f
        }
    }

    fun stopAndGetFile(): File? {
        val currentFile = outputFile
        return try {
            // Capture final amplitude reading before stopping.
            val tail = recorder?.maxAmplitude ?: 0
            if (tail > lastPeakAmplitude) lastPeakAmplitude = tail
            recorder?.stop()
            recorder?.release()
            recorder = null
            outputFile = null
            currentFile?.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Exception) {
            stopRecordingQuietly()
            currentFile?.takeIf { it.exists() && it.length() > 0L }
        }
    }

    fun stopRecordingQuietly() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile = null
    }
}
