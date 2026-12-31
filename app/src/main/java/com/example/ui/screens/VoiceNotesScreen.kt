package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.FieldAudioRecorder
import com.example.data.AudioSourceType
import com.example.data.UiState
import com.example.data.VoiceFieldNote
import com.example.ui.components.FieldWiseEmptyState
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.viewmodel.ActionState
import com.example.viewmodel.FieldWiseViewModel
import kotlinx.coroutines.delay

@Composable
fun VoiceNotesScreen(
    viewModel: FieldWiseViewModel,
    onAskAboutTranscript: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val recorder = remember(context) { FieldAudioRecorder(context.applicationContext) }
    val transcriptionState by viewModel.transcriptionState.collectAsStateWithLifecycle()
    val notesState by viewModel.voiceNotesState.collectAsStateWithLifecycle()
    val lastSourceType by viewModel.lastSourceType.collectAsStateWithLifecycle()

    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var recordingStartMs by remember { mutableLongStateOf(0L) }
    var cropContext by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var editableTranscript by remember { mutableStateOf("") }
    var micNotice by remember { mutableStateOf<String?>(null) }
    val waveform = remember { mutableStateListOf<Float>().apply { repeat(28) { add(0.08f) } } }

    DisposableEffect(Unit) {
        onDispose { recorder.stopRecordingQuietly() }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            while (isRecording) {
                elapsedSeconds = ((System.currentTimeMillis() - recordingStartMs) / 1000L).coerceAtLeast(0L)
                val amp = recorder.getNormalizedAmplitude()
                if (waveform.size >= 28) waveform.removeAt(0)
                waveform.add(amp)
                delay(120L)
            }
        }
    }

    LaunchedEffect(transcriptionState) {
        if (transcriptionState is ActionState.Success) {
            editableTranscript = (transcriptionState as ActionState.Success<String>).data
            if (noteTitle.isBlank()) {
                noteTitle = if (cropContext.isNotBlank()) "$cropContext Field Note" else "Field Observation"
            }
        }
    }

    val startMicCapture: () -> Unit = {
        try {
            micNotice = null
            elapsedSeconds = 0L
            recordingStartMs = System.currentTimeMillis()
            waveform.clear()
            repeat(28) { waveform.add(0.08f) }
            recorder.startRecording()
            isRecording = true
        } catch (e: Exception) {
            micNotice = e.localizedMessage ?: "Unable to start microphone recording."
            isRecording = false
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startMicCapture()
        else micNotice = "Microphone permission denied. You can still upload an audio file below."
    }

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.transcribeUploadedUri(context, uri, cropContext)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroBannerCard(
                    imageRes = R.drawable.img_voice_notes_1798641177232,
                    contentDescription = stringResource(R.string.cd_voice_notes),
                    eyebrow = "Gemini 3.5 Transcribe",
                    title = "Voice Field Notes",
                    subtitle = "Record live from the field or upload audio files for accurate, punctuated transcripts.",
                    height = 172.dp
                )
            }

            // Live Recorder & Upload Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OutlinedTextField(
                            value = cropContext,
                            onValueChange = { cropContext = it },
                            label = { Text("Crop / field terminology hint (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("voice_crop_hint_input")
                        )

                        // Waveform Canvas
                        val barColor = if (isRecording) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                ) {
                                    val count = waveform.size.coerceAtLeast(1)
                                    val gap = 4.dp.toPx()
                                    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                                    waveform.forEachIndexed { idx, level ->
                                        val h = (level * size.height).coerceAtLeast(6f)
                                        drawRoundRect(
                                            color = barColor,
                                            topLeft = Offset(idx * (barW + gap), (size.height - h) / 2f),
                                            size = Size(barW, h),
                                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isRecording) {
                                        "Recording · ${formatDuration(elapsedSeconds)}"
                                    } else {
                                        "Ready for live mic or audio upload"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isRecording) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (micNotice != null) {
                            Text(
                                micNotice.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    if (isRecording) {
                                        val duration = ((System.currentTimeMillis() - recordingStartMs) / 1000L)
                                            .coerceAtLeast(elapsedSeconds)
                                        isRecording = false
                                        val file = recorder.stopAndGetFile()
                                        val peak = recorder.lastPeakAmplitude
                                        if (file != null && file.length() >= 512L) {
                                            viewModel.transcribeRecordedFile(
                                                file = file,
                                                durationSeconds = duration.coerceAtLeast(1L),
                                                cropContext = cropContext,
                                                peakAmplitude = peak
                                            )
                                        } else {
                                            file?.delete()
                                            micNotice = "Recording was too short. Speak for at least a second and try again."
                                        }
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) startMicCapture()
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                colors = if (isRecording) {
                                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                shape = CircleShape,
                                enabled = transcriptionState !is ActionState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("record_audio_button")
                            ) {
                                Icon(
                                    if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                    contentDescription = stringResource(
                                        if (isRecording) R.string.cd_stop_record else R.string.cd_record
                                    ),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(if (isRecording) "Stop & Transcribe" else "Record Live")
                            }

                            OutlinedButton(
                                onClick = { audioFilePicker.launch("audio/*") },
                                enabled = !isRecording && transcriptionState !is ActionState.Loading,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("upload_audio_button")
                            ) {
                                Icon(
                                    Icons.Outlined.UploadFile,
                                    contentDescription = stringResource(R.string.cd_upload_audio),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text("Upload Audio")
                            }
                        }
                    }
                }
            }

            // Transcription Progress / Error / Editor
            when (val tState = transcriptionState) {
                is ActionState.Loading -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Column {
                                Text("Transcribing with Gemini 3.5 Transcribe...", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Cleaning filler words & formatting measurements.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                is ActionState.Error -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            tState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is ActionState.Success -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(22.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Transcript Ready", style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    label = lastSourceType.label,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.secondary
                                )
                            }
                            OutlinedTextField(
                                value = noteTitle,
                                onValueChange = { noteTitle = it },
                                label = { Text("Note title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editableTranscript,
                                onValueChange = { editableTranscript = it },
                                label = { Text("Transcribed text") },
                                minLines = 4,
                                maxLines = 10,
                                modifier = Modifier.fillMaxWidth().testTag("transcript_editor")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onAskAboutTranscript(
                                            "Here is my field voice note: \"$editableTranscript\". What actions or checks do you recommend?"
                                        )
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Ask AI")
                                }
                                Button(
                                    onClick = {
                                        viewModel.saveVoiceNote(noteTitle, editableTranscript, cropContext)
                                        noteTitle = ""
                                    },
                                    enabled = editableTranscript.isNotBlank(),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_voice_note_button")
                                ) {
                                    Text("Save Note")
                                }
                            }
                        }
                    }
                }
                is ActionState.Idle -> Unit
            }

            // Saved Notes List
            item {
                SectionHeader(
                    title = "Saved Field Notes",
                    subtitle = "Cloud-synced transcripts"
                )
            }

            when (val state = notesState) {
                is UiState.Loading -> item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> item {
                    Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            FieldWiseEmptyState(
                                icon = Icons.Outlined.AudioFile,
                                title = "No voice notes yet",
                                description = "Capture observations hands-free while walking your rows, or upload a recorded memo to transcribe it."
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { note ->
                            VoiceNoteCard(
                                note = note,
                                onAskAi = {
                                    onAskAboutTranscript(
                                        "Regarding my field note \"${note.title}\": ${note.transcript}. What should I do next?"
                                    )
                                },
                                onDelete = { viewModel.deleteVoiceNote(note.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun VoiceNoteCard(
    note: VoiceFieldNote,
    onAskAi: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val source = AudioSourceType.fromRaw(note.sourceType)

    Surface(
        onClick = { expanded = !expanded },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    val meta = buildList {
                        add(source.label)
                        if (note.durationSeconds > 0L) add(formatDuration(note.durationSeconds))
                        if (note.cropTag.isNotBlank()) add(note.cropTag)
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = note.transcript,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (expanded) 20 else 3
            )
            AnimatedVisibility(visible = expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onAskAi) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Ask Agronomist")
                    }
                }
            }
        }
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "%02d:%02d".format(mins, secs)
}
