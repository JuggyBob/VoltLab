package com.example.toolkit

import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.model.Wire
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ToolkitCategory(val uiKey: String) {
  BASIC_ELECTRICITY("tk_cat_basic"),
  RESISTORS_COMPONENTS("tk_cat_resistors"),
  ANALOG_ELECTRONICS("tk_cat_analog"),
  TIMING_OSCILLATORS("tk_cat_timing"),
  AC_CALCULATIONS("tk_cat_ac"),
}

enum class ToolkitToolId(val category: ToolkitCategory, val titleKey: String, val formulaLatex: String) {
  OHMS_LAW(ToolkitCategory.BASIC_ELECTRICITY, "tk_tool_ohms", "$$ V = I \\cdot R, \\quad P = V \\cdot I = I^2 R = \\frac{V^2}{R} $$"),
  SERIES_PARALLEL(ToolkitCategory.BASIC_ELECTRICITY, "tk_tool_sp", "$$ R_{ser} = \\sum R_k, \\quad \\frac{1}{R_{par}} = \\sum \\frac{1}{R_k} $$"),
  VOLTAGE_DIVIDER(ToolkitCategory.RESISTORS_COMPONENTS, "tk_tool_divider", "$$ V_{out} = V_{in} \\cdot \\frac{R_2}{R_1 + R_2} $$"),
  RESISTOR_COLOR(ToolkitCategory.RESISTORS_COMPONENTS, "tk_tool_color", "$$ R = d_{sig} \\times 10^{m} \\;\\Omega \\;\\pm \\text{tol} $$"),
  LED_RESISTOR(ToolkitCategory.RESISTORS_COMPONENTS, "tk_tool_led", "$$ R_{lim} = \\frac{V_S - V_F}{I_{LED}}, \\quad P_R = I_{LED}^2 R_{lim} $$"),
  OPAMP_GAIN(ToolkitCategory.ANALOG_ELECTRONICS, "tk_tool_opamp", "$$ A_{inv} = -\\frac{R_f}{R_1}, \\quad A_{non} = 1 + \\frac{R_f}{R_1} $$"),
  TIMER_555(ToolkitCategory.TIMING_OSCILLATORS, "tk_tool_555", "$$ f_{ast} = \\frac{1.44}{(R_1 + 2R_2)C}, \\quad T_{mono} = 1.1\\,R_1 C $$"),
  RC_RL_FILTER(ToolkitCategory.AC_CALCULATIONS, "tk_tool_filter", "$$ f_c = \\frac{1}{2\\pi R C} \\;(\\text{RC}), \\quad f_c = \\frac{R}{2\\pi L} \\;(\\text{RL}) $$"),
  AC_IMPEDANCE(ToolkitCategory.AC_CALCULATIONS, "tk_tool_ac_z", "$$ X_L = 2\\pi f L, \\quad X_C = \\frac{1}{2\\pi f C}, \\quad |Z| = \\sqrt{R^2 + (X_L - X_C)^2} $$"),
}

enum class ESeries {
  E12,
  E24,
}

data class StandardValueMatch(
  val targetValue: Double,
  val nearestValue: Double,
  val lowerValue: Double,
  val upperValue: Double,
  val percentError: Double,
  val series: ESeries,
)

enum class ResistorBandColor(
  val label: String,
  val argb: Long,
  val digit: Int?,
  val multiplier: Double?,
  val tolerancePct: Double?,
) {
  BLACK("Black", 0xFF1F2328, 0, 1.0, null),
  BROWN("Brown", 0xFF795548, 1, 10.0, 1.0),
  RED("Red", 0xFFD32F2F, 2, 100.0, 2.0),
  ORANGE("Orange", 0xFFF57C00, 3, 1000.0, null),
  YELLOW("Yellow", 0xFFFBC02D, 4, 10000.0, null),
  GREEN("Green", 0xFF388E3C, 5, 100000.0, 0.5),
  BLUE("Blue", 0xFF1976D2, 6, 1000000.0, 0.25),
  VIOLET("Violet", 0xFF7B1FA2, 7, 10000000.0, 0.1),
  GREY("Grey", 0xFF757575, 8, null, 0.05),
  WHITE("White", 0xFFF5F5F5, 9, null, null),
  GOLD("Gold", 0xFFD4AF37, null, 0.1, 5.0),
  SILVER("Silver", 0xFFB0BEC5, null, 0.01, 10.0),
}

