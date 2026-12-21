package com.example.learning

import com.example.catalog.TroubleshootingCatalog
import com.example.model.CustomLabRecord
import com.example.model.EditorPreferences
import kotlin.math.max
import kotlin.math.roundToLong

data class DrillCard(
  val id: String,
  val topicKey: String,
  val sourceType: String, // "builtin", "troubleshoot", "custom_lab", "exam"
  val sourceId: String,
  val cardType: String, // "mcq", "resistor_color"
  val prompt: String,
  val choices: List<String>,
  val correctAnswer: String,
  val explanation: String,
  val metaJson: String = "", // e.g., resistor band indices "1,0,2,10"
  val easeFactor: Double = 2.5,
  val intervalDays: Double = 0.0,
  val repetitions: Int = 0,
  val lapses: Int = 0,
  val dueAtMillis: Long = 0L,
  val lastReviewedAtMillis: Long? = null,
  val lastQuality: Int? = null,
)

data class Sm2UpdateResult(
  val easeFactor: Double,
  val intervalDays: Double,
  val repetitions: Int,
  val lapses: Int,
  val dueAtMillis: Long,
  val lastQuality: Int,
)

/**
 * Pure SM-2 spaced-repetition scheduler and grounded drill-card deck builder.
 * Seeds review cards directly from core electronics fundamentals AND the user's real
 * troubleshooting/custom-lab/exam struggles.
 */
object SpacedRepetitionEngine {
  private const val DAY_MS = 86_400_000L

