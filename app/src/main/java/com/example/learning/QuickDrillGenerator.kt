package com.example.learning

import com.example.catalog.GuidedLearningCatalog
import com.example.catalog.TroubleshootingCatalog
import com.example.model.CustomLabRecord
import com.example.model.EditorPreferences
import com.example.model.PlacedComponent
import com.example.model.SimulationStatus
import com.example.model.UiStrings
import com.example.model.UnitFormatter
import com.example.simulation.CircuitSimulator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Per-concept mastery statistics tracked alongside SM-2 card scheduling.
 */
data class ConceptMasteryStat(
  val topicKey: String,
  val attempts: Int = 0,
  val correct: Int = 0,
  val streak: Int = 0,
  val lastSeenAtMillis: Long = 0L,
) {
  val accuracy: Double get() = if (attempts <= 0) 0.0 else correct.toDouble() / attempts.toDouble()
  val masteryScore: Double
    get() = if (attempts <= 0) 0.0 else (accuracy * 0.75 + (streak.coerceAtMost(5) / 5.0) * 0.25)
}

/**
 * Descriptor for a 4-band or 5-band axial resistor.
 * metaJson format:
 * - 4-band: "d1,d2,multExp,tolCode" (e.g. "4,7,2,5" -> 4.7 kOhm +/-5%)
 * - 5-band: "d1,d2,d3,multExp,tolCode" (e.g. "1,0,0,1,1" -> 1 kOhm +/-1%)
 * multExp supports -2 (silver x0.01), -1 (gold x0.1), 0..9 (10^multExp).
 * tolCode is tolerance in hundredths of a percent OR standard code:
 *   1 = ±1% (brown), 2 = ±2% (red), 5 = ±5% (gold), 10 = ±10% (silver),
 *   50 = ±0.5% (green), 25 = ±0.25% (blue), 100 = ±0.1% (violet) ->
 *   Wait: keep clean unambiguous codes so existing 4-band "1,0,2,5" (gold ±5%) and "...,10" (silver ±10%) remain 100% compatible!
 *   Existing codes: 1 (±1%), 2 (±2%), 5 (±5%), 10 (±10%). Extended precision codes: 50 (±0.5%), 25 (±0.25%), 101 (±0.1%).
 */
data class ResistorSpec(
  val bands: Int, // 4 or 5
  val digits: List<Int>,
  val multExp: Int,
  val tolCode: Int,
) {
  val resistanceOhms: Double
    get() {
      val mantissa = digits.fold(0) { acc, d -> acc * 10 + d }
      return mantissa * 10.0.pow(multExp.toDouble())
    }

  fun toMeta(): String = (digits + listOf(multExp, tolCode)).joinToString(",")

  fun formatValue(): String = formatResistance(resistanceOhms)

  fun formatWithTolerance(): String = "${formatValue()} ${toleranceLabel(tolCode)}"

  companion object {
    val DIGIT_NAMES = listOf("Black", "Brown", "Red", "Orange", "Yellow", "Green", "Blue", "Violet", "Grey", "White")

    private val DIGIT_COLOR_KEYS = listOf(
      "tk_band_color_black",
      "tk_band_color_brown",
      "tk_band_color_red",
      "tk_band_color_orange",
      "tk_band_color_yellow",
      "tk_band_color_green",
      "tk_band_color_blue",
      "tk_band_color_violet",
      "tk_band_color_grey",
      "tk_band_color_white",
    )

    fun parseMeta(meta: String): ResistorSpec? {
      val parts = meta.split(",").mapNotNull { it.trim().toIntOrNull() }
      return when (parts.size) {
        4 -> {
          val d1 = parts[0]
          val d2 = parts[1]
          val mult = parts[2]
          val tol = parts[3]
          if (d1 in 1..9 && d2 in 0..9 && mult in -2..7 && isValidTolCode(tol)) {
            ResistorSpec(4, listOf(d1, d2), mult, tol)
          } else null
        }
        5 -> {
          val d1 = parts[0]
          val d2 = parts[1]
          val d3 = parts[2]
          val mult = parts[3]
          val tol = parts[4]
          if (d1 in 1..9 && d2 in 0..9 && d3 in 0..9 && mult in -2..6 && isValidTolCode(tol)) {
            ResistorSpec(5, listOf(d1, d2, d3), mult, tol)
          } else null
        }
        else -> null
      }
    }

    fun isValidTolCode(code: Int): Boolean =
      code in setOf(1, 2, 5, 10, 25, 50, 101)

    fun toleranceLabel(tolCode: Int): String =
      when (tolCode) {
        101 -> "±0.1%"
        25 -> "±0.25%"
        50 -> "±0.5%"
        1 -> "±1%"
        2 -> "±2%"
        5 -> "±5%"
        10 -> "±10%"
        else -> "±5%"
      }

    fun digitColorName(digit: Int, strings: UiStrings?): String =
      strings?.getOrNull(DIGIT_COLOR_KEYS.getOrElse(digit) { "tk_band_color_black" })
        ?: DIGIT_NAMES.getOrElse(digit) { "Black" }

    fun toleranceColorName(tolCode: Int): String =
      when (tolCode) {
        101 -> "Violet"
        25 -> "Blue"
        50 -> "Green"
        1 -> "Brown"
        2 -> "Red"
        5 -> "Gold"
        10 -> "Silver"
        else -> "Gold"
      }

    fun toleranceColorName(tolCode: Int, strings: UiStrings?): String {
      val key =
        when (tolCode) {
          101 -> "tk_band_color_violet"
          25 -> "tk_band_color_blue"
          50 -> "tk_band_color_green"
          1 -> "tk_band_color_brown"
          2 -> "tk_band_color_red"
          5 -> "tk_band_color_gold"
          10 -> "tk_band_color_silver"
          else -> "tk_band_color_gold"
        }
      return strings?.getOrNull(key) ?: toleranceColorName(tolCode)
    }

    fun multColorName(multExp: Int): String =
      when (multExp) {
        -2 -> "Silver"
        -1 -> "Gold"
        in 0..9 -> DIGIT_NAMES[multExp]
        else -> "Red"
      }

    fun multColorName(multExp: Int, strings: UiStrings?): String {
      val key =
        when (multExp) {
          -2 -> "tk_band_color_silver"
          -1 -> "tk_band_color_gold"
          in 0..9 -> DIGIT_COLOR_KEYS[multExp]
          else -> "tk_band_color_red"
        }
      return strings?.getOrNull(key) ?: multColorName(multExp)
    }

    fun multLabel(multExp: Int): String =
      when (multExp) {
        -2 -> "×0.01"
        -1 -> "×0.1"
        0 -> "×1"
        1 -> "×10"
        2 -> "×100"
        3 -> "×1k"
        4 -> "×10k"
        5 -> "×100k"
        6 -> "×1M"
        7 -> "×10M"
        else -> "×10^$multExp"
      }

    fun formatResistance(ohms: Double): String {
      return when {
        ohms >= 1_000_000.0 -> "${trimNum(ohms / 1_000_000.0)} MΩ"
        ohms >= 1_000.0 -> "${trimNum(ohms / 1_000.0)} kΩ"
        ohms >= 1.0 -> "${trimNum(ohms)} Ω"
        else -> "${trimNum(ohms * 1000.0)} mΩ"
      }
    }

    fun trimNum(v: Double): String {
      val rounded = (v * 1000.0).roundToInt() / 1000.0
      return if (abs(rounded - rounded.roundToInt()) < 1e-6) {
        rounded.roundToInt().toString()
      } else {
        String.format(java.util.Locale.US, "%.3f", rounded).trimEnd('0').trimEnd('.')
      }
    }
  }
}

