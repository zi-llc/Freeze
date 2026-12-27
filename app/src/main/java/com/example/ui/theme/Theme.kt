package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val FreezeChamberColorScheme =
  darkColorScheme(
    primary = CryoCyan,
    onPrimary = OnCryoCyan,
    primaryContainer = CryoCyanContainer,
    onPrimaryContainer = CryoCyanOnContainer,
    secondary = SafeEmerald,
    onSecondary = OnCryoCyan,
    secondaryContainer = SafeEmeraldContainer,
    onSecondaryContainer = SafeEmeraldOnContainer,
    tertiary = HazardAmber,
    onTertiary = CarbonBg,
    tertiaryContainer = HazardAmberContainer,
    onTertiaryContainer = HazardAmberOnContainer,
    error = PurgeCrimson,
    onError = TextPrimary,
    errorContainer = PurgeCrimsonContainer,
    onErrorContainer = PurgeCrimsonOnContainer,
    background = CarbonBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CarbonBg,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = CarbonSurfaceHigh,
    surfaceContainerHighest = CarbonSurfaceHighest,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineSubtle,
  )

private val FreezeChamberShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Composable
fun FreezeChamberTheme(content: @Composable () -> Unit) {
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
      }
    }
  }

  MaterialTheme(
    colorScheme = FreezeChamberColorScheme,
    typography = FreezeChamberTypography,
    shapes = FreezeChamberShapes,
    content = content,
  )
}
