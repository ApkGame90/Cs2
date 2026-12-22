package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = TacticalObsidian,
    primaryContainer = TeamTContainer,
    onPrimaryContainer = AmberGoldBright,
    secondary = CtBlue,
    onSecondary = TacticalObsidian,
    secondaryContainer = CtBlueContainer,
    onSecondaryContainer = HudTextPrimary,
    tertiary = TacticalGreen,
    background = TacticalObsidian,
    onBackground = HudTextPrimary,
    surface = TacticalSurface,
    onSurface = HudTextPrimary,
    surfaceVariant = TacticalSurfaceElevated,
    onSurfaceVariant = HudTextSecondary,
    outline = TacticalOutline,
    error = TacticalRed,
    onError = HudTextPrimary
)

private val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

@Composable
fun CS2MobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography = Typography,
        shapes = TacticalShapes,
        content = content
    )
}