  /**
   * Standard SM-2 algorithm.
   * @param quality 0..5 (e.g., 1 = Again, 3 = Hard, 4 = Good, 5 = Easy)
   */
  fun schedule(
    currentEase: Double,
    currentIntervalDays: Double,
    currentRepetitions: Int,
    currentLapses: Int,
    quality: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): Sm2UpdateResult {
    val q = quality.coerceIn(0, 5)
    val nextEase =
      (currentEase + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))).coerceAtLeast(1.3)
    if (q < 3) {
      return Sm2UpdateResult(
        easeFactor = nextEase,
        intervalDays = 0.5, // Retry soon (12 hours)
        repetitions = 0,
        lapses = currentLapses + 1,
        dueAtMillis = nowMillis + (0.5 * DAY_MS).roundToLong(),
        lastQuality = q,
      )
    }
    val nextReps = currentRepetitions + 1
    val nextInterval =
      when (nextReps) {
        1 -> 1.0
        2 -> 6.0
        else -> max(1.0, currentIntervalDays * nextEase)
      }
    return Sm2UpdateResult(
      easeFactor = nextEase,
      intervalDays = nextInterval,
      repetitions = nextReps,
      lapses = currentLapses,
      dueAtMillis = nowMillis + (nextInterval * DAY_MS).roundToLong(),
      lastQuality = q,
    )
  }

  fun buildSeedDeck(
    preferences: EditorPreferences,
    customLabs: List<CustomLabRecord>,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<DrillCard> {
    val cards = mutableListOf<DrillCard>()

    // 1. Resistor Color Code visual cards (metaJson = "band1,band2,multExp,tolPct")
    cards += listOf(
      DrillCard(
        id = "rc_1k",
        topicKey = "resistor_color",
        sourceType = "builtin",
        sourceId = "rc_1k",
        cardType = "resistor_color",
        prompt = "What resistance value do these 4 color bands represent?",
        choices = listOf("100 Ω ±5%", "1 kΩ ±5%", "10 kΩ ±5%", "1.2 kΩ ±5%"),
        correctAnswer = "1 kΩ ±5%",
        explanation = "Brown (1) · Black (0) · Red (×100) = 10 × 100 = 1,000 Ω = 1 kΩ, Gold = ±5%.",
        metaJson = "1,0,2,5",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "rc_4k7",
        topicKey = "resistor_color",
        sourceType = "builtin",
        sourceId = "rc_4k7",
        cardType = "resistor_color",
        prompt = "Identify the nominal resistance and tolerance of this resistor:",
        choices = listOf("470 Ω ±5%", "4.7 kΩ ±5%", "47 kΩ ±5%", "4.7 kΩ ±10%"),
        correctAnswer = "4.7 kΩ ±5%",
        explanation = "Yellow (4) · Violet (7) · Red (×100) = 47 × 100 = 4.7 kΩ, Gold = ±5%.",
        metaJson = "4,7,2,5",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "rc_10k",
        topicKey = "resistor_color",
        sourceType = "builtin",
        sourceId = "rc_10k",
        cardType = "resistor_color",
        prompt = "Decode this 4-band axial resistor:",
        choices = listOf("1 kΩ ±5%", "10 kΩ ±5%", "100 kΩ ±5%", "10 kΩ ±10%"),
        correctAnswer = "10 kΩ ±5%",
        explanation = "Brown (1) · Black (0) · Orange (×1,000) = 10 × 1,000 = 10 kΩ, Gold = ±5%.",
        metaJson = "1,0,3,5",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "rc_220",
        topicKey = "resistor_color",
        sourceType = "builtin",
        sourceId = "rc_220",
        cardType = "resistor_color",
        prompt = "Decode this LED current-limiting resistor:",
        choices = listOf("22 Ω ±5%", "220 Ω ±5%", "2.2 kΩ ±5%", "22 kΩ ±5%"),
        correctAnswer = "220 Ω ±5%",
        explanation = "Red (2) · Red (2) · Brown (×10) = 22 × 10 = 220 Ω, Gold = ±5%.",
        metaJson = "2,2,1,5",
        dueAtMillis = nowMillis,
      ),
    )

    // 2. Core formulas & polarity fundamentals
    cards += listOf(
      DrillCard(
        id = "ohm_v",
        topicKey = "ohms_law",
        sourceType = "builtin",
        sourceId = "ohm_v",
        cardType = "mcq",
        prompt = "A 1 kΩ resistor carries 5 mA. What is the voltage drop across it?",
        choices = listOf("0.5 V", "5 V", "50 V", "200 mV"),
        correctAnswer = "5 V",
        explanation = "Ohm's Law: V = I × R = 0.005 A × 1,000 Ω = 5 V.",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "rc_tau",
        topicKey = "rc_constant",
        sourceType = "builtin",
        sourceId = "rc_tau",
        cardType = "mcq",
        prompt = "What is the RC time constant τ for R = 10 kΩ and C = 100 µF?",
        choices = listOf("10 ms", "100 ms", "1 s", "10 s"),
        correctAnswer = "1 s",
        explanation = "τ = R × C = 10,000 Ω × 0.0001 F = 1.0 s (reaches ~63.2% in 1τ).",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "divider_half",
        topicKey = "voltage_divider",
        sourceType = "builtin",
        sourceId = "divider_half",
        cardType = "mcq",
        prompt = "An unloaded voltage divider has R1 = 10 kΩ (top) and R2 = 10 kΩ (bottom) with Vin = 9 V. What is Vout?",
        choices = listOf("3.0 V", "4.5 V", "6.0 V", "9.0 V"),
        correctAnswer = "4.5 V",
        explanation = "Vout = Vin × R2 / (R1 + R2) = 9 V × 10 / 20 = 4.5 V.",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "diode_pol",
        topicKey = "diode_polarity",
        sourceType = "builtin",
        sourceId = "diode_pol",
        cardType = "mcq",
        prompt = "For a standard silicon diode in forward bias, how does current flow?",
        choices = listOf(
          "Anode to Cathode (~0.7 V drop)",
          "Cathode to Anode (~0.7 V drop)",
          "Equally both ways",
          "Only above 5 V reverse bias",
        ),
        correctAnswer = "Anode to Cathode (~0.7 V drop)",
        explanation = "Conventional current enters the anode (+) and exits the banded cathode (−) with ~0.6–0.7 V forward drop.",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "cap_react",
        topicKey = "reactance",
        sourceType = "builtin",
        sourceId = "cap_react",
        cardType = "mcq",
        prompt = "As signal frequency doubles, what happens to a capacitor's capacitive reactance |Xc|?",
        choices = listOf("It doubles", "It is cut in half", "It stays constant", "It quadruples"),
        correctAnswer = "It is cut in half",
        explanation = "|Xc| = 1 / (2πfC), so reactance is inversely proportional to frequency.",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "led_res",
        topicKey = "led_limiting",
        sourceType = "builtin",
        sourceId = "led_res",
        cardType = "mcq",
        prompt = "To drive a 2 V LED at 10 mA from a 5 V rail, what series resistor is required?",
        choices = listOf("100 Ω", "300 Ω", "500 Ω", "1 kΩ"),
        correctAnswer = "300 Ω",
        explanation = "R = (Vsupply − Vf) / I = (5 − 2) / 0.01 = 300 Ω (nearest E12: 330 Ω).",
        dueAtMillis = nowMillis,
      ),
      DrillCard(
        id = "fuse_i2t",
        topicKey = "protection_fuse",
        sourceType = "builtin",
        sourceId = "fuse_i2t",
        cardType = "mcq",
        prompt = "Why does a slow-blow fuse tolerate a brief startup inrush current?",
        choices = listOf(
          "It requires excess I²·t thermal energy to melt",
          "It has infinite resistance at startup",
          "It automatically resets after cooling",
          "It only trips on reverse voltage",
        ),
        correctAnswer = "It requires excess I²·t thermal energy to melt",
        explanation = "Time-delay (slow-blow) fuses accumulate heating energy proportional to excess I²·t before opening.",
        dueAtMillis = nowMillis,
      ),
    )

    // 3. Adaptive cards seeded from real Troubleshooting misses/hints
    TroubleshootingCatalog.all.forEach { challenge ->
      val attempts = preferences.troubleAttempts[challenge.id] ?: 0
      val hints = preferences.troubleHintsUsed[challenge.id] ?: 0
      if (attempts >= 2 || hints > 0) {
        cards +=
          DrillCard(
            id = "tr_${challenge.id}",
            topicKey = "troubleshoot_${challenge.category.lowercase()}",
            sourceType = "troubleshoot",
            sourceId = challenge.id,
            cardType = "mcq",
            prompt = "Review from '${challenge.title}': what should you verify first before changing component values?",
            choices = listOf(
              "Measure key node voltages & branch currents vs expected",
              "Replace every component blindly",
              "Double the supply voltage",
              "Remove the ground reference",
            ),
            correctAnswer = "Measure key node voltages & branch currents vs expected",
            explanation = "Comparing measured DC/AC telemetry against expected values isolates the exact fault fastest.",
            dueAtMillis = nowMillis - 1_000L, // Prioritize struggled topics first
          )
      }
    }

    // 4. Adaptive cards seeded from struggled AI Custom Labs
    customLabs.filter { it.attempts >= 2 || it.hintsUsed > 0 }.take(5).forEach { lab ->
      cards +=
        DrillCard(
          id = "lab_${lab.spec.id}",
          topicKey = "lab_${lab.spec.category.lowercase()}",
          sourceType = "custom_lab",
          sourceId = lab.spec.id,
          cardType = "mcq",
          prompt = "Custom Lab Review (${lab.spec.title}): when verifying a fault fix, what confirms a real electrical repair?",
          choices = listOf(
            "Target node/current measurements meet spec with safe component ratings",
            "Only changing wire colors",
            "Ignoring overstress warnings",
            "Checking without a simulation run",
          ),
          correctAnswer = "Target node/current measurements meet spec with safe component ratings",
          explanation = "Always re-run simulation verification and confirm both target specs and component power/thermal margins.",
          dueAtMillis = nowMillis - 500L,
        )
    }

    return cards
  }
}