data class ResistorColorResult(
  val bands: List<ResistorBandColor>,
  val resistanceOhms: Double,
  val tolerancePct: Double,
  val formattedOhms: String,
)

data class GeneratedSubcircuitBlueprint(
  val title: String,
  val components: List<PlacedComponent>,
  val wires: List<Wire>,
)

data class OhmsLawResult(
  val voltageV: Double,
  val currentA: Double,
  val resistanceOhms: Double,
  val powerW: Double,
  val valid: Boolean,
  val errorNote: String? = null,
)

data class VoltageDividerResult(
  val vIn: Double,
  val vOutUnloaded: Double,
  val vOutLoaded: Double?,
  val totalCurrentA: Double,
  val r1Ohms: Double,
  val r2Ohms: Double,
  val powerR1W: Double,
  val powerR2W: Double,
  val nearestR1E24: Double,
  val nearestR2E24: Double,
)

data class LedResistorResult(
  val exactOhms: Double,
  val nearestE24Ohms: Double,
  val nearestE12Ohms: Double,
  val actualCurrentA: Double,
  val resistorPowerW: Double,
  val recommendedWattageW: Double,
  val valid: Boolean,
  val errorNote: String? = null,
)

data class RcRlFilterResult(
  val tauSec: Double,
  val cutoffFreqHz: Double,
  val settleTime5TauSec: Double,
  val reactanceAtTestFreqOhms: Double?,
  val gainDbAtTestFreq: Double?,
  val phaseDegAtTestFreq: Double?,
)

data class OpAmpGainResult(
  val gain: Double,
  val vOutIdeal: Double,
  val gainDb: Double,
  val rInApproxOhms: Double,
)

data class Timer555Result(
  val frequencyHz: Double?,
  val periodSec: Double,
  val highTimeSec: Double,
  val lowTimeSec: Double?,
  val dutyCyclePct: Double?,
)

data class AcImpedanceToolkitResult(
  val omegaRadSec: Double,
  val xlOhms: Double,
  val xcOhms: Double,
  val netReactanceOhms: Double,
  val impedanceMagOhms: Double,
  val impedancePhaseDeg: Double,
  val resonantFreqHz: Double?,
  val qualityFactor: Double?,
  val bandwidthHz: Double?,
)

object ElectronicsToolkitEngine {
  val E12_MANTISSAS = listOf(1.0, 1.2, 1.5, 1.8, 2.2, 2.7, 3.3, 3.9, 4.7, 5.6, 6.8, 8.2)
  val E24_MANTISSAS =
    listOf(
      1.0, 1.1, 1.2, 1.3, 1.5, 1.6, 1.8, 2.0, 2.2, 2.4, 2.7, 3.0,
      3.3, 3.6, 3.9, 4.3, 4.7, 5.1, 5.6, 6.2, 6.8, 7.5, 8.2, 9.1,
    )