/**
 * Pure offline procedural generator for effectively inexhaustible VoltLab Quick Drills.
 * Combines:
 *  - 4-band & 5-band axial resistor color-code drills (both bands->value, value->bands, tolerance ID)
 *  - Procedural electronics calculations & formula reasoning (Ohm, divider, series/parallel, power, RC/RL, Xc/Xl, |Z|, LED)
 *  - Genuine circuit-specific drills extracted from completed Guided Lessons, Troubleshooting Labs, and Custom Labs
 *    using real component values and real MNA simulation telemetry.
 */
object QuickDrillGenerator {

  private val e24Mantissas = listOf(
    10, 11, 12, 13, 15, 16, 18, 20, 22, 24, 27, 30,
    33, 36, 39, 43, 47, 51, 56, 62, 68, 75, 82, 91,
  )

  private val e12Ohms = listOf(
    100.0, 120.0, 150.0, 180.0, 220.0, 270.0, 330.0, 390.0, 470.0, 560.0, 680.0, 820.0,
    1_000.0, 1_200.0, 1_500.0, 2_200.0, 2_700.0, 3_300.0, 4_700.0, 5_600.0, 6_800.0, 8_200.0,
    10_000.0, 15_000.0, 22_000.0, 33_000.0, 47_000.0, 68_000.0, 100_000.0,
  )

  private val e96SampleMantissas = listOf(
    100, 102, 105, 107, 110, 115, 121, 124, 130, 137, 143, 150, 158, 162, 169, 178,
    182, 191, 200, 210, 221, 232, 243, 255, 267, 274, 287, 301, 316, 332, 348, 365,
    383, 402, 422, 442, 464, 475, 499, 511, 536, 562, 590, 619, 649, 681, 715, 750,
    787, 825, 866, 909, 953,
  )

  private val capValuesF = listOf(
    100e-12, 220e-12, 470e-12, 1e-9, 2.2e-9, 4.7e-9, 10e-9, 22e-9, 47e-9, 100e-9,
    220e-9, 470e-9, 1e-6, 2.2e-6, 4.7e-6, 10e-6, 22e-6, 47e-6, 100e-6, 220e-6, 470e-6,
  )

  private val inductorValuesH = listOf(
    10e-6, 22e-6, 47e-6, 100e-6, 220e-6, 470e-6, 1e-3, 2.2e-3, 4.7e-3, 10e-3, 22e-3, 47e-3, 100e-3,
  )

  private val testFreqsHz = listOf(
    50.0, 60.0, 100.0, 250.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0, 50_000.0, 100_000.0,
  )

  val allConceptTopics: List<String> = listOf(
    "resistor_color_4",
    "resistor_color_5",
    "ohms_law",
    "power_law",
    "voltage_divider",
    "series_parallel",
    "rc_constant",
    "rl_constant",
    "reactance",
    "impedance",
    "led_limiting",
    "formulas",
    "circuit_analysis",
  )

  /**
   * Generates a balanced, validated batch of procedural drill cards, prioritizing weaker
   * concepts when [mastery] data is present and avoiding [recentIds] repeats.
   */
  fun generateBatch(
    count: Int = 6,
    preferences: EditorPreferences = EditorPreferences(),
    customLabs: List<CustomLabRecord> = emptyList(),
    mastery: Map<String, ConceptMasteryStat> = emptyMap(),
    recentIds: Set<String> = emptySet(),
    seed: Long = System.nanoTime(),
    strings: UiStrings? = null,
    nowMillis: Long = System.currentTimeMillis(),
    focusTopic: String? = null,
    completedLessonIds: Set<String> = emptySet(),
  ): List<DrillCard> {
    val rng = Random(seed)
    val result = mutableListOf<DrillCard>()
    val seenPromptSignatures = recentIds.toMutableSet()

    val topicPool =
      if (focusTopic != null && focusTopic in allConceptTopics) {
        listOf(focusTopic)
      } else {
        // Weight topics so weaker or unseen concepts appear more frequently
        buildWeightedTopicList(mastery, rng)
      }

    var attempts = 0
    val maxAttempts = count * 12
    while (result.size < count && attempts < maxAttempts) {
      val topic = topicPool[attempts % topicPool.size]
      attempts++
      val candidate = generateForTopic(topic, rng, preferences, customLabs, strings, nowMillis, completedLessonIds)
      if (candidate != null && validate(candidate) && candidate.id !in seenPromptSignatures) {
        val sig = "${candidate.topicKey}|${candidate.prompt}|${candidate.metaJson}|${candidate.correctAnswer}"
        if (sig !in seenPromptSignatures) {
          seenPromptSignatures += candidate.id
          seenPromptSignatures += sig
          result += candidate
        }
      }
    }

    // Safety fallback if filter exhausted narrow pool
    while (result.size < count && attempts < maxAttempts + 30) {
      attempts++
      val topic = allConceptTopics[rng.nextInt(allConceptTopics.size)]
      val candidate = generateForTopic(topic, rng, preferences, customLabs, strings, nowMillis, completedLessonIds)
      if (candidate != null && validate(candidate) && result.none { it.id == candidate.id }) {
        result += candidate
      }
    }

    return result
  }

  private fun buildWeightedTopicList(
    mastery: Map<String, ConceptMasteryStat>,
    rng: Random,
  ): List<String> {
    val shuffled = allConceptTopics.shuffled(rng)
    // Put weaker / unseen topics earlier, ensuring variety across resistor color, math, and circuit-specific
    return shuffled.sortedBy { topic ->
      val stat = mastery[topic]
      if (stat == null || stat.attempts == 0) 0.25 + rng.nextDouble(0.25)
      else stat.masteryScore + rng.nextDouble(0.35)
    }
  }

  private fun generateForTopic(
    topic: String,
    rng: Random,
    preferences: EditorPreferences,
    customLabs: List<CustomLabRecord>,
    strings: UiStrings?,
    nowMillis: Long,
    completedLessonIds: Set<String> = emptySet(),
  ): DrillCard? =
    when (topic) {
      "resistor_color_4" -> {
        when (rng.nextInt(3)) {
          0 -> generateResistorBandsToValue(4, rng, strings, nowMillis)
          1 -> generateResistorValueToBands(4, rng, strings, nowMillis)
          else -> generateResistorToleranceDrill(4, rng, strings, nowMillis)
        }
      }
      "resistor_color_5" -> {
        when (rng.nextInt(3)) {
          0 -> generateResistorBandsToValue(5, rng, strings, nowMillis)
          1 -> generateResistorValueToBands(5, rng, strings, nowMillis)
          else -> generateResistorToleranceDrill(5, rng, strings, nowMillis)
        }
      }
      "ohms_law" -> generateOhmsLaw(rng, strings, nowMillis)
      "power_law" -> generatePowerLaw(rng, strings, nowMillis)
      "voltage_divider" -> generateVoltageDivider(rng, strings, nowMillis)
      "series_parallel" -> generateSeriesParallel(rng, strings, nowMillis)
      "rc_constant" -> generateRcConstant(rng, strings, nowMillis)
      "rl_constant" -> generateRlConstant(rng, strings, nowMillis)
      "reactance" -> generateReactance(rng, strings, nowMillis)
      "impedance" -> generateImpedance(rng, strings, nowMillis)
      "led_limiting" -> generateLedResistor(rng, strings, nowMillis)
      "formulas" -> generateFormulaDrill(rng, strings, nowMillis)
      "circuit_analysis" -> generateCircuitSpecific(rng, completedLessonIds, customLabs, strings, nowMillis)
        ?: generateOhmsLaw(rng, strings, nowMillis)
      else -> generateOhmsLaw(rng, strings, nowMillis)
    }

  // ==================== 1. RESISTOR COLOR CODES (4-BAND & 5-BAND) ====================

