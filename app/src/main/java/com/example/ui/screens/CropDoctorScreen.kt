package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CropDiagnosis
import com.example.data.DiseaseSeverity
import com.example.data.UiState
import com.example.ui.components.FieldWiseEmptyState
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeverityBadge
import com.example.viewmodel.ActionState
import com.example.viewmodel.FieldWiseViewModel

@Composable
fun CropDoctorScreen(
    viewModel: FieldWiseViewModel,
    onAskAboutDiagnosis: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val diagnosisResult by viewModel.diagnosisResult.collectAsStateWithLifecycle()
    val diagnosisSaved by viewModel.diagnosisSaved.collectAsStateWithLifecycle()
    val historyState by viewModel.diagnosesState.collectAsStateWithLifecycle()

    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cropHint by remember { mutableStateOf("") }
    var photoLoadError by remember { mutableStateOf<String?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val maxDim = 1024
                        val w = info.size.width
                        val h = info.size.height
                        if (w > maxDim || h > maxDim) {
                            val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
                            decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                        }
                        decoder.isMutableRequired = false
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                selectedBitmap = decoded
                photoLoadError = null
                viewModel.clearDiagnosisResult()
            } catch (e: Exception) {
                photoLoadError = e.localizedMessage ?: "Failed to load selected image."
            }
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
                    imageRes = R.drawable.img_crop_diagnose_1798641174712,
                    contentDescription = stringResource(R.string.cd_crop_diagnose),
                    eyebrow = "AI Plant Pathology",
                    title = "Crop Doctor",
                    subtitle = "Upload a photo of a sick leaf to identify diseases with organic and chemical treatments.",
                    height = 172.dp
                )
            }

            // Image Upload Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val bmp = selectedBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Selected plant photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        pickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("pick_plant_photo_box"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Outlined.CameraAlt,
                                        contentDescription = stringResource(R.string.cd_pick_image),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Tap to choose plant photo",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Uses zero-permission Android Photo Picker",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (photoLoadError != null) {
                            Text(
                                text = photoLoadError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        OutlinedTextField(
                            value = cropHint,
                            onValueChange = { cropHint = it },
                            label = { Text("Crop name hint (optional, e.g. Tomato)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("crop_hint_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    pickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f).height(50.dp).testTag("choose_photo_button")
                            ) {
                                Text(if (bmp == null) "Select Photo" else "Change Photo")
                            }
                            Button(
                                onClick = {
                                    if (bmp != null) viewModel.analyzePlantImage(bmp, cropHint)
                                },
                                enabled = bmp != null && diagnosisResult !is ActionState.Loading,
                                modifier = Modifier.weight(1f).height(50.dp).testTag("analyze_plant_button")
                            ) {
                                if (diagnosisResult is ActionState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Diagnose")
                                }
                            }
                        }
                    }
                }
            }

            // Live Diagnosis Result
            when (val res = diagnosisResult) {
                is ActionState.Loading -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Column {
                                Text("Inspecting foliage...", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Checking lesions, yellowing, pests & treatment options.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            text = res.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is ActionState.Success -> item {
                    DiagnosisResultCard(
                        diagnosis = res.data,
                        isSaved = diagnosisSaved,
                        onSave = { viewModel.saveCurrentDiagnosis(res.data) },
                        onAskFollowUp = {
                            onAskAboutDiagnosis(
                                "I just scanned my ${res.data.cropName} and got ${res.data.conditionName} (${res.data.severity}). Summary: ${res.data.summary} What exact step-by-step action should I take first this week?"
                            )
                        }
                    )
                }
                is ActionState.Idle -> Unit
            }

            // Saved History
            item {
                SectionHeader(
                    title = "Saved Scan Log",
                    subtitle = "Cloud-synced crop health history"
                )
            }

            when (val state = historyState) {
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
                                icon = Icons.Outlined.Eco,
                                title = "No saved diagnoses yet",
                                description = "Analyze a leaf photo above and tap Save to Log to track outbreaks across your season."
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { item ->
                            SavedDiagnosisCard(
                                diagnosis = item,
                                onDelete = { viewModel.deleteDiagnosis(item.id) }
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
private fun DiagnosisResultCard(
    diagnosis: CropDiagnosis,
    isSaved: Boolean,
    onSave: () -> Unit,
    onAskFollowUp: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Organic, 1 = Chemical, 2 = Prevention
    val severity = DiseaseSeverity.fromRaw(diagnosis.severity)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = diagnosis.cropName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = diagnosis.conditionName,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                SeverityBadge(severity = severity)
            }

            // Confidence Meter
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Confidence", style = MaterialTheme.typography.labelMedium)
                    Text("${diagnosis.confidencePercent}%", style = MaterialTheme.typography.labelSmall)
                }
                LinearProgressIndicator(
                    progress = { (diagnosis.confidencePercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                )
            }

            Text(diagnosis.summary, style = MaterialTheme.typography.bodyMedium)

            if (diagnosis.symptoms.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Observed Symptoms", style = MaterialTheme.typography.labelLarge)
                        diagnosis.symptoms.forEach { symptom ->
                            Text("• $symptom", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = listOf("Organic", "Chemical", "Prevention")
                val icons = listOf(Icons.Outlined.Eco, Icons.Outlined.Science, Icons.Outlined.Shield)
                options.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        icon = { Icon(icons[index], contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }

            val activeList = when (selectedTab) {
                0 -> diagnosis.organicTreatments
                1 -> diagnosis.chemicalTreatments
                else -> diagnosis.preventionTips
            }

            if (selectedTab == 1) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "Always follow local agricultural label rates, PPE requirements, and pre-harvest intervals.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeList.isEmpty()) {
                    Text(
                        "No specific recommendations listed for this category.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeList.forEachIndexed { idx, step ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "${idx + 1}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(step, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onAskFollowUp,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Ask Agronomist")
                }
                Button(
                    onClick = onSave,
                    enabled = !isSaved,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_diagnosis_button")
                ) {
                    Icon(
                        if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(if (isSaved) "Saved" else "Save to Log")
                }
            }
        }
    }
}

@Composable
private fun SavedDiagnosisCard(
    diagnosis: CropDiagnosis,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        onClick = { expanded = !expanded },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(diagnosis.conditionName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${diagnosis.cropName} · ${diagnosis.confidencePercent}% confidence",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SeverityBadge(DiseaseSeverity.fromRaw(diagnosis.severity))
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(diagnosis.summary, style = MaterialTheme.typography.bodySmall)
                    if (diagnosis.organicTreatments.isNotEmpty()) {
                        Text("Organic:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        diagnosis.organicTreatments.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    if (diagnosis.chemicalTreatments.isNotEmpty()) {
                        Text("Chemical:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        diagnosis.chemicalTreatments.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
