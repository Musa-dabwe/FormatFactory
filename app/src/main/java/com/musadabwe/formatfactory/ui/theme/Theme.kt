package com.musadabwe.formatfactory.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FfColorScheme = darkColorScheme(
    primary = FfTextPrimary,
    onPrimary = Color.Black,
    primaryContainer = FfElevated,
    onPrimaryContainer = FfTextPrimary,
    secondary = FfTextSecondary,
    onSecondary = FfTextPrimary,
    background = FfBackground,
    onBackground = FfTextPrimary,
    surface = FfSurface,
    onSurface = FfTextPrimary,
    surfaceVariant = FfElevated,
    onSurfaceVariant = FfTextSecondary,
    outline = FfBorder,
    error = FfError,
    onError = FfBackground
)

@Composable
fun FormatFactoryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FfColorScheme,
        typography = FfTypography,
        content = content
    )
}