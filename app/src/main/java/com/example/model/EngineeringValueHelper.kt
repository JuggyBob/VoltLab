package com.example.model

import java.util.Locale
import kotlin.math.abs

data class SiUnitChoice(
  val suffix: String,
  val label: String,
  val multiplier: Double,
)

data class QuickPreset(
  val label: String,
  val rawValue: String,
)

data class PrimaryParamSpec(
  val key: String,
  val label: String,
  val unitChoices: List<SiUnitChoice>,
  val presets: List<QuickPreset>,
)

object EngineeringValueHelper {
  private val resistanceUnits =
    listOf(
      SiUnitChoice("m", "mΩ", 1e-3),
      SiUnitChoice("", "Ω", 1.0),
      SiUnitChoice("k", "kΩ", 1e3),
      SiUnitChoice("M", "MΩ", 1e6),
    )
  private val capacitanceUnits =
    listOf(
      SiUnitChoice("p", "pF", 1e-12),
      SiUnitChoice("n", "nF", 1e-9),
      SiUnitChoice("u", "µF", 1e-6),
      SiUnitChoice("m", "mF", 1e-3),
    )
  private val inductanceUnits =
    listOf(
      SiUnitChoice("u", "µH", 1e-6),
      SiUnitChoice("m", "mH", 1e-3),
      SiUnitChoice("", "H", 1.0),
    )
  private val voltageUnits =
    listOf(
      SiUnitChoice("m", "mV", 1e-3),
      SiUnitChoice("", "V", 1.0),
    )
  private val currentUnits =
    listOf(
      SiUnitChoice("u", "µA", 1e-6),
      SiUnitChoice("m", "mA", 1e-3),
      SiUnitChoice("", "A", 1.0),
    )
  private val frequencyUnits =
    listOf(
      SiUnitChoice("", "Hz", 1.0),
      SiUnitChoice("k", "kHz", 1e3),
      SiUnitChoice("M", "MHz", 1e6),
    )

