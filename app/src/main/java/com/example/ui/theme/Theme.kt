package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = CalmTealPrimary,
    onPrimary = CalmTealOnPrimary,
    primaryContainer = CalmTealPrimaryContainer,
    onPrimaryContainer = CalmTealOnPrimaryContainer,
    secondary = CalmSlateSecondary,
    onSecondary = CalmSlateOnSecondary,
    secondaryContainer = CalmSlateSecondaryContainer,
    onSecondaryContainer = CalmSlateOnSecondaryContainer,
    tertiary = WarmAmberTertiary,
    onTertiary = WarmAmberOnTertiary,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = WarmAmberOnTertiaryContainer,
    background = MistBackground,
    onBackground = MistOnBackground,
    surface = MistSurface,
    onSurface = MistOnSurface,
    surfaceVariant = MistSurfaceVariant,
    onSurfaceVariant = MistOnSurfaceVariant,
    outline = MistOutline,
    outlineVariant = MistOutlineVariant,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = CalmTealDarkPrimary,
    onPrimary = CalmTealDarkOnPrimary,
    primaryContainer = CalmTealDarkPrimaryContainer,
    onPrimaryContainer = CalmTealDarkOnPrimaryContainer,
    secondary = CalmSlateDarkSecondary,
    onSecondary = CalmSlateDarkOnSecondary,
    secondaryContainer = CalmSlateDarkSecondaryContainer,
    onSecondaryContainer = CalmSlateDarkOnSecondaryContainer,
    tertiary = WarmAmberDarkTertiary,
    onTertiary = WarmAmberDarkOnTertiary,
    tertiaryContainer = WarmAmberDarkContainer,
    onTertiaryContainer = WarmAmberDarkOnTertiaryContainer,
    background = DeepSlateBackground,
    onBackground = DeepSlateOnBackground,
    surface = DeepSlateSurface,
    onSurface = DeepSlateOnSurface,
    surfaceVariant = DeepSlateSurfaceVariant,
    onSurfaceVariant = DeepSlateOnSurfaceVariant,
    outline = DeepSlateOutline,
    outlineVariant = DeepSlateOutlineVariant,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

private val ReelLessShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun ReelLessTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ReelLessTypography,
        shapes = ReelLessShapes,
        content = content,
    )
}
