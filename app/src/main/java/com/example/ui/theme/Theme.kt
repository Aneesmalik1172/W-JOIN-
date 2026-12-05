package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ExtendedColors(
  val success: Color,
  val successContainer: Color,
  val onSuccessContainer: Color,
  val warning: Color,
  val warningContainer: Color,
  val onWarningContainer: Color,
  val cardElevated: Color,
  val borderSubtle: Color,
  val isDark: Boolean,
)

val LocalExtendedColors = staticCompositionLocalOf {
  ExtendedColors(
    success = EmeraldPrimary,
    successContainer = EmeraldContainer,
    onSuccessContainer = EmeraldOnContainer,
    warning = AmberWarning,
    warningContainer = AmberContainer,
    onWarningContainer = AmberOnContainer,
    cardElevated = ObsidianCardElevated,
    borderSubtle = ObsidianBorder,
    isDark = true,
  )
}

private val DarkColorScheme =
  darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = TealSecondary,
    onSecondary = TealOnSecondary,
    secondaryContainer = TealContainer,
    onSecondaryContainer = TealOnContainer,
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = CoralOnContainer,
    background = ObsidianBg,
    onBackground = IvoryText,
    surface = ObsidianSurface,
    onSurface = IvoryText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SageMutedText,
    outline = ObsidianBorder,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMutedText,
    outline = LightBorder,
  )

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun GroupFlowTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val extended =
    if (darkTheme) {
      ExtendedColors(
        success = EmeraldPrimary,
        successContainer = EmeraldContainer,
        onSuccessContainer = EmeraldOnContainer,
        warning = AmberWarning,
        warningContainer = AmberContainer,
        onWarningContainer = AmberOnContainer,
        cardElevated = ObsidianCardElevated,
        borderSubtle = ObsidianBorder,
        isDark = true,
      )
    } else {
      ExtendedColors(
        success = Color(0xFF0E8C47),
        successContainer = Color(0xFFDCFCE7),
        onSuccessContainer = Color(0xFF14532D),
        warning = Color(0xFFD97706),
        warningContainer = Color(0xFFFEF3C7),
        onWarningContainer = Color(0xFF78350F),
        cardElevated = Color(0xFFFFFFFF),
        borderSubtle = LightBorder,
        isDark = false,
      )
    }

  CompositionLocalProvider(LocalExtendedColors provides extended) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
