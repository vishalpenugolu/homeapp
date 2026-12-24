package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private fun themedColorScheme() =
  if (ThemeState.isLight)
    lightColorScheme(
      primary = ThemeAccent,
      onPrimary = PureBlack,
      secondary = TextSecondary,
      onSecondary = PureBlack,
      background = PureBlack,
      onBackground = TextPrimary,
      surface = DarkCard,
      onSurface = TextPrimary,
      surfaceVariant = DarkSurfaceElevated,
      onSurfaceVariant = TextSecondary,
      outline = SubtleOutline,
      outlineVariant = DarkKey,
    )
  else
    darkColorScheme(
      primary = ThemeAccent,
      onPrimary = PureBlack,
      secondary = TextSecondary,
      onSecondary = PureBlack,
      background = PureBlack,
      onBackground = TextPrimary,
      surface = DarkCard,
      onSurface = TextPrimary,
      surfaceVariant = DarkSurfaceElevated,
      onSurfaceVariant = TextSecondary,
      outline = SubtleOutline,
      outlineVariant = DarkKey,
    )

@Composable
fun SimpleLauncherTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = themedColorScheme(),
    typography = Typography,
    content = content,
  )
}
