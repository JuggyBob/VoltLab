package com.example.simulation

import com.example.breadboard.BreadboardEngine
import com.example.catalog.ComponentCatalog
import com.example.catalog.ComponentRatingsCatalog
import com.example.model.CircuitProject
import com.example.model.LocalizedCatalogBundle
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.model.WarningSeverity

enum class CoachFindingKind(val label: String) {
  CONFIRMED_FAULT("Confirmed Fault"),
  POSSIBLE_CAUSE("Possible Cause"),
}

data class CoachDiagnosticFinding(
  val id: String,
  val kind: CoachFindingKind,
  val title: String,
  val detail: String,
  val componentIds: Set<String> = emptySet(),
  val pins: List<Pair<String, String>> = emptyList(),
)

data class CoachHintStep(
  val level: Int,
  val heading: String,
  val message: String,
  val highlightComponentIds: Set<String> = emptySet(),
  val highlightPins: List<Pair<String, String>> = emptyList(),
)

data class TroubleshootingCoachReport(
  val confirmedFaults: List<CoachDiagnosticFinding>,
  val possibleCauses: List<CoachDiagnosticFinding>,
  val hints: List<CoachHintStep>,
  val allHighlightComponentIds: Set<String>,
  val healthSummary: String,
)

/**
 * Interactive electronics troubleshooting coach combining topological [ConnectivityReport],
 * [CircuitOverstressSummary], breadboard strip checks, and [SimulationSnapshot] electrical readings
 * into structured confirmed faults, possible causes, and 5 progressive hint levels.
 * Strictly read-only: never mutates the circuit automatically.
 */