  private fun randomResistorSpec(bands: Int, rng: Random): ResistorSpec {
    return if (bands == 4) {
      val mantissa = e24Mantissas[rng.nextInt(e24Mantissas.size)]
      val d1 = mantissa / 10
      val d2 = mantissa % 10
      val multExp = rng.nextInt(-1, 6) // x0.1 .. x100k -> 1 Ω .. 9.1 MΩ
      val tolChoices = listOf(5, 5, 5, 10, 1, 2)
      val tol = tolChoices[rng.nextInt(tolChoices.size)]
      ResistorSpec(4, listOf(d1, d2), multExp, tol)
    } else {
      val mantissa = e96SampleMantissas[rng.nextInt(e96SampleMantissas.size)]
      val d1 = mantissa / 100
      val d2 = (mantissa / 10) % 10
      val d3 = mantissa % 10
      val multExp = rng.nextInt(-1, 5) // x0.1 .. x10k -> 10 Ω .. 9.53 MΩ
      val tolChoices = listOf(1, 1, 1, 2, 50, 25, 101)
      val tol = tolChoices[rng.nextInt(tolChoices.size)]
      ResistorSpec(5, listOf(d1, d2, d3), multExp, tol)
    }
  }

  private fun buildResistorDistractors(target: ResistorSpec, rng: Random): List<ResistorSpec> {
    val set = mutableListOf<ResistorSpec>()
    val seen = mutableSetOf(target.formatWithTolerance())

    val candidates = mutableListOf<ResistorSpec>()
    // Decade shift distractors (most common real error!)
    if (target.multExp + 1 <= (if (target.bands == 4) 6 else 5)) {
      candidates += target.copy(multExp = target.multExp + 1)
    }
    if (target.multExp - 1 >= -2) {
      candidates += target.copy(multExp = target.multExp - 1)
    }
    // Wrong tolerance distractor
    val altTols = (if (target.bands == 4) listOf(1, 2, 5, 10) else listOf(1, 2, 50, 25, 101)).filter { it != target.tolCode }
    if (altTols.isNotEmpty()) {
      candidates += target.copy(tolCode = altTols[rng.nextInt(altTols.size)])
    }
    // Swapped first two digits
    if (target.digits.size >= 2 && target.digits[0] != target.digits[1] && target.digits[1] != 0) {
      val swapped = target.digits.toMutableList().apply { val t = this[0]; this[0] = this[1]; this[1] = t }
      candidates += target.copy(digits = swapped)
    }
    // Close mantissa neighbor
    repeat(4) {
      val delta = listOf(-1, 1, -2, 2)[rng.nextInt(4)]
      val lastIdx = target.digits.lastIndex
      val nextLast = (target.digits[lastIdx] + delta).coerceIn(0, 9)
      if (nextLast != target.digits[lastIdx]) {
        val mod = target.digits.toMutableList().apply { this[lastIdx] = nextLast }
        candidates += target.copy(digits = mod)
      }
    }

    candidates.shuffled(rng).forEach { c ->
      val fmt = c.formatWithTolerance()
      if (set.size < 3 && fmt !in seen) {
        seen += fmt
        set += c
      }
    }
    // Ensure exactly 3 distractors
    while (set.size < 3) {
      val r = randomResistorSpec(target.bands, rng)
      val fmt = r.formatWithTolerance()
      if (fmt !in seen) {
        seen += fmt
        set += r
      }
    }
    return set
  }

  private fun generateResistorBandsToValue(
    bands: Int,
    rng: Random,
    strings: UiStrings?,
    nowMillis: Long,
  ): DrillCard {
    val spec = randomResistorSpec(bands, rng)
    val correct = spec.formatWithTolerance()
    val distractors = buildResistorDistractors(spec, rng).map { it.formatWithTolerance() }
    val choices = (distractors + correct).shuffled(rng)
    val digitNames = spec.digits.joinToString(" · ") { "${ResistorSpec.digitColorName(it, strings)} ($it)" }
    val multStr = "${ResistorSpec.multColorName(spec.multExp, strings)} (${ResistorSpec.multLabel(spec.multExp)})"
    val tolStr = "${ResistorSpec.toleranceColorName(spec.tolCode, strings)} (${ResistorSpec.toleranceLabel(spec.tolCode)})"
    val mantissaStr = spec.digits.joinToString("")

    val prompt =
      if (bands == 5) {
        strings?.get("drill_gen_rc5_prompt") ?: "What resistance and tolerance do these 5 color bands represent?"
      } else {
        strings?.get("drill_gen_rc4_prompt") ?: "What resistance and tolerance do these 4 color bands represent?"
      }
    val explanation =
      strings?.format("drill_gen_rc_explain", digitNames, multStr, mantissaStr, ResistorSpec.multLabel(spec.multExp), spec.formatValue(), tolStr)
        ?: "$digitNames · $multStr = $mantissaStr ${ResistorSpec.multLabel(spec.multExp)} = ${spec.formatValue()}, $tolStr."

    return DrillCard(
      id = "gen_rc${bands}_b2v_${spec.toMeta()}",
      topicKey = if (bands == 5) "resistor_color_5" else "resistor_color_4",
      sourceType = "procedural",
      sourceId = "rc${bands}_b2v",
      cardType = "resistor_color",
      prompt = prompt,
      choices = choices,
      correctAnswer = correct,
      explanation = explanation,
      metaJson = spec.toMeta(),
      dueAtMillis = nowMillis,
    )
  }

  private fun generateResistorValueToBands(
    bands: Int,
    rng: Random,
    strings: UiStrings?,
    nowMillis: Long,
  ): DrillCard {
    val spec = randomResistorSpec(bands, rng)
    val correctMeta = spec.toMeta()
    val distractors = buildResistorDistractors(spec, rng).map { it.toMeta() }
    val choices = (distractors + correctMeta).shuffled(rng)
    val targetLabel = spec.formatWithTolerance()
    val digitNames = spec.digits.joinToString(" · ") { "${ResistorSpec.digitColorName(it, strings)} ($it)" }
    val multStr = "${ResistorSpec.multColorName(spec.multExp, strings)} (${ResistorSpec.multLabel(spec.multExp)})"
    val tolStr = "${ResistorSpec.toleranceColorName(spec.tolCode, strings)} (${ResistorSpec.toleranceLabel(spec.tolCode)})"

    val prompt =
      if (bands == 5) {
        strings?.format("drill_gen_v2b5_prompt", targetLabel)
          ?: "Which 5-band resistor matches $targetLabel?"
      } else {
        strings?.format("drill_gen_v2b4_prompt", targetLabel)
          ?: "Which 4-band resistor matches $targetLabel?"
      }
    val explanation =
      strings?.format("drill_gen_v2b_explain", targetLabel, digitNames, multStr, tolStr)
        ?: "$targetLabel encodes as: $digitNames · $multStr · $tolStr."

    return DrillCard(
      id = "gen_rc${bands}_v2b_${spec.toMeta()}",
      topicKey = if (bands == 5) "resistor_color_5" else "resistor_color_4",
      sourceType = "procedural",
      sourceId = "rc${bands}_v2b",
      cardType = "resistor_value_to_bands",
      prompt = prompt,
      choices = choices,
      correctAnswer = correctMeta,
      explanation = explanation,
      metaJson = spec.toMeta(),
      dueAtMillis = nowMillis,
    )
  }

