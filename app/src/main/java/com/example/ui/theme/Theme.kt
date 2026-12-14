package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AccessibilityMode

@Immutable
data class AccessibilityStyle(
    val mode: AccessibilityMode = AccessibilityMode.STANDARD,
    val highContrast: Boolean = false,
    val largeText: Boolean = false,
    val reducedMotion: Boolean = false,
    val minTouchTarget: Dp = 52.dp,
    val cardBorderWidth: Dp = 1.dp,
    val cardBorderColor: Color = CharcoalBorder
)

val LocalAccessibilityStyle = staticCompositionLocalOf { AccessibilityStyle() }

private val StandardDarkScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueBright,
    secondary = SafeEmerald,
    onSecondary = Color(0xFF022117),
    secondaryContainer = SafeEmeraldContainer,
    onSecondaryContainer = Color(0xFF6EE7B7),
    tertiary = CautionAmber,
    onTertiary = Color(0xFF2A1B02),
    tertiaryContainer = CautionAmberContainer,
    onTertiaryContainer = Color(0xFFFCD34D),
    error = UrgentCrimson,
    onError = Color.White,
    errorContainer = UrgentCrimsonContainer,
    onErrorContainer = Color(0xFFFCA5A5),
    background = NavyCanvas,
    onBackground = InkPrimary,
    surface = CharcoalSurface,
    onSurface = InkPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = InkSecondary,
    outline = CharcoalBorder,
    outlineVariant = Color(0xFF1F2D49)
)

private val HighContrastScheme = darkColorScheme(
    primary = ElectricBlueBright,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF0A2548),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF34D399),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF451A03),
    onTertiaryContainer = Color.White,
    error = Color(0xFFFF5A5F),
    onError = Color.Black,
    errorContainer = Color(0xFF5C0F14),
    onErrorContainer = Color.White,
    background = PureBlack,
    onBackground = Color.White,
    surface = HighContrastCard,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF16223A),
    onSurfaceVariant = Color(0xFFF1F5F9),
    outline = HighContrastBorder,
    outlineVariant = Color(0xFF3B82F6)
)

private val RaahSaathiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RaahSaathiTheme(
    accessibilityMode: AccessibilityMode = AccessibilityMode.STANDARD,
    highContrast: Boolean = false,
    largeText: Boolean = false,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val isHighContrast = highContrast ||
        accessibilityMode == AccessibilityMode.LOW_VISION ||
        accessibilityMode == AccessibilityMode.BLIND

    val fontScale = when {
        accessibilityMode == AccessibilityMode.LOW_VISION && largeText -> 1.32f
        accessibilityMode == AccessibilityMode.LOW_VISION -> 1.24f
        accessibilityMode == AccessibilityMode.BLIND -> 1.18f
        largeText -> 1.16f
        else -> 1.0f
    }

    val minTouch = when (accessibilityMode) {
        AccessibilityMode.BLIND -> 72.dp
        AccessibilityMode.LOW_VISION -> 64.dp
        AccessibilityMode.STANDARD -> 52.dp
    }

    val style = AccessibilityStyle(
        mode = accessibilityMode,
        highContrast = isHighContrast,
        largeText = largeText || accessibilityMode == AccessibilityMode.LOW_VISION,
        reducedMotion = reducedMotion,
        minTouchTarget = minTouch,
        cardBorderWidth = if (isHighContrast) 2.dp else 1.dp,
        cardBorderColor = if (isHighContrast) HighContrastBorder else CharcoalBorder
    )

    CompositionLocalProvider(LocalAccessibilityStyle provides style) {
        MaterialTheme(
            colorScheme = if (isHighContrast) HighContrastScheme else StandardDarkScheme,
            typography = buildRaahSaathiTypography(fontScale),
            shapes = RaahSaathiShapes,
            content = content
        )
    }
}
