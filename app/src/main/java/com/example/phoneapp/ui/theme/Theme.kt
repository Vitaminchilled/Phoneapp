package com.example.phoneapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = LightOrangeSoft,
    onPrimary = DarkOrangeOnPrimary,
    primaryContainer = DarkOrangeContainer,
    onPrimaryContainer = LightOrangeContainer,
    secondary = DarkSlateSecondary,
    onSecondary = DarkSlateOnSecondary,
    secondaryContainer = DarkSlateContainer,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = LightOrangeAccent,
    onTertiary = DarkOrangeOnPrimary,
    background = DarkSurfaceBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurfaceCard,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = ErrorContainerLight,
)

private val LightColorScheme = lightColorScheme(
    primary = LightOrangePrimary,
    onPrimary = Color.White,
    primaryContainer = LightOrangeContainer,
    onPrimaryContainer = LightOrangeDark,
    secondary = LightOrangeAccent,
    onSecondary = SlateTextPrimary,
    secondaryContainer = LightGreyContainer,
    onSecondaryContainer = SlateTextPrimary,
    tertiary = LightOrangePulse,
    onTertiary = Color.White,
    background = LightGreySurface,
    onBackground = SlateTextPrimary,
    surface = Color.White,
    onSurface = SlateTextPrimary,
    onSurfaceVariant = SlateTextSecondary,
    outline = LightGreyStroke,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorRed,
)

@Composable
fun PhoneAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
