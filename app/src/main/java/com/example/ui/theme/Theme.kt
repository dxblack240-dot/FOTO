package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val StudioDarkColorScheme =
  darkColorScheme(
    primary = StudioAmber,
    onPrimary = StudioObsidian,
    primaryContainer = StudioAmberSoft,
    onPrimaryContainer = StudioAmber,
    secondary = StudioTeal,
    onSecondary = StudioObsidian,
    secondaryContainer = StudioTealSoft,
    onSecondaryContainer = StudioTeal,
    tertiary = StudioCoral,
    onTertiary = Color.White,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    outline = StudioOutline,
    outlineVariant = StudioOutline.copy(alpha = 0.5f),
    error = StudioCoral,
    onError = Color.White,
  )

@Composable
fun LuminaPhotoTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = StudioDarkColorScheme,
    typography = StudioTypography,
    content = content,
  )
}