  private fun generateResistorToleranceDrill(
    bands: Int,
    rng: Random,
    strings: UiStrings?,
    nowMillis: Long,
  ): DrillCard {
    val spec = randomResistorSpec(bands, rng)
    val correct = "${ResistorSpec.toleranceColorName(spec.tolCode, strings)} (${ResistorSpec.toleranceLabel(spec.tolCode)})"
    val pool =
      listOf(1, 2, 5, 10, 50, 25, 101)
        .filter { it != spec.tolCode }
        .shuffled(rng)
        .take(3)
        .map { "${ResistorSpec.toleranceColorName(it, strings)} (${ResistorSpec.toleranceLabel(it)})" }
    val choices = (pool + correct).shuffled(rng)
    val prompt =
      strings?.format("drill_gen_rc_tol_prompt", bands)
        ?: "Looking at the final band of this $bands-band resistor, what is its tolerance rating?"
    val minR = ResistorSpec.formatResistance(spec.resistanceOhms * (1.0 - tolFraction(spec.tolCode)))
    val maxR = ResistorSpec.formatResistance(spec.resistanceOhms * (1.0 + tolFraction(spec.tolCode)))
    val explanation =
      strings?.format("drill_gen_rc_tol_explain", correct, spec.formatValue(), minR, maxR)
        ?: "The tolerance band is $correct. Around ${spec.formatValue()}, acceptable values span $minR to $maxR."

    return DrillCard(
      id = "gen_rc${bands}_tol_${spec.toMeta()}",
      topicKey = if (bands == 5) "resistor_color_5" else "resistor_color_4",
      sourceType = "procedural",
      sourceId = "rc${bands}_tol",
      cardType = "resistor_color",
      prompt = prompt,
      choices = choices,
      correctAnswer = correct,
      explanation = explanation,
      metaJson = spec.toMeta(),
      dueAtMillis = nowMillis,
    )
  }

  private fun tolFraction(tolCode: Int): Double =
    when (tolCode) {
      101 -> 0.001
      25 -> 0.0025
      50 -> 0.005
      1 -> 0.01
      2 -> 0.02
      5 -> 0.05
      10 -> 0.10
      else -> 0.05
    }

  // ==================== 2. PROCEDURAL CALCULATIONS & FORMULAS ====================

  private fun numericDistractors(
    correctVal: Double,
    unit: String,
    decimals: Int,
    rng: Random,
  ): List<String> {
    val correctStr = UnitFormatter.formatSI(correctVal, unit, decimals)
    val multipliers = listOf(0.5, 2.0, 0.1, 10.0, 0.25, 1.5, 0.75, 4.0, 1.25).shuffled(rng)
    val out = mutableListOf<String>()
    val seen = mutableSetOf(correctStr)
    for (m in multipliers) {
      val cand = abs(correctVal) * m
      if (cand.isFinite() && cand > 0.0) {
        val s = UnitFormatter.formatSI(if (correctVal < 0) -cand else cand, unit, decimals)
        if (s !in seen) {
          seen += s
          out += s
        }
      }
      if (out.size == 3) break
    }
    return out
  }

  private fun generateOhmsLaw(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val r = e12Ohms[rng.nextInt(e12Ohms.size)]
    val v = listOf(1.5, 3.0, 3.3, 5.0, 6.0, 9.0, 12.0, 15.0, 18.0, 24.0)[rng.nextInt(10)]
    val i = v / r
    val rStr = UnitFormatter.formatSI(r, "Ω", 2)
    val vStr = UnitFormatter.formatSI(v, "V", 2)
    val iStr = UnitFormatter.formatSI(i, "A", 2)
    val mode = rng.nextInt(3)
    return when (mode) {
      0 -> {
        val distractors = numericDistractors(v, "V", 2, rng)
        DrillCard(
          id = "gen_ohm_v_${r.toInt()}_${(v * 10).roundToInt()}",
          topicKey = "ohms_law",
          sourceType = "procedural",
          sourceId = "ohms_v",
          cardType = "mcq",
          prompt = strings?.format("drill_gen_ohm_v_prompt", rStr, iStr)
            ?: "A $rStr resistor carries $iStr. What is the voltage drop across it?",
          choices = (distractors + vStr).shuffled(rng),
          correctAnswer = vStr,
          explanation = strings?.format("drill_gen_ohm_v_explain", iStr, rStr, vStr)
            ?: "Ohm's Law: V = I × R = $iStr × $rStr = $vStr.",
          dueAtMillis = nowMillis,
        )
      }
      1 -> {
        val distractors = numericDistractors(i, "A", 2, rng)
        DrillCard(
          id = "gen_ohm_i_${r.toInt()}_${(v * 10).roundToInt()}",
          topicKey = "ohms_law",
          sourceType = "procedural",
          sourceId = "ohms_i",
          cardType = "mcq",
          prompt = strings?.format("drill_gen_ohm_i_prompt", vStr, rStr)
            ?: "A $vStr supply drives a $rStr resistor. What current flows through it?",
          choices = (distractors + iStr).shuffled(rng),
          correctAnswer = iStr,
          explanation = strings?.format("drill_gen_ohm_i_explain", vStr, rStr, iStr)
            ?: "Ohm's Law: I = V / R = $vStr / $rStr = $iStr.",
          dueAtMillis = nowMillis,
        )
      }
      else -> {
        val distractors = numericDistractors(r, "Ω", 2, rng)
        DrillCard(
          id = "gen_ohm_r_${r.toInt()}_${(v * 10).roundToInt()}",
          topicKey = "ohms_law",
          sourceType = "procedural",
          sourceId = "ohms_r",
          cardType = "mcq",
          prompt = strings?.format("drill_gen_ohm_r_prompt", vStr, iStr)
            ?: "A component drops $vStr while conducting $iStr. What is its effective resistance?",
          choices = (distractors + rStr).shuffled(rng),
          correctAnswer = rStr,
          explanation = strings?.format("drill_gen_ohm_r_explain", vStr, iStr, rStr)
            ?: "Ohm's Law: R = V / I = $vStr / $iStr = $rStr.",
          dueAtMillis = nowMillis,
        )
      }
    }
  }

  private fun generatePowerLaw(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val r = e12Ohms[rng.nextInt(14)] // lower resistances for practical wattage
    val v = listOf(3.3, 5.0, 9.0, 12.0, 15.0, 24.0)[rng.nextInt(6)]
    val i = v / r
    val p = v * i
    val pStr = UnitFormatter.formatSI(p, "W", 2)
    val vStr = UnitFormatter.formatSI(v, "V", 2)
    val rStr = UnitFormatter.formatSI(r, "Ω", 2)
    val iStr = UnitFormatter.formatSI(i, "A", 2)
    val useVR = rng.nextBoolean()
    return if (useVR) {
      val distractors = numericDistractors(p, "W", 2, rng)
      DrillCard(
        id = "gen_pwr_vr_${r.toInt()}_${(v * 10).roundToInt()}",
        topicKey = "power_law",
        sourceType = "procedural",
        sourceId = "power_vr",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_pwr_vr_prompt", vStr, rStr)
          ?: "How much power does a $rStr resistor dissipate with $vStr across it?",
        choices = (distractors + pStr).shuffled(rng),
        correctAnswer = pStr,
        explanation = strings?.format("drill_gen_pwr_vr_explain", vStr, rStr, pStr)
          ?: "Power: P = V² / R = ($vStr)² / $rStr = $pStr.",
        dueAtMillis = nowMillis,
      )
    } else {
      val distractors = numericDistractors(p, "W", 2, rng)
      DrillCard(
        id = "gen_pwr_vi_${r.toInt()}_${(v * 10).roundToInt()}",
        topicKey = "power_law",
        sourceType = "procedural",
        sourceId = "power_vi",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_pwr_vi_prompt", vStr, iStr)
          ?: "A load operates at $vStr drawing $iStr. What is its power consumption?",
        choices = (distractors + pStr).shuffled(rng),
        correctAnswer = pStr,
        explanation = strings?.format("drill_gen_pwr_vi_explain", vStr, iStr, pStr)
          ?: "Power: P = V × I = $vStr × $iStr = $pStr.",
        dueAtMillis = nowMillis,
      )
    }
  }

