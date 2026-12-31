package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DailyForecast
import com.example.data.IrrigationRecommendation
import com.example.data.SoilType
import com.example.data.UiState
import com.example.data.WeatherSnapshot
import com.example.ui.components.FieldWiseEmptyState
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.HealthyGreen
import com.example.ui.theme.WarningOchre
import com.example.viewmodel.ActionState
import com.example.viewmodel.FieldWiseViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherIrrigationScreen(
    viewModel: FieldWiseViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val weatherState by viewModel.weatherState.collectAsStateWithLifecycle()
    val locationResults by viewModel.locationResults.collectAsStateWithLifecycle()
    val searchingLocations by viewModel.searchingLocations.collectAsStateWithLifecycle()
    val plotsState by viewModel.plotsState.collectAsStateWithLifecycle()
    val planState by viewModel.irrigationPlanState.collectAsStateWithLifecycle()

    val plots = (plotsState as? UiState.Success)?.data.orEmpty()

    var searchQuery by remember { mutableStateOf("") }
    var cropType by remember { mutableStateOf(plots.firstOrNull()?.cropType ?: "Tomato") }
    var growthStage by remember { mutableStateOf(plots.firstOrNull()?.growthStage ?: "Vegetative") }
    var soilType by remember {
        mutableStateOf(
            plots.firstOrNull()?.let { SoilType.fromRaw(it.soilType) } ?: SoilType.LOAM
        )
    }
    var moisturePercent by remember {
        mutableFloatStateOf(plots.firstOrNull()?.moisturePercent?.toFloat() ?: 40f)
    }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            permissionNotice = null
            viewModel.fetchWeatherFromDeviceGps(context)
        } else {
            permissionNotice = "Location permission denied. Search any city or farm region above."
        }
    }

    val requestGpsWeather: () -> Unit = {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            permissionNotice = null
            viewModel.fetchWeatherFromDeviceGps(context)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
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
                    imageRes = R.drawable.img_weather_field_1798641178405,
                    contentDescription = stringResource(R.string.cd_weather_field),
                    eyebrow = "Open-Meteo Live Weather",
                    title = "Weather & Irrigation",
                    subtitle = "Local forecasts & ET₀ evapotranspiration paired with AI watering advice.",
                    height = 172.dp
                )
            }

            // Location Search + GPS
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    viewModel.searchLocations(it)
                                },
                                label = { Text("Search city or region") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("weather_city_input")
                            )
                            Surface(
                                onClick = requestGpsWeather,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("use_gps_button")
                            ) {
                                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.MyLocation,
                                        contentDescription = stringResource(R.string.cd_use_gps),
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }

                        if (permissionNotice != null) {
                            Text(
                                permissionNotice.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        if (searchingLocations) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Searching locations...", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (locationResults.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    locationResults.forEachIndexed { index, loc ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    searchQuery = loc.displayName
                                                    viewModel.clearLocationResults()
                                                    viewModel.fetchWeatherForCoordinates(
                                                        loc.latitude,
                                                        loc.longitude,
                                                        loc.displayName
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.LocationOn,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(loc.displayName, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        if (index < locationResults.lastIndex) HorizontalDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Weather Data Display
            when (val wState = weatherState) {
                is ActionState.Idle -> item {
                    FieldWiseEmptyState(
                        icon = Icons.Outlined.WbSunny,
                        title = "Load your local weather",
                        description = "Search your town or tap GPS to fetch live temperature, rainfall probability, and ET₀ evaporation.",
                        action = {
                            OutlinedButton(onClick = requestGpsWeather) {
                                Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Use My Location")
                            }
                        }
                    )
                }
                is ActionState.Loading -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text("Fetching live Open-Meteo forecast...", style = MaterialTheme.typography.bodyMedium)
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
                            wState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is ActionState.Success -> {
                    item {
                        LiveWeatherCard(
                            weather = wState.data,
                            onRefresh = {
                                viewModel.fetchWeatherForCoordinates(
                                    wState.data.latitude,
                                    wState.data.longitude,
                                    wState.data.locationName
                                )
                            }
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(wState.data.forecast, key = { it.date }) { day ->
                                ForecastDayChip(day)
                            }
                        }
                    }
                }
            }

            // Irrigation Planner Form
            item {
                SectionHeader(
                    title = "AI Irrigation Planner",
                    subtitle = "Tailored watering schedule for crop & soil moisture"
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (plots.isNotEmpty()) {
                            Text("Quick Fill from Saved Plots", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(plots, key = { it.id }) { plot ->
                                    FilterChip(
                                        selected = cropType.equals(plot.cropType, ignoreCase = true) &&
                                            moisturePercent.roundToInt() == plot.moisturePercent.toInt(),
                                        onClick = {
                                            cropType = plot.cropType
                                            growthStage = plot.growthStage
                                            soilType = SoilType.fromRaw(plot.soilType)
                                            moisturePercent = plot.moisturePercent.toFloat()
                                        },
                                        label = { Text("${plot.name} (${plot.cropType})") }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = cropType,
                                onValueChange = { cropType = it },
                                label = { Text("Crop Type") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("irrigation_crop_input")
                            )
                            OutlinedTextField(
                                value = growthStage,
                                onValueChange = { growthStage = it },
                                label = { Text("Growth Stage") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Soil Texture", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SoilType.entries.forEach { option ->
                                FilterChip(
                                    selected = soilType == option,
                                    onClick = { soilType = option },
                                    label = { Text(option.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Current Soil Moisture", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${moisturePercent.roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Slider(
                            value = moisturePercent,
                            onValueChange = { moisturePercent = it },
                            valueRange = 0f..100f,
                            modifier = Modifier.testTag("moisture_slider")
                        )

                        Button(
                            onClick = {
                                viewModel.generateIrrigationPlan(
                                    cropType = cropType,
                                    soilType = soilType,
                                    moisturePercent = moisturePercent.roundToInt(),
                                    growthStage = growthStage
                                )
                            },
                            enabled = weatherState is ActionState.Success && planState !is ActionState.Loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("generate_irrigation_button")
                        ) {
                            if (planState is ActionState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Generate Daily Watering Plan")
                            }
                        }
                        if (weatherState !is ActionState.Success) {
                            Text(
                                "Fetch local weather above to unlock AI watering recommendations.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Irrigation Recommendation Result
            when (val pState = planState) {
                is ActionState.Error -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            pState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is ActionState.Success -> item {
                    IrrigationRecommendationCard(pState.data)
                }
                else -> Unit
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun LiveWeatherCard(weather: WeatherSnapshot, onRefresh: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        weather.locationName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        "${weather.temperatureC.roundToInt()}°C · ${weather.conditionLabel}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_weather),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                WeatherStat(Icons.Outlined.WaterDrop, "Humidity", "${weather.humidityPercent}%")
                WeatherStat(Icons.Outlined.Grain, "Rain", "${weather.todayRainMm}mm (${weather.todayRainChancePercent}%)")
                WeatherStat(Icons.Outlined.Air, "Wind", "${weather.windKmh.roundToInt()} km/h")
                WeatherStat(Icons.Outlined.WbSunny, "ET₀", "${weather.todayEt0Mm} mm")
            }
        }
    }
}

@Composable
private fun WeatherStat(icon: ImageVector, label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
        Text(value, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ForecastDayChip(day: DailyForecast) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.width(114.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(day.date.takeLast(5), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                "${day.maxTempC.roundToInt()}° / ${day.minTempC.roundToInt()}°",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                day.conditionLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                "Rain ${day.rainChancePercent}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun IrrigationRecommendationCard(plan: IrrigationRecommendation) {
    val (badgeBg, badgeFg, badgeLabel) = when (plan.decision) {
        "WATER_NOW" -> Triple(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.tertiary, "Water Today")
        "DELAY_FOR_RAIN" -> Triple(MaterialTheme.colorScheme.primaryContainer, HealthyGreen, "Delay for Rain")
        "LIGHT_MIST" -> Triple(MaterialTheme.colorScheme.secondaryContainer, WarningOchre, "Light Watering")
        else -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface, "Hold Off")
    }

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
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(label = badgeLabel, containerColor = badgeBg, contentColor = badgeFg, icon = Icons.Outlined.WaterDrop)
                Text(
                    "Recheck in ${plan.nextCheckHours}h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(plan.headline, style = MaterialTheme.typography.headlineSmall)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Volume", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "%.1f L/m²".format(plan.waterAmountLitersPerSqM),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Duration", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${plan.durationMinutes} min",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                Text("Best window: ${plan.bestTimeWindow}", style = MaterialTheme.typography.labelLarge)
            }

            Text(plan.reasoning, style = MaterialTheme.typography.bodyMedium)

            if (plan.soilTips.isNotEmpty()) {
                HorizontalDivider()
                Text("Moisture & Soil Tips", style = MaterialTheme.typography.labelLarge)
                plan.soilTips.forEach { tip ->
                    Text("• $tip", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