  fun nearestStandardValue(targetValue: Double, series: ESeries = ESeries.E24): StandardValueMatch {
    if (!targetValue.isFinite() || targetValue <= 0.0) {
      return StandardValueMatch(targetValue, 1000.0, 820.0, 1200.0, 0.0, series)
    }
    val mantissas = if (series == ESeries.E12) E12_MANTISSAS else E24_MANTISSAS
    val candidates = mutableListOf<Double>()
    for (exp in -12..9) {
      val mul = 10.0.pow(exp)
      for (m in mantissas) {
        candidates.add(m * mul)
      }
    }
    var bestIdx = 0
    var bestRelErr = Double.POSITIVE_INFINITY
    for (i in candidates.indices) {
      val c = candidates[i]
      val rel = abs(c - targetValue) / targetValue
      if (rel < bestRelErr) {
        bestRelErr = rel
        bestIdx = i
      }
    }
    val nearest = candidates[bestIdx]
    val lower = candidates[(bestIdx - 1).coerceAtLeast(0)]
    val upper = candidates[(bestIdx + 1).coerceAtMost(candidates.lastIndex)]
    val errPct = (abs(nearest - targetValue) / targetValue) * 100.0
    return StandardValueMatch(targetValue, nearest, lower, upper, errPct, series)
  }

  /**
   * Produces a compact sorted list of practical E12/E24 standard values near [aroundValue] for
   * quick selection inside component value editors.
   */
  fun quickStandardSuggestions(aroundValue: Double, series: ESeries = ESeries.E12): List<Double> {
    val safe = aroundValue.takeIf { it.isFinite() && it > 0.0 } ?: 1000.0
    val match = nearestStandardValue(safe, series)
    return listOf(match.lowerValue, match.nearestValue, match.upperValue)
      .plus(listOf(100.0, 220.0, 330.0, 470.0, 1000.0, 2200.0, 4700.0, 10000.0, 47000.0, 100000.0))
      .distinctBy { UnitFormatter.formatNumber(it, 3) }
      .sortedBy { abs(log10(it / safe)) }
      .take(6)
      .sorted()
  }

  fun decodeResistorBands(bands: List<ResistorBandColor>): ResistorColorResult? {
    return when (bands.size) {
      4 -> {
        val d1 = bands[0].digit ?: return null
        val d2 = bands[1].digit ?: return null
        val mul = bands[2].multiplier ?: return null
        val tol = bands[3].tolerancePct ?: 5.0
        val ohms = (d1 * 10 + d2) * mul
        ResistorColorResult(bands, ohms, tol, "${UnitFormatter.formatSI(ohms, "Ω", 2)} ±$tol%")
      }
      5 -> {
        val d1 = bands[0].digit ?: return null
        val d2 = bands[1].digit ?: return null
        val d3 = bands[2].digit ?: return null
        val mul = bands[3].multiplier ?: return null
        val tol = bands[4].tolerancePct ?: 1.0
        val ohms = (d1 * 100 + d2 * 10 + d3) * mul
        ResistorColorResult(bands, ohms, tol, "${UnitFormatter.formatSI(ohms, "Ω", 2)} ±$tol%")
      }
      else -> null
    }
  }

  fun encodeResistorValue(ohms: Double, bandCount: Int = 4, tolerancePct: Double = 5.0): ResistorColorResult {
    val safeOhms = ohms.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(0.1, 9.99e9) ?: 1000.0
    val tolBand =
      ResistorBandColor.entries.filter { it.tolerancePct != null }
        .minBy { abs((it.tolerancePct ?: 5.0) - tolerancePct) }

    val sigCount = if (bandCount >= 5) 3 else 2
    val expRaw = kotlin.math.floor(log10(safeOhms)).toInt() - (sigCount - 1)
    val expClamped = expRaw.coerceIn(-2, 7)
    val powFactor = 10.0.pow(expClamped)
    val sigDigits = (safeOhms / powFactor).roundToInt().coerceIn(
      if (sigCount == 3) 100 else 10,
      if (sigCount == 3) 999 else 99,
    )

    fun colorForDigit(d: Int) = ResistorBandColor.entries.first { it.digit == d.coerceIn(0, 9) }
    val mulColor =
      when (expClamped) {
        -2 -> ResistorBandColor.SILVER
        -1 -> ResistorBandColor.GOLD
        0 -> ResistorBandColor.BLACK
        1 -> ResistorBandColor.BROWN
        2 -> ResistorBandColor.RED
        3 -> ResistorBandColor.ORANGE
        4 -> ResistorBandColor.YELLOW
        5 -> ResistorBandColor.GREEN
        6 -> ResistorBandColor.BLUE
        else -> ResistorBandColor.VIOLET
      }

    val bands =
      if (sigCount == 3) {
        val d1 = sigDigits / 100
        val d2 = (sigDigits / 10) % 10
        val d3 = sigDigits % 10
        listOf(colorForDigit(d1), colorForDigit(d2), colorForDigit(d3), mulColor, tolBand)
      } else {
        val d1 = sigDigits / 10
        val d2 = sigDigits % 10
        listOf(colorForDigit(d1), colorForDigit(d2), mulColor, tolBand)
      }
    val quantizedOhms = sigDigits * powFactor
    return ResistorColorResult(
      bands = bands,
      resistanceOhms = quantizedOhms,
      tolerancePct = tolBand.tolerancePct ?: 5.0,
      formattedOhms = "${UnitFormatter.formatSI(quantizedOhms, "Ω", 2)} ±${tolBand.tolerancePct ?: 5.0}%",
    )
  }