  fun primaryParamFor(
    definition: ComponentDefinition,
    bundle: LocalizedCatalogBundle? = null,
  ): PrimaryParamSpec? {
    val firstDouble = definition.params.firstOrNull { it.type == ParamType.DOUBLE } ?: return null
    val key = firstDouble.key
    val resolvedLabel = bundle?.paramLabel(definition.typeId, firstDouble) ?: firstDouble.label
    return when {
      key == "resistance" || key == "maxResistance" || key == "r25" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = resistanceUnits,
          presets =
            listOf(
              QuickPreset("100 Ω", "100"),
              QuickPreset("220 Ω", "220"),
              QuickPreset("330 Ω", "330"),
              QuickPreset("1 kΩ", "1000"),
              QuickPreset("4.7 kΩ", "4700"),
              QuickPreset("10 kΩ", "10000"),
              QuickPreset("100 kΩ", "100000"),
            ),
        )
      key == "capacitance" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = capacitanceUnits,
          presets =
            listOf(
              QuickPreset("22 pF", "22e-12"),
              QuickPreset("100 nF", "100e-9"),
              QuickPreset("1 µF", "1e-6"),
              QuickPreset("10 µF", "10e-6"),
              QuickPreset("100 µF", "100e-6"),
              QuickPreset("470 µF", "470e-6"),
            ),
        )
      key == "inductance" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = inductanceUnits,
          presets =
            listOf(
              QuickPreset("100 µH", "100e-6"),
              QuickPreset("1 mH", "1e-3"),
              QuickPreset("10 mH", "10e-3"),
              QuickPreset("100 mH", "100e-3"),
              QuickPreset("1 H", "1"),
            ),
        )
      key in setOf("voltage", "amplitude", "zenerVoltage", "vOut", "forwardVoltage", "clampVoltage", "varistorVoltage", "vRef", "voc", "triggerVoltage", "vfRed") ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = voltageUnits,
          presets =
            when (key) {
              "zenerVoltage" ->
                listOf(
                  QuickPreset("3.3 V", "3.3"),
                  QuickPreset("5.1 V", "5.1"),
                  QuickPreset("6.8 V", "6.8"),
                  QuickPreset("9.1 V", "9.1"),
                  QuickPreset("12 V", "12"),
                )
              "clampVoltage", "varistorVoltage" ->
                listOf(
                  QuickPreset("5 V", "5.0"),
                  QuickPreset("12 V", "12.0"),
                  QuickPreset("18 V", "18.0"),
                  QuickPreset("24 V", "24.0"),
                  QuickPreset("36 V", "36.0"),
                )
              "vRef" ->
                listOf(
                  QuickPreset("1.25 V", "1.25"),
                  QuickPreset("2.495 V", "2.495"),
                  QuickPreset("3.3 V", "3.3"),
                )
              else ->
                listOf(
                  QuickPreset("1.5 V", "1.5"),
                  QuickPreset("3.3 V", "3.3"),
                  QuickPreset("5.0 V", "5.0"),
                  QuickPreset("9.0 V", "9.0"),
                  QuickPreset("12 V", "12.0"),
                  QuickPreset("24 V", "24.0"),
                )
            },
        )
      key == "capacitanceZero" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = capacitanceUnits,
          presets =
            listOf(
              QuickPreset("10 pF", "10e-12"),
              QuickPreset("22 pF", "22e-12"),
              QuickPreset("30 pF", "30e-12"),
              QuickPreset("47 pF", "47e-12"),
              QuickPreset("100 pF", "100e-12"),
            ),
        )
      key == "frequency" || key == "blinkHz" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = frequencyUnits,
          presets =
            if (definition.typeId == "crystal") {
              listOf(
                QuickPreset("32.768 kHz", "32768"),
                QuickPreset("1 MHz", "1000000"),
                QuickPreset("4 MHz", "4000000"),
                QuickPreset("8 MHz", "8000000"),
                QuickPreset("16 MHz", "16000000"),
              )
            } else {
              listOf(
                QuickPreset("1 Hz", "1"),
                QuickPreset("10 Hz", "10"),
                QuickPreset("50 Hz", "50"),
                QuickPreset("1 kHz", "1000"),
                QuickPreset("10 kHz", "10000"),
              )
            },
        )
      key in setOf("current", "ratedCurrent", "holdCurrent", "idss", "isc") ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = currentUnits,
          presets =
            listOf(
              QuickPreset("1 mA", "0.001"),
              QuickPreset("10 mA", "0.01"),
              QuickPreset("20 mA", "0.02"),
              QuickPreset("100 mA", "0.1"),
              QuickPreset("250 mA", "0.25"),
              QuickPreset("500 mA", "0.5"),
              QuickPreset("1 A", "1.0"),
            ),
        )
      key == "transconductance" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices =
            listOf(
              SiUnitChoice("u", "µS", 1e-6),
              SiUnitChoice("m", "mS", 1e-3),
              SiUnitChoice("", "S", 1.0),
            ),
          presets =
            listOf(
              QuickPreset("1 mS", "0.001"),
              QuickPreset("10 mS", "0.01"),
              QuickPreset("100 mS", "0.1"),
              QuickPreset("1 S", "1.0"),
            ),
        )
      key == "transresistance" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = resistanceUnits,
          presets =
            listOf(
              QuickPreset("100 Ω", "100"),
              QuickPreset("1 kΩ", "1000"),
              QuickPreset("10 kΩ", "10000"),
              QuickPreset("100 kΩ", "100000"),
            ),
        )
      key == "gain" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = listOf(SiUnitChoice("", firstDouble.unit.ifBlank { "×" }, 1.0)),
          presets =
            listOf(
              QuickPreset("1×", "1"),
              QuickPreset("2×", "2"),
              QuickPreset("5×", "5"),
              QuickPreset("10×", "10"),
              QuickPreset("50×", "50"),
              QuickPreset("100×", "100"),
            ),
        )
      key == "lux" ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = listOf(SiUnitChoice("", "lx", 1.0)),
          presets =
            listOf(
              QuickPreset("0 lx", "0"),
              QuickPreset("100 lx", "100"),
              QuickPreset("500 lx", "500"),
              QuickPreset("2000 lx", "2000"),
              QuickPreset("10000 lx", "10000"),
            ),
        )
      else ->
        PrimaryParamSpec(
          key = key,
          label = resolvedLabel,
          unitChoices = listOf(SiUnitChoice("", firstDouble.unit.ifBlank { "val" }, 1.0)),
          presets = emptyList(),
        )
    }
  }

  fun splitValueAndUnit(
    numericValue: Double,
    choices: List<SiUnitChoice>,
  ): Pair<String, SiUnitChoice> {
    if (choices.isEmpty()) return formatPlainNumber(numericValue) to SiUnitChoice("", "", 1.0)
    val absVal = abs(numericValue)
    val bestUnit =
      if (absVal == 0.0) {
        choices.firstOrNull { it.multiplier == 1.0 } ?: choices.first()
      } else {
        choices
          .sortedByDescending { it.multiplier }
          .firstOrNull { absVal / it.multiplier >= 0.999 }
          ?: choices.minBy { it.multiplier }
      }
    val scaled = numericValue / bestUnit.multiplier
    return formatPlainNumber(scaled) to bestUnit
  }

  fun combineToRawValue(numberText: String, unit: SiUnitChoice): String? {
    val norm = UnitFormatter.normalizeNumericToken(numberText) ?: return null
    val num = norm.toDoubleOrNull() ?: return null
    if (!num.isFinite()) return null
    val base = num * unit.multiplier
    if (!base.isFinite()) return null
    return if (abs(base) >= 1e-3 && abs(base) < 1e7) {
      formatPlainNumber(base)
    } else {
      val formatted = String.format(Locale.US, "%.10g", base)
      if (!formatted.contains('e', true) && formatted.contains('.')) {
        formatted.trimEnd('0').trimEnd('.')
      } else {
        formatted
      }
    }
  }

  fun formatPlainNumber(v: Double): String {
    if (!v.isFinite()) return "0"
    if (abs(v) < 1e-18) return "0"
    if (abs(v) >= 1e-4 && abs(v) < 1e10) {
      val str = String.format(Locale.US, "%.10g", v)
      if (!str.contains('e', true)) {
        return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
      }
    }
    val big = java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString()
    return if (big == "-0") "0" else big
  }
}
