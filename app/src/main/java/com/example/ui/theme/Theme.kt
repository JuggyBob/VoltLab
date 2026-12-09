package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.FontScalePreset
import com.example.model.ThemeMode
import com.example.model.UiDensity

val VoltLabShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
  )

@Immutable
data class VoltLabDesignTokens(
  val themeMode: ThemeMode,
  val isLight: Boolean,
  val borderSubtle: Color,
  val borderStrong: Color,
  val canvasBg: Color,
  val canvasGridMinor: Color,
  val canvasGridMajor: Color,
  val canvasOriginCrosshair: Color,
  val wireIdleColor: Color,
  val surfaceCard: Color,
  val surfaceElevated: Color,
  val surfaceMuted: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val accentSoftFill: Color,
  val uiDensity: UiDensity = UiDensity.COMFORTABLE,
  val animationsEnabled: Boolean = true,
)

val LocalVoltLabTokens =
  staticCompositionLocalOf {
    buildVoltLabTokens(ThemeMode.DARK, Color(0xFFF4F4F6))
  }

object VoltLabThemeTokens {
  val current: VoltLabDesignTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalVoltLabTokens.current
}

fun buildVoltLabTokens(
  themeMode: ThemeMode,
  accentColor: Color,
  uiDensity: UiDensity = UiDensity.COMFORTABLE,
  animationsEnabled: Boolean = true,
): VoltLabDesignTokens {
  return when (themeMode) {
    ThemeMode.SYSTEM, ThemeMode.LIGHT ->
      VoltLabDesignTokens(
        themeMode = themeMode,
        isLight = true,
        borderSubtle = LightBorderSubtle,
        borderStrong = LightBorderStrong,
        canvasBg = Color(0xFFFAFAFC),
        canvasGridMinor = Color(0xFFE7E9EF),
        canvasGridMajor = Color(0xFFD0D5DF),
        canvasOriginCrosshair = Color(0xFF9EA5B5),
        wireIdleColor = Color(0xFF1D2026),
        surfaceCard = LightSurface,
        surfaceElevated = LightSurfaceElevated,
        surfaceMuted = LightSurfaceMuted,
        textPrimary = LightOnSurface,
        textSecondary = LightOnSurfaceVariant,
        accentSoftFill = accentColor.copy(alpha = 0.11f),
        uiDensity = uiDensity,
        animationsEnabled = animationsEnabled,
      )
    ThemeMode.DARK ->
      VoltLabDesignTokens(
        themeMode = themeMode,
        isLight = false,
        borderSubtle = DarkBorderSubtle,
        borderStrong = DarkBorderStrong,
        canvasBg = Color(0xFF121214),
        canvasGridMinor = Color(0xFF1B1B1F),
        canvasGridMajor = Color(0xFF28282E),
        canvasOriginCrosshair = Color(0xFF42424A),
        wireIdleColor = Color(0xFFD6D6DD),
        surfaceCard = DarkSurface,
        surfaceElevated = DarkSurfaceElevated,
        surfaceMuted = DarkSurfaceMuted,
        textPrimary = DarkOnSurface,
        textSecondary = DarkOnSurfaceVariant,
        accentSoftFill = accentColor.copy(alpha = if (accentColor.saturationScore() < 0.14f) 0.12f else 0.15f),
        uiDensity = uiDensity,
        animationsEnabled = animationsEnabled,
      )
    ThemeMode.AMOLED ->
      VoltLabDesignTokens(
        themeMode = themeMode,
        isLight = false,
        borderSubtle = AmoledBorderSubtle,
        borderStrong = AmoledBorderStrong,
        canvasBg = Color(0xFF000000),
        canvasGridMinor = Color(0xFF131317),
        canvasGridMajor = Color(0xFF25252D),
        canvasOriginCrosshair = Color(0xFF3E3E48),
        wireIdleColor = Color(0xFFE2E2E8),
        surfaceCard = AmoledSurface,
        surfaceElevated = AmoledSurfaceElevated,
        surfaceMuted = AmoledSurfaceMuted,
        textPrimary = AmoledOnSurface,
        textSecondary = AmoledOnSurfaceVariant,
        accentSoftFill = accentColor.copy(alpha = if (accentColor.saturationScore() < 0.14f) 0.14f else 0.16f),
        uiDensity = uiDensity,
        animationsEnabled = animationsEnabled,
      )
  }
}