  fun solveOhmsLaw(voltage: Double?, current: Double?, resistance: Double?, power: Double?): OhmsLawResult {
    val knownCount = listOf(voltage, current, resistance, power).count { it != null && it.isFinite() }
    if (knownCount < 2) {
      return OhmsLawResult(0.0, 0.0, 0.0, 0.0, valid = false, errorNote = "Enter any two known values (V, I, R, or P).")
    }
    if (resistance != null && resistance <= 0.0) {
      return OhmsLawResult(0.0, 0.0, 0.0, 0.0, valid = false, errorNote = "Resistance must be > 0 Ω.")
    }
    return try {
      when {
        voltage != null && resistance != null -> {
          val i = voltage / resistance
          OhmsLawResult(voltage, i, resistance, voltage * i, valid = true)
        }
        voltage != null && current != null -> {
          if (abs(current) < 1e-18) return OhmsLawResult(voltage, 0.0, Double.POSITIVE_INFINITY, 0.0, false, "Current cannot be 0 A when solving R = V / I.")
          OhmsLawResult(voltage, current, abs(voltage / current), voltage * current, valid = true)
        }
        current != null && resistance != null -> {
          val v = current * resistance
          OhmsLawResult(v, current, resistance, v * current, valid = true)
        }
        voltage != null && power != null -> {
          if (abs(voltage) < 1e-15) return OhmsLawResult(0.0, 0.0, 0.0, power, false, "Voltage cannot be 0 V when solving from V and P.")
          if (abs(power) < 1e-18) return OhmsLawResult(voltage, 0.0, Double.POSITIVE_INFINITY, 0.0, false, "Power cannot be 0 W when solving R = V² / P.")
          val i = power / voltage
          val r = abs((voltage * voltage) / power)
          OhmsLawResult(voltage, i, r, power, valid = true)
        }
        current != null && power != null -> {
          if (abs(current) < 1e-15) return OhmsLawResult(0.0, 0.0, 0.0, power, false, "Current cannot be 0 A when solving from I and P.")
          val v = power / current
          val r = abs(power / (current * current))
          OhmsLawResult(v, current, r, power, valid = true)
        }
        resistance != null && power != null -> {
          if (power < 0.0) return OhmsLawResult(0.0, 0.0, resistance, power, false, "Power P must be ≥ 0 W.")
          val v = sqrt(power * resistance)
          val i = sqrt(power / resistance)
          OhmsLawResult(v, i, resistance, power, valid = true)
        }
        else -> OhmsLawResult(0.0, 0.0, 0.0, 0.0, valid = false, errorNote = "Enter two valid values.")
      }
    } catch (_: Exception) {
      OhmsLawResult(0.0, 0.0, 0.0, 0.0, valid = false, errorNote = "Invalid numeric combination.")
    }
  }

