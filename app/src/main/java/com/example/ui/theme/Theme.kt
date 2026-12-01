package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AppDarkColorScheme = darkColorScheme(
  primary = DiDiOrange,
  onPrimary = CharcoalBg,
  primaryContainer = DiDiOrangeContainer,
  onPrimaryContainer = OnDiDiOrangeContainer,
  secondary = DiDiOrange,
  onSecondary = CharcoalBg,
  secondaryContainer = DiDiOrangeContainer,
  onSecondaryContainer = OffWhiteText,
  tertiary = MutedGrayText,
  onTertiary = CharcoalBg,
  tertiaryContainer = CharcoalSurfaceElevated,
  onTertiaryContainer = OffWhiteText,
  error = MutedErrorRed,
  onError = OffWhiteText,
  errorContainer = Color(0xFF331917),
  onErrorContainer = OffWhiteText,
  background = CharcoalBg,
  onBackground = OffWhiteText,
  surface = CharcoalSurface,
  onSurface = OffWhiteText,
  surfaceVariant = CharcoalSurfaceElevated,
  onSurfaceVariant = MutedGrayText,
  surfaceTint = Color.Transparent,
  surfaceContainerLowest = CharcoalBg,
  surfaceContainerLow = CharcoalSurface,
  surfaceContainer = CharcoalSurface,
  surfaceContainerHigh = CharcoalSurfaceElevated,
  surfaceContainerHighest = CharcoalBorder,
  outline = CharcoalBorder,
  outlineVariant = CharcoalBorder
)

@Composable
fun AceptaONelTheme(
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = AppDarkColorScheme,
    typography = AppTypography,
    content = content
  )
}
