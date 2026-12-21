package com.example.simulation

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.ComponentToleranceSpec
import com.example.model.PlacedComponent
import com.example.model.ToleranceDistribution
import com.example.model.UnitFormatter
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Provides genuine engineering parameter tolerance metadata and perturbation helpers.
 * Parts without real manufacturing tolerances (e.g., ideal switches, ground, connectors, probes)
 * return null rather than fabricated tolerance ranges.
 */
object ComponentToleranceEngine {
  data class TolerableParamInfo(
    val paramKey: String,
    val defaultPercent: Double,
    val unit: String,
    val hardMin: Double,
    val hardMax: Double,
  )

  fun tolerableParamFor(comp: PlacedComponent): TolerableParamInfo? {
    val def = ComponentCatalog.find(comp.typeId) ?: return null
    val key =
      when (comp.typeId) {
        "resistor", "potentiometer", "trimmer" -> "resistance"
        "variable_resistor" -> "maxResistance"
        "thermistor_ntc", "thermistor_ptc" -> "r25"
        "ldr" -> "r10Lux"
        "capacitor", "capacitor_electrolytic", "capacitor_ceramic", "capacitor_film", "capacitor_variable" -> "capacitance"
        "inductor", "ferrite_bead" -> "inductance"
        "crystal" -> "frequency"
        "diode", "rectifier_diode", "schottky_diode", "led" -> "forwardVoltage"
        "zener_diode" -> "zenerVoltage"
        "tvs_diode" -> "clampVoltage"
        "varistor" -> "varistorVoltage"
        "polyfuse" -> "holdCurrent"
        "varactor_diode" -> "capacitanceZero"
        "pjfet" -> "idss"
        "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor" -> "beta"
        "nmos", "pmos" -> "vth"
        "vreg_7805", "vreg_7905" -> "vOut"
        "tl431" -> "vRef"
        "dc_voltage_source", "battery", "battery_pack", "power_rail" -> "voltage"
        else -> return null
      }
    val paramDef = def.params.firstOrNull { it.key == key } ?: return null
    val defaultPct =
      when (comp.typeId) {
        "resistor" -> parsePercent(comp.params["tolerance"]) ?: 5.0
        "capacitor", "capacitor_ceramic", "capacitor_electrolytic" -> 10.0
        "capacitor_film" -> 5.0
        "inductor" -> 10.0
        "crystal" -> 0.01
        "varactor_diode" -> 10.0
        "tvs_diode", "varistor", "polyfuse" -> 10.0
        "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor", "pjfet" -> 20.0
        "nmos", "pmos" -> 10.0
        "vreg_7805", "vreg_7905" -> 2.0
        "tl431" -> 1.0
        "zener_diode", "diode", "rectifier_diode", "schottky_diode", "led" -> 5.0
        "dc_voltage_source", "power_rail" -> 2.0
        "battery", "battery_pack" -> 5.0
        else -> 5.0
      }
    return TolerableParamInfo(
      paramKey = key,
      defaultPercent = defaultPct,
      unit = paramDef.unit,
      hardMin = paramDef.min ?: 1e-12,
      hardMax = paramDef.max ?: 1e12,
    )
  }

  fun parsePercent(raw: String?): Double? {
    if (raw.isNullOrBlank()) return null
    return raw.trim().removeSuffix("%").toDoubleOrNull()?.takeIf { it > 0.0 && it <= 95.0 }
  }

  fun effectiveToleranceSpec(
    comp: PlacedComponent,
    project: CircuitProject,
  ): ComponentToleranceSpec? {
    val existing = project.tolerances[comp.id]
    if (existing != null) return existing
    val info = tolerableParamFor(comp) ?: return null
    return ComponentToleranceSpec(
      componentId = comp.id,
      paramKey = info.paramKey,
      percentTolerance = info.defaultPercent,
      distribution = ToleranceDistribution.NORMAL,
    )
  }

  fun samplePerturbedValue(
    nominal: Double,
    spec: ComponentToleranceSpec,
    random: java.util.Random,
    hardMin: Double = 1e-12,
    hardMax: Double = 1e12,
  ): Double {
    val frac = (spec.percentTolerance.coerceIn(0.0, 95.0)) / 100.0
    if (frac <= 0.0) return nominal.coerceIn(hardMin, hardMax)

    val lo = maxOf(hardMin, spec.minLimit ?: (nominal * (1.0 - frac)))
    val hi = minOf(hardMax, spec.maxLimit ?: (nominal * (1.0 + frac)))
    if (hi <= lo) return nominal.coerceIn(hardMin, hardMax)

    val sampled =
      when (spec.distribution) {
        ToleranceDistribution.UNIFORM -> {
          val u = random.nextDouble()
          lo + u * (hi - lo)
        }
        ToleranceDistribution.NORMAL -> {
          // Tolerance +/-p% corresponds to +/-3 sigma (99.7% inside datasheet band), truncated at [lo, hi]
          val u1 = random.nextDouble().coerceIn(1e-12, 1.0 - 1e-12)
          val u2 = random.nextDouble()
          val z = sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
          val sigma = (nominal * frac) / 3.0
          (nominal + z * sigma).coerceIn(lo, hi)
        }
      }
    return sampled.coerceIn(hardMin, hardMax)
  }

  fun nominalDouble(comp: PlacedComponent, paramKey: String): Double? {
    val def = ComponentCatalog.find(comp.typeId) ?: return null
    return UnitFormatter.getDouble(def, comp.params, paramKey)
  }
}
