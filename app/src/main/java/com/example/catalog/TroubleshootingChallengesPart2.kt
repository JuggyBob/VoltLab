package com.example.catalog

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.TroubleDiagnosisOption
import com.example.model.TroubleDifficulty
import com.example.model.TroubleshootingChallenge
import com.example.model.Wire
import kotlin.math.abs
import java.util.Locale

internal object TroubleshootingChallengesPart2 {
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
      // --- INTERMEDIATE ---
      TroubleshootingChallenge(
        id = "tb_i1_npn_cutoff",
        title = "Cut-Off NPN Transistor Stage",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "Transistors",
        symptomSummary = "Q1 collector current stays ~0 mA so collector load Rc never energizes.",
        expectedBehavior = "Bias Rb from +9 V so Q1 enters saturation/active conduction (Ic ≥ 15 mA).",
        faultedProject = CircuitProject(
          id = "tb_i1_fault",
          name = "NPN Cutoff Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9")),
            c("rc", "resistor", "Rc", 3f, -4f, rot = 90, params = mapOf("resistance" to "220")),
            c("rb", "resistor", "Rb", -1f, 0f, params = mapOf("resistance" to "4700")),
            c("q1", "npn_bjt", "Q1", 3f, 0f, params = mapOf("beta" to "150")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "rc", "p1"),
            w("w2", "rc", "p2", "q1", "c"),
            w("w3", "rb", "p2", "q1", "b"),
            w("w4", "rb", "p1", "v1", "neg"),
            w("w5", "q1", "e", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i1_fixed",
          name = "NPN Cutoff Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9")),
            c("rc", "resistor", "Rc", 3f, -4f, rot = 90, params = mapOf("resistance" to "220")),
            c("rb", "resistor", "Rb", -1f, 0f, params = mapOf("resistance" to "4700")),
            c("q1", "npn_bjt", "Q1", 3f, 0f, params = mapOf("beta" to "150")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "rc", "p1"),
            w("w2", "rc", "p2", "q1", "c"),
            w("w3", "rb", "p2", "q1", "b"),
            w("w4", "rb", "p1", "v1", "pos"),
            w("w5", "q1", "e", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "An NPN transistor needs Vbe ≈ 0.7 V to forward-bias the base-emitter junction.",
          "Trace where the left pin (p1) of base resistor Rb is connected.",
          "Delete the wire from Rb p1 to GND and connect Rb p1 to V1(+) instead.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Base resistor Rb is tied to GND instead of +9 V, keeping Vbe = 0 V", true),
          TroubleDiagnosisOption("o2", "Rc = 220 Ω is too high for 9 V", false),
          TroubleDiagnosisOption("o3", "Emitter should be left floating", false),
        ),
        explanation = "Tying Rb to GND clamps Vbe = 0 V, keeping Q1 in cutoff. Rewiring Rb to +9 V injects ~1.76 mA base current and turns Q1 fully on.",
        verifyFix = { snap, _ ->
          val icMa = abs(snap.componentStates["rc"]?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && icMa >= 15.0) {
            true to "NPN conducting strongly: Ic = %.1f mA!".format(Locale.ROOT, icMa)
          } else {
            false to "Collector load current is %.2f mA (target: ≥ 15 mA).".format(Locale.ROOT, icMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val icMa = abs(snap.componentStates["rc"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && icMa >= 15.0
          val fb = if (ok) "NPN conducting strongly: Ic = %.1f mA!" else "Collector load current is %.2f mA (target: ≥ 15 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_i1_npn_cutoff", if (ok) "pass" else "fail", fb, icMa) ?: fb.format(Locale.ROOT, icMa))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_i2_nmos_gate",
        title = "NMOS Stuck Below Threshold",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "MOSFETs",
        symptomSummary = "Power NMOS M1 fails to switch the 12 V / 100 Ω drain load (Id ≈ 0 mA).",
        expectedBehavior = "Drive gate voltage Vg above Vth (2.5 V) so M1 conducts ≥ 40 mA.",
        faultedProject = CircuitProject(
          id = "tb_i2_fault",
          name = "NMOS Gate Drive",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vdd", "dc_voltage_source", "VDD", -7f, -2f, params = mapOf("voltage" to "12")),
            c("vg", "dc_voltage_source", "Vg", -3f, 2f, params = mapOf("voltage" to "1.0")),
            c("rd", "resistor", "Rd", 4f, -4f, rot = 90, params = mapOf("resistance" to "100")),
            c("m1", "nmos", "M1", 4f, 1f, params = mapOf("vth" to "2.5", "kp" to "0.5")),
            c("gnd", "ground", "GND", -7f, 6f),
          ),
          wires = listOf(
            w("w1", "vdd", "pos", "rd", "p1"),
            w("w2", "rd", "p2", "m1", "d"),
            w("w3", "vg", "pos", "m1", "g"),
            w("w4", "m1", "s", "gnd", "gnd"),
            w("w5", "vdd", "neg", "gnd", "gnd"),
            w("w6", "vg", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i2_fixed",
          name = "NMOS Gate Drive",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vdd", "dc_voltage_source", "VDD", -7f, -2f, params = mapOf("voltage" to "12")),
            c("vg", "dc_voltage_source", "Vg", -3f, 2f, params = mapOf("voltage" to "6.0")),
            c("rd", "resistor", "Rd", 4f, -4f, rot = 90, params = mapOf("resistance" to "100")),
            c("m1", "nmos", "M1", 4f, 1f, params = mapOf("vth" to "2.5", "kp" to "0.5")),
            c("gnd", "ground", "GND", -7f, 6f),
          ),
          wires = listOf(
            w("w1", "vdd", "pos", "rd", "p1"),
            w("w2", "rd", "p2", "m1", "d"),
            w("w3", "vg", "pos", "m1", "g"),
            w("w4", "m1", "s", "gnd", "gnd"),
            w("w5", "vdd", "neg", "gnd", "gnd"),
            w("w6", "vg", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Inspect M1's threshold voltage Vth in the Property Inspector.",
          "With Vg = 1.0 V and Vth = 2.5 V, Vgs < Vth keeps the channel pinched off.",
          "Increase Vg to at least 5.0 V (e.g., 6 V or 10 V).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Gate drive Vg (1.0 V) is below M1's 2.5 V threshold Vth", true),
          TroubleDiagnosisOption("o2", "Source must be connected to +12 V", false),
          TroubleDiagnosisOption("o3", "Rd (100 Ω) blocks gate current", false),
        ),
        explanation = "An enhancement NMOS requires Vgs > Vth to form an inversion channel. Raising Vg to 6 V drives M1 cleanly into conduction.",
        verifyFix = { snap, _ ->
          val idMa = abs(snap.componentStates["rd"]?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && idMa in 40.0..250.0) {
            true to "NMOS channel conducting: Id = %.1f mA!".format(Locale.ROOT, idMa)
          } else {
            false to "Drain current is %.2f mA (target: 40–250 mA).".format(Locale.ROOT, idMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val idMa = abs(snap.componentStates["rd"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && idMa in 40.0..250.0
          val fb = if (ok) "NMOS channel conducting: Id = %.1f mA!" else "Drain current is %.2f mA (target: ≥ 40 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_i2_nmos_gate", if (ok) "pass" else "fail", fb, idMa) ?: fb.format(Locale.ROOT, idMa))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_i3_opamp_rail",
        title = "Op-Amp Latched to Saturation Rail",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "Op-Amps & Feedback",
        symptomSummary = "Designed as a 3x non-inverting amplifier (Vin = 2 V -> Vout = 6 V), U1 snaps straight to the rail!",
        expectedBehavior = "Restore negative feedback so U1 amplifies Vin = 2 V to 6.0 V (±0.5 V).",
        faultedProject = CircuitProject(
          id = "tb_i3_fault",
          name = "Op-Amp Feedback Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vin", "dc_voltage_source", "Vin", -6f, -1f, params = mapOf("voltage" to "2.0")),
            c("u1", "opamp", "U1", 1f, 0f),
            c("rf", "resistor", "Rf", 4f, 4f, params = mapOf("resistance" to "2000")),
            c("rg", "resistor", "Rg", -2f, 4f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            // Fault: positive feedback! Vin on in_n and divider on in_p
            w("w1", "vin", "pos", "u1", "in_n"),
            w("w2", "u1", "out", "rf", "p2"),
            w("w3", "rf", "p1", "rg", "p1"),
            w("w4", "rg", "p1", "u1", "in_p"),
            w("w5", "rg", "p2", "gnd", "gnd"),
            w("w6", "vin", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i3_fixed",
          name = "Op-Amp Feedback Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vin", "dc_voltage_source", "Vin", -6f, -1f, params = mapOf("voltage" to "2.0")),
            c("u1", "opamp", "U1", 1f, 0f),
            c("rf", "resistor", "Rf", 4f, 4f, params = mapOf("resistance" to "2000")),
            c("rg", "resistor", "Rg", -2f, 4f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "vin", "pos", "u1", "in_p"),
            w("w2", "u1", "out", "rf", "p2"),
            w("w3", "rf", "p1", "rg", "p1"),
            w("w4", "rg", "p1", "u1", "in_n"),
            w("w5", "rg", "p2", "gnd", "gnd"),
            w("w6", "vin", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Linear amplification requires NEGATIVE feedback to the inverting (-) input.",
          "Right now Rf/Rg feeds back into in_p (+) instead of in_n (-), creating a bistable latch!",
          "Swap the wires on U1's inputs: send Vin to in_p (+) and the Rf/Rg junction to in_n (-).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "U1 inputs are swapped — positive feedback latches output to the rail", true),
          TroubleDiagnosisOption("o2", "Rf should be 0 Ω", false),
          TroubleDiagnosisOption("o3", "Vin (2 V) exceeds the ±12 V supply rails", false),
        ),
        explanation = "Feedback must go to the inverting (-) terminal for stability. Putting Rf/Rg on in_n and Vin on in_p yields Vout = 2 V × (1 + 2k/1k) = 6.0 V.",
        verifyFix = { snap, _ ->
          val vOut = snap.pinStates["u1" to "out"]?.voltage ?: 0.0
          if (snap.converged && vOut in 5.5..6.5) {
            true to "Linear gain restored: V(out) = %.2f V (3.0× Vin).".format(Locale.ROOT, vOut)
          } else {
            false to "U1 output is %.2f V (target: 5.5 V – 6.5 V).".format(Locale.ROOT, vOut)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vOut = snap.pinStates["u1" to "out"]?.voltage ?: 0.0
          val ok = snap.converged && vOut in 5.5..6.5
          val fb = if (ok) "Linear gain restored: V(out) = %.2f V (3.0× Vin)." else "U1 output is %.2f V (target: 5.5 V – 6.5 V)."
          ok to (bundle?.challengeVerifyMessage("tb_i3_opamp_rail", if (ok) "pass" else "fail", fb, vOut) ?: fb.format(Locale.ROOT, vOut))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_i4_rc_cutoff",
        title = "Over-Filtered Audio Low-Pass",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "AC & Filters",
        symptomSummary = "This RC low-pass filter attenuates a 1 kHz signal below -30 dB instead of passing it!",
        expectedBehavior = "Tune R1 or C1 so the 1 kHz AC sweep passband magnitude is > -3.5 dB.",
        faultedProject = CircuitProject(
          id = "tb_i4_fault",
          name = "RC Cutoff Tune",
          simulationSettings = SimulationSettings(
            analysisMode = AnalysisMode.AC_SWEEP,
            acStartHz = 10.0,
            acStopHz = 100000.0,
            acPointsPerDecade = 12,
          ),
          components = listOf(
            c("v1", "ac_voltage_source", "Vac", -5f, 0f, params = mapOf("amplitude" to "1.0", "frequency" to "1000")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "100000")),
            c("c1", "capacitor", "C1", 3f, 0f, rot = 90, params = mapOf("capacitance" to "1e-6")),
            c("vp", "voltage_probe", "Vout", 6f, -3f),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "c1", "p1"),
            w("w3", "c1", "p1", "vp", "p"),
            w("w4", "c1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i4_fixed",
          name = "RC Cutoff Tune",
          simulationSettings = SimulationSettings(
            analysisMode = AnalysisMode.AC_SWEEP,
            acStartHz = 10.0,
            acStopHz = 100000.0,
            acPointsPerDecade = 12,
          ),
          components = listOf(
            c("v1", "ac_voltage_source", "Vac", -5f, 0f, params = mapOf("amplitude" to "1.0", "frequency" to "1000")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "100")),
            c("c1", "capacitor", "C1", 3f, 0f, rot = 90, params = mapOf("capacitance" to "1e-6")),
            c("vp", "voltage_probe", "Vout", 6f, -3f),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "c1", "p1"),
            w("w3", "c1", "p1", "vp", "p"),
            w("w4", "c1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Cutoff frequency is fc = 1 / (2π · R · C).",
          "With R1 = 100 kΩ and C1 = 1 µF, fc = 1.6 Hz — crushing 1 kHz audio!",
          "Reduce R1 to ≤ 150 Ω (or C1 to ≤ 1 nF) so fc sits above 1 kHz.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "RC time constant is far too large (fc ≈ 1.6 Hz instead of > 1 kHz)", true),
          TroubleDiagnosisOption("o2", "Voltage probe loads down the output node", false),
          TroubleDiagnosisOption("o3", "Capacitor blocks AC signals to ground", false),
        ),
        explanation = "Lowering R1 from 100 kΩ to 100 Ω raises fc from 1.59 Hz to 1.59 kHz, passing 1 kHz at ~ -1.4 dB.",
        verifyFix = { snap, _ ->
          val pts = snap.acSweepPoints.filter { it.frequencyHz in 800.0..1250.0 }
          val target = pts.minByOrNull { abs(it.frequencyHz - 1000.0) }
          val db1k = target?.magnitudeDb ?: -99.0
          if (snap.converged && target != null && db1k >= -3.5) {
            true to "1 kHz response is %.2f dB — crisp passband!".format(Locale.ROOT, db1k)
          } else {
            false to "1 kHz AC gain is %.1f dB (target: ≥ -3.5 dB). Run AC Sweep to inspect Bode curve.".format(Locale.ROOT, db1k)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val pts = snap.acSweepPoints.filter { it.frequencyHz in 800.0..1250.0 }
          val target = pts.minByOrNull { abs(it.frequencyHz - 1000.0) }
          val db1k = target?.magnitudeDb ?: -99.0
          val ok = snap.converged && target != null && db1k >= -3.5
          val fb = if (ok) "1 kHz response is %.2f dB — crisp passband!" else "1 kHz AC gain is %.1f dB (target: ≥ -3.5 dB). Run AC Sweep to inspect Bode curve."
          ok to (bundle?.challengeVerifyMessage("tb_i4_rc_cutoff", if (ok) "pass" else "fail", fb, db1k) ?: fb.format(Locale.ROOT, db1k))
        },
      ),

      // --- ADVANCED ---
      TroubleshootingChallenge(
        id = "tb_a1_thermal_overload",
        title = "Overheating 24 V Bleeder Resistor",
        difficulty = TroubleDifficulty.ADVANCED,
        category = "Thermal & Power",
        symptomSummary = "Resistor R1 across 24 V dissipates nearly 58 W, glowing red-hot in the Power overlay!",
        expectedBehavior = "Keep load current ≥ 15 mA while bringing R1 power dissipation down to ≤ 2.5 W.",
        faultedProject = CircuitProject(
          id = "tb_a1_fault",
          name = "24V Thermal Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "24")),
            c("r1", "resistor", "R1", 3f, 0f, rot = 90, params = mapOf("resistance" to "10")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "v1", "neg"),
            w("w3", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_a1_fixed",
          name = "24V Thermal Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "24")),
            c("r1", "resistor", "R1", 3f, 0f, rot = 90, params = mapOf("resistance" to "470")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "v1", "neg"),
            w("w3", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Power P = V² / R. At 24 V, R = 10 Ω gives P = 576 / 10 = 57.6 W!",
          "Solve R_min = 24² / 2.5 = 230.4 Ω, while R_max = 24 / 0.015 = 1600 Ω.",
          "Set R1 between 240 Ω and 1.5 kΩ (e.g., 470 Ω gives 1.23 W at 51 mA).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "R1 = 10 Ω draws 2.4 A at 24 V (57.6 W) — severe thermal overload", true),
          TroubleDiagnosisOption("o2", "24 V cannot be used with DC resistors", false),
          TroubleDiagnosisOption("o3", "Ground node is absorbing excess power", false),
        ),
        explanation = "Selecting R1 = 470 Ω satisfies both constraints: P = 24² / 470 = 1.23 W (safe) and I = 51.1 mA (≥ 15 mA).",
        verifyFix = { snap, _ ->
          val st = snap.componentStates["r1"]
          val pW = abs(st?.powerWatts ?: 0.0)
          val iA = abs(st?.branchCurrentAmps ?: 0.0)
          if (snap.converged && pW <= 2.5 && iA >= 0.015) {
            true to "Safe thermal margin: %.2f W at %.1f mA.".format(Locale.ROOT, pW, iA * 1000.0)
          } else {
            false to "Power=%.2f W (target ≤ 2.5 W), Current=%.1f mA (target ≥ 15 mA).".format(Locale.ROOT, pW, iA * 1000.0)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val st = snap.componentStates["r1"]
          val pW = abs(st?.powerWatts ?: 0.0)
          val iA = abs(st?.branchCurrentAmps ?: 0.0)
          val ok = snap.converged && pW <= 2.5 && iA >= 0.015
          val fb = if (ok) "Safe thermal margin: %.2f W at %.1f mA." else "Power=%.2f W (target ≤ 2.5 W), Current=%.1f mA (target ≥ 15 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_a1_thermal_overload", if (ok) "pass" else "fail", fb, pW, iA * 1000.0) ?: fb.format(Locale.ROOT, pW, iA * 1000.0))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_a2_vreg_dropout",
        title = "7805 Linear Regulator Dropout",
        difficulty = TroubleDifficulty.ADVANCED,
        category = "Power Regulation",
        symptomSummary = "The 7805 5 V regulator only outputs 3.7 V to the 1 kΩ load instead of a rock-solid 5.0 V.",
        expectedBehavior = "Provide sufficient input headroom (Vin ≥ Vout + Vdropout) so RL gets 4.8 V – 5.2 V.",
        faultedProject = CircuitProject(
          id = "tb_a2_fault",
          name = "7805 Dropout",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "Vin", -6f, 0f, params = mapOf("voltage" to "5.5")),
            c("u1", "vreg_7805", "U_7805", 0f, 0f, params = mapOf("vOut" to "5.0", "dropout" to "1.8")),
            c("r1", "resistor", "RL", 5f, 1f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "u1", "vin"),
            w("w2", "u1", "vout", "r1", "p1"),
            w("w3", "u1", "gnd", "gnd", "gnd"),
            w("w4", "r1", "p2", "gnd", "gnd"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_a2_fixed",
          name = "7805 Dropout",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "Vin", -6f, 0f, params = mapOf("voltage" to "9.0")),
            c("u1", "vreg_7805", "U_7805", 0f, 0f, params = mapOf("vOut" to "5.0", "dropout" to "1.8")),
            c("r1", "resistor", "RL", 5f, 1f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "u1", "vin"),
            w("w2", "u1", "vout", "r1", "p1"),
            w("w3", "u1", "gnd", "gnd", "gnd"),
            w("w4", "r1", "p2", "gnd", "gnd"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Linear regulators need Vin ≥ Vout + Vdropout to maintain regulation.",
          "With Vout = 5.0 V and dropout = 1.8 V, minimum Vin is 6.8 V (currently only 5.5 V!).",
          "Increase Vin to 8 V – 12 V (e.g., 9.0 V).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Input voltage 5.5 V violates 7805's 1.8 V dropout headroom", true),
          TroubleDiagnosisOption("o2", "RL (1 kΩ) draws more current than 7805 can supply", false),
          TroubleDiagnosisOption("o3", "U_7805 GND pin must connect to Vout", false),
        ),
        explanation = "7805 drops ~1.8 V across its internal pass transistor, so Vin = 5.5 V can only output 3.7 V. Supplying 9 V restores clean 5.0 V regulation.",
        verifyFix = { snap, _ ->
          val vLoad = abs(snap.componentStates["r1"]?.voltageDropVolts ?: 0.0)
          if (snap.converged && vLoad in 4.8..5.2) {
            true to "Regulator locked at %.2f V across RL!".format(Locale.ROOT, vLoad)
          } else {
            false to "Load voltage is %.2f V (target: 4.80 V – 5.20 V).".format(Locale.ROOT, vLoad)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vLoad = abs(snap.componentStates["r1"]?.voltageDropVolts ?: 0.0)
          val ok = snap.converged && vLoad in 4.8..5.2
          val fb = if (ok) "Regulator locked at %.2f V across RL!" else "Load voltage is %.2f V (target: 4.80 V – 5.20 V)."
          ok to (bundle?.challengeVerifyMessage("tb_a2_vreg_dropout", if (ok) "pass" else "fail", fb, vLoad) ?: fb.format(Locale.ROOT, vLoad))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_a3_comparator_threshold",
        title = "Inverted Comparator Trip Threshold",
        difficulty = TroubleDifficulty.ADVANCED,
        category = "Comparators",
        symptomSummary = "Alert comparator CMP1 output stays stuck at 0 V despite sensor level exceeding 3.0 V.",
        expectedBehavior = "Rewire inputs or adjust threshold so V(in+) > V(in-) and CMP1 outputs ≥ 4.0 V.",
        faultedProject = CircuitProject(
          id = "tb_a3_fault",
          name = "Comparator Threshold",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vcc", "dc_voltage_source", "VCC", -7f, -4f, params = mapOf("voltage" to "5.0")),
            c("vsens", "dc_voltage_source", "Vsens", -7f, 0f, params = mapOf("voltage" to "4.0")),
            c("vref", "dc_voltage_source", "Vref", -7f, 4f, params = mapOf("voltage" to "3.0")),
            c("cmp", "comparator", "CMP1", 1f, 0f, params = mapOf("vHigh" to "5.0")),
            c("rpu", "resistor", "R_pull", 4f, -4f, rot = 90, params = mapOf("resistance" to "1000")),
            c("rl", "resistor", "R_out", 6f, 2f, rot = 90, params = mapOf("resistance" to "10000")),
            c("gnd", "ground", "GND", 0f, 6f),
          ),
          wires = listOf(
            w("w1", "vcc", "pos", "cmp", "vcc"),
            // Fault: Vref (3V) is on in_p, Vsens (4V) is on in_n -> V+ < V- -> OUT = 0 V!
            w("w2", "vref", "pos", "cmp", "in_p"),
            w("w3", "vsens", "pos", "cmp", "in_n"),
            w("w4", "cmp", "out", "rl", "p1"),
            w("w5", "rl", "p2", "gnd", "gnd"),
            w("w6", "cmp", "gnd", "gnd", "gnd"),
            w("w7", "vcc", "neg", "gnd", "gnd"),
            w("w8", "vsens", "neg", "gnd", "gnd"),
            w("w9", "vref", "neg", "gnd", "gnd"),
            w("w10", "vcc", "pos", "rpu", "p1"),
            w("w11", "rpu", "p2", "cmp", "out"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_a3_fixed",
          name = "Comparator Threshold",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vcc", "dc_voltage_source", "VCC", -7f, -4f, params = mapOf("voltage" to "5.0")),
            c("vsens", "dc_voltage_source", "Vsens", -7f, 0f, params = mapOf("voltage" to "4.0")),
            c("vref", "dc_voltage_source", "Vref", -7f, 4f, params = mapOf("voltage" to "3.0")),
            c("cmp", "comparator", "CMP1", 1f, 0f, params = mapOf("vHigh" to "5.0")),
            c("rpu", "resistor", "R_pull", 4f, -4f, rot = 90, params = mapOf("resistance" to "1000")),
            c("rl", "resistor", "R_out", 6f, 2f, rot = 90, params = mapOf("resistance" to "10000")),
            c("gnd", "ground", "GND", 0f, 6f),
          ),
          wires = listOf(
            w("w1", "vcc", "pos", "cmp", "vcc"),
            w("w2", "vsens", "pos", "cmp", "in_p"),
            w("w3", "vref", "pos", "cmp", "in_n"),
            w("w4", "cmp", "out", "rl", "p1"),
            w("w5", "rl", "p2", "gnd", "gnd"),
            w("w6", "cmp", "gnd", "gnd", "gnd"),
            w("w7", "vcc", "neg", "gnd", "gnd"),
            w("w8", "vsens", "neg", "gnd", "gnd"),
            w("w9", "vref", "neg", "gnd", "gnd"),
            w("w10", "vcc", "pos", "rpu", "p1"),
            w("w11", "rpu", "p2", "cmp", "out"),
          ),
        ),
        hints = listOf(
          "A comparator outputs HIGH when V(in_p) > V(in_n).",
          "Check which source feeds in_p vs in_n: Vsens (4 V) is wired to in_n, and Vref (3 V) to in_p.",
          "Swap Vsens and Vref connections so Vsens drives in_p (+) and Vref drives in_n (-).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Vsens and Vref are swapped on CMP1's inputs (active-low instead of active-high)", true),
          TroubleDiagnosisOption("o2", "R_out pulls output down to ground too strongly", false),
          TroubleDiagnosisOption("o3", "VCC needs to be 12 V for comparator operation", false),
        ),
        explanation = "Wiring Vsens (4 V) to in_p and Vref (3 V) to in_n makes V+ > V- whenever Vsens exceeds 3 V, driving CMP1 output high (~5 V).",
        verifyFix = { snap, _ ->
          val vOut = snap.pinStates["cmp" to "out"]?.voltage ?: 0.0
          if (snap.converged && vOut in 4.0..5.5) {
            true to "Comparator triggered HIGH at %.2f V!".format(Locale.ROOT, vOut)
          } else {
            false to "Comparator output is %.2f V (target: 4.0 V – 5.5 V).".format(Locale.ROOT, vOut)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vOut = snap.pinStates["cmp" to "out"]?.voltage ?: 0.0
          val ok = snap.converged && vOut in 4.0..5.5
          val fb = if (ok) "Comparator triggered HIGH at %.2f V!" else "Comparator output is %.2f V (target: ≥ 4.0 V)."
          ok to (bundle?.challengeVerifyMessage("tb_a3_comparator_threshold", if (ok) "pass" else "fail", fb, vOut) ?: fb.format(Locale.ROOT, vOut))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_a4_zener_overload",
        title = "Burned-Out 5.1 V Zener Shunt",
        difficulty = TroubleDifficulty.ADVANCED,
        category = "Zener Regulation",
        symptomSummary = "The 5.1 V Zener regulator uses a 1 Ω ballast from 12 V, pulling nearly 7 A and > 80 W!",
        expectedBehavior = "Size series resistor R1 so Zener regulates at 4.8 V – 5.4 V with total circuit power < 1.0 W.",
        faultedProject = CircuitProject(
          id = "tb_a4_fault",
          name = "Zener Shunt Overload",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "1.0")),
            c("zd", "zener_diode", "ZD1", 3f, 0f, rot = 270, params = mapOf("zenerVoltage" to "5.1")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "zd", "cathode"),
            w("w3", "zd", "anode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_a4_fixed",
          name = "Zener Shunt Overload",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "330")),
            c("zd", "zener_diode", "ZD1", 3f, 0f, rot = 270, params = mapOf("zenerVoltage" to "5.1")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "zd", "cathode"),
            w("w3", "zd", "anode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Current through the Zener shunt is I = (Vin - Vz) / R1 = (12 - 5.1) / R1.",
          "With R1 = 1 Ω, I = 6.9 A, destroying both R1 and ZD1!",
          "Choose R1 ≥ 150 Ω (e.g., 330 Ω gives ~21 mA and 0.25 W total power).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Series ballast R1 (1 Ω) is far too small for 12 V -> 5.1 V shunt", true),
          TroubleDiagnosisOption("o2", "ZD1 is reverse-biased and should be forward-biased", false),
          TroubleDiagnosisOption("o3", "Zener voltage should be set to 12 V", false),
        ),
        explanation = "A shunt Zener relies on a series current-limiting resistor. Raising R1 to 330 Ω biases ZD1 cleanly at ~21 mA and keeps total power to 0.25 W.",
        verifyFix = { snap, _ ->
          val vz = snap.pinStates["zd" to "cathode"]?.voltage ?: 0.0
          if (snap.converged && vz in 4.8..5.4 && snap.totalPowerWatts < 1.0) {
            true to "Zener holding %.2f V safely at %.3f W total power.".format(Locale.ROOT, vz, snap.totalPowerWatts)
          } else {
            false to "Vz=%.2f V, Total Power=%.2f W (target: 4.8–5.4 V and < 1.0 W).".format(Locale.ROOT, vz, snap.totalPowerWatts)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vz = snap.pinStates["zd" to "cathode"]?.voltage ?: 0.0
          val ok = snap.converged && vz in 4.8..5.4 && snap.totalPowerWatts < 1.0
          val fb = if (ok) "Zener holding %.2f V safely at %.3f W total power." else "Vz=%.2f V, Total Power=%.2f W (target: 4.8–5.4 V and < 1.0 W)."
          ok to (bundle?.challengeVerifyMessage("tb_a4_zener_overload", if (ok) "pass" else "fail", fb, vz, snap.totalPowerWatts) ?: fb.format(Locale.ROOT, vz, snap.totalPowerWatts))
        },
      ),
    )
  }
}