object TroubleshootingCoachEngine {
  fun analyze(
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    localization: LocalizedCatalogBundle? = null,
  ): TroubleshootingCoachReport {
    val effectiveSnap =
      if (snapshot.nodeVoltages.isEmpty() && snapshot.warnings.isEmpty() && project.components.isNotEmpty()) {
        CircuitSimulator().solveDcOperatingPoint(project, localization)
      } else {
        snapshot
      }

    val conn = ConnectivityAnalyzer.analyzeProject(project, localization?.ui, localization)
    val overstress = OverstressAnalyzer.analyze(project, effectiveSnap)

    val confirmed = mutableListOf<CoachDiagnosticFinding>()
    val possible = mutableListOf<CoachDiagnosticFinding>()

    if (project.components.isEmpty()) {
      return TroubleshootingCoachReport(
        confirmedFaults = emptyList(),
        possibleCauses = emptyList(),
        hints = listOf(
          CoachHintStep(1, "Level 1 — Getting Started", "Add a power source, load, and ground reference to run diagnostics.")
        ),
        allHighlightComponentIds = emptySet(),
        healthSummary = "Canvas is empty.",
      )
    }

    // 1. Breadboard strip shorts
    project.breadboardState?.let { bb ->
      for (sw in BreadboardEngine.detectStripShorts(bb, project)) {
        confirmed.add(
          CoachDiagnosticFinding(
            id = "bb_short_${sw.componentId}",
            kind = CoachFindingKind.CONFIRMED_FAULT,
            title = "Breadboard Strip Short (${sw.componentLabel})",
            detail = sw.message,
            componentIds = setOf(sw.componentId),
          )
        )
      }
    }

    // 2. Missing explicit ground or connectivity errors
    if (conn.groundNetId == null) {
      confirmed.add(
        CoachDiagnosticFinding(
          id = "missing_gnd",
          kind = CoachFindingKind.CONFIRMED_FAULT,
          title = "No Ground Reference",
          detail = "The circuit has no GND (0 V) reference node, so nodal equations cannot establish absolute voltages.",
        )
      )
    } else if (project.components.none { it.typeId == "ground" }) {
      possible.add(
        CoachDiagnosticFinding(
          id = "implicit_gnd",
          kind = CoachFindingKind.POSSIBLE_CAUSE,
          title = "Implicit Negative Reference",
          detail = "No explicit Ground symbol is placed; simulator temporarily uses a source negative terminal as 0 V.",
        )
      )
    }

    val floatingIdSet = conn.floatingComponents.toSet()
    val reportedConnCompIds = mutableSetOf<String>()
    for (w in conn.warnings.filter { it.severity == WarningSeverity.ERROR }) {
      val cid = w.componentId
      if (cid != null && cid in floatingIdSet) continue
      if (conn.groundNetId == null && cid == null && w.title.contains("Ground", ignoreCase = true)) continue
      if (cid != null) reportedConnCompIds.add(cid)
      confirmed.add(
        CoachDiagnosticFinding(
          id = "conn_err_${w.title}_$cid",
          kind = CoachFindingKind.CONFIRMED_FAULT,
          title = w.title,
          detail = w.message,
          componentIds = setOfNotNull(cid),
        )
      )
    }

    // 3. Reversed polarized parts & unlit/blocked LEDs
    val ledDef = ComponentCatalog.find("led")
    for (comp in project.components) {
      val stress = overstress.reportsByComponentId[comp.id]
      val hasRevPolFault = stress?.polarityReversed == true
      if (hasRevPolFault) {
        val rating = ComponentRatingsCatalog.ratingFor(comp)
        val polPins =
          if (rating?.positivePinId != null && rating.negativePinId != null) {
            listOf(comp.id to rating.positivePinId, comp.id to rating.negativePinId)
          } else {
            val defPins = ComponentCatalog.find(comp.typeId)?.pins.orEmpty()
            defPins.take(2).map { comp.id to it.id }
          }
        confirmed.add(
          CoachDiagnosticFinding(
            id = "rev_pol_${comp.id}",
            kind = CoachFindingKind.CONFIRMED_FAULT,
            title = "Reversed Polarity on ${comp.label}",
            detail = "Measured voltage polarity on ${comp.label} opposes its datasheet orientation.",
            componentIds = setOf(comp.id),
            pins = polPins,
          )
        )
      }
      if (comp.typeId == "led") {
        val vA = effectiveSnap.pinStates[comp.id to "anode"]?.voltage
        val vK = effectiveSnap.pinStates[comp.id to "cathode"]?.voltage
        val st = effectiveSnap.componentStates[comp.id]
        if (vA != null && vK != null && vA.isFinite() && vK.isFinite() &&
          conn.isConnected(comp.id, "anode") && conn.isConnected(comp.id, "cathode")
        ) {
          val vDrop = vA - vK
          val expectedVf = (ledDef?.let { UnitFormatter.getDouble(it, comp.params, "forwardVoltage") } ?: 2.0).coerceIn(0.8, 5.0)
          if (vDrop < -0.5 && !hasRevPolFault) {
            confirmed.add(
              CoachDiagnosticFinding(
                id = "led_rev_${comp.id}",
                kind = CoachFindingKind.CONFIRMED_FAULT,
                title = "${comp.label} Appears Reverse-Biased",
                detail = "Cathode (${UnitFormatter.formatSI(vK, "V")}) is higher than Anode (${UnitFormatter.formatSI(vA, "V")}); flip ${comp.label} so current flows A -> K.",
                componentIds = setOf(comp.id),
                pins = listOf(comp.id to "anode", comp.id to "cathode"),
              )
            )
          } else if (st != null && st.illumination < 0.05f && vDrop in -0.5..(expectedVf * 0.85)) {
            possible.add(
              CoachDiagnosticFinding(
                id = "led_dim_${comp.id}",
                kind = CoachFindingKind.POSSIBLE_CAUSE,
                title = "${comp.label} Under-Driven (V_AK = ${UnitFormatter.formatSI(vDrop, "V")})",
                detail = "Forward voltage (${UnitFormatter.formatSI(vDrop, "V")}) is below the ${UnitFormatter.formatSI(expectedVf, "V")} threshold; check series resistor value or supply rail.",
                componentIds = setOf(comp.id),
              )
            )
          }
        }
      }
    }

    // 4. Component overstress & near-limit warnings
    for (rep in overstress.rankedAlerts) {
      val pct = rep.maxUtilizationRatio?.let { "${(it * 100).toInt()}%" } ?: "exceeded"
      val topCheck = rep.checks.maxByOrNull { it.ratio ?: 0.0 }
      if (rep.overallStatus == StressLevel.EXCEEDING) {
        confirmed.add(
          CoachDiagnosticFinding(
            id = "overstress_${rep.componentId}",
            kind = CoachFindingKind.CONFIRMED_FAULT,
            title = "${rep.componentLabel} Exceeding Rating ($pct)",
            detail = topCheck?.explanation ?: "${rep.componentLabel} exceeds its continuous operating rating.",
            componentIds = setOf(rep.componentId),
          )
        )
      } else {
        possible.add(
          CoachDiagnosticFinding(
            id = "stress_warn_${rep.componentId}",
            kind = CoachFindingKind.POSSIBLE_CAUSE,
            title = "${rep.componentLabel} Approaching Limit ($pct)",
            detail = topCheck?.explanation ?: "${rep.componentLabel} operates above 80% of rated capacity.",
            componentIds = setOf(rep.componentId),
          )
        )
      }
    }

    // 5. Floating components & open terminals
    for (fcId in conn.floatingComponents) {
      val comp = project.components.firstOrNull { it.id == fcId } ?: continue
      confirmed.add(
        CoachDiagnosticFinding(
          id = "float_$fcId",
          kind = CoachFindingKind.CONFIRMED_FAULT,
          title = "${comp.label} Is Disconnected",
          detail = "${comp.label} has no wires attached to any of its terminals.",
          componentIds = setOf(fcId),
        )
      )
    }

    val icPowerPinNames = setOf("vcc", "vdd", "v5", "v33", "vin", "vee", "vss", "gnd")
    val openPinComps =
      conn.unconnectedPins
        .groupBy { it.first }
        .filter { (cid, _) -> cid !in floatingIdSet && cid !in reportedConnCompIds }
    for ((cid, pins) in openPinComps) {
      val comp = project.components.firstOrNull { it.id == cid } ?: continue
      val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions) ?: continue
      if (def.category == com.example.model.ComponentCategory.MICROCONTROLLERS || def.pins.size > 4) {
        val openPowerPins = pins.filter { it.second.lowercase() in icPowerPinNames }
        if (openPowerPins.isNotEmpty()) {
          confirmed.add(
            CoachDiagnosticFinding(
              id = "open_ic_pwr_$cid",
              kind = CoachFindingKind.CONFIRMED_FAULT,
              title = "${comp.label} Missing Power/Ground Connection",
              detail = "Power/ground pin(s) ${openPowerPins.joinToString(", ") { it.second }} on ${comp.label} are left open.",
              componentIds = setOf(cid),
              pins = openPowerPins,
            )
          )
        } else if (pins.size >= def.pins.size - 1) {
          // Multi-pin ICs/MCUs commonly leave unused GPIO pins open; classify as Possible Cause
          possible.add(
            CoachDiagnosticFinding(
              id = "open_ic_$cid",
              kind = CoachFindingKind.POSSIBLE_CAUSE,
              title = "${comp.label} Has Unconnected Power/Signal Pins",
              detail = "${pins.size} of ${def.pins.size} pins on ${comp.label} are unconnected.",
              componentIds = setOf(cid),
              pins = pins,
            )
          )
        }
      } else {
        confirmed.add(
          CoachDiagnosticFinding(
            id = "open_pin_$cid",
            kind = CoachFindingKind.CONFIRMED_FAULT,
            title = "Open Terminal on ${comp.label}",
            detail = "Pin(s) ${pins.joinToString(", ") { it.second }} on ${comp.label} are left open.",
            componentIds = setOf(cid),
            pins = pins,
          )
        )
      }
    }

