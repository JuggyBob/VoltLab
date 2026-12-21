package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Semantic electrical & instrument colors
val PositiveRailColor = Color(0xFFF85149)
val NegativeRailColor = Color(0xFF58A6FF)
val GroundColor = Color(0xFF7D8590)
val ActiveCurrentColor = Color(0xFF39D3F2)
val InfoCyanColor = Color(0xFF39D3F2)
val WarningAmberColor = Color(0xFFD29922)
val SuccessGreenColor = Color(0xFF3FB950)
val ErrorRedColor = Color(0xFFF85149)

// Oscilloscope trace channels (high legibility on #090C10 graticule)
val Channel1Color = Color(0xFF39D3F2)
val Channel2Color = Color(0xFFF0B429)
val Channel3Color = Color(0xFF3FB950)
val Channel4Color = Color(0xFFFF7B72)

// Light Theme (Crisp Technical Paper — clear card vs canvas & gray borders)
val LightBackground = Color(0xFFF2F3F6)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceMuted = Color(0xFFEBECEF)
val LightSurfaceElevated = Color(0xFFE3E5EA)
val LightSurfaceHighest = Color(0xFFD6D9E0)
val LightOnSurface = Color(0xFF14151A)
val LightOnSurfaceVariant = Color(0xFF525663)
val LightBorderSubtle = Color(0xFFC8CCD6)
val LightBorderStrong = Color(0xFF989FA9)

// Dark Theme (VS Code / GitHub Neutral Charcoal — zero navy/blue tint)
val DarkBackground = Color(0xFF141416)
val DarkSurface = Color(0xFF1B1B1E)
val DarkSurfaceMuted = Color(0xFF232327)
val DarkSurfaceElevated = Color(0xFF2A2A2F)
val DarkSurfaceHighest = Color(0xFF34343B)
val DarkOnSurface = Color(0xFFF3F3F5)
val DarkOnSurfaceVariant = Color(0xFFA0A0AA)
val DarkBorderSubtle = Color(0xFF323238)
val DarkBorderStrong = Color(0xFF4A4A54)

// AMOLED Theme (True Black #000000 with crisp unmistakable card outlines)
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF08080A)
val AmoledSurfaceMuted = Color(0xFF121215)
val AmoledSurfaceElevated = Color(0xFF19191D)
val AmoledSurfaceHighest = Color(0xFF24242A)
val AmoledOnSurface = Color(0xFFF5F5F7)
val AmoledOnSurfaceVariant = Color(0xFFA4A4AE)
val AmoledBorderSubtle = Color(0xFF2E2E36)
val AmoledBorderStrong = Color(0xFF484854)

// Benchtop instrument display screen (always dark phosphor-friendly neutral contrast)
val InstrumentScreenBg = Color(0xFF09090B)
val InstrumentGraticule = Color(0xFF1A1A1F)
val InstrumentGraticuleMajor = Color(0xFF2A2A32)

fun Color.luminanceScore(): Float {
  return 0.299f * red + 0.587f * green + 0.114f * blue
}

fun Color.contrastingContentColor(): Color {
  // WCAG 2.1 equal-contrast threshold for linear relative luminance between white and #121215
  return if (luminance() > 0.1791f) Color(0xFF121215) else Color(0xFFFFFFFF)
}

fun Color.saturationScore(): Float {
  val maxC = maxOf(red, green, blue)
  val minC = minOf(red, green, blue)
  return if (maxC <= 0.001f) 0f else (maxC - minC) / maxC
}

fun Color.adaptiveAccentFor(isLight: Boolean): Color {
  val lum = luminanceScore()
  val sat = saturationScore()
  return if (isLight) {
    when {
      sat < 0.14f && lum > 0.62f -> Color(0xFF18181B)
      lum > 0.62f -> mixWith(Color(0xFF141418), ((lum - 0.52f) / 0.48f).coerceIn(0.28f, 0.72f))
      else -> this
    }
  } else {
    when {
      sat < 0.14f && lum > 0.75f -> Color(0xFFF4F4F6)
      lum < 0.28f -> mixWith(Color.White, 0.45f)
      else -> this
    }
  }
}

