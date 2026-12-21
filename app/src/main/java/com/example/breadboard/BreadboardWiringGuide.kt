package com.example.breadboard

import com.example.catalog.ComponentCatalog
import com.example.model.BreadboardJumperWire
import com.example.model.BreadboardLayoutState
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.StressLevel

enum class WiringStepType {
  POWER_PREP,
  IC_PLACEMENT,
  POLARIZED_PART,
  PASSIVE_PART,
  POWER_JUMPER,
  SIGNAL_JUMPER,
  SAFETY_CHECK,
}

data class WiringStep(
  val stepNumber: Int,
  val type: WiringStepType,
  val title: String,
  val instruction: String,
  val highlightComponentIds: List<String> = emptyList(),
  val highlightHoles: List<String> = emptyList(),
  val highlightJumperId: String? = null,
  val pinToHoleSummary: List<String> = emptyList(),
  val polarityWarning: String? = null,
  val safetyNote: String? = null,
)

data class BreadboardWiringGuidePlan(
  val steps: List<WiringStep>,
  val unplacedComponentLabels: List<String>,
  val stripShortWarnings: List<BreadboardStripShortWarning>,
  val hardwareNotes: List<String>,
)

object BreadboardWiringGuide {
  private val polarizedTypes =
    setOf(
      "led", "rgb_led", "diode", "rectifier_diode", "schottky_diode", "zener_diode",
      "varactor_diode", "tvs_diode", "capacitor_electrolytic", "battery", "battery_pack",
      "dc_voltage_source", "solar_cell", "buzzer",
    )
  private val icOrMultiPinTypes =
    setOf(
      "timer_555", "opamp", "comparator", "ina_amp", "vreg_7805", "vreg_7905", "vreg_lm317", "tl431",
      "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor", "nmos", "pmos", "igbt", "jfet_n", "pjfet",
      "optocoupler", "transformer_ct", "dip_switch_4", "rotary_switch", "ssr_relay", "rgb_led",
      "vcvs", "vccs", "ccvs", "cccs",
    )

  fun generate(
    project: CircuitProject,
    layout: BreadboardLayoutState = BreadboardEngine.ensureSynchronizedLayout(project),
    snapshot: SimulationSnapshot? = null,
    overstressSummary: CircuitOverstressSummary? = null,
  ): BreadboardWiringGuidePlan {
    val steps = mutableListOf<WiringStep>()
    val stripShorts = BreadboardEngine.detectStripShorts(layout, project)
    val unplaced =
      project.components.filter { c ->
        c.typeId !in setOf("ground", "junction", "breadboard_mini") && !layout.placements.containsKey(c.id)
      }

    // 1. Power Rail Preparation (always keep supply OFF while building)
    val hasSupplyOrGround = project.components.any {
      it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "power_rail", "ground", "ac_voltage_source", "function_generator")
    }
    if (hasSupplyOrGround) {
      steps +=
        WiringStep(
          stepNumber = 0,
          type = WiringStepType.POWER_PREP,
          title = "Verify Power Is OFF & Identify Rails",
          instruction = "Keep the external battery or bench supply disconnected while wiring. Reserve the top red rail (TP) for V+ and the bottom blue/black rail (BN) for Ground (0 V).",
          polarityWarning = "Never connect power before finishing all jumper checks.",
        )
    }

    // 2. Partition placed components into logical assembly order: ICs/transistors -> Polarized parts -> Passives & Switches
    val placedPairs =
      project.components.mapNotNull { c ->
        val pl = layout.placements[c.id] ?: return@mapNotNull null
        val def = ComponentCatalog.resolve(c, project.subcircuitDefinitions)
        Triple(c, def, pl)
      }

    val icParts = placedPairs.filter { (c, def, _) ->
      c.typeId in icOrMultiPinTypes || (def?.pins?.size ?: 0) >= 3
    }
    val polarizedParts = placedPairs.filter { (c, def, _) ->
      c.typeId !in icParts.map { it.first.id } && c.typeId in polarizedTypes
    }
    val passiveParts = placedPairs.filter { (c, _, _) ->
      c.id !in icParts.map { it.first.id } && c.id !in polarizedParts.map { it.first.id }
    }

    fun formatPrimaryValue(c: PlacedComponent): String {
      val def = ComponentCatalog.resolve(c, project.subcircuitDefinitions) ?: return ""
      val p = def.params.firstOrNull() ?: return ""
      val v = UnitFormatter.getDouble(def, c.params, p.key)
      return if (p.unit.isNotBlank() && v.isFinite()) " (${UnitFormatter.formatSI(v, p.unit, 2)})" else ""
    }