  fun solveVoltageDivider(vIn: Double, r1Ohms: Double, r2Ohms: Double, rLoadOhms: Double? = null): VoltageDividerResult {
    val r1 = r1Ohms.coerceAtLeast(1e-3)
    val r2 = r2Ohms.coerceAtLeast(1e-3)
    val r2Eff = if (rLoadOhms != null && rLoadOhms > 0.0) (r2 * rLoadOhms) / (r2 + rLoadOhms) else r2
    val vOut = vIn * (r2 / (r1 + r2))
    val vOutLoaded = if (rLoadOhms != null && rLoadOhms > 0.0) vIn * (r2Eff / (r1 + r2Eff)) else null
    val iTot = vIn / (r1 + r2Eff)
    val vr1 = vIn - (vOutLoaded ?: vOut)
    val vo = vOutLoaded ?: vOut
    return VoltageDividerResult(
      vIn = vIn,
      vOutUnloaded = vOut,
      vOutLoaded = vOutLoaded,
      totalCurrentA = iTot,
      r1Ohms = r1,
      r2Ohms = r2,
      powerR1W = (vr1 * vr1) / r1,
      powerR2W = (vo * vo) / r2,
      nearestR1E24 = nearestStandardValue(r1, ESeries.E24).nearestValue,
      nearestR2E24 = nearestStandardValue(r2, ESeries.E24).nearestValue,
    )
  }

  fun solveLedResistor(vSupply: Double, vForward: Double, iTargetMa: Double): LedResistorResult {
    val iA = (iTargetMa / 1000.0).coerceAtLeast(1e-5)
    if (vSupply <= vForward) {
      return LedResistorResult(
        exactOhms = 0.0,
        nearestE24Ohms = 0.0,
        nearestE12Ohms = 0.0,
        actualCurrentA = 0.0,
        resistorPowerW = 0.0,
        recommendedWattageW = 0.25,
        valid = false,
        errorNote = "Supply voltage ($vSupply V) must exceed LED forward voltage ($vForward V).",
      )
    }
    val exact = (vSupply - vForward) / iA
    val e24 = nearestStandardValue(exact, ESeries.E24).nearestValue
    val e12 = nearestStandardValue(exact, ESeries.E12).nearestValue
    val actualI = (vSupply - vForward) / e24.coerceAtLeast(1.0)
    val p = actualI * actualI * e24
    val watt =
      when {
        p <= 0.12 -> 0.25
        p <= 0.25 -> 0.5
        p <= 0.5 -> 1.0
        else -> 2.0
      }
    return LedResistorResult(exact, e24, e12, actualI, p, watt, valid = true)
  }

  fun solveRcRlFilter(isRc: Boolean, rOhms: Double, reactiveValue: Double, testFreqHz: Double? = null): RcRlFilterResult {
    val r = rOhms.coerceAtLeast(1e-3)
    val xVal = reactiveValue.coerceAtLeast(1e-15)
    val tau = if (isRc) r * xVal else xVal / r
    val fc = 1.0 / (2.0 * PI * tau)
    val reactTest =
      testFreqHz?.takeIf { it.isFinite() && it > 0.0 }?.let { f ->
        if (isRc) 1.0 / (2.0 * PI * f * xVal) else 2.0 * PI * f * xVal
      }
    val gainDb =
      testFreqHz?.takeIf { it.isFinite() && it > 0.0 }?.let { f ->
        val ratio = f / fc
        // Standard 1st-order low-pass magnitude 1 / sqrt(1 + (f/fc)^2)
        -10.0 * log10(1.0 + ratio * ratio)
      }
    val phaseDeg =
      testFreqHz?.takeIf { it.isFinite() && it > 0.0 }?.let { f ->
        -Math.toDegrees(atan2(f, fc))
      }
    return RcRlFilterResult(
      tauSec = tau,
      cutoffFreqHz = fc,
      settleTime5TauSec = 5.0 * tau,
      reactanceAtTestFreqOhms = reactTest,
      gainDbAtTestFreq = gainDb,
      phaseDegAtTestFreq = phaseDeg,
    )
  }