fun Color.mixWith(other: Color, ratio: Float): Color {
  val t = ratio.coerceIn(0f, 1f)
  return Color(
    red = red * (1f - t) + other.red * t,
    green = green * (1f - t) + other.green * t,
    blue = blue * (1f - t) + other.blue * t,
    alpha = 1f,
  )
}

fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
  val h = ((hue % 360f) + 360f) % 360f
  val s = saturation.coerceIn(0f, 1f)
  val l = lightness.coerceIn(0f, 1f)
  val c = (1f - abs(2f * l - 1f)) * s
  val x = c * (1f - abs((h / 60f) % 2f - 1f))
  val m = l - c / 2f
  val (r1, g1, b1) =
    when {
      h < 60f -> Triple(c, x, 0f)
      h < 120f -> Triple(x, c, 0f)
      h < 180f -> Triple(0f, c, x)
      h < 240f -> Triple(0f, x, c)
      h < 300f -> Triple(x, 0f, c)
      else -> Triple(c, 0f, x)
    }
  return Color(r1 + m, g1 + m, b1 + m, 1f)
}

fun hsvToColor(hue: Float, saturation: Float, value: Float): Color {
  val h = ((hue % 360f) + 360f) % 360f
  val s = saturation.coerceIn(0f, 1f)
  val v = value.coerceIn(0f, 1f)
  val c = v * s
  val x = c * (1f - abs((h / 60f) % 2f - 1f))
  val m = v - c
  val (r1, g1, b1) =
    when {
      h < 60f -> Triple(c, x, 0f)
      h < 120f -> Triple(x, c, 0f)
      h < 180f -> Triple(0f, c, x)
      h < 240f -> Triple(0f, x, c)
      h < 300f -> Triple(x, 0f, c)
      else -> Triple(c, 0f, x)
    }
  return Color(r1 + m, g1 + m, b1 + m, 1f)
}

fun Color.toHsv(): Triple<Float, Float, Float> {
  val r = red.coerceIn(0f, 1f)
  val g = green.coerceIn(0f, 1f)
  val b = blue.coerceIn(0f, 1f)
  val maxC = maxOf(r, g, b)
  val minC = minOf(r, g, b)
  val delta = maxC - minC
  val hue =
    when {
      delta < 1e-5f -> 0f
      maxC == r -> 60f * (((g - b) / delta) % 6f)
      maxC == g -> 60f * (((b - r) / delta) + 2f)
      else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
  val sat = if (maxC < 1e-5f) 0f else delta / maxC
  return Triple(hue, sat, maxC)
}

fun Color.toHexRgb(): String {
  val r = (red * 255f).roundToInt().coerceIn(0, 255)
  val g = (green * 255f).roundToInt().coerceIn(0, 255)
  val b = (blue * 255f).roundToInt().coerceIn(0, 255)
  return String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b)
}

fun Color.toHexArgb(): String {
  val a = (alpha * 255f).roundToInt().coerceIn(0, 255)
  val r = (red * 255f).roundToInt().coerceIn(0, 255)
  val g = (green * 255f).roundToInt().coerceIn(0, 255)
  val b = (blue * 255f).roundToInt().coerceIn(0, 255)
  return if (a == 255) {
    String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b)
  } else {
    String.format(Locale.ROOT, "#%02X%02X%02X%02X", a, r, g, b)
  }
}

private fun isAsciiHexDigit(ch: Char): Boolean =
  ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'

fun parseHexRgb(input: String): Color? {
  val cleaned = input.trim().removePrefix("#")
  if (cleaned.isEmpty() || !cleaned.all(::isAsciiHexDigit)) return null
  return when (cleaned.length) {
    3 -> {
      val r = cleaned[0].digitToInt(16)
      val g = cleaned[1].digitToInt(16)
      val b = cleaned[2].digitToInt(16)
      val expanded = (r * 0x11L shl 16) or (g * 0x11L shl 8) or (b * 0x11L)
      Color(0xFF000000L or expanded)
    }
    6 -> {
      val rgb = cleaned.toLong(16)
      Color(0xFF000000L or rgb)
    }
    8 -> {
      val argb = cleaned.toLong(16)
      Color(argb)
    }
    else -> null
  }
}