    for ((comp, def, pl) in icParts) {
      val pinList =
        pl.pinHoles.entries.map { (pid, hole) ->
          val pName = def?.pins?.firstOrNull { it.id == pid }?.name ?: pid
          "$pName → $hole"
        }
      val orientHint =
        when (comp.typeId) {
          "timer_555", "opamp", "comparator", "ina_amp", "dip_switch_4" ->
            "Straddle the center isolation trench (rows E & F) with Pin-1 / switch-1 oriented consistently."
          "npn_bjt", "pnp_bjt", "nmos", "pmos", "pjfet", "darlington_npn", "phototransistor" ->
            "Check the flat face / datasheet pinout before seating pins (${pinList.joinToString(", ")})."
          "vreg_7805", "vreg_lm317" -> "Verify IN / GND / OUT orientation on the physical TO-220 package."
          "vreg_7905" -> "Caution: 7905 pinout (GND / IN / OUT) differs from 7805! Verify negative rail polarity."
          "tl431" -> "Confirm REF, Anode (A), and Cathode (K) pin order on the TO-92 flat face."
          "rgb_led" -> "Identify the longest lead as Common Cathode (K-) and wire separate series resistors to R+, G+, B+."
          "ssr_relay" -> "Keep +CTRL/-CTRL low-voltage pins clear of LOAD1/LOAD2 across the center trench."
          else -> "Confirm pin orientation before pressing leads fully into the sockets."
        }
      steps +=
        WiringStep(
          stepNumber = 0,
          type = WiringStepType.IC_PLACEMENT,
          title = "Insert ${comp.label}${formatPrimaryValue(comp)}",
          instruction = "Place ${comp.label} across distinct tie-strips so no two pins share the same vertical column.",
          highlightComponentIds = listOf(comp.id),
          highlightHoles = pl.pinHoles.values.toList(),
          pinToHoleSummary = pinList,
          polarityWarning = orientHint,
        )
    }

    for ((comp, def, pl) in polarizedParts) {
      val pinList =
        pl.pinHoles.entries.map { (pid, hole) ->
          val friendlyPin =
            when (pid) {
              "anode" -> "Anode (+ / long lead)"
              "cathode" -> "Cathode (− / flat edge)"
              "p1" -> if (comp.typeId == "capacitor_electrolytic") "+ (long lead)" else pid
              "p2" -> if (comp.typeId == "capacitor_electrolytic") "− (stripe)" else pid
              else -> def?.pins?.firstOrNull { it.id == pid }?.name ?: pid
            }
          "$friendlyPin → $hole"
        }
      val polWarn =
        when (comp.typeId) {
          "led" -> "Match the longer leg (Anode) and flat plastic rim (Cathode) accurately — reversed LEDs will not light."
          "capacitor_electrolytic" -> "Match the negative stripe (−) carefully; reverse voltage on electrolytic capacitors can damage them."
          "diode", "rectifier_diode", "schottky_diode", "zener_diode", "varactor_diode" ->
            "Match the printed cathode band to the Cathode hole."
          "tvs_diode" -> "Check whether the TVS diode is unidirectional (band marks cathode) or bidirectional."
          "solar_cell" -> "Observe + and − PV cell lead polarity before connecting to chargers or loads."
          else -> "Observe + and − polarity markings before seating leads."
        }
      steps +=
        WiringStep(
          stepNumber = 0,
          type = WiringStepType.POLARIZED_PART,
          title = "Place Polarized ${comp.label}${formatPrimaryValue(comp)}",
          instruction = "Insert ${comp.label} into ${pl.pinHoles.values.joinToString(" & ")} respecting lead polarity.",
          highlightComponentIds = listOf(comp.id),
          highlightHoles = pl.pinHoles.values.toList(),
          pinToHoleSummary = pinList,
          polarityWarning = polWarn,
        )
    }

    for ((comp, def, pl) in passiveParts) {
      val pinList =
        pl.pinHoles.entries.map { (pid, hole) ->
          val pName = def?.pins?.firstOrNull { it.id == pid }?.name ?: pid
          "$pName → $hole"
        }
      steps +=
        WiringStep(
          stepNumber = 0,
          type = WiringStepType.PASSIVE_PART,
          title = "Place ${comp.label}${formatPrimaryValue(comp)}",
          instruction = "Bend leads cleanly and seat ${comp.label} between ${pl.pinHoles.values.joinToString(" and ")}.",
          highlightComponentIds = listOf(comp.id),
          highlightHoles = pl.pinHoles.values.toList(),
          pinToHoleSummary = pinList,
        )
    }

