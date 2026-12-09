package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class FontCategory(val label: String) {
  SANS_SERIF("Sans-Serif"),
  MONOSPACE("Monospace"),
  DISPLAY("Display"),
  SERIF("Serif"),
}

@Serializable
enum class FontScalePreset(val label: String, val multiplier: Float, val summary: String) {
  COMPACT("Compact", 0.90f, "90%"),
  STANDARD("Standard", 1.00f, "100%"),
  LARGE("Large", 1.12f, "112%"),
  EXTRA_LARGE("Extra", 1.24f, "124%"),
}

@Serializable
enum class UiDensity(val label: String, val paddingScale: Float, val summary: String) {
  COMPACT("Compact", 0.85f, "Tighter cards and denser lists"),
  COMFORTABLE("Comfortable", 1.00f, "Balanced touch spacing"),
}

data class AppFontDefinition(
  val id: String,
  val name: String,
  val category: FontCategory,
  val isMonospace: Boolean,
  val subtitle: String,
  val previewSample: String = "V = I · R  |  5.00 V  10.0 kΩ  4.7 µF  NE555",
)
