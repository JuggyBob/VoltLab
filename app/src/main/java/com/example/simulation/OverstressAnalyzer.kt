package com.example.simulation

import com.example.catalog.ComponentRatingsCatalog
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

enum class StressLevel(val label: String) {
  EXCEEDING("Exceeding Limit"),
  APPROACHING("Approaching Limit"),
  SAFE("Safe"),
  UNKNOWN("Rating Unknown"),
}

enum class ThermalStatus {
  UNKNOWN,
  NORMAL,
  WARM,
  OVERHEATING,
  THERMAL_RUNAWAY_RISK,
}

data class ThermalAssessment(
  val status: ThermalStatus,
  val ambientTempC: Double,
  val estimatedTempC: Double?,
  val maxTempC: Double?,
  val thermalResistanceCPerW: Double?,
  val isEstimated: Boolean = true,
  val explanation: String = "",
)

data class StressMetricCheck(
  val dimensionLabel: String,
  val measuredValue: Double,
  val ratedLimit: Double?,
  val unit: String,
  val ratio: Double?,
  val status: StressLevel,
  val explanation: String,
)

data class ComponentStressReport(
  val componentId: String,
  val componentLabel: String,
  val typeId: String,
  val overallStatus: StressLevel,
  val maxUtilizationRatio: Double?,
  val checks: List<StressMetricCheck>,
  val powerWatts: Double,
  val peakPowerWatts: Double,
  val voltageDropVolts: Double,
  val peakCurrentAmps: Double,
  val rmsCurrentAmps: Double,
  val polarityReversed: Boolean = false,
  val ratingSource: String = "",
  val thermal: ThermalAssessment? = null,
)

data class CircuitOverstressSummary(
  val reportsByComponentId: Map<String, ComponentStressReport>,
  val exceedingCount: Int,
  val approachingCount: Int,
  val safeCount: Int,
  val unknownCount: Int,
) {
  val rankedAlerts: List<ComponentStressReport>
    get() =
      reportsByComponentId.values
        .filter { it.overallStatus == StressLevel.EXCEEDING || it.overallStatus == StressLevel.APPROACHING }
        .sortedByDescending { it.maxUtilizationRatio ?: 0.0 }
}

object OverstressAnalyzer {
  fun analyze(
    project: CircuitProject,
    snapshot: SimulationSnapshot,
  ): CircuitOverstressSummary {
    val expanded = SubcircuitExpander.expand(project)
    val reports = linkedMapOf<String, ComponentStressReport>()

    val labelCounts = expanded.flatProject.components.groupingBy { it.label }.eachCount()

    val ambientTempC = project.simulationSettings.ambientTempC.takeIf { it.isFinite() } ?: 25.0
    for (comp in expanded.flatProject.components) {
      if (comp.typeId in setOf("ground", "junction", "test_point")) continue
      val isUniqueLabel = (labelCounts[comp.label] ?: 0) == 1
      val rep = evaluateSingle(comp, snapshot, isUniqueLabel, ambientTempC)
      val topId = expanded.virtualToTopParentId[comp.id] ?: comp.id
      val existing = reports[topId]
      val repRank = severityRank(rep.overallStatus)
      val existingRank = existing?.let { severityRank(it.overallStatus) } ?: -1
      val repRatio = rep.maxUtilizationRatio ?: -1.0
      val existingRatio = existing?.maxUtilizationRatio ?: -1.0
      val isChild = topId != comp.id
      val childChecks =
        if (!isChild) rep.checks
        else {
          rep.checks
            .filter { it.status != StressLevel.UNKNOWN }
            .map { chk -> chk.copy(dimensionLabel = "${rep.componentLabel}: ${chk.dimensionLabel}") }
        }
      val replace = existing == null || repRank > existingRank || (repRank == existingRank && repRatio > existingRatio)
      if (replace) {
        val totalP = (existing?.powerWatts ?: 0.0) + rep.powerWatts
        val totalPeakP = (existing?.peakPowerWatts ?: 0.0) + rep.peakPowerWatts
        val mergedChecks =
          if (!isChild) rep.checks
          else (childChecks + existing?.checks.orEmpty()).distinctBy { it.dimensionLabel }
        reports[topId] =
          if (!isChild) rep
          else {
            val topComp = project.components.firstOrNull { it.id == topId }
            rep.copy(
              componentId = topId,
              componentLabel = topComp?.label ?: rep.componentLabel,
              checks = mergedChecks.ifEmpty { rep.checks },
              powerWatts = totalP,
              peakPowerWatts = totalPeakP,
            )
          }
      } else if (isChild) {
        val mergedChecks =
          (existing.checks + childChecks)
            .distinctBy { it.dimensionLabel }
            .sortedByDescending { severityRank(it.status) }
        reports[topId] = existing.copy(
          checks = mergedChecks,
          powerWatts = existing.powerWatts + rep.powerWatts,
          peakPowerWatts = existing.peakPowerWatts + rep.peakPowerWatts,
        )
      }
    }

    var exceeding = 0
    var approaching = 0
    var safe = 0
    var unknown = 0
    for (r in reports.values) {
      when (r.overallStatus) {
        StressLevel.EXCEEDING -> exceeding++
        StressLevel.APPROACHING -> approaching++
        StressLevel.SAFE -> safe++
        StressLevel.UNKNOWN -> unknown++
      }
    }
    return CircuitOverstressSummary(
      reportsByComponentId = reports,
      exceedingCount = exceeding,
      approachingCount = approaching,
      safeCount = safe,
      unknownCount = unknown,
    )
  }