    // 3. Jumper Wires: Ground (black/BN) & V+ (red/TP) first, then signal jumpers
    fun isPowerJumper(j: BreadboardJumperWire): Boolean {
      val s1 = BreadboardEngine.stripIdForHole(j.fromHole, layout.columns).orEmpty()
      val s2 = BreadboardEngine.stripIdForHole(j.toHole, layout.columns).orEmpty()
      return s1.startsWith("RAIL_") || s2.startsWith("RAIL_") ||
        j.colorTag.equals("red", true) || j.colorTag.equals("black", true)
    }

    val powerJumpers = layout.jumpers.filter { isPowerJumper(it) }
    val signalJumpers = layout.jumpers.filterNot { isPowerJumper(it) }

    for (j in powerJumpers) {
      val isGnd = j.colorTag.equals("black", true) ||
        BreadboardEngine.stripIdForHole(j.fromHole, layout.columns)?.contains("NEG") == true ||
        BreadboardEngine.stripIdForHole(j.toHole, layout.columns)?.contains("NEG") == true
      steps +=
        WiringStep(
          stepNumber = 0,
          type = WiringStepType.POWER_JUMPER,
          title = if (isGnd) "Ground Jumper: ${j.fromHole} → ${j.toHole}" else "Power Rail Jumper: ${j.fromHole} → ${j.toHole}",
          instruction = "Route a ${j.colorTag.lowercase()} jumper wire from socket ${j.fromHole} to ${j.toHole}.",
          highlightHoles = listOf(j.fromHole, j.toHole),
          highlightJumperId = j.id,
          pinToHoleSummary = listOf("From ${j.fromHole}", "To ${j.toHole}"),
        )
    }

    for (j in signalJumpers) {
      steps +=
        WiringStep(
          stepNumber = 0,
          type = WiringStepType.SIGNAL_JUMPER,
          title = "Signal Jumper: ${j.fromHole} → ${j.toHole}",
          instruction = "Connect a ${j.colorTag.lowercase()} signal jumper from ${j.fromHole} to ${j.toHole}.",
          highlightHoles = listOf(j.fromHole, j.toHole),
          highlightJumperId = j.id,
          pinToHoleSummary = listOf("From ${j.fromHole}", "To ${j.toHole}"),
        )
    }

    // 4. Final Safety & Pre-Power Verification Step
    val stress = overstressSummary ?: snapshot?.let { OverstressAnalyzer.analyze(project, it) }
    val stressAlerts =
      stress?.reportsByComponentId?.values
        ?.filter { it.overallStatus == StressLevel.EXCEEDING }
        ?.map { "${it.componentLabel}: exceeds simulated rating" }
        .orEmpty()

    val safetyIssues = mutableListOf<String>()
    if (stripShorts.isNotEmpty()) {
      safetyIssues += "${stripShorts.size} breadboard strip short / hole collision alert(s) detected."
    }
    if (unplaced.isNotEmpty()) {
      safetyIssues += "Unplaced parts on board: ${unplaced.joinToString(", ") { it.label }}."
    }
    safetyIssues.addAll(stressAlerts)

    steps +=
      WiringStep(
        stepNumber = 0,
        type = WiringStepType.SAFETY_CHECK,
        title = "Final Continuity & Power-On Check",
        instruction =
          if (safetyIssues.isEmpty()) {
            "Confirm no exposed bare component leads touch across adjacent columns, verify V+ and GND rail polarity, then connect power."
          } else {
            safetyIssues.joinToString(" ")
          },
        polarityWarning =
          if (safetyIssues.isNotEmpty()) "Resolve highlighted shorts/warnings before applying real power." else null,
        safetyNote = "Real components vary by ±1–10% tolerance, and breadboard rows add ~2–5 pF stray capacitance and ~0.1 Ω clip resistance.",
      )

    val numberedSteps = steps.mapIndexed { idx, s -> s.copy(stepNumber = idx + 1) }
    val hwNotes =
      listOf(
        "Real resistors (±1–5%) and electrolytic capacitors (±20%) differ slightly from nominal simulated values.",
        "Solderless spring clips introduce ~0.05–0.2 Ω contact resistance and ~2–5 pF inter-row capacitance.",
        "Avoid exceeding 500 mA–1 A through standard 22 AWG breadboard tie strips.",
      )

    return BreadboardWiringGuidePlan(
      steps = numberedSteps,
      unplacedComponentLabels = unplaced.map { it.label },
      stripShortWarnings = stripShorts,
      hardwareNotes = hwNotes,
    )
  }
}
