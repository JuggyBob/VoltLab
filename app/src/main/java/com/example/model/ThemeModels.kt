package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
  AMOLED("AMOLED"),
}

@Serializable
data class AccentPreset(
  val id: String,
  val name: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val tertiaryHex: Long,
)

object AccentPresets {
  val Monochrome =
    AccentPreset(
      id = "monochrome",
      name = "Pure White",
      primaryHex = 0xFFFFFFFF,
      secondaryHex = 0xFFD4D4D8,
      tertiaryHex = 0xFF9CA3AF,
    )
  val ElectricCyan =
    AccentPreset(
      id = "electric_cyan",
      name = "Oscilloscope Cyan",
      primaryHex = 0xFF00B4D8,
      secondaryHex = 0xFF48CAE4,
      tertiaryHex = 0xFFFFB703,
    )
  val LabAmber =
    AccentPreset(
      id = "lab_amber",
      name = "Signal Amber",
      primaryHex = 0xFFF59E0B,
      secondaryHex = 0xFF38BDF8,
      tertiaryHex = 0xFF10B981,
    )
  val PhosphorGreen =
    AccentPreset(
      id = "phosphor_green",
      name = "Phosphor Trace",
      primaryHex = 0xFF10B981,
      secondaryHex = 0xFF06B6D4,
      tertiaryHex = 0xFFF59E0B,
    )
  val IndigoPulse =
    AccentPreset(
      id = "indigo_pulse",
      name = "Cobalt Probe",
      primaryHex = 0xFF4F46E5,
      secondaryHex = 0xFF0EA5E9,
      tertiaryHex = 0xFFF97316,
    )
  val CrimsonLaser =
    AccentPreset(
      id = "crimson_laser",
      name = "Diode Crimson",
      primaryHex = 0xFFE11D48,
      secondaryHex = 0xFFFB923C,
      tertiaryHex = 0xFF06B6D4,
    )
  val VioletLogic =
    AccentPreset(
      id = "violet_logic",
      name = "Logic Violet",
      primaryHex = 0xFF8B5CF6,
      secondaryHex = 0xFF22D3EE,
      tertiaryHex = 0xFFFBBF24,
    )
  val CopperTrace =
    AccentPreset(
      id = "copper_trace",
      name = "PCB Copper",
      primaryHex = 0xFFD97706,
      secondaryHex = 0xFF0D9488,
      tertiaryHex = 0xFF3B82F6,
    )
  val MintTeal =
    AccentPreset(
      id = "mint_teal",
      name = "Silicon Teal",
      primaryHex = 0xFF0D9488,
      secondaryHex = 0xFF6366F1,
      tertiaryHex = 0xFFF43F5E,
    )

  val all =
    listOf(
      Monochrome,
      ElectricCyan,
      LabAmber,
      PhosphorGreen,
      IndigoPulse,
      CrimsonLaser,
      VioletLogic,
      CopperTrace,
      MintTeal,
    )

  fun findById(id: String): AccentPreset = all.firstOrNull { it.id == id } ?: Monochrome
}
