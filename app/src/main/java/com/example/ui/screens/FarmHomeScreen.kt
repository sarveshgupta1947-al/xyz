package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Agriculture
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Grass
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.FarmPlot
import com.example.data.FarmTask
import com.example.data.SoilType
import com.example.data.TaskCategory
import com.example.data.UiState
import com.example.data.WeatherSnapshot
import com.example.ui.components.FieldWiseEmptyState
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.viewmodel.ActionState
import com.example.viewmodel.FieldWiseViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmHomeScreen(
    viewModel: FieldWiseViewModel,
    userDisplayName: String,
    userEmail: String,
    onNavigateToTab: (Int) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plotsState by viewModel.plotsState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val diagnosesState by viewModel.diagnosesState.collectAsStateWithLifecycle()
    val voiceNotesState by viewModel.voiceNotesState.collectAsStateWithLifecycle()
    val weatherState by viewModel.weatherState.collectAsStateWithLifecycle()

    var showAddPlotSheet by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    val plots = (plotsState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val pendingTasksCount = tasks.count { !it.completed }
    val scansCount = (diagnosesState as? UiState.Success)?.data?.size ?: 0
    val voiceCount = (voiceNotesState as? UiState.Success)?.data?.size ?: 0
    val weather = (weatherState as? ActionState.Success)?.data

    val firstName = userDisplayName.substringBefore(" ").ifBlank { "Farmer" }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Good day, $firstName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "FieldWise Farm Dashboard",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        onClick = { showAccountDialog = true },
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.testTag("profile_button")
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Person,
                                contentDescription = stringResource(R.string.cd_profile),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                HeroBannerCard(
                    imageRes = R.drawable.img_hero_farm_1798641174207,
                    contentDescription = stringResource(R.string.cd_hero_farm),
                    eyebrow = if (weather != null) weather.locationName else "Live AI Farm Hub",
                    title = if (weather != null) "${weather.temperatureC.roundToInt()}°C · ${weather.conditionLabel}" else "Monitor Every Acre",
                    subtitle = if (weather != null) {
                        "Humidity ${weather.humidityPercent}% · Rain chance ${weather.todayRainChancePercent}% · ET₀ ${weather.todayEt0Mm} mm"
                    } else {
                        "Tap Weather to load local forecasts and smart daily watering advice."
                    },
                    trailing = {
                        Surface(
                            onClick = { onNavigateToTab(2) },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.22f)
                        ) {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open weather and irrigation",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                )
            }

            // Glance KPI Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Plots",
                        value = "${plots.size}",
                        icon = Icons.Outlined.Grass,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Tasks",
                        value = "$pendingTasksCount",
                        icon = Icons.Outlined.TaskAlt,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Scans",
                        value = "$scansCount",
                        icon = Icons.Outlined.CameraAlt,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Notes",
                        value = "$voiceCount",
                        icon = Icons.Outlined.Mic,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Quick AI Tools 2x2 Grid
            item {
                SectionHeader(title = "Field Tools")
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickToolCard(
                            title = "Crop Doctor",
                            subtitle = "Photo disease diagnosis",
                            icon = Icons.Outlined.CameraAlt,
                            container = MaterialTheme.colorScheme.primaryContainer,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onNavigateToTab(1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_tool_doctor")
                        )
                        QuickToolCard(
                            title = "Irrigation",
                            subtitle = "Weather & watering plan",
                            icon = Icons.Outlined.WaterDrop,
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { onNavigateToTab(2) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_tool_weather")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickToolCard(
                            title = "Voice Notes",
                            subtitle = "Gemini 3.5 Transcribe",
                            icon = Icons.Outlined.Mic,
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = { onNavigateToTab(3) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_tool_voice")
                        )
                        QuickToolCard(
                            title = "Ask AI",
                            subtitle = "Field agronomist chat",
                            icon = Icons.Outlined.AutoAwesome,
                            container = MaterialTheme.colorScheme.surfaceContainerHigh,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onNavigateToTab(4) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_tool_ask")
                        )
                    }
                }
            }

            // Farm Plots Section
            item {
                SectionHeader(
                    title = "My Farm Plots",
                    subtitle = "Track crop stage & soil moisture",
                    action = {
                        OutlinedButton(
                            onClick = { showAddPlotSheet = true },
                            modifier = Modifier.testTag("add_plot_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Add Plot")
                        }
                    }
                )
            }

            when (val state = plotsState) {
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
                                icon = Icons.Outlined.Agriculture,
                                title = "No plots tracked yet",
                                description = "Add a field or bed to link its crop type, soil texture, and moisture level to your daily irrigation plan.",
                                action = {
                                    Button(onClick = { showAddPlotSheet = true }) {
                                        Text("Add First Plot")
                                    }
                                }
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { plot ->
                            PlotCard(
                                plot = plot,
                                onUpdateMoisture = { newVal -> viewModel.updatePlotMoisture(plot.id, newVal) },
                                onDelete = { viewModel.deletePlot(plot.id) }
                            )
                        }
                    }
                }
            }

            // Daily Tasks Section
            item {
                SectionHeader(
                    title = "Field Tasks",
                    subtitle = "$pendingTasksCount remaining",
                    action = {
                        OutlinedButton(
                            onClick = { showAddTaskDialog = true },
                            modifier = Modifier.testTag("add_task_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Add Task")
                        }
                    }
                )
            }

            when (val state = tasksState) {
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
                                icon = Icons.Outlined.CheckCircle,
                                title = "All caught up",
                                description = "Add watering, fertilizing, pest scouting, or harvest reminders to keep your crew aligned."
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { task ->
                            TaskRowCard(
                                task = task,
                                onToggle = { checked -> viewModel.toggleTaskCompleted(task.id, checked) },
                                onDelete = { viewModel.deleteTask(task.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddPlotSheet) {
        AddPlotBottomSheet(
            onDismiss = { showAddPlotSheet = false },
            onSave = { name, crop, acres, soil, moisture, stage, notes ->
                viewModel.addPlot(name, crop, acres, soil, moisture, stage, notes)
                showAddPlotSheet = false
            }
        )
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            plots = plots,
            onDismiss = { showAddTaskDialog = false },
            onSave = { title, category, plotName, due ->
                viewModel.addTask(title, category, plotName, due)
                showAddTaskDialog = false
            }
        )
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(userDisplayName.ifBlank { "FieldWise Grower" }, style = MaterialTheme.typography.titleMedium)
                    Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Signed in with Google. All farm records are synced privately to your account.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountDialog = false }) {
                    Text("Close")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccountDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Text(stringResource(R.string.sign_out))
                }
            }
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    container: Color,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = container,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlotCard(
    plot: FarmPlot,
    onUpdateMoisture: (Int) -> Unit,
    onDelete: () -> Unit
) {
    var editingMoisture by remember { mutableStateOf(false) }
    var draftMoisture by remember(plot.moisturePercent) { mutableFloatStateOf(plot.moisturePercent.toFloat()) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plot.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${plot.cropType} · ${plot.areaAcres} ac · ${SoilType.fromRaw(plot.soilType).label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = plot.growthStage,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editingMoisture = !editingMoisture }
                    .padding(vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Outlined.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Soil Moisture", style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    "${plot.moisturePercent}% · Tap to adjust",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (plot.moisturePercent / 100f).coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            AnimatedVisibility(visible = editingMoisture) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Slider(
                        value = draftMoisture,
                        onValueChange = { draftMoisture = it },
                        valueRange = 0f..100f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { editingMoisture = false }) { Text("Cancel") }
                        Button(onClick = {
                            onUpdateMoisture(draftMoisture.roundToInt())
                            editingMoisture = false
                        }) {
                            Text("Save ${draftMoisture.roundToInt()}%")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRowCard(
    task: FarmTask,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.completed,
                onCheckedChange = onToggle
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                val meta = listOfNotNull(
                    TaskCategory.fromRaw(task.category).label,
                    task.plotName.takeIf { it.isNotBlank() },
                    task.dueDateLabel.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPlotBottomSheet(
    onDismiss: () -> Unit,
    onSave: (String, String, Double, SoilType, Int, String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var crop by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("1.5") }
    var soil by remember { mutableStateOf(SoilType.LOAM) }
    var moisture by remember { mutableFloatStateOf(45f) }
    var stage by remember { mutableStateOf("Vegetative") }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Add Farm Plot", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Plot Name (e.g. South Ridge)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("plot_name_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = crop,
                    onValueChange = { crop = it },
                    label = { Text("Crop Type") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f).testTag("plot_crop_input")
                )
                OutlinedTextField(
                    value = area,
                    onValueChange = { area = it },
                    label = { Text("Acres") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(0.8f)
                )
            }
            Text("Soil Texture", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SoilType.entries.forEach { option ->
                    FilterChip(
                        selected = soil == option,
                        onClick = { soil = option },
                        label = { Text(option.label) }
                    )
                }
            }
            Text("Initial Soil Moisture: ${moisture.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(value = moisture, onValueChange = { moisture = it }, valueRange = 0f..100f)
            OutlinedTextField(
                value = stage,
                onValueChange = { stage = it },
                label = { Text("Growth Stage") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val acres = area.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 1.0
                    onSave(name, crop, acres, soil, moisture.roundToInt(), stage, notes)
                },
                enabled = name.isNotBlank() && crop.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_plot_button")
            ) {
                Text("Save Plot")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AddTaskDialog(
    plots: List<FarmPlot>,
    onDismiss: () -> Unit,
    onSave: (String, TaskCategory, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(TaskCategory.IRRIGATION) }
    var plotName by remember { mutableStateOf(plots.firstOrNull()?.name.orEmpty()) }
    var due by remember { mutableStateOf("Today") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Field Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                )
                OutlinedTextField(
                    value = plotName,
                    onValueChange = { plotName = it },
                    label = { Text("Plot name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = due,
                    onValueChange = { due = it },
                    label = { Text("Due (e.g. Today, Tomorrow)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TaskCategory.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { cat ->
                                FilterChip(
                                    selected = category == cat,
                                    onClick = { category = cat },
                                    label = { Text(cat.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onSave(title, category, plotName, due) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("save_task_button")
            ) {
                Text("Save Task")
            }
        }
    )
}
