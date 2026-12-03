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

private val TutorHubLightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = Color.White,
    primaryContainer = SaffronContainer,
    onPrimaryContainer = OnSaffronContainer,
    secondary = MidnightIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8F2),
    onSecondaryContainer = MidnightIndigo,
    tertiary = SageEmerald,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = IvoryCanvas,
    onBackground = MidnightIndigo,
    surface = PureCard,
    onSurface = MidnightIndigo,
    surfaceVariant = WarmPaper,
    onSurfaceVariant = MutedInk,
    outline = SoftOutline,
    outlineVariant = Color(0xFFECE7DC),
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFF690005)
)

private val TutorHubDarkColorScheme = darkColorScheme(
    primary = LuminousSaffron,
    onPrimary = Color(0xFF3A1600),
    primaryContainer = Color(0xFF5A2707),
    onPrimaryContainer = Color(0xFFFFDBC5),
    secondary = Color(0xFFBAC8E0),
    onSecondary = DarkNavyCanvas,
    secondaryContainer = DarkSurfaceElevated,
    onSecondaryContainer = WarmParchmentText,
    tertiary = LuminousSage,
    onTertiary = Color(0xFF003824),
    tertiaryContainer = Color(0xFF0E4D36),
    onTertiaryContainer = Color(0xFFB7F5DA),
    background = DarkNavyCanvas,
    onBackground = WarmParchmentText,
    surface = DarkSurfaceCard,
    onSurface = WarmParchmentText,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkMutedText,
    outline = DarkOutline,
    outlineVariant = Color(0xFF23324B),
    error = Color(0xFFFF897D),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD6)
)

val TutorHubShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TutorHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TutorHubDarkColorScheme else TutorHubLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = TutorHubTypography,
        shapes = TutorHubShapes,
        content = content
    )
}