fun buildVoltLabColorScheme(
  themeMode: ThemeMode,
  accentColor: Color,
  secondaryAccent: Color = WarningAmberColor,
): ColorScheme {
  return when (themeMode) {
    ThemeMode.SYSTEM, ThemeMode.LIGHT -> {
      val primary = accentColor.adaptiveAccentFor(isLight = true)
      val container =
        if (primary.saturationScore() < 0.14f) LightSurfaceElevated
        else primary.mixWith(Color.White, 0.86f)
      val secContainer = secondaryAccent.mixWith(Color.White, 0.86f)
      lightColorScheme(
        primary = primary,
        onPrimary = primary.contrastingContentColor(),
        primaryContainer = container,
        onPrimaryContainer = primary.mixWith(Color.Black, 0.60f),
        secondary = secondaryAccent.mixWith(Color(0xFF18181B), 0.14f),
        onSecondary = secondaryAccent.contrastingContentColor(),
        secondaryContainer = secContainer,
        onSecondaryContainer = LightOnSurface,
        tertiary = SuccessGreenColor,
        onTertiary = Color.White,
        tertiaryContainer = SuccessGreenColor.mixWith(Color.White, 0.86f),
        onTertiaryContainer = Color(0xFF0F5132),
        background = LightBackground,
        onBackground = LightOnSurface,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceElevated,
        onSurfaceVariant = LightOnSurfaceVariant,
        surfaceContainerLowest = LightSurface,
        surfaceContainerLow = LightBackground,
        surfaceContainer = LightSurfaceMuted,
        surfaceContainerHigh = LightSurfaceElevated,
        surfaceContainerHighest = LightSurfaceHighest,
        outline = LightBorderStrong,
        outlineVariant = LightBorderSubtle,
        error = Color(0xFFCF222E),
        onError = Color.White,
      )
    }
    ThemeMode.DARK -> {
      val primary = accentColor.adaptiveAccentFor(isLight = false)
      val container =
        if (primary.saturationScore() < 0.14f) DarkSurfaceHighest
        else primary.mixWith(DarkSurface, 0.78f)
      val secContainer = secondaryAccent.mixWith(DarkSurface, 0.80f)
      darkColorScheme(
        primary = primary,
        onPrimary = primary.contrastingContentColor(),
        primaryContainer = container,
        onPrimaryContainer = if (primary.saturationScore() < 0.14f) DarkOnSurface else primary.mixWith(Color.White, 0.78f),
        secondary = secondaryAccent.mixWith(Color.White, 0.10f),
        onSecondary = secondaryAccent.contrastingContentColor(),
        secondaryContainer = secContainer,
        onSecondaryContainer = DarkOnSurface,
        tertiary = SuccessGreenColor,
        onTertiary = Color(0xFF06210E),
        tertiaryContainer = Color(0xFF122E1A),
        onTertiaryContainer = Color(0xFF7EE787),
        background = DarkBackground,
        onBackground = DarkOnSurface,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = DarkSurfaceElevated,
        onSurfaceVariant = DarkOnSurfaceVariant,
        surfaceContainerLowest = DarkBackground,
        surfaceContainerLow = DarkSurface,
        surfaceContainer = DarkSurfaceMuted,
        surfaceContainerHigh = DarkSurfaceElevated,
        surfaceContainerHighest = DarkSurfaceHighest,
        outline = DarkBorderStrong,
        outlineVariant = DarkBorderSubtle,
        error = ErrorRedColor,
        onError = Color(0xFF280707),
      )
    }
    ThemeMode.AMOLED -> {
      val primary = accentColor.adaptiveAccentFor(isLight = false)
      val container =
        if (primary.saturationScore() < 0.14f) AmoledSurfaceHighest
        else primary.mixWith(Color.Black, 0.82f)
      val secContainer = secondaryAccent.mixWith(Color.Black, 0.84f)
      darkColorScheme(
        primary = primary,
        onPrimary = primary.contrastingContentColor(),
        primaryContainer = container,
        onPrimaryContainer = if (primary.saturationScore() < 0.14f) AmoledOnSurface else primary.mixWith(Color.White, 0.82f),
        secondary = secondaryAccent.mixWith(Color.White, 0.12f),
        onSecondary = secondaryAccent.contrastingContentColor(),
        secondaryContainer = secContainer,
        onSecondaryContainer = AmoledOnSurface,
        tertiary = SuccessGreenColor,
        onTertiary = Color(0xFF041809),
        tertiaryContainer = Color(0xFF0C2414),
        onTertiaryContainer = Color(0xFF7EE787),
        background = AmoledBackground,
        onBackground = AmoledOnSurface,
        surface = AmoledSurface,
        onSurface = AmoledOnSurface,
        surfaceVariant = AmoledSurfaceElevated,
        onSurfaceVariant = AmoledOnSurfaceVariant,
        surfaceContainerLowest = AmoledBackground,
        surfaceContainerLow = AmoledSurface,
        surfaceContainer = AmoledSurfaceMuted,
        surfaceContainerHigh = AmoledSurfaceElevated,
        surfaceContainerHighest = AmoledSurfaceHighest,
        outline = AmoledBorderStrong,
        outlineVariant = AmoledBorderSubtle,
        error = ErrorRedColor,
        onError = Color(0xFF280707),
      )
    }
  }
}

@Composable
fun VoltLabTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  accentColor: Color = Color(0xFFFFFFFF),
  secondaryAccent: Color = WarningAmberColor,
  fontFamilyId: String = "plus_jakarta_sans",
  fontScalePreset: FontScalePreset = FontScalePreset.STANDARD,
  uiDensity: UiDensity = UiDensity.COMFORTABLE,
  animationsEnabled: Boolean = true,
  isCjk: Boolean = false,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val resolvedMode =
    if (themeMode == ThemeMode.SYSTEM) {
      if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else {
      themeMode
    }
  val colorScheme = buildVoltLabColorScheme(resolvedMode, accentColor, secondaryAccent)
  val tokens = buildVoltLabTokens(resolvedMode, colorScheme.primary, uiDensity, animationsEnabled)
  val typography =
    androidx.compose.runtime.remember(fontFamilyId, fontScalePreset, isCjk) {
      buildVoltLabTypography(fontFamilyId, fontScalePreset.multiplier, isCjk)
    }
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).apply {
          isAppearanceLightStatusBars = tokens.isLight
          isAppearanceLightNavigationBars = tokens.isLight
        }
      }
    }
  }
  CompositionLocalProvider(LocalVoltLabTokens provides tokens) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = VoltLabShapes,
      content = content,
    )
  }
}
