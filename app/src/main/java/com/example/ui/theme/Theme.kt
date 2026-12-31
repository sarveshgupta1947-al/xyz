package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestEmerald,
    onPrimary = Color.White,
    primaryContainer = SageMist,
    onPrimaryContainer = DeepCanopy,
    secondary = HarvestAmber,
    onSecondary = Color.White,
    secondaryContainer = WarmWheat,
    onSecondaryContainer = DeepAmber,
    tertiary = IrrigationTeal,
    onTertiary = Color.White,
    tertiaryContainer = MistAqua,
    onTertiaryContainer = DeepTeal,
    background = Parchment,
    onBackground = WarmBark,
    surface = Parchment,
    onSurface = WarmBark,
    surfaceVariant = CreamStone,
    onSurfaceVariant = MossMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Linen,
    surfaceContainer = CreamStone,
    surfaceContainerHigh = Oat,
    surfaceContainerHighest = Color(0xFFD8CEB8),
    outline = SageOutline,
    outlineVariant = SageOutlineVariant,
    error = RustError,
    onError = Color.White,
    errorContainer = RustErrorContainer,
    onErrorContainer = Color(0xFF5A160E)
)

private val DarkColorScheme = darkColorScheme(
    primary = SageLeaf,
    onPrimary = DeepCanopy,
    primaryContainer = ForestEmerald,
    onPrimaryContainer = SageMist,
    secondary = HarvestAmberBright,
    onSecondary = DeepAmber,
    secondaryContainer = Color(0xFF5E3A08),
    onSecondaryContainer = WarmWheat,
    tertiary = IrrigationTealBright,
    onTertiary = DeepTeal,
    tertiaryContainer = Color(0xFF13484A),
    onTertiaryContainer = MistAqua,
    background = DeepLoam,
    onBackground = CreamInk,
    surface = DeepLoam,
    onSurface = CreamInk,
    surfaceVariant = PineSurfaceHigh,
    onSurfaceVariant = SoftSageInk,
    surfaceContainerLowest = Color(0xFF0A110D),
    surfaceContainerLow = PineSurface,
    surfaceContainer = PineSurfaceHigh,
    surfaceContainerHigh = PineSurfaceHighest,
    surfaceContainerHighest = Color(0xFF324B3D),
    outline = DarkOutline,
    outlineVariant = Color(0xFF28372E),
    error = RustErrorDark,
    onError = Color(0xFF47120C),
    errorContainer = RustErrorContainerDark,
    onErrorContainer = RustErrorContainer
)

val FieldWiseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FieldWiseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FieldWiseTypography,
        shapes = FieldWiseShapes,
        content = content
    )
}