  fun solveOpAmpGain(isInverting: Boolean, r1Ohms: Double, rfOhms: Double, vIn: Double): OpAmpGainResult {
    val r1 = r1Ohms.coerceAtLeast(1.0)
    val rf = rfOhms.coerceAtLeast(0.0)
    val gain = if (isInverting) -(rf / r1) else 1.0 + (rf / r1)
    val vOut = gain * vIn
    val db = if (abs(gain) > 1e-12) 20.0 * log10(abs(gain)) else -120.0
    return OpAmpGainResult(
      gain = gain,
      vOutIdeal = vOut,
      gainDb = db,
      rInApproxOhms = if (isInverting) r1 else 1e12,
    )
  }

  fun solveTimer555(astable: Boolean, r1Ohms: Double, r2Ohms: Double, capF: Double): Timer555Result {
    val r1 = r1Ohms.coerceAtLeast(10.0)
    val r2 = r2Ohms.coerceAtLeast(10.0)
    val c = capF.coerceAtLeast(1e-12)
    val ln2 = ln(2.0)
    return if (astable) {
      val tHigh = ln2 * (r1 + r2) * c
      val tLow = ln2 * r2 * c
      val period = tHigh + tLow
      Timer555Result(
        frequencyHz = 1.0 / period,
        periodSec = period,
        highTimeSec = tHigh,
        lowTimeSec = tLow,
        dutyCyclePct = (tHigh / period) * 100.0,
      )
    } else {
      val tPulse = 1.1 * r1 * c
      Timer555Result(
        frequencyHz = null,
        periodSec = tPulse,
        highTimeSec = tPulse,
        lowTimeSec = null,
        dutyCyclePct = null,
      )
    }
  }

  fun solveAcImpedance(freqHz: Double, rOhms: Double, lHenries: Double, cFarads: Double): AcImpedanceToolkitResult {
    val f = freqHz.coerceAtLeast(1e-3)
    val omega = 2.0 * PI * f
    val r = rOhms.coerceAtLeast(0.0)
    val xl = if (lHenries > 0.0) omega * lHenries else 0.0
    val xc = if (cFarads > 0.0) 1.0 / (omega * cFarads) else 0.0
    val xNet = xl - xc
    val zMag = hypot(r, xNet)
    val zPhase = Math.toDegrees(atan2(xNet, r))
    val f0 = if (lHenries > 0.0 && cFarads > 0.0) 1.0 / (2.0 * PI * sqrt(lHenries * cFarads)) else null
    val q = if (f0 != null && r > 1e-6) sqrt(lHenries / cFarads) / r else null
    val bw = if (f0 != null && q != null && q > 1e-6) f0 / q else null
    return AcImpedanceToolkitResult(
      omegaRadSec = omega,
      xlOhms = xl,
      xcOhms = xc,
      netReactanceOhms = xNet,
      impedanceMagOhms = zMag,
      impedancePhaseDeg = zPhase,
      resonantFreqHz = f0,
      qualityFactor = q,
      bandwidthHz = bw,
    )
  }

  // ---- Real Schematic Subcircuit Builders ("Insert into Schematic") ----

