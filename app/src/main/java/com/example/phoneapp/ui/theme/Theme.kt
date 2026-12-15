package com.example.phoneapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = LightOrangeSoft,
    secondary = LightGreyContainer,
    tertiary = LightOrangePrimary,
)

private val LightColorScheme = lightColorScheme(
    primary = LightOrangePrimary,
    onPrimary = Color.White,
    primaryContainer = LightOrangeContainer,
    onPrimaryContainer = LightOrangeDark,
    secondary = LightOrangeSoft,
    onSecondary = SlateTextPrimary,
    secondaryContainer = LightGreyContainer,
    onSecondaryContainer = SlateTextPrimary,
    background = LightGreySurface,
    surface = Color.White,
    onBackground = SlateTextPrimary,
    onSurface = SlateTextPrimary,
    onSurfaceVariant = SlateTextSecondary,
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