  private fun evaluateSingle(
    comp: PlacedComponent,
    snapshot: SimulationSnapshot,
    isUniqueLabel: Boolean,
    ambientTempC: Double,
  ): ComponentStressReport {
    val st = snapshot.componentStates[comp.id]
    val pInstRaw = st?.powerWatts ?: 0.0
    val iInstRaw = st?.branchCurrentAmps ?: 0.0
    val vDropRaw = st?.voltageDropVolts ?: 0.0
    val hasNonFiniteState =
      !pInstRaw.isFinite() || !iInstRaw.isFinite() || !vDropRaw.isFinite() ||
        snapshot.pinStates.entries.any { it.key.first == comp.id && !it.value.voltage.isFinite() }
    val pInst = if (pInstRaw.isFinite()) abs(pInstRaw) else Double.NaN
    val iInst = if (iInstRaw.isFinite()) abs(iInstRaw) else Double.NaN
    val vDrop = if (vDropRaw.isFinite()) vDropRaw else Double.NaN

    // Compute RMS & peak current and paired same-instant peak power when label is unique
    val def = com.example.catalog.ComponentCatalog.find(comp.typeId)
    val n0 = def?.pins?.getOrNull(0)?.let { snapshot.netByTerminal[comp.id to it.id] }
    val n1 = def?.pins?.getOrNull(1)?.let { snapshot.netByTerminal[comp.id to it.id] }
    val historySamples =
      if (isUniqueLabel) {
        snapshot.oscilloscopeHistory.mapNotNull { s ->
          val iSample = s.channelCurrents[comp.label]?.takeIf { it.isFinite() } ?: return@mapNotNull null
          val pSample =
            if (n0 != null && n1 != null && (s.netVoltages.containsKey(n0) || s.netVoltages.containsKey(n1))) {
              val v0 = if (n0 == 0) 0.0 else (s.netVoltages[n0]?.takeIf { it.isFinite() } ?: return@mapNotNull null)
              val v1 = if (n1 == 0) 0.0 else (s.netVoltages[n1]?.takeIf { it.isFinite() } ?: return@mapNotNull null)
              abs((v0 - v1) * iSample)
            } else {
              null
            }
          iSample to pSample
        }
      } else {
        emptyList()
      }
    val iPeak =
      if (!iInst.isFinite()) Double.NaN
      else max(iInst, historySamples.maxOfOrNull { abs(it.first) } ?: 0.0)
    val iRms =
      if (!iInst.isFinite()) Double.NaN
      else if (historySamples.isNotEmpty()) {
        sqrt(historySamples.sumOf { it.first * it.first } / historySamples.size)
      } else {
        iInst
      }
    val pairedPeakPower = historySamples.mapNotNull { it.second }.maxOrNull() ?: 0.0
    val resistivePower =
      if (comp.typeId == "resistor" && def != null && iPeak.isFinite()) {
        val r = UnitFormatter.getDouble(def, comp.params, "resistance").coerceAtLeast(1e-3)
        iPeak * iPeak * r
      } else {
        0.0
      }
    val pPeak =
      if (!pInst.isFinite() || !iPeak.isFinite()) Double.NaN
      else maxOf(pInst, pairedPeakPower, resistivePower)

    val rating = ComponentRatingsCatalog.ratingFor(comp)
    if (hasNonFiniteState) {
      return ComponentStressReport(
        componentId = comp.id,
        componentLabel = comp.label,
        typeId = comp.typeId,
        overallStatus = StressLevel.UNKNOWN,
        maxUtilizationRatio = null,
        checks =
          listOf(
            StressMetricCheck(
              dimensionLabel = "Solver State",
              measuredValue = Double.NaN,
              ratedLimit = null,
              unit = "",
              ratio = null,
              status = StressLevel.UNKNOWN,
              explanation = "Non-finite simulation state (NaN/Infinity); ratings cannot be verified.",
            )
          ),
        powerWatts = 0.0,
        peakPowerWatts = 0.0,
        voltageDropVolts = 0.0,
        peakCurrentAmps = 0.0,
        rmsCurrentAmps = 0.0,
        ratingSource = rating?.ratingSource ?: "Unknown",
      )
    }
    if (rating == null || !rating.hasAnyKnownRating) {
      return ComponentStressReport(
        componentId = comp.id,
        componentLabel = comp.label,
        typeId = comp.typeId,
        overallStatus = StressLevel.UNKNOWN,
        maxUtilizationRatio = null,
        checks =
          listOf(
            StressMetricCheck(
              dimensionLabel = "Physical Rating",
              measuredValue = pInst,
              ratedLimit = null,
              unit = "W",
              ratio = null,
              status = StressLevel.UNKNOWN,
              explanation = "No unambiguous datasheet thermal/voltage limit is defined for this device type.",
            )
          ),
        powerWatts = pInst,
        peakPowerWatts = pPeak,
        voltageDropVolts = abs(vDrop),
        peakCurrentAmps = iPeak,
        rmsCurrentAmps = iRms,
        ratingSource = "Unknown / Behavioral Part",
      )
    }

    val checks = mutableListOf<StressMetricCheck>()
    var reversed = false

    // 1. Power dissipation check
    rating.maxPowerWatts?.let { pMax ->
      val ratio = pPeak / max(pMax, 1e-9)
      val status = classifyRatio(ratio)
      checks.add(
        StressMetricCheck(
          dimensionLabel = "Power Dissipation",
          measuredValue = pPeak,
          ratedLimit = pMax,
          unit = "W",
          ratio = ratio.takeIf { it.isFinite() },
          status = status,
          explanation =
            "${UnitFormatter.formatSI(pPeak, "W")} dissipated vs ${UnitFormatter.formatSI(pMax, "W")} max (${if (ratio.isFinite()) "${(ratio * 100).toInt()}%" else "—"}).",
        )
      )
    }

    // 2. Polarity & Forward/Reverse checks
    if (rating.isPolarized && rating.positivePinId != null && rating.negativePinId != null) {
      val vPos = snapshot.pinStates[comp.id to rating.positivePinId]?.voltage
      val vNeg = snapshot.pinStates[comp.id to rating.negativePinId]?.voltage
      if (vPos != null && vNeg != null && vPos.isFinite() && vNeg.isFinite()) {
        val vAcross = vPos - vNeg
        if (comp.typeId == "capacitor_electrolytic") {
          if (vAcross < -0.2) {
            reversed = true
            checks.add(
              StressMetricCheck(
                dimensionLabel = "Polarized Reverse Bias",
                measuredValue = abs(vAcross),
                ratedLimit = null,
                unit = "V",
                ratio = null,
                status = StressLevel.EXCEEDING,
                explanation = "Reverse biased by ${UnitFormatter.formatSI(abs(vAcross), "V")}! Any sustained reverse bias risks electrolytic venting.",
              )
            )
          }
          rating.maxVoltageVolts?.let { vMax ->
            val ratio = abs(vAcross) / max(vMax, 1e-6)
            checks.add(
              StressMetricCheck(
                dimensionLabel = "Working Voltage",
                measuredValue = abs(vAcross),
                ratedLimit = vMax,
                unit = "V",
                ratio = ratio.takeIf { it.isFinite() },
                status = classifyRatio(ratio),
                explanation = "${UnitFormatter.formatSI(abs(vAcross), "V")} vs ${UnitFormatter.formatSI(vMax, "V")} rated.",
              )
            )
          }
        } else if (comp.typeId == "led" || comp.typeId == "diode" || comp.typeId == "rectifier_diode" || comp.typeId == "schottky_diode") {
          val vRev = -vAcross
          if (vRev > 0.2) {
            reversed = true
          }
          rating.maxReverseVoltageVolts?.let { vrMax ->
            if (vRev > 0.1) {
              val ratio = vRev / max(vrMax, 1e-6)
              checks.add(
                StressMetricCheck(
                  dimensionLabel = "Reverse Voltage (Vr)",
                  measuredValue = vRev,
                  ratedLimit = vrMax,
                  unit = "V",
                  ratio = ratio.takeIf { it.isFinite() },
                  status = classifyRatio(ratio),
                  explanation = "Reverse bias ${UnitFormatter.formatSI(vRev, "V")} vs ${UnitFormatter.formatSI(vrMax, "V")} breakdown limit.",
                )
              )
            }
          }
        }
      }
    }

    // 3. Forward / Continuous Current check
    val currentLimit = rating.maxForwardCurrentAmps ?: rating.maxCurrentAmps
    if (currentLimit != null) {
      val reverseCurrentConduction =
        rating.maxForwardCurrentAmps != null && st != null && st.branchCurrentAmps < -1e-6
      val measuredI = iPeak
      val ratio = measuredI / max(currentLimit, 1e-9)
      checks.add(
        StressMetricCheck(
          dimensionLabel =
            when {
              reverseCurrentConduction -> "Reverse Current"
              rating.maxForwardCurrentAmps != null -> "Forward Current"
              else -> "Peak Current"
            },
          measuredValue = measuredI,
          ratedLimit = currentLimit,
          unit = "A",
          ratio = ratio.takeIf { it.isFinite() },
          status =
            if (reverseCurrentConduction) maxOf(classifyRatio(ratio), StressLevel.APPROACHING, compareBy { severityRank(it) })
            else classifyRatio(ratio),
          explanation =
            if (reverseCurrentConduction) {
              "Reverse current ${UnitFormatter.formatSI(measuredI, "A")} vs ${UnitFormatter.formatSI(currentLimit, "A")} rating."
            } else {
              "${UnitFormatter.formatSI(measuredI, "A")} vs ${UnitFormatter.formatSI(currentLimit, "A")} limit (${if (ratio.isFinite()) "${(ratio * 100).toInt()}%" else "—"})."
            },
        )
      )
    }

    // 4. Non-polarized voltage rating & terminal-specific breakdown checks
    if (!rating.isPolarized && rating.maxVoltageVolts != null) {
      val vMax = rating.maxVoltageVolts
      val vPeakAcross =
        when (comp.typeId) {
          "vreg_7805", "vreg_7905", "vreg_lm317" -> {
            val vin = snapshot.pinStates[comp.id to "vin"]?.voltage ?: 0.0
            val ref = snapshot.pinStates[comp.id to (if (comp.typeId == "vreg_lm317") "vout" else "gnd")]?.voltage ?: 0.0
            abs(vin - ref)
          }
          "opamp", "ina_amp" -> {
            val vcc = snapshot.pinStates[comp.id to "vcc"]?.voltage
            val vee = snapshot.pinStates[comp.id to "vee"]?.voltage
            if (vcc != null && vee != null) abs(vcc - vee) else abs(vDrop)
          }
          "comparator" -> {
            val vcc = snapshot.pinStates[comp.id to "vcc"]?.voltage
            val gnd = snapshot.pinStates[comp.id to "gnd"]?.voltage ?: 0.0
            if (vcc != null) abs(vcc - gnd) else abs(vDrop)
          }
          "timer_555" -> {
            val vcc = snapshot.pinStates[comp.id to "vcc"]?.voltage
            val gnd = snapshot.pinStates[comp.id to "gnd"]?.voltage ?: 0.0
            if (vcc != null) abs(vcc - gnd) else abs(vDrop)
          }
          "tl431" -> {
            val vk = snapshot.pinStates[comp.id to "cathode"]?.voltage ?: 0.0
            val va = snapshot.pinStates[comp.id to "anode"]?.voltage ?: 0.0
            abs(vk - va)
          }
          "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor" -> {
            val vc = snapshot.pinStates[comp.id to "c"]?.voltage ?: 0.0
            val ve = snapshot.pinStates[comp.id to "e"]?.voltage ?: 0.0
            abs(vc - ve)
          }
          "nmos", "pmos", "pjfet" -> {
            val vd = snapshot.pinStates[comp.id to "d"]?.voltage ?: 0.0
            val vs = snapshot.pinStates[comp.id to "s"]?.voltage ?: 0.0
            abs(vd - vs)
          }
          "rgb_led" -> {
            val vk = snapshot.pinStates[comp.id to "cathode"]?.voltage ?: 0.0
            listOf("r", "g", "b").maxOfOrNull { pin ->
              abs((snapshot.pinStates[comp.id to pin]?.voltage ?: vk) - vk)
            } ?: abs(vDrop)
          }
          else -> abs(vDrop)
        }
      val ratio = vPeakAcross / max(vMax, 1e-6)
      checks.add(
        StressMetricCheck(
          dimensionLabel =
            when (comp.typeId) {
              "opamp", "ina_amp", "comparator", "timer_555" -> "Supply Voltage"
              else -> "Voltage Rating"
            },
          measuredValue = vPeakAcross,
          ratedLimit = vMax,
          unit = "V",
          ratio = ratio,
          status = classifyRatio(ratio),
          explanation = "${UnitFormatter.formatSI(vPeakAcross, "V")} vs ${UnitFormatter.formatSI(vMax, "V")} max (${(ratio * 100).toInt()}%).",
        )
      )
    }

    // 4b. MOSFET Gate-Source breakdown check (|Vgs|)
    rating.maxGateSourceVolts?.let { vgsMax ->
      val vg = snapshot.pinStates[comp.id to "g"]?.voltage
      val vs = snapshot.pinStates[comp.id to "s"]?.voltage
      if (vg != null && vs != null) {
        val vgsAbs = abs(vg - vs)
        val ratio = vgsAbs / max(vgsMax, 1e-6)
        checks.add(
          StressMetricCheck(
            dimensionLabel = "Gate-Source Voltage (Vgs)",
            measuredValue = vgsAbs,
            ratedLimit = vgsMax,
            unit = "V",
            ratio = ratio,
            status = classifyRatio(ratio),
            explanation = "|Vgs| = ${UnitFormatter.formatSI(vgsAbs, "V")} vs ±${UnitFormatter.formatSI(vgsMax, "V")} gate oxide limit.",
          )
        )
      }
    }

    // 4c. BJT Reverse Base-Emitter breakdown check (Vebo)
    rating.maxBaseEmitterReverseVolts?.let { veboMax ->
      val vb = snapshot.pinStates[comp.id to "b"]?.voltage
      val ve = snapshot.pinStates[comp.id to "e"]?.voltage
      if (vb != null && ve != null) {
        val vReverseBe = if (comp.typeId == "pnp_bjt") vb - ve else ve - vb
        if (vReverseBe > 0.1) {
          val ratio = vReverseBe / max(veboMax, 1e-6)
          checks.add(
            StressMetricCheck(
              dimensionLabel = "Reverse Base-Emitter (Vebo)",
              measuredValue = vReverseBe,
              ratedLimit = veboMax,
              unit = "V",
              ratio = ratio,
              status = classifyRatio(ratio),
              explanation = "Reverse BE bias ${UnitFormatter.formatSI(vReverseBe, "V")} vs ${UnitFormatter.formatSI(veboMax, "V")} Vebo breakdown.",
            )
          )
        }
      }
    }

    val worstStatus = checks.maxByOrNull { severityRank(it.status) }?.status ?: StressLevel.UNKNOWN
    val maxRatio = checks.mapNotNull { it.ratio }.maxOrNull()
    val rTheta = rating.thermalResistanceCPerW
    val maxTempC = rating.maxJunctionTempC
    val thermal =
      if (rTheta != null && maxTempC != null && pInst.isFinite()) {
        val estTj = ambientTempC + pInst * rTheta
        val runawayRisk =
          (comp.typeId in setOf("npn_bjt", "pnp_bjt", "darlington_npn", "vreg_7805", "vreg_7905", "vreg_lm317") && estTj >= maxTempC * 0.92) ||
            (comp.typeId == "capacitor_electrolytic" && reversed) ||
            (comp.typeId in setOf("npn_bjt", "pnp_bjt", "darlington_npn") && rating.maxPowerWatts != null && pPeak > rating.maxPowerWatts * 1.1)
        val tStatus =
          when {
            runawayRisk -> ThermalStatus.THERMAL_RUNAWAY_RISK
            estTj >= maxTempC -> ThermalStatus.OVERHEATING
            estTj >= ambientTempC + (maxTempC - ambientTempC) * 0.65 -> ThermalStatus.WARM
            else -> ThermalStatus.NORMAL
          }
        val desc =
          when (tStatus) {
            ThermalStatus.THERMAL_RUNAWAY_RISK ->
              "Est. Tj ≈ ${estTj.toInt()} °C (${rating.thermalBasis}). Potential thermal runaway: rising junction temp can increase current/loss."
            ThermalStatus.OVERHEATING ->
              "Est. Tj ≈ ${estTj.toInt()} °C exceeds ${maxTempC.toInt()} °C nominal limit (${rating.thermalBasis})."
            ThermalStatus.WARM ->
              "Est. Tj ≈ ${estTj.toInt()} °C approaching ${maxTempC.toInt()} °C limit (${rating.thermalBasis})."
            ThermalStatus.NORMAL ->
              "Est. Tj ≈ ${estTj.toInt()} °C (steady-state estimate; ${rating.thermalBasis})."
            ThermalStatus.UNKNOWN -> ""
          }
        ThermalAssessment(
          status = tStatus,
          ambientTempC = ambientTempC,
          estimatedTempC = estTj,
          maxTempC = maxTempC,
          thermalResistanceCPerW = rTheta,
          isEstimated = true,
          explanation = desc,
        )
      } else if (comp.typeId == "capacitor_electrolytic" && reversed) {
        ThermalAssessment(
          status = ThermalStatus.THERMAL_RUNAWAY_RISK,
          ambientTempC = ambientTempC,
          estimatedTempC = null,
          maxTempC = null,
          thermalResistanceCPerW = null,
          isEstimated = false,
          explanation = "Reverse bias on polarized electrolytic capacitor risks internal heating and venting (no temperature model available).",
        )
      } else {
        ThermalAssessment(
          status = ThermalStatus.UNKNOWN,
          ambientTempC = ambientTempC,
          estimatedTempC = null,
          maxTempC = null,
          thermalResistanceCPerW = null,
          isEstimated = false,
          explanation = "No package thermal resistance (RθJA) model is defined for this device type.",
        )
      }

    return ComponentStressReport(
      componentId = comp.id,
      componentLabel = comp.label,
      typeId = comp.typeId,
      overallStatus = worstStatus,
      maxUtilizationRatio = maxRatio,
      checks = checks,
      powerWatts = pInst,
      peakPowerWatts = pPeak,
      voltageDropVolts = abs(vDrop),
      peakCurrentAmps = iPeak,
      rmsCurrentAmps = iRms,
      polarityReversed = reversed,
      ratingSource = rating.ratingSource,
      thermal = thermal,
    )
  }

  private fun classifyRatio(ratio: Double): StressLevel =
    when {
      !ratio.isFinite() -> StressLevel.UNKNOWN
      ratio > 1.0 -> StressLevel.EXCEEDING
      ratio >= 0.8 -> StressLevel.APPROACHING
      else -> StressLevel.SAFE
    }

  private fun severityRank(s: StressLevel): Int =
    when (s) {
      StressLevel.EXCEEDING -> 3
      StressLevel.APPROACHING -> 2
      StressLevel.SAFE -> 1
      StressLevel.UNKNOWN -> 0
    }
}