  private fun generateVoltageDivider(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val vin = listOf(5.0, 9.0, 10.0, 12.0, 15.0, 18.0, 24.0)[rng.nextInt(7)]
    val r1 = e12Ohms[rng.nextInt(8, e12Ohms.size)]
    val r2 = e12Ohms[rng.nextInt(8, e12Ohms.size)]
    val loaded = rng.nextInt(3) == 0
    val rLoad = if (loaded) e12Ohms[rng.nextInt(12, e12Ohms.size)] else null
    val rBottom = if (rLoad != null) (r2 * rLoad) / (r2 + rLoad) else r2
    val vout = vin * rBottom / (r1 + rBottom)
    val vinStr = UnitFormatter.formatSI(vin, "V", 2)
    val r1Str = UnitFormatter.formatSI(r1, "Ω", 2)
    val r2Str = UnitFormatter.formatSI(r2, "Ω", 2)
    val voutStr = UnitFormatter.formatSI(vout, "V", 2)
    val distractors = numericDistractors(vout, "V", 2, rng).toMutableList()
    // Add classic unloaded mistake for loaded dividers if distinct
    if (rLoad != null) {
      val unloadedStr = UnitFormatter.formatSI(vin * r2 / (r1 + r2), "V", 2)
      if (unloadedStr != voutStr && unloadedStr !in distractors) {
        distractors[0] = unloadedStr
      }
    }
    val prompt =
      if (rLoad != null) {
        val rlStr = UnitFormatter.formatSI(rLoad, "Ω", 2)
        strings?.format("drill_gen_div_loaded_prompt", vinStr, r1Str, r2Str, rlStr)
          ?: "A divider (Vin = $vinStr, R1 = $r1Str, R2 = $r2Str) is loaded by RL = $rlStr. What is Vout?"
      } else {
        strings?.format("drill_gen_div_prompt", vinStr, r1Str, r2Str)
          ?: "An unloaded voltage divider has Vin = $vinStr, R1 = $r1Str (top), R2 = $r2Str (bottom). What is Vout?"
      }
    val explain =
      if (rLoad != null) {
        val rlStr = UnitFormatter.formatSI(rLoad, "Ω", 2)
        val rbStr = UnitFormatter.formatSI(rBottom, "Ω", 2)
        strings?.format("drill_gen_div_loaded_explain", r2Str, rlStr, rbStr, vinStr, r1Str, voutStr)
          ?: "R2 || RL = $r2Str || $rlStr = $rbStr. Then Vout = $vinStr × $rbStr / ($r1Str + $rbStr) = $voutStr."
      } else {
        strings?.format("drill_gen_div_explain", vinStr, r2Str, r1Str, voutStr)
          ?: "Vout = Vin × R2 / (R1 + R2) = $vinStr × $r2Str / ($r1Str + $r2Str) = $voutStr."
      }
    return DrillCard(
      id = "gen_div_${vin.toInt()}_${r1.toInt()}_${r2.toInt()}_${rLoad?.toInt() ?: 0}",
      topicKey = "voltage_divider",
      sourceType = "procedural",
      sourceId = if (rLoad != null) "divider_loaded" else "divider_unloaded",
      cardType = "mcq",
      prompt = prompt,
      choices = (distractors + voutStr).shuffled(rng),
      correctAnswer = voutStr,
      explanation = explain,
      dueAtMillis = nowMillis,
    )
  }

  private fun generateSeriesParallel(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val r1 = e12Ohms[rng.nextInt(e12Ohms.size)]
    val r2 = e12Ohms[rng.nextInt(e12Ohms.size)]
    val parallel = rng.nextBoolean()
    val eq = if (parallel) (r1 * r2) / (r1 + r2) else r1 + r2
    val r1Str = UnitFormatter.formatSI(r1, "Ω", 2)
    val r2Str = UnitFormatter.formatSI(r2, "Ω", 2)
    val eqStr = UnitFormatter.formatSI(eq, "Ω", 2)
    val distractors = numericDistractors(eq, "Ω", 2, rng).toMutableList()
    // Add opposite connection as realistic trap
    val oppositeStr = UnitFormatter.formatSI(if (parallel) r1 + r2 else (r1 * r2) / (r1 + r2), "Ω", 2)
    if (oppositeStr != eqStr && oppositeStr !in distractors) distractors[0] = oppositeStr

    return DrillCard(
      id = "gen_sp_${if (parallel) "p" else "s"}_${r1.toInt()}_${r2.toInt()}",
      topicKey = "series_parallel",
      sourceType = "procedural",
      sourceId = if (parallel) "parallel_r" else "series_r",
      cardType = "mcq",
      prompt =
        if (parallel) {
          strings?.format("drill_gen_par_prompt", r1Str, r2Str)
            ?: "What is the equivalent resistance of $r1Str and $r2Str in parallel?"
        } else {
          strings?.format("drill_gen_ser_prompt", r1Str, r2Str)
            ?: "What is the equivalent resistance of $r1Str and $r2Str in series?"
        },
      choices = (distractors + eqStr).shuffled(rng),
      correctAnswer = eqStr,
      explanation =
        if (parallel) {
          strings?.format("drill_gen_par_explain", r1Str, r2Str, eqStr)
            ?: "Parallel: Req = (R1 × R2) / (R1 + R2) = ($r1Str × $r2Str) / ($r1Str + $r2Str) = $eqStr."
        } else {
          strings?.format("drill_gen_ser_explain", r1Str, r2Str, eqStr)
            ?: "Series: Req = R1 + R2 = $r1Str + $r2Str = $eqStr."
        },
      dueAtMillis = nowMillis,
    )
  }

  private fun generateRcConstant(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val r = e12Ohms[rng.nextInt(e12Ohms.size)]
    val c = capValuesF[rng.nextInt(capValuesF.size)]
    val tau = r * c
    val fc = 1.0 / (2.0 * PI * tau)
    val rStr = UnitFormatter.formatSI(r, "Ω", 2)
    val cStr = UnitFormatter.formatSI(c, "F", 2)
    return if (rng.nextBoolean()) {
      val tauStr = UnitFormatter.formatSI(tau, "s", 2)
      DrillCard(
        id = "gen_rc_tau_${r.toInt()}_${log10(c).roundToInt()}_${(c * 1e12).roundToLong()}",
        topicKey = "rc_constant",
        sourceType = "procedural",
        sourceId = "rc_tau",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_rc_tau_prompt", rStr, cStr)
          ?: "What is the RC time constant τ for R = $rStr and C = $cStr?",
        choices = (numericDistractors(tau, "s", 2, rng) + tauStr).shuffled(rng),
        correctAnswer = tauStr,
        explanation = strings?.format("drill_gen_rc_tau_explain", rStr, cStr, tauStr)
          ?: "τ = R × C = $rStr × $cStr = $tauStr (reaches ~63.2% of final voltage in 1τ).",
        dueAtMillis = nowMillis,
      )
    } else {
      val fcStr = UnitFormatter.formatSI(fc, "Hz", 2)
      DrillCard(
        id = "gen_rc_fc_${r.toInt()}_${(c * 1e12).roundToLong()}",
        topicKey = "rc_constant",
        sourceType = "procedural",
        sourceId = "rc_fc",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_rc_fc_prompt", rStr, cStr)
          ?: "What is the −3 dB cutoff frequency fc of an RC filter with R = $rStr and C = $cStr?",
        choices = (numericDistractors(fc, "Hz", 2, rng) + fcStr).shuffled(rng),
        correctAnswer = fcStr,
        explanation = strings?.format("drill_gen_rc_fc_explain", rStr, cStr, fcStr)
          ?: "fc = 1 / (2πRC) = 1 / (2π × $rStr × $cStr) = $fcStr.",
        dueAtMillis = nowMillis,
      )
    }
  }

