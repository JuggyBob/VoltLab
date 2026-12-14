package com.example.catalog

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.TroubleDiagnosisOption
import com.example.model.TroubleDifficulty
import com.example.model.TroubleshootingChallenge
import com.example.model.WarningSeverity
import com.example.model.Wire
import kotlin.math.abs
import java.util.Locale

internal object TroubleshootingChallengesPart1 {
  private fun c(
    id: String,
    typeId: String,
    label: String,
    x: Float,
    y: Float,
    rot: Int = 0,
    params: Map<String, String> = emptyMap(),
  ) = PlacedComponent(id = id, typeId = typeId, label = label, x = x, y = y, rotationDeg = rot, params = params)

  private fun w(id: String, c1: String, p1: String, c2: String, p2: String) =
    Wire(id = id, fromComponentId = c1, fromPinId = p1, toComponentId = c2, toPinId = p2)

  val challenges: List<TroubleshootingChallenge> by lazy {
    listOf(
      // --- BEGINNER ---
      TroubleshootingChallenge(
        id = "tb_b1_dim_led",
        title = "Dim LED — Oversized Ballast",
        difficulty = TroubleDifficulty.BEGINNER,
        category = "DC Fundamentals",
        symptomSummary = "The red LED barely glows (~60 µA) even though the 5 V supply is connected.",
        expectedBehavior = "LED should glow brightly with 5 mA to 25 mA forward current.",
        faultedProject = CircuitProject(
          id = "tb_b1_fault",
          name = "Dim LED Lab",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "5")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "47000")),
            c("d1", "led", "LED1", 3f, 0f, rot = 90, params = mapOf("color" to "red")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "d1", "anode"),
            w("w3", "d1", "cathode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_b1_fixed",
          name = "Dim LED Lab",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "5")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "220")),
            c("d1", "led", "LED1", 3f, 0f, rot = 90, params = mapOf("color" to "red")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "d1", "anode"),
            w("w3", "d1", "cathode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Use Ohm's Law: I = (5 V - 1.9 V) / R1.",
          "Inspect R1's resistance — 47 kΩ limits current far below 1 mA.",
          "Set R1 between 150 Ω and 560 Ω (for example 220 Ω or 330 Ω).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "R1 is 47 kΩ — too large, starving LED1 of current", true),
          TroubleDiagnosisOption("o2", "V1 polarity is inverted", false),
          TroubleDiagnosisOption("o3", "Ground symbol is disconnected from V1", false),
        ),
        explanation = "With Vf ≈ 1.9 V, a 47 kΩ resistor gives only ~66 µA. Reducing R1 to 220 Ω yields ~14 mA for bright, safe illumination.",
        verifyFix = { snap, _ ->
          val st = snap.componentStates["d1"]
          val iMa = (st?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && iMa in 5.0..30.0) {
            true to "LED forward current is %.1f mA — bright and within safe rating.".format(Locale.ROOT, iMa)
          } else {
            false to "LED current is %.2f mA (target: 5 mA to 30 mA).".format(Locale.ROOT, iMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val st = snap.componentStates["d1"]
          val iMa = (st?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && iMa in 5.0..30.0
          val fb = if (ok) "LED forward current is %.1f mA — bright and within safe rating." else "LED current is %.2f mA (target: 5 mA to 30 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_b1_dim_led", if (ok) "pass" else "fail", fb, iMa) ?: fb.format(Locale.ROOT, iMa))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_b2_open_wire",
        title = "Dead Lamp — Open Return Loop",
        difficulty = TroubleDifficulty.BEGINNER,
        category = "DC Fundamentals",
        symptomSummary = "A 12 V lamp receives +12 V on pin 1, yet draws 0 A and stays completely dark.",
        expectedBehavior = "Current must return to the source negative terminal so the lamp lights up.",
        faultedProject = CircuitProject(
          id = "tb_b2_fault",
          name = "Open Return Lamp",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "12")),
            c("l1", "lamp", "LP1", 3f, 0f, rot = 90),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "l1", "p1"),
            w("w2", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_b2_fixed",
          name = "Open Return Lamp",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "12")),
            c("l1", "lamp", "LP1", 3f, 0f, rot = 90),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "l1", "p1"),
            w("w2", "v1", "neg", "gnd", "gnd"),
            w("w3", "l1", "p2", "v1", "neg"),
          ),
        ),
        hints = listOf(
          "Look closely at LP1's bottom pin — is the circuit loop closed?",
          "Switch on the Voltage Map overlay: both pins float or show an unconnected terminal warning.",
          "Wire LP1 pin 2 back to V1 negative / GND.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Open circuit: LP1 pin 2 has no return wire to V1 negative / GND", true),
          TroubleDiagnosisOption("o2", "Lamp rated voltage is 240 V", false),
          TroubleDiagnosisOption("o3", "V1 needs to be an AC source", false),
        ),
        explanation = "Current can only flow in a closed loop. Connecting LP1 pin 2 back to the negative terminal completes the circuit.",
        verifyFix = { snap, _ ->
          val st = snap.componentStates["l1"]
          val cur = abs(st?.branchCurrentAmps ?: 0.0)
          if (snap.converged && cur > 0.1 && (st?.illumination ?: 0f) > 0.4f) {
            true to "Closed loop verified — lamp current %.2f A and illuminated.".format(Locale.ROOT, cur)
          } else {
            false to "Lamp current is %.3f A. Ensure a complete return path to V1 negative.".format(Locale.ROOT, cur)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val st = snap.componentStates["l1"]
          val cur = abs(st?.branchCurrentAmps ?: 0.0)
          val ok = snap.converged && cur > 0.1 && (st?.illumination ?: 0f) > 0.4f
          val fb = if (ok) "Closed loop verified — lamp current %.2f A and illuminated." else "Lamp current is %.3f A. Ensure a complete return path to V1 negative."
          ok to (bundle?.challengeVerifyMessage("tb_b2_open_wire", if (ok) "pass" else "fail", fb, cur) ?: fb.format(Locale.ROOT, cur))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_b3_reversed_led",
        title = "Backwards LED Polarity",
        difficulty = TroubleDifficulty.BEGINNER,
        category = "Diodes & LEDs",
        symptomSummary = "With 5 V applied across R1 (220 Ω) and LED1, current reads ~0 mA and LED1 stays off.",
        expectedBehavior = "Forward-biased LED should conduct ~14 mA from Anode (+) to Cathode (-).",
        faultedProject = CircuitProject(
          id = "tb_b3_fault",
          name = "Reversed LED",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "5")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "220")),
            c("d1", "led", "LED1", 3f, 0f, rot = 90, params = mapOf("color" to "green")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "d1", "cathode"),
            w("w3", "d1", "anode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_b3_fixed",
          name = "Reversed LED",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "5")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "220")),
            c("d1", "led", "LED1", 3f, 0f, rot = 90, params = mapOf("color" to "green")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "d1", "anode"),
            w("w3", "d1", "cathode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "An LED is a polarized diode: current enters Anode (A) and leaves Cathode (K).",
          "Use the Voltage Map or pin labels to see that Cathode is tied to the positive resistor side.",
          "Rotate LED1 by 180° (or rewire Anode to R1 and Cathode to GND).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "LED1 is reverse-biased (Cathode wired toward +5 V)", true),
          TroubleDiagnosisOption("o2", "R1 value 220 Ω is too small", false),
          TroubleDiagnosisOption("o3", "The 5 V source cannot forward-bias a green LED", false),
        ),
        explanation = "Diodes block reverse current. Reversing LED1 so its Anode faces the positive supply allows forward conduction.",
        verifyFix = { snap, _ ->
          val st = snap.componentStates["d1"]
          val iMa = (st?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && iMa in 4.0..50.0) {
            true to "LED forward-biased at %.1f mA!".format(Locale.ROOT, iMa)
          } else {
            false to "LED still reverse-biased or over-driven (I = %.2f mA, target 4–50 mA).".format(Locale.ROOT, iMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val st = snap.componentStates["d1"]
          val iMa = (st?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && iMa in 4.0..50.0
          val fb = if (ok) "LED forward-biased at %.1f mA!" else "LED still reverse-biased or open (I = %.2f mA)."
          ok to (bundle?.challengeVerifyMessage("tb_b3_reversed_led", if (ok) "pass" else "fail", fb, iMa) ?: fb.format(Locale.ROOT, iMa))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_b4_missing_gnd",
        title = "Floating Reference — Solver Fails",
        difficulty = TroubleDifficulty.BEGINNER,
        category = "Nodal Analysis",
        symptomSummary = "The 9 V voltage divider cannot solve because the circuit lacks a 0 V reference node.",
        expectedBehavior = "Add a Ground (0 V) reference to V1 negative so node midpoint solves to 6.0 V.",
        faultedProject = CircuitProject(
          id = "tb_b4_fault",
          name = "Floating Divider",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "9")),
            c("r1", "resistor", "R1", 2f, -2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("r2", "resistor", "R2", 2f, 2f, rot = 90, params = mapOf("resistance" to "2000")),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r2", "p2", "v1", "neg"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_b4_fixed",
          name = "Floating Divider",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "9")),
            c("r1", "resistor", "R1", 2f, -2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("r2", "resistor", "R2", 2f, 2f, rot = 90, params = mapOf("resistance" to "2000")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r2", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Every nodal analysis matrix needs a 0 V reference node (Ground).",
          "Place a Ground component from the palette and connect it to V1's negative terminal.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Missing Ground reference node (0 V datum)", true),
          TroubleDiagnosisOption("o2", "R1 and R2 cannot share a node", false),
          TroubleDiagnosisOption("o3", "Voltage divider needs a capacitor", false),
        ),
        explanation = "Voltages are always relative. Adding a Ground symbol defines V = 0 V so MNA can solve unique node potentials.",
        verifyFix = { snap, proj ->
          val hasGnd = proj.components.any { it.typeId == "ground" }
          val noErrorWarn = snap.warnings.none { it.severity == WarningSeverity.ERROR }
          val vR2 = abs(snap.componentStates["r2"]?.voltageDropVolts ?: 0.0)
          if (hasGnd && snap.converged && noErrorWarn && vR2 in 5.8..6.2) {
            true to "Ground connected — midpoint stabilized at %.2f V.".format(Locale.ROOT, vR2)
          } else {
            false to "Circuit still lacks Ground reference or midpoint isn't 6.0 V (got %.2f V).".format(Locale.ROOT, vR2)
          }
        },
        verifyFixLocalized = { snap, proj, bundle ->
          val hasGnd = proj.components.any { it.typeId == "ground" }
          val noErrorWarn = snap.warnings.none { it.severity == WarningSeverity.ERROR }
          val vR2 = abs(snap.componentStates["r2"]?.voltageDropVolts ?: 0.0)
          val ok = hasGnd && snap.converged && noErrorWarn && vR2 in 5.8..6.2
          val fb = if (ok) "Ground connected — midpoint stabilized at %.2f V." else "Circuit still lacks Ground reference or midpoint isn't 6.0 V (got %.2f V)."
          ok to (bundle?.challengeVerifyMessage("tb_b4_missing_gnd", if (ok) "pass" else "fail", fb, vR2) ?: fb.format(Locale.ROOT, vR2))
        },
      ),

      // --- ELEMENTARY ---
      TroubleshootingChallenge(
        id = "tb_e1_low_source",
        title = "Underpowered 12 V Lamp",
        difficulty = TroubleDifficulty.ELEMENTARY,
        category = "Power & Loads",
        symptomSummary = "The 12 V incandescent lamp glows barely orange at < 5% brightness.",
        expectedBehavior = "Increase source voltage to match the 12 V lamp rating (> 70% illumination).",
        faultedProject = CircuitProject(
          id = "tb_e1_fault",
          name = "Low Supply Lamp",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "2.0")),
            c("l1", "lamp", "LP1", 3f, 0f, rot = 90, params = mapOf("ratedV" to "12.0", "ratedW" to "3.0")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "l1", "p1"),
            w("w2", "l1", "p2", "v1", "neg"),
            w("w3", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_e1_fixed",
          name = "Low Supply Lamp",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "12.0")),
            c("l1", "lamp", "LP1", 3f, 0f, rot = 90, params = mapOf("ratedV" to "12.0", "ratedW" to "3.0")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "l1", "p1"),
            w("w2", "l1", "p2", "v1", "neg"),
            w("w3", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Measure the voltage across LP1 using the Bench DMM.",
          "Power scales as V²/R — at 2 V, a 12 V lamp receives under 3% of its rated power!",
          "Edit V1 to 11 V – 12 V.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "V1 is set to 2.0 V instead of the lamp's 12 V supply", true),
          TroubleDiagnosisOption("o2", "Lamp pins are wired backwards", false),
          TroubleDiagnosisOption("o3", "Ground should be connected to positive rail", false),
        ),
        explanation = "Since P = V²/R, running a 12 V lamp at 2 V delivers only (2/12)² = 2.8% of rated power. Restoring V1 to 12 V gives full brightness.",
        verifyFix = { snap, _ ->
          val illum = snap.componentStates["l1"]?.illumination ?: 0f
          if (snap.converged && illum >= 0.7f) {
            true to "Lamp operating brightly (illumination ${(illum * 100).toInt()}%)."
          } else {
            false to "Lamp brightness is ${(illum * 100).toInt()}% (target: ≥ 70%)."
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val illum = snap.componentStates["l1"]?.illumination ?: 0f
          val pct = (illum * 100).toInt()
          val ok = snap.converged && illum >= 0.7f
          val fb = if (ok) "Lamp operating brightly (illumination %d%%)." else "Lamp brightness is %d%% (target: ≥ 70%%)."
          ok to (bundle?.challengeVerifyMessage("tb_e1_low_source", if (ok) "pass" else "fail", fb, pct) ?: fb.format(Locale.ROOT, pct))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_e2_blown_fuse",
        title = "Tripped 1 A Protection Fuse",
        difficulty = TroubleDifficulty.ELEMENTARY,
        category = "Protection & Overcurrent",
        symptomSummary = "Fuse F1 blew open and load R_load gets 0 V because a 2 Ω fault load drew 6 A on 12 V.",
        expectedBehavior = "Raise R_load to ≥ 20 Ω AND reset fuse F1 (blown = false) so current stays safely below 1 A.",
        faultedProject = CircuitProject(
          id = "tb_e2_fault",
          name = "Blown Fuse Circuit",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("f1", "fuse", "F1", -1f, -3f, params = mapOf("ratedCurrent" to "1.0", "blown" to "true")),
            c("r1", "resistor", "R_load", 4f, 0f, rot = 90, params = mapOf("resistance" to "2.0")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "f1", "p1"),
            w("w2", "f1", "p2", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_e2_fixed",
          name = "Blown Fuse Circuit",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("f1", "fuse", "F1", -1f, -3f, params = mapOf("ratedCurrent" to "1.0", "blown" to "false")),
            c("r1", "resistor", "R_load", 4f, 0f, rot = 90, params = mapOf("resistance" to "24.0")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "f1", "p1"),
            w("w2", "f1", "p2", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Fixing just the fuse without fixing the 2 Ω overload will immediately blow it again (12 V / 2 Ω = 6 A > 1 A).",
          "Set R_load ≥ 15 Ω (e.g. 24 Ω) first, then open F1 properties and set Blown = false.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "R_load (2 Ω) overloaded the 1 A fuse — fix load resistance and reset F1", true),
          TroubleDiagnosisOption("o2", "12 V is too low to pass through a fuse", false),
          TroubleDiagnosisOption("o3", "Fuse must be wired in parallel with R_load", false),
        ),
        explanation = "Safety devices blow to protect wiring from faults. Always clear the excessive load (R ≥ 15 Ω for < 0.8 A) before replacing/resetting the fuse.",
        verifyFix = { snap, _ ->
          val fuse = snap.componentStates["f1"]
          val rLoad = snap.componentStates["r1"]
          val cur = abs(rLoad?.branchCurrentAmps ?: 0.0)
          if (snap.converged && fuse?.blown == false && cur in 0.05..0.95) {
            true to "Fuse intact! Safe load current %.2f A.".format(Locale.ROOT, cur)
          } else {
            false to "Fuse blown=${fuse?.blown}, load current=%.2f A (target: intact and < 0.95 A).".format(Locale.ROOT, cur)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val fuse = snap.componentStates["f1"]
          val rLoad = snap.componentStates["r1"]
          val cur = abs(rLoad?.branchCurrentAmps ?: 0.0)
          val ok = snap.converged && fuse?.blown == false && cur in 0.05..0.95
          if (ok) {
            val fb = "Fuse intact! Safe load current %.2f A."
            true to (bundle?.challengeVerifyMessage("tb_e2_blown_fuse", "pass", fb, cur) ?: fb.format(Locale.ROOT, cur))
          } else {
            val fb = "Fuse blown=%s, load current=%.2f A (target: intact and < 0.95 A)."
            false to (bundle?.challengeVerifyMessage("tb_e2_blown_fuse", "fail", fb, fuse?.blown.toString(), cur)
              ?: fb.format(Locale.ROOT, fuse?.blown.toString(), cur))
          }
        },
      ),

      TroubleshootingChallenge(
        id = "tb_e3_wrong_divider",
        title = "Divider Producing 1 V Instead of 5 V",
        difficulty = TroubleDifficulty.ELEMENTARY,
        category = "Voltage Dividers",
        symptomSummary = "A 10 V divider outputs only 1.0 V across R2 instead of the required 5.0 V reference.",
        expectedBehavior = "Adjust R1 and R2 so V(R2) equals 5.0 V ± 0.25 V.",
        faultedProject = CircuitProject(
          id = "tb_e3_fault",
          name = "5V Reference Divider",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "10")),
            c("r1", "resistor", "R1", 2f, -2f, rot = 90, params = mapOf("resistance" to "9000")),
            c("r2", "resistor", "R2", 2f, 2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r2", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_e3_fixed",
          name = "5V Reference Divider",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "10")),
            c("r1", "resistor", "R1", 2f, -2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("r2", "resistor", "R2", 2f, 2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r2", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Vout = Vin · R2 / (R1 + R2).",
          "Currently R1 = 9 kΩ and R2 = 1 kΩ gives 10 V × 1/10 = 1.0 V.",
          "Make R1 equal to R2 (e.g., both 1 kΩ).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Resistor ratio is 9:1 instead of 1:1 (R1 = 9 kΩ vs R2 = 1 kΩ)", true),
          TroubleDiagnosisOption("o2", "R2 is shorted to ground", false),
          TroubleDiagnosisOption("o3", "10 V source is dropping out", false),
        ),
        explanation = "To divide 10 V evenly to 5.0 V, the upper and lower divider resistors must match (R1 = R2).",
        verifyFix = { snap, _ ->
          val vR2 = abs(snap.componentStates["r2"]?.voltageDropVolts ?: 0.0)
          if (snap.converged && vR2 in 4.75..5.25) {
            true to "Midpoint voltage is %.2f V — right on target!".format(Locale.ROOT, vR2)
          } else {
            false to "Midpoint voltage is %.2f V (target: 4.75 V – 5.25 V).".format(Locale.ROOT, vR2)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vR2 = abs(snap.componentStates["r2"]?.voltageDropVolts ?: 0.0)
          val ok = snap.converged && vR2 in 4.75..5.25
          val fb = if (ok) "Midpoint voltage is %.2f V — right on target!" else "Midpoint voltage is %.2f V (target: 4.75 V – 5.25 V)."
          ok to (bundle?.challengeVerifyMessage("tb_e3_wrong_divider", if (ok) "pass" else "fail", fb, vR2) ?: fb.format(Locale.ROOT, vR2))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_e4_reversed_diode",
        title = "Blocked Rectifier Stage",
        difficulty = TroubleDifficulty.ELEMENTARY,
        category = "Diodes & Rectifiers",
        symptomSummary = "The 9 V DC power feed passes through rectifier D1 into 1 kΩ load RL, yet RL reads 0 V.",
        expectedBehavior = "Forward-biased D1 delivers ~8.3 V (> 7.5 V) across RL.",
        faultedProject = CircuitProject(
          id = "tb_e4_fault",
          name = "Blocked Diode Stage",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9")),
            c("d1", "rectifier_diode", "D1", -1f, -3f),
            c("r1", "resistor", "RL", 4f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "d1", "cathode"),
            w("w2", "d1", "anode", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_e4_fixed",
          name = "Blocked Diode Stage",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9")),
            c("d1", "rectifier_diode", "D1", -1f, -3f),
            c("r1", "resistor", "RL", 4f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "d1", "anode"),
            w("w2", "d1", "cathode", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Inspect the cathode/anode orientation on D1.",
          "Right now Cathode faces +9 V, so the protection diode blocks all forward current.",
          "Rewire D1 with Anode to V1(+) and Cathode to RL.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Rectifier diode D1 is installed backwards (reverse-biased)", true),
          TroubleDiagnosisOption("o2", "RL 1 kΩ is open-circuit", false),
          TroubleDiagnosisOption("o3", "A rectifier requires a capacitor to conduct DC", false),
        ),
        explanation = "Series reverse-polarity protection diodes only conduct when Anode is positive relative to Cathode, dropping ~0.7 V.",
        verifyFix = { snap, _ ->
          val vLoad = abs(snap.componentStates["r1"]?.voltageDropVolts ?: 0.0)
          if (snap.converged && vLoad >= 7.5) {
            true to "Load energized at %.2f V across RL!".format(Locale.ROOT, vLoad)
          } else {
            false to "Load voltage is %.2f V (target: ≥ 7.5 V).".format(Locale.ROOT, vLoad)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vLoad = abs(snap.componentStates["r1"]?.voltageDropVolts ?: 0.0)
          val ok = snap.converged && vLoad >= 7.5
          val fb = if (ok) "Load energized at %.2f V across RL!" else "Load voltage is %.2f V (target: ≥ 7.5 V)."
          ok to (bundle?.challengeVerifyMessage("tb_e4_reversed_diode", if (ok) "pass" else "fail", fb, vLoad) ?: fb.format(Locale.ROOT, vLoad))
        },
      ),
    )
  }
}