    // Build 5 progressive hint levels targeting top finding
    val primary = confirmed.firstOrNull() ?: possible.firstOrNull()
    val allHighlights = (confirmed.flatMap { it.componentIds } + possible.flatMap { it.componentIds }).toSet()

    val hints =
      if (primary == null) {
        listOf(
          CoachHintStep(1, "Level 1 — Continuity", "All active component terminals appear wired to closed loops."),
          CoachHintStep(2, "Level 2 — Nodal Reference", "Ground reference is present and MNA converged cleanly."),
          CoachHintStep(3, "Level 3 — Electrical Stress", "No components are operating above 80% of known ratings."),
          CoachHintStep(4, "Level 4 — Bias Check", "Check your target oscilloscope or multimeter readings against expected design values."),
          CoachHintStep(5, "Level 5 — Next Step", "Use Monte Carlo or Parameter Sweep to verify sensitivity across component tolerances."),
        )
      } else {
        val targetLabels =
          primary.componentIds.mapNotNull { cid -> project.components.firstOrNull { it.id == cid }?.label }
        val compTag = if (targetLabels.isNotEmpty()) targetLabels.joinToString(", ") else "circuit loop"
        listOf(
          CoachHintStep(
            level = 1,
            heading = "Level 1 — Observation",
            message =
              if (confirmed.isNotEmpty()) "${confirmed.size} confirmed issue(s) and ${possible.size} possible cause(s) detected."
              else "${possible.size} potential marginal condition(s) spotted.",
          ),
          CoachHintStep(
            level = 2,
            heading = "Level 2 — Inspection Area",
            message = "Focus your attention around $compTag and verify expected voltage drops across that branch.",
            highlightComponentIds = primary.componentIds,
          ),
          CoachHintStep(
            level = 3,
            heading = "Level 3 — Specific Symptom",
            message = primary.title,
            highlightComponentIds = primary.componentIds,
            highlightPins = primary.pins,
          ),
          CoachHintStep(
            level = 4,
            heading = "Level 4 — Measurement Clue",
            message = primary.detail,
            highlightComponentIds = primary.componentIds,
            highlightPins = primary.pins,
          ),
          CoachHintStep(
            level = 5,
            heading = "Level 5 — Recommended Action",
            message = suggestedRemediationFor(primary),
            highlightComponentIds = primary.componentIds,
            highlightPins = primary.pins,
          ),
        )
      }