  private fun generateRlConstant(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val r = e12Ohms[rng.nextInt(14)]
    val l = inductorValuesH[rng.nextInt(inductorValuesH.size)]
    val tau = l / r
    val fc = r / (2.0 * PI * l)
    val rStr = UnitFormatter.formatSI(r, "Ω", 2)
    val lStr = UnitFormatter.formatSI(l, "H", 2)
    return if (rng.nextBoolean()) {
      val tauStr = UnitFormatter.formatSI(tau, "s", 2)
      DrillCard(
        id = "gen_rl_tau_${r.toInt()}_${(l * 1e6).roundToLong()}",
        topicKey = "rl_constant",
        sourceType = "procedural",
        sourceId = "rl_tau",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_rl_tau_prompt", rStr, lStr)
          ?: "What is the RL time constant τ for R = $rStr and L = $lStr?",
        choices = (numericDistractors(tau, "s", 2, rng) + tauStr).shuffled(rng),
        correctAnswer = tauStr,
        explanation = strings?.format("drill_gen_rl_tau_explain", lStr, rStr, tauStr)
          ?: "τ = L / R = $lStr / $rStr = $tauStr.",
        dueAtMillis = nowMillis,
      )
    } else {
      val fcStr = UnitFormatter.formatSI(fc, "Hz", 2)
      DrillCard(
        id = "gen_rl_fc_${r.toInt()}_${(l * 1e6).roundToLong()}",
        topicKey = "rl_constant",
        sourceType = "procedural",
        sourceId = "rl_fc",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_rl_fc_prompt", rStr, lStr)
          ?: "What is the −3 dB corner frequency of an RL circuit with R = $rStr and L = $lStr?",
        choices = (numericDistractors(fc, "Hz", 2, rng) + fcStr).shuffled(rng),
        correctAnswer = fcStr,
        explanation = strings?.format("drill_gen_rl_fc_explain", rStr, lStr, fcStr)
          ?: "fc = R / (2πL) = $rStr / (2π × $lStr) = $fcStr.",
        dueAtMillis = nowMillis,
      )
    }
  }

  private fun generateReactance(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val f = testFreqsHz[rng.nextInt(testFreqsHz.size)]
    val fStr = UnitFormatter.formatSI(f, "Hz", 2)
    return if (rng.nextBoolean()) {
      val c = capValuesF[rng.nextInt(capValuesF.size)]
      val xc = 1.0 / (2.0 * PI * f * c)
      val cStr = UnitFormatter.formatSI(c, "F", 2)
      val xcStr = UnitFormatter.formatSI(xc, "Ω", 2)
      DrillCard(
        id = "gen_xc_${f.toInt()}_${(c * 1e12).roundToLong()}",
        topicKey = "reactance",
        sourceType = "procedural",
        sourceId = "xc",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_xc_prompt", cStr, fStr)
          ?: "What is the capacitive reactance |Xc| of a $cStr capacitor at $fStr?",
        choices = (numericDistractors(xc, "Ω", 2, rng) + xcStr).shuffled(rng),
        correctAnswer = xcStr,
        explanation = strings?.format("drill_gen_xc_explain", fStr, cStr, xcStr)
          ?: "|Xc| = 1 / (2πfC) = 1 / (2π × $fStr × $cStr) = $xcStr.",
        dueAtMillis = nowMillis,
      )
    } else {
      val l = inductorValuesH[rng.nextInt(inductorValuesH.size)]
      val xl = 2.0 * PI * f * l
      val lStr = UnitFormatter.formatSI(l, "H", 2)
      val xlStr = UnitFormatter.formatSI(xl, "Ω", 2)
      DrillCard(
        id = "gen_xl_${f.toInt()}_${(l * 1e6).roundToLong()}",
        topicKey = "reactance",
        sourceType = "procedural",
        sourceId = "xl",
        cardType = "mcq",
        prompt = strings?.format("drill_gen_xl_prompt", lStr, fStr)
          ?: "What is the inductive reactance |Xl| of a $lStr inductor at $fStr?",
        choices = (numericDistractors(xl, "Ω", 2, rng) + xlStr).shuffled(rng),
        correctAnswer = xlStr,
        explanation = strings?.format("drill_gen_xl_explain", fStr, lStr, xlStr)
          ?: "|Xl| = 2πfL = 2π × $fStr × $lStr = $xlStr.",
        dueAtMillis = nowMillis,
      )
    }
  }

  private fun generateImpedance(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    // Use clean Pythagorean triples scaled so |Z| is intuitive and exact!
    val triples = listOf(Triple(3.0, 4.0, 5.0), Triple(6.0, 8.0, 10.0), Triple(5.0, 12.0, 13.0), Triple(8.0, 15.0, 17.0))
    val (a, b, c) = triples[rng.nextInt(triples.size)]
    val scale = listOf(10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0)[rng.nextInt(7)]
    val r = a * scale
    val x = b * scale
    val z = sqrt(r * r + x * x) // equals c * scale
    val isCapacitive = rng.nextBoolean()
    val rStr = UnitFormatter.formatSI(r, "Ω", 2)
    val xStr = UnitFormatter.formatSI(x, "Ω", 2)
    val zStr = UnitFormatter.formatSI(z, "Ω", 2)
    val distractors = numericDistractors(z, "Ω", 2, rng).toMutableList()
    val sumTrap = UnitFormatter.formatSI(r + x, "Ω", 2)
    if (sumTrap != zStr && sumTrap !in distractors) distractors[0] = sumTrap
    val kind = if (isCapacitive) "Xc" else "Xl"
    return DrillCard(
      id = "gen_z_${kind}_${r.toInt()}_${x.toInt()}",
      topicKey = "impedance",
      sourceType = "procedural",
      sourceId = "series_z",
      cardType = "mcq",
      prompt = strings?.format("drill_gen_z_prompt", rStr, kind, xStr)
        ?: "A series circuit has R = $rStr and |$kind| = $xStr. What is the impedance magnitude |Z|?",
      choices = (distractors + zStr).shuffled(rng),
      correctAnswer = zStr,
      explanation = strings?.format("drill_gen_z_explain", rStr, xStr, zStr)
        ?: "|Z| = √(R² + X²) = √(($rStr)² + ($xStr)²) = $zStr (not R + X because of 90° phase shift).",
      dueAtMillis = nowMillis,
    )
  }

  private fun generateLedResistor(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    val vs = listOf(3.3, 5.0, 9.0, 12.0, 15.0)[rng.nextInt(5)]
    val vfOptions = listOf(1.8, 2.0, 2.1, 2.2, 3.0).filter { it < vs - 0.5 }
    val vf = vfOptions[rng.nextInt(vfOptions.size)]
    val currentMa = listOf(5.0, 10.0, 15.0, 20.0)[rng.nextInt(4)]
    val rExact = (vs - vf) / (currentMa / 1000.0)
    val vsStr = UnitFormatter.formatSI(vs, "V", 2)
    val vfStr = UnitFormatter.formatSI(vf, "V", 2)
    val iStr = UnitFormatter.formatSI(currentMa / 1000.0, "A", 2)
    val rStr = UnitFormatter.formatSI(rExact, "Ω", 2)
    val distractors = numericDistractors(rExact, "Ω", 2, rng).toMutableList()
    val noDropTrap = UnitFormatter.formatSI(vs / (currentMa / 1000.0), "Ω", 2)
    if (noDropTrap != rStr && noDropTrap !in distractors) distractors[0] = noDropTrap
    return DrillCard(
      id = "gen_led_${(vs * 10).roundToInt()}_${(vf * 10).roundToInt()}_${currentMa.toInt()}",
      topicKey = "led_limiting",
      sourceType = "procedural",
      sourceId = "led_res",
      cardType = "mcq",
      prompt = strings?.format("drill_gen_led_prompt", vfStr, iStr, vsStr)
        ?: "Which series resistor sets an LED (Vf = $vfStr) to $iStr from a $vsStr supply?",
      choices = (distractors + rStr).shuffled(rng),
      correctAnswer = rStr,
      explanation = strings?.format("drill_gen_led_explain", vsStr, vfStr, iStr, rStr)
        ?: "R = (Vs − Vf) / I = ($vsStr − $vfStr) / $iStr = $rStr.",
      dueAtMillis = nowMillis,
    )
  }