  fun buildVoltageDividerSubcircuit(vIn: Double, r1Ohms: Double, r2Ohms: Double): GeneratedSubcircuitBlueprint {
    val components =
      listOf(
        PlacedComponent("v_div", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to vIn.toString())),
        PlacedComponent("r1_div", "resistor", "R1", 0f, -3f, params = mapOf("resistance" to r1Ohms.toString())),
        PlacedComponent("r2_div", "resistor", "R2", 0f, 3f, rotationDeg = 90, params = mapOf("resistance" to r2Ohms.toString())),
        PlacedComponent("probe_div", "voltage_probe", "VOUT", 5f, 0f),
        PlacedComponent("gnd_div", "ground", "GND", 0f, 8f),
      )
    val wires =
      listOf(
        Wire("w1", "v_div", "pos", "r1_div", "p1"),
        Wire("w2", "r1_div", "p2", "r2_div", "p1"),
        Wire("w3", "r2_div", "p1", "probe_div", "p"),
        Wire("w4", "r2_div", "p2", "gnd_div", "gnd"),
        Wire("w5", "v_div", "neg", "gnd_div", "gnd"),
      )
    return GeneratedSubcircuitBlueprint("Voltage Divider", components, wires)
  }

  fun buildLedResistorSubcircuit(vSupply: Double, rOhms: Double, vf: Double, iMa: Double): GeneratedSubcircuitBlueprint {
    val components =
      listOf(
        PlacedComponent("v_led", "dc_voltage_source", "VS", -6f, 0f, params = mapOf("voltage" to vSupply.toString())),
        PlacedComponent("r_led", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to rOhms.toString())),
        PlacedComponent("d_led", "led", "LED1", 4f, -3f, params = mapOf("forwardVoltage" to vf.toString(), "ratedCurrent" to (iMa / 1000.0).toString())),
        PlacedComponent("gnd_led", "ground", "GND", 0f, 6f),
      )
    val wires =
      listOf(
        Wire("wl1", "v_led", "pos", "r_led", "p1"),
        Wire("wl2", "r_led", "p2", "d_led", "anode"),
        Wire("wl3", "d_led", "cathode", "gnd_led", "gnd"),
        Wire("wl4", "v_led", "neg", "gnd_led", "gnd"),
      )
    return GeneratedSubcircuitBlueprint("LED Driver", components, wires)
  }

  fun buildRcFilterSubcircuit(rOhms: Double, capF: Double, freqHz: Double): GeneratedSubcircuitBlueprint {
    val components =
      listOf(
        PlacedComponent("vin_rc", "ac_voltage_source", "VAC", -7f, 0f, params = mapOf("amplitude" to "5.0", "frequency" to freqHz.toString())),
        PlacedComponent("r_rc", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to rOhms.toString())),
        PlacedComponent("c_rc", "capacitor", "C1", 3f, 2f, rotationDeg = 90, params = mapOf("capacitance" to capF.toString())),
        PlacedComponent("probe_rc", "voltage_probe", "VOUT", 7f, -2f),
        PlacedComponent("gnd_rc", "ground", "GND", 0f, 7f),
      )
    val wires =
      listOf(
        Wire("wr1", "vin_rc", "pos", "r_rc", "p1"),
        Wire("wr2", "r_rc", "p2", "c_rc", "p1"),
        Wire("wr3", "r_rc", "p2", "probe_rc", "p"),
        Wire("wr4", "c_rc", "p2", "gnd_rc", "gnd"),
        Wire("wr5", "vin_rc", "neg", "gnd_rc", "gnd"),
      )
    return GeneratedSubcircuitBlueprint("RC Low-Pass Filter", components, wires)
  }

  fun buildOpAmpSubcircuit(isInverting: Boolean, r1Ohms: Double, rfOhms: Double, vIn: Double): GeneratedSubcircuitBlueprint {
    val components =
      listOf(
        PlacedComponent("u_oa", "opamp", "U1", 3f, 0f),
        PlacedComponent("vin_oa", "dc_voltage_source", "VIN", -8f, 1f, params = mapOf("voltage" to vIn.toString())),
        PlacedComponent("r1_oa", "resistor", "R1", -3f, 2f, params = mapOf("resistance" to r1Ohms.toString())),
        PlacedComponent("rf_oa", "resistor", "Rf", 3f, -4f, params = mapOf("resistance" to rfOhms.toString())),
        PlacedComponent("probe_oa", "voltage_probe", "VOUT", 9f, 0f),
        PlacedComponent("gnd_oa", "ground", "GND", -3f, 7f),
      )
    val wires =
      if (isInverting) {
        listOf(
          Wire("wo1", "vin_oa", "pos", "r1_oa", "p1"),
          Wire("wo2", "r1_oa", "p2", "u_oa", "in_n"),
          Wire("wo3", "u_oa", "in_n", "rf_oa", "p1"),
          Wire("wo4", "rf_oa", "p2", "u_oa", "out"),
          Wire("wo5", "u_oa", "out", "probe_oa", "p"),
          Wire("wo6", "u_oa", "in_p", "gnd_oa", "gnd"),
          Wire("wo7", "vin_oa", "neg", "gnd_oa", "gnd"),
        )
      } else {
        listOf(
          Wire("wo1", "vin_oa", "pos", "u_oa", "in_p"),
          Wire("wo2", "r1_oa", "p1", "gnd_oa", "gnd"),
          Wire("wo3", "r1_oa", "p2", "u_oa", "in_n"),
          Wire("wo4", "u_oa", "in_n", "rf_oa", "p1"),
          Wire("wo5", "rf_oa", "p2", "u_oa", "out"),
          Wire("wo6", "u_oa", "out", "probe_oa", "p"),
          Wire("wo7", "vin_oa", "neg", "gnd_oa", "gnd"),
        )
      }
    return GeneratedSubcircuitBlueprint(if (isInverting) "Inverting Op-Amp" else "Non-Inverting Op-Amp", components, wires)
  }

  fun buildTimer555Subcircuit(astable: Boolean, r1Ohms: Double, r2Ohms: Double, capF: Double): GeneratedSubcircuitBlueprint {
    val components =
      mutableListOf(
        PlacedComponent("vcc_555", "dc_voltage_source", "VCC", -9f, -2f, params = mapOf("voltage" to "5.0")),
        PlacedComponent("u_555", "timer_555", "U1", 2f, 0f),
        PlacedComponent("ra_555", "resistor", "R1", -4f, -4f, rotationDeg = 90, params = mapOf("resistance" to r1Ohms.toString())),
        PlacedComponent("c_555", "capacitor", "C1", -4f, 4f, rotationDeg = 90, params = mapOf("capacitance" to capF.toString())),
        PlacedComponent("probe_555", "voltage_probe", "OUT", 8f, 0f),
        PlacedComponent("gnd_555", "ground", "GND", 0f, 8f),
      )
    val wires =
      mutableListOf(
        Wire("w555_1", "vcc_555", "pos", "u_555", "vcc"),
        Wire("w555_2", "vcc_555", "pos", "u_555", "reset"),
        Wire("w555_3", "vcc_555", "pos", "ra_555", "p1"),
        Wire("w555_4", "u_555", "gnd", "gnd_555", "gnd"),
        Wire("w555_5", "vcc_555", "neg", "gnd_555", "gnd"),
        Wire("w555_6", "c_555", "p2", "gnd_555", "gnd"),
        Wire("w555_7", "u_555", "out", "probe_555", "p"),
      )
    if (astable) {
      components += PlacedComponent("rb_555", "resistor", "R2", -4f, 0f, rotationDeg = 90, params = mapOf("resistance" to r2Ohms.toString()))
      wires +=
        listOf(
          Wire("w555_a1", "ra_555", "p2", "u_555", "disch"),
          Wire("w555_a2", "u_555", "disch", "rb_555", "p1"),
          Wire("w555_a3", "rb_555", "p2", "c_555", "p1"),
          Wire("w555_a4", "c_555", "p1", "u_555", "trig"),
          Wire("w555_a5", "u_555", "trig", "u_555", "thresh"),
        )
    } else {
      wires +=
        listOf(
          Wire("w555_m1", "ra_555", "p2", "u_555", "disch"),
          Wire("w555_m2", "u_555", "disch", "u_555", "thresh"),
          Wire("w555_m3", "u_555", "thresh", "c_555", "p1"),
          Wire("w555_m4", "vcc_555", "pos", "u_555", "trig"),
        )
    }
    return GeneratedSubcircuitBlueprint(if (astable) "555 Astable Oscillator" else "555 Monostable Timer", components, wires)
  }
}