    val summary =
      when {
        confirmed.isEmpty() && possible.isEmpty() -> "No faults detected. Circuit converged cleanly within known component limits."
        confirmed.isNotEmpty() -> "${confirmed.size} confirmed fault(s), ${possible.size} possible cause(s)."
        else -> "No hard faults; ${possible.size} possible cause(s) worth reviewing."
      }

    return TroubleshootingCoachReport(
      confirmedFaults = confirmed,
      possibleCauses = possible,
      hints = hints,
      allHighlightComponentIds = allHighlights,
      healthSummary = summary,
    )
  }

  private fun suggestedRemediationFor(finding: CoachDiagnosticFinding): String {
    return when {
      finding.id.startsWith("missing_gnd") -> "Place a Ground (GND) component and connect it to the negative return node."
      finding.id.startsWith("rev_pol") || finding.id.startsWith("led_rev") ->
        "Rotate the polarized component 180° (or swap wires) so positive/anode connects to higher potential."
      finding.id.startsWith("led_dim") ->
        "Lower the series resistor or raise the supply voltage so forward drop reaches the LED's rated threshold."
      finding.id.startsWith("overstress") ->
        "Increase resistance, lower supply voltage, or raise the component's power/voltage rating in Properties."
      finding.id.startsWith("stress_warn") ->
        "Operating near rated limits — increase component rating headroom, add series resistance, or reduce supply voltage."
      finding.id.startsWith("open_ic") || finding.id.startsWith("open_pin") || finding.id.startsWith("float") ->
        "Connect the highlighted open pin(s) into a closed loop back to your source or ground."
      finding.id.startsWith("bb_short") ->
        "Move one lead of the shorted component to a different numbered tie-strip column."
      else -> finding.detail
    }
  }
}