  private fun generateFormulaDrill(rng: Random, strings: UiStrings?, nowMillis: Long): DrillCard {
    data class FormulaQ(
      val id: String,
      val prompt: String,
      val correct: String,
      val wrongs: List<String>,
      val explain: String,
    )
    val bank = listOf(
      FormulaQ("f_ohm_r", "Rearrange Ohm's Law (V = I·R) to solve for resistance R:", "R = V / I", listOf("R = I / V", "R = V × I", "R = V² / I"), "Divide both sides of V = I·R by current I."),
      FormulaQ("f_pwr_i", "Which formula correctly gives power dissipated in a resistor from current I and resistance R?", "P = I² × R", listOf("P = I / R²", "P = I × R", "P = R / I²"), "Substitute V = I·R into P = V·I to get P = I²·R."),
      FormulaQ("f_rc_fc", "Which formula gives the −3 dB cutoff frequency of a first-order RC filter?", "fc = 1 / (2πRC)", listOf("fc = 2πRC", "fc = R / (2πC)", "fc = C / (2πR)"), "At fc, |Xc| = R, so 1/(2πfcC) = R ⇒ fc = 1/(2πRC)."),
      FormulaQ("f_xc", "How is capacitive reactance magnitude |Xc| calculated?", "|Xc| = 1 / (2πfC)", listOf("|Xc| = 2πfC", "|Xc| = f / (2πC)", "|Xc| = C / (2πf)"), "Higher frequency or larger capacitance lowers opposition to AC."),
      FormulaQ("f_xl", "How is inductive reactance magnitude |Xl| calculated?", "|Xl| = 2πfL", listOf("|Xl| = 1 / (2πfL)", "|Xl| = L / (2πf)", "|Xl| = f / (2πL)"), "Inductors oppose rapid current changes, so |Xl| rises linearly with frequency."),
      FormulaQ("f_rl_tau", "What is the time constant τ of an RL circuit?", "τ = L / R", listOf("τ = R × L", "τ = R / L", "τ = 1 / (2πRL)"), "Higher inductance slows current change while higher resistance speeds decay."),
      FormulaQ("f_div", "For an unloaded divider (R1 on top, R2 to GND), which equation gives Vout?", "Vout = Vin × R2 / (R1 + R2)", listOf("Vout = Vin × R1 / R2", "Vout = Vin × (R1 + R2) / R2", "Vout = Vin × R1 / (R1 + R2)"), "Output is taken across the bottom resistor R2, weighted by total series resistance R1 + R2."),
      FormulaQ("f_z_err", "Spot the error: a student writes |Z| = R + |Xl| for a series RL circuit. Why is that wrong?", "V_R and V_L are 90° out of phase; use √(R² + Xl²)", listOf("It should be R − |Xl|", "Inductors have zero impedance at AC", "Impedance must be divided by frequency"), "Phasors add vectorially using the Pythagorean theorem, not scalar addition."),
      FormulaQ("f_kcl", "Kirchhoff's Current Law (KCL) states that at any circuit node:", "Sum of currents entering equals sum leaving", listOf("Sum of voltages equals zero", "All branch currents are equal", "Power supplied equals zero"), "Charge cannot accumulate at a lumped circuit node."),
      FormulaQ("f_kvl", "Kirchhoff's Voltage Law (KVL) states that around any closed loop:", "Sum of voltage rises equals sum of drops (ΣV = 0)", listOf("All resistors drop the same voltage", "Sum of currents equals zero", "Total impedance equals zero"), "Energy is conserved around every closed electrical loop."),
      FormulaQ("f_par_two", "Which shortcut works for two resistors R1 and R2 in parallel?", "Req = (R1 × R2) / (R1 + R2)", listOf("Req = (R1 + R2) / (R1 × R2)", "Req = R1 + R2", "Req = √(R1² + R2²)"), "Product-over-sum is algebraically identical to 1 / (1/R1 + 1/R2)."),
      FormulaQ("f_fres", "At what resonant frequency f0 do |Xl| and |Xc| cancel in an RLC circuit?", "f0 = 1 / (2π√(LC))", listOf("f0 = 2π√(LC)", "f0 = 1 / (2πLC)", "f0 = √(L / C)"), "Set 2πfL = 1/(2πfC) and solve for f."),
    )
    val q = bank[rng.nextInt(bank.size)]
    val prompt = strings?.getOrNull("drill_form_${q.id}_q") ?: q.prompt
    val correct = strings?.getOrNull("drill_form_${q.id}_ans") ?: q.correct
    val wrongs =
      listOf(
        strings?.getOrNull("drill_form_${q.id}_w1") ?: q.wrongs[0],
        strings?.getOrNull("drill_form_${q.id}_w2") ?: q.wrongs[1],
        strings?.getOrNull("drill_form_${q.id}_w3") ?: q.wrongs[2],
      )
    val explain = strings?.getOrNull("drill_form_${q.id}_exp") ?: q.explain
    return DrillCard(
      id = "gen_form_${q.id}",
      topicKey = "formulas",
      sourceType = "procedural",
      sourceId = q.id,
      cardType = "mcq",
      prompt = prompt,
      choices = (wrongs + correct).shuffled(rng),
      correctAnswer = correct,
      explanation = explain,
      dueAtMillis = nowMillis,
    )
  }

  // ==================== 3. GENUINE CIRCUIT-SPECIFIC QUESTIONS ====================

