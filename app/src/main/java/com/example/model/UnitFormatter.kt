package com.example.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

object UnitFormatter {
  @Volatile
  var activeLocale: Locale = Locale.US

  fun formatNumber(value: Double, decimals: Int = 2, locale: Locale = activeLocale): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    return String.format(locale, "%.${decimals}f", value)
  }

  fun formatSI(value: Double, unit: String, decimals: Int = 2, locale: Locale = activeLocale): String {
    if (value.isNaN() || value.isInfinite()) return "— $unit"
    if (unit == "dB") return "${formatNumber(value, decimals, locale)} dB"
    val absVal = abs(value)
    if (absVal == 0.0) return "0 $unit"
    if (absVal < 1e-15) return "0 $unit"

    val prefixes =
      listOf(
        -12 to "p",
        -9 to "n",
        -6 to "µ",
        -3 to "m",
        0 to "",
        3 to "k",
        6 to "M",
        9 to "G",
      )
    val exp3 = (floor(log10(absVal) / 3.0).toInt() * 3).coerceIn(-12, 9)
    val prefix = prefixes.firstOrNull { it.first == exp3 }?.second ?: ""
    val scaled = value / 10.0.pow(exp3.toDouble())
    val rawFormatted =
      if (abs(scaled) >= 100.0 && decimals > 1) {
        String.format(locale, "%.1f", scaled)
      } else {
        String.format(locale, "%.${decimals}f", scaled)
      }
    val sep = java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator
    val formatted =
      if (rawFormatted.contains(sep)) {
        rawFormatted.trimEnd('0').trimEnd(sep)
      } else {
        rawFormatted
      }
    return "$formatted $prefix$unit".trim()
  }

  fun parseSI(raw: String): Double? {
    var s = raw.trim().replace("Ω", "").replace("ohm", "", ignoreCase = true).trim()
    if (s.isEmpty()) return null
    val suffixMap =
      mapOf(
        'p' to 1e-12,
        'n' to 1e-9,
        'u' to 1e-6,
        'µ' to 1e-6,
        'm' to 1e-3,
        'k' to 1e3,
        'K' to 1e3,
        'M' to 1e6,
        'G' to 1e9,
      )
    val last = s.last()
    val mult = suffixMap[last]
    val numToken = if (mult != null) s.dropLast(1).trim() else s
    val normalizedNum = normalizeNumericToken(numToken) ?: return null
    val parsed = normalizedNum.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    val result = if (mult != null) parsed * mult else parsed
    return result.takeIf { it.isFinite() }
  }

  internal fun normalizeNumericToken(token: String): String? {
    val t = token.trim()
    if (t.isEmpty()) return null
    val commaCount = t.count { it == ',' }
    return when {
      commaCount == 0 -> t
      Regex("""^[+-]?\d{1,3}(?:,\d{3})+(?:\.\d+)?(?:[eE][+-]?\d+)?$""").matches(t) -> t.replace(",", "")
      commaCount == 1 && !t.contains('.') -> t.replace(',', '.')
      else -> null
    }
  }

  fun validateParams(
    definition: ComponentDefinition,
    params: Map<String, String>,
    labelResolver: ((ParamDefinition) -> String)? = null,
    strings: UiStrings? = null,
  ): Map<String, ParamValidationResult> {
    val results = mutableMapOf<String, ParamValidationResult>()
    for (p in definition.params) {
      val displayLabel = labelResolver?.invoke(p) ?: p.label
      val valueStr = params[p.key] ?: p.defaultValue
      val res =
        when (p.type) {
          ParamType.DOUBLE -> {
            val parsed = parseSI(valueStr)
            when {
              parsed == null || parsed.isNaN() || parsed.isInfinite() ->
                ParamValidationResult(
                  false,
                  strings?.get("validation_invalid_number")
                    ?: "$displayLabel must be a valid number (supports k, M, m, u, n, p)",
                )
              p.min != null && parsed < p.min ->
                ParamValidationResult(
                  false,
                  strings?.format("validation_min", formatSI(p.min, p.unit))
                    ?: "$displayLabel must be ≥ ${formatSI(p.min, p.unit)}",
                )
              p.max != null && parsed > p.max ->
                ParamValidationResult(
                  false,
                  strings?.format("validation_max", formatSI(p.max, p.unit))
                    ?: "$displayLabel must be ≤ ${formatSI(p.max, p.unit)}",
                )
              else -> ParamValidationResult(true)
            }
          }
          ParamType.INT -> {
            val parsed = valueStr.trim().toIntOrNull()
            when {
              parsed == null ->
                ParamValidationResult(
                  false,
                  strings?.get("validation_invalid_int")
                    ?: "$displayLabel must be a whole integer",
                )
              p.min != null && parsed < p.min ->
                ParamValidationResult(
                  false,
                  strings?.format("validation_min", p.min.toInt().toString())
                    ?: "$displayLabel must be ≥ ${p.min.toInt()}",
                )
              p.max != null && parsed > p.max ->
                ParamValidationResult(
                  false,
                  strings?.format("validation_max", p.max.toInt().toString())
                    ?: "$displayLabel must be ≤ ${p.max.toInt()}",
                )
              else -> ParamValidationResult(true)
            }
          }
          ParamType.BOOLEAN -> {
            val lower = valueStr.lowercase(Locale.US)
            if (lower == "true" || lower == "false") ParamValidationResult(true)
            else {
              ParamValidationResult(
                false,
                strings?.get("validation_invalid_bool")
                  ?: "$displayLabel must be true or false",
              )
            }
          }
          ParamType.CHOICE -> {
            if (p.choices.isEmpty() || valueStr in p.choices) ParamValidationResult(true)
            else {
              val choicesStr = p.choices.joinToString { c -> strings?.choiceLabel(c) ?: c }
              ParamValidationResult(
                false,
                strings?.format("validation_invalid_choice", choicesStr)
                  ?: "$displayLabel must be one of ${p.choices.joinToString()}",
              )
            }
          }
        }
      results[p.key] = res
    }
    return results
  }

  fun getDouble(def: ComponentDefinition, params: Map<String, String>, key: String): Double {
    val param = def.params.firstOrNull { it.key == key }
    val raw = params[key] ?: param?.defaultValue ?: "0"
    val parsed = parseSI(raw) ?: parseSI(param?.defaultValue ?: "0") ?: 0.0
    val min = param?.min
    val max = param?.max
    return when {
      min != null && parsed < min -> min
      max != null && parsed > max -> max
      else -> parsed
    }
  }

  fun getInt(def: ComponentDefinition, params: Map<String, String>, key: String): Int {
    val param = def.params.firstOrNull { it.key == key }
    val raw = params[key] ?: param?.defaultValue ?: "0"
    val parsed = raw.trim().toIntOrNull() ?: param?.defaultValue?.trim()?.toIntOrNull() ?: 0
    val min = param?.min?.toInt()
    val max = param?.max?.toInt()
    return when {
      min != null && parsed < min -> min
      max != null && parsed > max -> max
      else -> parsed
    }
  }

  fun getBool(def: ComponentDefinition, params: Map<String, String>, key: String): Boolean {
    val param = def.params.firstOrNull { it.key == key }
    val raw = params[key] ?: param?.defaultValue ?: "false"
    return raw.equals("true", ignoreCase = true)
  }

  fun getString(def: ComponentDefinition, params: Map<String, String>, key: String): String {
    val param = def.params.firstOrNull { it.key == key }
    return params[key] ?: param?.defaultValue ?: ""
  }
}