  private fun generateCircuitSpecific(
    rng: Random,
    completedLessonIds: Set<String>,
    customLabs: List<CustomLabRecord>,
    strings: UiStrings?,
    nowMillis: Long,
  ): DrillCard? {
    val sources = mutableListOf<() -> DrillCard?>()

    // Completed guided lessons (prefer completed, fall back to all Level 1-2 lessons so beginners get real circuits!)
    val completedLessons = GuidedLearningCatalog.allLessons.filter { it.id in completedLessonIds }
    val lessonPool = if (completedLessons.isNotEmpty()) completedLessons else GuidedLearningCatalog.allLessons.take(8)
    lessonPool.forEach { lesson ->
      // Real simulation telemetry question from the lesson's actual circuit!
      sources += { buildLessonTelemetryCard(lesson.id, lesson.title, lesson.circuitProject, rng, strings, nowMillis) }
      // Real quiz questions from completed lessons (with shuffled choices)
      if (lesson.quizQuestions.isNotEmpty()) {
        sources += {
          val q = lesson.quizQuestions[rng.nextInt(lesson.quizQuestions.size)]
          if (q.correctIndex in q.options.indices && q.options.distinct().size >= 4) {
            val opts = q.options.take(4)
            val ans = q.options[q.correctIndex]
            val finalOpts = if (ans in opts) opts else opts.dropLast(1) + ans
            DrillCard(
              id = "gen_lq_${lesson.id}_${q.id}",
              topicKey = "circuit_analysis",
              sourceType = "guided_lesson",
              sourceId = lesson.id,
              cardType = "mcq",
              prompt = "[${lesson.title}] ${q.prompt}",
              choices = finalOpts.shuffled(rng),
              correctAnswer = ans,
              explanation = q.explanation,
              dueAtMillis = nowMillis,
            )
          } else null
        }
      }
    }

    // Troubleshooting challenges with real faulted/repaired projects & diagnosis options
    TroubleshootingCatalog.all.forEach { ch ->
      sources += {
        val correctOpt = ch.diagnosisOptions.firstOrNull { it.isCorrect }
        val wrongOpts = ch.diagnosisOptions.filter { !it.isCorrect }.map { it.label }.distinct().take(3)
        if (correctOpt != null && wrongOpts.size == 3) {
          DrillCard(
            id = "gen_tr_diag_${ch.id}",
            topicKey = "circuit_analysis",
            sourceType = "troubleshoot",
            sourceId = ch.id,
            cardType = "mcq",
            prompt = strings?.format("drill_gen_tr_diag_prompt", ch.title, ch.symptomSummary)
              ?: "[${ch.title}] Symptom: ${ch.symptomSummary} — What is the most likely fault?",
            choices = (wrongOpts + correctOpt.label).shuffled(rng),
            correctAnswer = correctOpt.label,
            explanation = ch.explanation,
            dueAtMillis = nowMillis,
          )
        } else null
      }
      sources += {
        val repairedTitle = strings?.format("drill_tr_repaired_suffix", ch.title) ?: "${ch.title} (Repaired)"
        buildLessonTelemetryCard("tr_${ch.id}", repairedTitle, ch.repairedProject, rng, strings, nowMillis)
      }
    }

    // Saved / AI Custom Labs with real circuits & fault explanations
    customLabs.forEach { lab ->
      sources += {
        buildLessonTelemetryCard("lab_${lab.spec.id}", lab.spec.title, lab.spec.repairedProject, rng, strings, nowMillis)
      }
    }

    if (sources.isEmpty()) return null
    val shuffled = sources.shuffled(rng)
    for (fn in shuffled.take(10)) {
      val card = runCatching { fn() }.getOrNull()
      if (card != null && validate(card)) return card
    }
    return null
  }

  private fun buildLessonTelemetryCard(
    idPrefix: String,
    circuitTitle: String,
    project: com.example.model.CircuitProject,
    rng: Random,
    strings: UiStrings?,
    nowMillis: Long,
  ): DrillCard? {
    if (project.components.isEmpty()) return null
    val snap = runCatching { CircuitSimulator().solveDcOperatingPoint(project) }.getOrNull() ?: return null
    if (snap.status == SimulationStatus.ERROR || !snap.converged) return null

    val measurable =
      project.components.mapNotNull { comp ->
        val st = snap.componentStates[comp.id] ?: return@mapNotNull null
        if (abs(st.voltageDropVolts) in 0.05..200.0 && abs(st.branchCurrentAmps) in 1e-5..50.0) {
          comp to st
        } else null
      }
    if (measurable.isEmpty()) return null

    val (comp, st) = measurable[rng.nextInt(measurable.size)]
    val label = comp.label.ifBlank { comp.typeId }
    val compSummary = componentParamSummary(comp)
    val askCurrent = rng.nextBoolean()

    return if (askCurrent) {
      val iAbs = abs(st.branchCurrentAmps)
      val iStr = UnitFormatter.formatSI(iAbs, "A", 2)
      val vStr = UnitFormatter.formatSI(abs(st.voltageDropVolts), "V", 2)
      val pStr = UnitFormatter.formatSI(abs(st.powerWatts), "W", 2)
      val distractors = numericDistractors(iAbs, "A", 2, rng)
      DrillCard(
        id = "gen_sim_i_${idPrefix}_${comp.id}",
        topicKey = "circuit_analysis",
        sourceType = "circuit_sim",
        sourceId = idPrefix,
        cardType = "mcq",
        prompt = strings?.format("drill_sim_i_prompt", circuitTitle, "$label$compSummary")
          ?: "In \"$circuitTitle\", what is the steady-state DC current through $label$compSummary?",
        choices = (distractors + iStr).shuffled(rng),
        correctAnswer = iStr,
        explanation = strings?.format("drill_sim_i_explain", circuitTitle, label, iStr, vStr, pStr)
          ?: "Solved directly by VoltLab's MNA engine on \"$circuitTitle\": |$label current| = $iStr (Vdrop = $vStr, P = $pStr).",
        dueAtMillis = nowMillis,
      )
    } else {
      val vAbs = abs(st.voltageDropVolts)
      val vStr = UnitFormatter.formatSI(vAbs, "V", 2)
      val iStr = UnitFormatter.formatSI(abs(st.branchCurrentAmps), "A", 2)
      val pStr = UnitFormatter.formatSI(abs(st.powerWatts), "W", 2)
      val distractors = numericDistractors(vAbs, "V", 2, rng)
      DrillCard(
        id = "gen_sim_v_${idPrefix}_${comp.id}",
        topicKey = "circuit_analysis",
        sourceType = "circuit_sim",
        sourceId = idPrefix,
        cardType = "mcq",
        prompt = strings?.format("drill_sim_v_prompt", circuitTitle, "$label$compSummary")
          ?: "In \"$circuitTitle\", what is the magnitude of the DC voltage drop across $label$compSummary?",
        choices = (distractors + vStr).shuffled(rng),
        correctAnswer = vStr,
        explanation = strings?.format("drill_sim_v_explain", circuitTitle, label, vStr, iStr, pStr)
          ?: "Solved directly by VoltLab's MNA engine on \"$circuitTitle\": |$label Vdrop| = $vStr (I = $iStr, P = $pStr).",
        dueAtMillis = nowMillis,
      )
    }
  }

  private fun componentParamSummary(comp: PlacedComponent): String {
    val r = comp.params["resistance"]?.toDoubleOrNull()
    val v = comp.params["voltage"]?.toDoubleOrNull()
    val c = comp.params["capacitance"]?.toDoubleOrNull()
    return when {
      r != null && r > 0 -> " (${UnitFormatter.formatSI(r, "Ω", 2)})"
      v != null -> " (${UnitFormatter.formatSI(v, "V", 2)})"
      c != null && c > 0 -> " (${UnitFormatter.formatSI(c, "F", 2)})"
      else -> ""
    }
  }

  // ==================== 4. SELF-VALIDATION GATE ====================

  fun validate(card: DrillCard): Boolean {
    if (card.id.isBlank() || card.prompt.isBlank() || card.correctAnswer.isBlank() || card.explanation.isBlank()) {
      return false
    }
    if (card.choices.size != 4) return false
    if (card.choices.any { it.isBlank() || it.contains("NaN") || it.contains("Infinity") }) return false
    val normalizedChoices = card.choices.map { it.trim().lowercase() }
    if (normalizedChoices.distinct().size != 4) return false
    val matches = card.choices.count { it == card.correctAnswer }
    if (matches != 1) return false

    if (card.cardType == "resistor_color") {
      val spec = ResistorSpec.parseMeta(card.metaJson) ?: return false
      if (card.sourceId.endsWith("b2v") && card.correctAnswer != spec.formatWithTolerance()) return false
    }
    if (card.cardType == "resistor_value_to_bands") {
      val spec = ResistorSpec.parseMeta(card.correctAnswer) ?: return false
      if (card.choices.any { ResistorSpec.parseMeta(it) == null }) return false
      // Ensure no two band choices decode to identical resistance+tolerance text
      val formatted = card.choices.mapNotNull { ResistorSpec.parseMeta(it)?.formatWithTolerance() }
      if (formatted.distinct().size != 4) return false
      if (spec.toMeta() != card.metaJson) return false
    }
    return true
  }
}
