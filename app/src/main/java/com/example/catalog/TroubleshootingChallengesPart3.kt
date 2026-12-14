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

internal object TroubleshootingChallengesPart3 {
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
      // --- BEGINNER (MULTI-FAULT) ---
      TroubleshootingChallenge(
        id = "tb_b5_dual_led_fault",
        title = "Double Fault: Reversed & Starved LED",
        difficulty = TroubleDifficulty.BEGINNER,
        category = "DC Fundamentals",
        faultCount = 2,
        symptomSummary = "Zero current flows through LED1 even across a 9 V rail — both resistor sizing and diode orientation look suspect.",
        expectedBehavior = "Correct LED1 polarity and size R1 so forward current sits safely between 8 mA and 30 mA.",
        faultedProject = CircuitProject(
          id = "tb_b5_fault",
          name = "Dual LED Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "9")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "10000")),
            c("d1", "led", "LED1", 3f, 0f, rot = 90, params = mapOf("color" to "green")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            // Fault 1: R1 feeds cathode instead of anode; Fault 2: R1 = 10k limits current to < 1 mA
            w("w2", "r1", "p2", "d1", "cathode"),
            w("w3", "d1", "anode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_b5_fixed",
          name = "Dual LED Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "9")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "330")),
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
          "Fixing the LED wires alone with R1 = 10 kΩ still yields under 0.8 mA.",
          "LED1 cathode is wired toward +9 V (reverse-biased), blocking conduction completely.",
          "Rewire R1.p2 → LED1.anode and LED1.cathode → V1(-), and reduce R1 to 330 Ω – 680 Ω.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "LED1 is reverse-biased AND R1 (10 kΩ) is far too high for 9 V", true),
          TroubleDiagnosisOption("o2", "Only R1 needs to be lowered to 1 Ω", false),
          TroubleDiagnosisOption("o3", "Ground needs to move to LED1 anode", false),
        ),
        explanation = "Both faults masked each other: reversing the LED blocked all current, while 10 kΩ starved the loop once reversed back. Fixing polarity and setting R1 = 330 Ω produces ~20 mA.",
        verifyFix = { snap, _ ->
          val iMa = (snap.componentStates["d1"]?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && iMa in 8.0..30.0) {
            true to "Both faults fixed! LED conducting cleanly at %.1f mA.".format(Locale.ROOT, iMa)
          } else {
            false to "LED forward current is %.2f mA (target: 8 mA – 30 mA).".format(Locale.ROOT, iMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val iMa = (snap.componentStates["d1"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && iMa in 8.0..30.0
          val fb = if (ok) "Both faults fixed! LED conducting cleanly at %.1f mA." else "LED forward current is %.2f mA (target: 8 mA – 30 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_b5_dual_led_fault", if (ok) "pass" else "fail", fb, iMa) ?: fb.format(Locale.ROOT, iMa))
        },
      ),

      // --- ELEMENTARY (MULTI-FAULT + REACTIVE) ---
      TroubleshootingChallenge(
        id = "tb_e5_loaded_divider_multi",
        title = "Collapsed Sensor Divider Under Load",
        difficulty = TroubleDifficulty.ELEMENTARY,
        category = "Voltage Dividers",
        faultCount = 2,
        symptomSummary = "A 12 V divider designed for ~5.7 V collapses to 0.23 V at the output tap under load.",
        expectedBehavior = "Deliver 5.0 V – 6.3 V across load RL without disconnecting RL from the midpoint.",
        faultedProject = CircuitProject(
          id = "tb_e5_fault",
          name = "Loaded Divider Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("r1", "resistor", "R1", -1f, -3f, rot = 90, params = mapOf("resistance" to "4700")),
            c("r2", "resistor", "R2", -1f, 3f, rot = 90, params = mapOf("resistance" to "1000")),
            c("rl", "resistor", "RL", 4f, 3f, rot = 90, params = mapOf("resistance" to "100")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r1", "p2", "rl", "p1"),
            w("w4", "r2", "p2", "v1", "neg"),
            w("w5", "rl", "p2", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_e5_fixed",
          name = "Loaded Divider Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("r1", "resistor", "R1", -1f, -3f, rot = 90, params = mapOf("resistance" to "1000")),
            c("r2", "resistor", "R2", -1f, 3f, rot = 90, params = mapOf("resistance" to "1000")),
            c("rl", "resistor", "RL", 4f, 3f, rot = 90, params = mapOf("resistance" to "10000")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r1", "p2", "rl", "p1"),
            w("w4", "r2", "p2", "v1", "neg"),
            w("w5", "rl", "p2", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "RL is in parallel with R2: Req = (R2 || RL).",
          "With R1 = 4.7 kΩ and RL = 100 Ω, both legs fight each other and pull Vmid below 0.3 V.",
          "Set R1 ≈ 1 kΩ (matching R2) AND raise load impedance RL to ≥ 10 kΩ.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "R1 is mismatched (4.7 kΩ) AND low-impedance load RL (100 Ω) loads down the divider", true),
          TroubleDiagnosisOption("o2", "R2 should be shorted directly to ground", false),
          TroubleDiagnosisOption("o3", "12 V source lacks an AC coupling capacitor", false),
        ),
        explanation = "Voltage dividers drop sharply if load resistance isn't ≥ 10× R2. Balancing R1 = R2 = 1 kΩ and raising RL to 10 kΩ keeps Vout at 5.71 V.",
        verifyFix = { snap, proj ->
          val hasLoad = proj.wires.any { (it.fromComponentId == "rl" || it.toComponentId == "rl") }
          val vLoad = abs(snap.componentStates["rl"]?.voltageDropVolts ?: 0.0)
          if (snap.converged && hasLoad && vLoad in 5.0..6.3) {
            true to "Loaded divider holding steady at %.2f V across RL!".format(Locale.ROOT, vLoad)
          } else {
            false to "Load voltage V(RL) = %.2f V (target: 5.0 V – 6.3 V with RL connected).".format(Locale.ROOT, vLoad)
          }
        },
        verifyFixLocalized = { snap, proj, bundle ->
          val hasLoad = proj.wires.any { (it.fromComponentId == "rl" || it.toComponentId == "rl") }
          val vLoad = abs(snap.componentStates["rl"]?.voltageDropVolts ?: 0.0)
          val ok = snap.converged && hasLoad && vLoad in 5.0..6.3
          val fb = if (ok) "Loaded divider holding steady at %.2f V across RL!" else "Load voltage V(RL) = %.2f V (target: 5.0 V – 6.3 V with RL connected)."
          ok to (bundle?.challengeVerifyMessage("tb_e5_loaded_divider_multi", if (ok) "pass" else "fail", fb, vLoad) ?: fb.format(Locale.ROOT, vLoad))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_e6_inductor_coil_open",
        title = "Stalled Relay Coil Loop",
        difficulty = TroubleDifficulty.ELEMENTARY,
        category = "Reactive Circuits",
        faultCount = 2,
        symptomSummary = "Inductor coil L1 draws 0 mA right now, and even closing SW1 leaves current way below the 100 mA pull-in threshold.",
        expectedBehavior = "Close control switch SW1 and adjust R1 so steady coil current sits between 100 mA and 300 mA.",
        faultedProject = CircuitProject(
          id = "tb_e6_fault",
          name = "Relay Coil Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10")),
            c("sw1", "spst_switch", "SW1", -2f, -3f, params = mapOf("closed" to "false")),
            c("r1", "resistor", "R1", 2f, -3f, params = mapOf("resistance" to "500")),
            c("l1", "inductor", "L1", 5f, 0f, rot = 90, params = mapOf("inductance" to "10e-3", "seriesResistance" to "1.0")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "sw1", "p1"),
            w("w2", "sw1", "p2", "r1", "p1"),
            w("w3", "r1", "p2", "l1", "p1"),
            w("w4", "l1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_e6_fixed",
          name = "Relay Coil Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10")),
            c("sw1", "spst_switch", "SW1", -2f, -3f, params = mapOf("closed" to "true")),
            c("r1", "resistor", "R1", 2f, -3f, params = mapOf("resistance" to "47")),
            c("l1", "inductor", "L1", 5f, 0f, rot = 90, params = mapOf("inductance" to "10e-3", "seriesResistance" to "1.0")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "sw1", "p1"),
            w("w2", "sw1", "p2", "r1", "p1"),
            w("w3", "r1", "p2", "l1", "p1"),
            w("w4", "l1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Double-tap SW1 (or inspect its Closed parameter) to energize the coil path.",
          "With SW1 closed and R1 = 500 Ω, coil current is only 10 V / 501 Ω ≈ 20 mA.",
          "Close SW1 and set R1 between 33 Ω and 90 Ω (e.g., 47 Ω gives ~208 mA).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "SW1 is open AND series resistor R1 (500 Ω) starves the coil below 100 mA", true),
          TroubleDiagnosisOption("o2", "L1 inductance (10 mH) blocks all DC current", false),
          TroubleDiagnosisOption("o3", "GND must connect between R1 and L1", false),
        ),
        explanation = "In steady-state DC, an inductor acts as its small winding resistance (1 Ω). Closing SW1 and lowering R1 from 500 Ω to 47 Ω yields ~208 mA.",
        verifyFix = { snap, _ ->
          val iMa = abs(snap.componentStates["l1"]?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && iMa in 100.0..300.0) {
            true to "Coil energized strongly at %.1f mA!".format(Locale.ROOT, iMa)
          } else {
            false to "Coil current is %.1f mA (target: 100 mA – 300 mA).".format(Locale.ROOT, iMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val iMa = abs(snap.componentStates["l1"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && iMa in 100.0..300.0
          val fb = if (ok) "Coil energized strongly at %.1f mA!" else "Coil current is %.1f mA (target: 100 mA – 300 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_e6_inductor_coil_open", if (ok) "pass" else "fail", fb, iMa) ?: fb.format(Locale.ROOT, iMa))
        },
      ),

      // --- INTERMEDIATE (MULTI-FAULT BJT, OP-AMP GAIN, HIGH-PASS FILTER) ---
      TroubleshootingChallenge(
        id = "tb_i5_bjt_dual_bias_fault",
        title = "Starved Common-Emitter Q-Point",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "Transistors",
        faultCount = 2,
        symptomSummary = "Q1 sits nearly cut off (Ic < 1 mA), while its collector load Rc is sized so tiny that Vce cannot center in the active region.",
        expectedBehavior = "Bias Q1 in active linear mode: Ic between 8 mA and 20 mA with collector-emitter voltage Vce between 3.0 V and 7.0 V.",
        faultedProject = CircuitProject(
          id = "tb_i5_fault",
          name = "BJT Q-Point Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "VCC", -6f, 0f, params = mapOf("voltage" to "10")),
            c("rc", "resistor", "Rc", 3f, -4f, rot = 90, params = mapOf("resistance" to "10")),
            c("rb", "resistor", "Rb", -1f, 0f, params = mapOf("resistance" to "1000000")),
            c("q1", "npn_bjt", "Q1", 3f, 0f, params = mapOf("beta" to "100")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "rc", "p1"),
            w("w2", "rc", "p2", "q1", "c"),
            w("w3", "v1", "pos", "rb", "p1"),
            w("w4", "rb", "p2", "q1", "b"),
            w("w5", "q1", "e", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i5_fixed",
          name = "BJT Q-Point Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "VCC", -6f, 0f, params = mapOf("voltage" to "10")),
            c("rc", "resistor", "Rc", 3f, -4f, rot = 90, params = mapOf("resistance" to "330")),
            c("rb", "resistor", "Rb", -1f, 0f, params = mapOf("resistance" to "68000")),
            c("q1", "npn_bjt", "Q1", 3f, 0f, params = mapOf("beta" to "100")),
            c("gnd", "ground", "GND", -6f, 6f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "rc", "p1"),
            w("w2", "rc", "p2", "q1", "c"),
            w("w3", "v1", "pos", "rb", "p1"),
            w("w4", "rb", "p2", "q1", "b"),
            w("w5", "q1", "e", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "For Beta = 100 and target Ic ≈ 14 mA, base current needs Ib ≈ 0.14 mA -> Rb ≈ (10 - 0.7) / 0.14 mA ≈ 68 kΩ.",
          "With Rc = 10 Ω, even 14 mA only drops 0.14 V, leaving Vce pinned near 9.86 V!",
          "Set Rb ≈ 68 kΩ AND Rc ≈ 330 Ω so Vce centers around 5.4 V.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Rb (1 MΩ) starves base drive AND Rc (10 Ω) prevents mid-rail collector swing", true),
          TroubleDiagnosisOption("o2", "Emitter needs a 10 kΩ resistor directly to +10 V", false),
          TroubleDiagnosisOption("o3", "Beta = 100 is too high for DC biasing", false),
        ),
        explanation = "Setting Rb = 68 kΩ establishes Ib ≈ 137 µA (Ic ≈ 13.7 mA), and Rc = 330 Ω drops ~4.5 V to place Vce squarely in the linear active region (~5.5 V).",
        verifyFix = { snap, _ ->
          val icMa = abs(snap.componentStates["rc"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val vc = snap.pinStates["q1" to "c"]?.voltage ?: 0.0
          val ve = snap.pinStates["q1" to "e"]?.voltage ?: 0.0
          val vce = vc - ve
          if (snap.converged && icMa in 8.0..20.0 && vce in 3.0..7.0) {
            true to "Active Q-point locked: Ic = %.1f mA, Vce = %.2f V.".format(Locale.ROOT, icMa, vce)
          } else {
            false to "Ic = %.2f mA (target 8–20 mA), Vce = %.2f V (target 3.0–7.0 V).".format(Locale.ROOT, icMa, vce)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val icMa = abs(snap.componentStates["rc"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val vc = snap.pinStates["q1" to "c"]?.voltage ?: 0.0
          val ve = snap.pinStates["q1" to "e"]?.voltage ?: 0.0
          val vce = vc - ve
          val ok = snap.converged && icMa in 8.0..20.0 && vce in 3.0..7.0
          val fb = if (ok) "Active Q-point locked: Ic = %.1f mA, Vce = %.2f V." else "Ic = %.2f mA (target 8–20 mA), Vce = %.2f V (target 3.0–7.0 V)."
          ok to (bundle?.challengeVerifyMessage("tb_i5_bjt_dual_bias_fault", if (ok) "pass" else "fail", fb, icMa, vce) ?: fb.format(Locale.ROOT, icMa, vce))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_i6_opamp_inverting_gain",
        title = "Under-Gained Inverting Amplifier",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "Op-Amps & Feedback",
        symptomSummary = "With Vin = +2.0 V and Rin = 1 kΩ, this inverting amplifier outputs only -0.44 V instead of -6.6 V.",
        expectedBehavior = "Adjust feedback resistor Rf so Vout sits between -7.5 V and -5.5 V.",
        faultedProject = CircuitProject(
          id = "tb_i6_fault",
          name = "Inverting Gain Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vin", "dc_voltage_source", "Vin", -6f, -1f, params = mapOf("voltage" to "2.0")),
            c("rin", "resistor", "Rin", -2f, -1f, params = mapOf("resistance" to "1000")),
            c("rf", "resistor", "Rf", 1f, -4f, params = mapOf("resistance" to "220")),
            c("u1", "opamp", "U1", 2f, 0f),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "vin", "pos", "rin", "p1"),
            w("w2", "rin", "p2", "u1", "in_n"),
            w("w3", "u1", "in_n", "rf", "p1"),
            w("w4", "rf", "p2", "u1", "out"),
            w("w5", "u1", "in_p", "gnd", "gnd"),
            w("w6", "vin", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i6_fixed",
          name = "Inverting Gain Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vin", "dc_voltage_source", "Vin", -6f, -1f, params = mapOf("voltage" to "2.0")),
            c("rin", "resistor", "Rin", -2f, -1f, params = mapOf("resistance" to "1000")),
            c("rf", "resistor", "Rf", 1f, -4f, params = mapOf("resistance" to "3300")),
            c("u1", "opamp", "U1", 2f, 0f),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "vin", "pos", "rin", "p1"),
            w("w2", "rin", "p2", "u1", "in_n"),
            w("w3", "u1", "in_n", "rf", "p1"),
            w("w4", "rf", "p2", "u1", "out"),
            w("w5", "u1", "in_p", "gnd", "gnd"),
            w("w6", "vin", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Inverting amplifier closed-loop gain is Av = -Rf / Rin.",
          "With Vin = 2.0 V and Rin = 1 kΩ, Rf = 220 Ω gives Av = -0.22.",
          "Increase Rf to ~3.3 kΩ (range 2.8 kΩ – 3.7 kΩ) for -6.6 V output.",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Feedback resistor Rf (220 Ω) is smaller than Rin (1 kΩ), attenuating instead of amplifying", true),
          TroubleDiagnosisOption("o2", "Non-inverting input in_p must be disconnected from ground", false),
          TroubleDiagnosisOption("o3", "Positive feedback is missing", false),
        ),
        explanation = "Inverting gain follows Vout = -(Rf / Rin)·Vin. Raising Rf from 220 Ω to 3.3 kΩ yields Av = -3.3× and Vout = -6.6 V.",
        verifyFix = { snap, _ ->
          val vOut = snap.pinStates["u1" to "out"]?.voltage ?: 0.0
          if (snap.converged && vOut in -7.5..-5.5) {
            true to "Inverting stage calibrated: V(out) = %.2f V.".format(Locale.ROOT, vOut)
          } else {
            false to "V(out) is %.2f V (target: -7.50 V to -5.50 V).".format(Locale.ROOT, vOut)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vOut = snap.pinStates["u1" to "out"]?.voltage ?: 0.0
          val ok = snap.converged && vOut in -7.5..-5.5
          val fb = if (ok) "Inverting stage calibrated: V(out) = %.2f V." else "V(out) is %.2f V (target: -7.50 V to -5.50 V)."
          ok to (bundle?.challengeVerifyMessage("tb_i6_opamp_inverting_gain", if (ok) "pass" else "fail", fb, vOut) ?: fb.format(Locale.ROOT, vOut))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_i7_rc_highpass_attenuation",
        title = "Strangled High-Pass Coupling Cap",
        difficulty = TroubleDifficulty.INTERMEDIATE,
        category = "AC & Filters",
        symptomSummary = "A 100 pF coupling cap makes this 1 kΩ high-pass input stage drop 10 kHz signals by more than -40 dB.",
        expectedBehavior = "Size C1 so 10 kHz passes cleanly with gain ≥ -2.5 dB while DC remains blocked.",
        faultedProject = CircuitProject(
          id = "tb_i7_fault",
          name = "High-Pass Coupling",
          simulationSettings = SimulationSettings(
            analysisMode = AnalysisMode.AC_SWEEP,
            acStartHz = 10.0,
            acStopHz = 100000.0,
            acPointsPerDecade = 12,
          ),
          components = listOf(
            c("v1", "ac_voltage_source", "Vac", -5f, 0f, params = mapOf("amplitude" to "1.0", "frequency" to "10000")),
            c("c1", "capacitor", "C1", -1f, -3f, params = mapOf("capacitance" to "100e-12")),
            c("r1", "resistor", "R1", 3f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            c("vp", "voltage_probe", "Vout", 6f, -3f),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "c1", "p1"),
            w("w2", "c1", "p2", "r1", "p1"),
            w("w3", "r1", "p1", "vp", "p"),
            w("w4", "r1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_i7_fixed",
          name = "High-Pass Coupling",
          simulationSettings = SimulationSettings(
            analysisMode = AnalysisMode.AC_SWEEP,
            acStartHz = 10.0,
            acStopHz = 100000.0,
            acPointsPerDecade = 12,
          ),
          components = listOf(
            c("v1", "ac_voltage_source", "Vac", -5f, 0f, params = mapOf("amplitude" to "1.0", "frequency" to "10000")),
            c("c1", "capacitor", "C1", -1f, -3f, params = mapOf("capacitance" to "100e-9")),
            c("r1", "resistor", "R1", 3f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            c("vp", "voltage_probe", "Vout", 6f, -3f),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "c1", "p1"),
            w("w2", "c1", "p2", "r1", "p1"),
            w("w3", "r1", "p1", "vp", "p"),
            w("w4", "r1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "High-pass corner frequency is fc = 1 / (2π · R1 · C1).",
          "At C1 = 100 pF and R1 = 1 kΩ, fc ≈ 1.59 MHz — starving everything in the audio band!",
          "Increase C1 to ≥ 47 nF (e.g., 100 nF moves fc down to 1.59 kHz).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Coupling capacitor C1 (100 pF) is 1000× too small, putting fc at 1.59 MHz", true),
          TroubleDiagnosisOption("o2", "R1 must be 1 Ω to pass high frequencies", false),
          TroubleDiagnosisOption("o3", "Vout probe shorts AC to ground", false),
        ),
        explanation = "Replacing 100 pF with 100 nF drops the high-pass corner from 1.59 MHz to 1.59 kHz, passing 10 kHz at -0.1 dB.",
        verifyFix = { snap, _ ->
          val pts = snap.acSweepPoints.filter { it.frequencyHz in 8000.0..12500.0 }
          val target = pts.minByOrNull { abs(it.frequencyHz - 10000.0) }
          val db10k = target?.magnitudeDb ?: -99.0
          if (snap.converged && target != null && db10k >= -2.5) {
            true to "10 kHz coupling gain is %.2f dB — flat passband!".format(Locale.ROOT, db10k)
          } else {
            false to "10 kHz AC gain is %.1f dB (target: ≥ -2.5 dB).".format(Locale.ROOT, db10k)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val pts = snap.acSweepPoints.filter { it.frequencyHz in 8000.0..12500.0 }
          val target = pts.minByOrNull { abs(it.frequencyHz - 10000.0) }
          val db10k = target?.magnitudeDb ?: -99.0
          val ok = snap.converged && target != null && db10k >= -2.5
          val fb = if (ok) "10 kHz coupling gain is %.2f dB — flat passband!" else "10 kHz AC gain is %.1f dB (target: ≥ -2.5 dB)."
          ok to (bundle?.challengeVerifyMessage("tb_i7_rc_highpass_attenuation", if (ok) "pass" else "fail", fb, db10k) ?: fb.format(Locale.ROOT, db10k))
        },
      ),

      // --- ADVANCED (MULTI-FAULT INTERACTING BUGS) ---
      TroubleshootingChallenge(
        id = "tb_a5_dual_zener_load_fault",
        title = "Double Fault: Clamped Zener & Heavy Load",
        difficulty = TroubleDifficulty.ADVANCED,
        category = "Zener Regulation",
        faultCount = 2,
        symptomSummary = "The 5.1 V rail across RL = 220 Ω collapses to ~0.7 V, and simply flipping ZD1 still stalls below 2.2 V!",
        expectedBehavior = "Orient ZD1 properly and resize R1 so load RL receives a regulated 4.8 V – 5.4 V under 1.2 W total power.",
        faultedProject = CircuitProject(
          id = "tb_a5_fault",
          name = "Dual Zener Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("r1", "resistor", "R1", -2f, -3f, params = mapOf("resistance" to "1000")),
            c("zd", "zener_diode", "ZD1", 2f, 0f, rot = 270, params = mapOf("zenerVoltage" to "5.1")),
            c("rl", "resistor", "RL", 6f, 0f, rot = 90, params = mapOf("resistance" to "220")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            // Fault 1: ZD1 forward-biased (anode to +); Fault 2: R1 = 1k starves 220 Ohm load below Vz
            w("w2", "r1", "p2", "zd", "anode"),
            w("w3", "r1", "p2", "rl", "p1"),
            w("w4", "zd", "cathode", "v1", "neg"),
            w("w5", "rl", "p2", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_a5_fixed",
          name = "Dual Zener Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "12")),
            c("r1", "resistor", "R1", -2f, -3f, params = mapOf("resistance" to "100")),
            c("zd", "zener_diode", "ZD1", 2f, 0f, rot = 270, params = mapOf("zenerVoltage" to "5.1")),
            c("rl", "resistor", "RL", 6f, 0f, rot = 90, params = mapOf("resistance" to "220")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "zd", "cathode"),
            w("w3", "r1", "p2", "rl", "p1"),
            w("w4", "zd", "anode", "v1", "neg"),
            w("w5", "rl", "p2", "v1", "neg"),
            w("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "ZD1 is connected forward-biased (anode at R1), clamping output to ~0.7 V instead of 5.1 V.",
          "After reversing ZD1 (cathode to R1), check unloaded divider V = 12 × 220 / (R1 + 220) — it must exceed 5.1 V!",
          "Put ZD1 cathode on R1/RL, anode on GND, and lower R1 to ~100 Ω (≤ 220 Ω, ≥ 70 Ω).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "ZD1 is forward-biased AND R1 (1 kΩ) drops too much voltage for a 220 Ω load", true),
          TroubleDiagnosisOption("o2", "RL should be shorted to V1(+)", false),
          TroubleDiagnosisOption("o3", "Zener diodes only conduct in AC circuits", false),
        ),
        explanation = "Reversing ZD1 to reverse breakdown AND lowering R1 to 100 Ω supplies ~69 mA (23 mA to RL, 46 mA shunt) to lock the output at 5.1 V safely under 0.85 W.",
        verifyFix = { snap, _ ->
          val vLoad = abs(snap.componentStates["rl"]?.voltageDropVolts ?: 0.0)
          if (snap.converged && vLoad in 4.8..5.6 && snap.totalPowerWatts < 1.2) {
            true to "Regulated 5.1 V rail restored: V(RL) = %.2f V at %.2f W.".format(Locale.ROOT, vLoad, snap.totalPowerWatts)
          } else {
            false to "V(RL) = %.2f V, Power = %.2f W (target: 4.8–5.6 V and < 1.2 W).".format(Locale.ROOT, vLoad, snap.totalPowerWatts)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val vLoad = abs(snap.componentStates["rl"]?.voltageDropVolts ?: 0.0)
          val ok = snap.converged && vLoad in 4.8..5.6 && snap.totalPowerWatts < 1.2
          val fb = if (ok) "Regulated 5.1 V rail restored: V(RL) = %.2f V at %.2f W." else "V(RL) = %.2f V, Power = %.2f W (target: 4.8–5.6 V and < 1.2 W)."
          ok to (bundle?.challengeVerifyMessage("tb_a5_dual_zener_load_fault", if (ok) "pass" else "fail", fb, vLoad, snap.totalPowerWatts) ?: fb.format(Locale.ROOT, vLoad, snap.totalPowerWatts))
        },
      ),

      TroubleshootingChallenge(
        id = "tb_a6_nmos_multi_degeneration",
        title = "Double Fault: Gate Drive & Source Degeneration",
        difficulty = TroubleDifficulty.ADVANCED,
        category = "MOSFETs",
        faultCount = 2,
        symptomSummary = "M1 barely turns on (< 5 mA) because both its gate bias is below Vth and a 470 Ω source resistor chokes Vgs via feedback.",
        expectedBehavior = "Correct both Vg and source resistor Rs so M1 drives ≥ 60 mA through 100 Ω drain load Rd.",
        faultedProject = CircuitProject(
          id = "tb_a6_fault",
          name = "MOSFET Multi-Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vdd", "dc_voltage_source", "VDD", -7f, -2f, params = mapOf("voltage" to "12")),
            c("vg", "dc_voltage_source", "Vg", -3f, 1f, params = mapOf("voltage" to "2.0")),
            c("rd", "resistor", "Rd", 4f, -4f, rot = 90, params = mapOf("resistance" to "100")),
            c("m1", "nmos", "M1", 4f, 0f, params = mapOf("vth" to "2.5", "kp" to "0.5")),
            c("rs", "resistor", "Rs", 4f, 4f, rot = 90, params = mapOf("resistance" to "470")),
            c("gnd", "ground", "GND", -7f, 6f),
          ),
          wires = listOf(
            w("w1", "vdd", "pos", "rd", "p1"),
            w("w2", "rd", "p2", "m1", "d"),
            w("w3", "vg", "pos", "m1", "g"),
            w("w4", "m1", "s", "rs", "p1"),
            w("w5", "rs", "p2", "gnd", "gnd"),
            w("w6", "vdd", "neg", "gnd", "gnd"),
            w("w7", "vg", "neg", "gnd", "gnd"),
          ),
        ),
        repairedProject = CircuitProject(
          id = "tb_a6_fixed",
          name = "MOSFET Multi-Fault",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vdd", "dc_voltage_source", "VDD", -7f, -2f, params = mapOf("voltage" to "12")),
            c("vg", "dc_voltage_source", "Vg", -3f, 1f, params = mapOf("voltage" to "8.0")),
            c("rd", "resistor", "Rd", 4f, -4f, rot = 90, params = mapOf("resistance" to "100")),
            c("m1", "nmos", "M1", 4f, 0f, params = mapOf("vth" to "2.5", "kp" to "0.5")),
            c("rs", "resistor", "Rs", 4f, 4f, rot = 90, params = mapOf("resistance" to "10")),
            c("gnd", "ground", "GND", -7f, 6f),
          ),
          wires = listOf(
            w("w1", "vdd", "pos", "rd", "p1"),
            w("w2", "rd", "p2", "m1", "d"),
            w("w3", "vg", "pos", "m1", "g"),
            w("w4", "m1", "s", "rs", "p1"),
            w("w5", "rs", "p2", "gnd", "gnd"),
            w("w6", "vdd", "neg", "gnd", "gnd"),
            w("w7", "vg", "neg", "gnd", "gnd"),
          ),
        ),
        hints = listOf(
          "Vgs = Vg - (Id × Rs). Large Rs pushes the source voltage up and throttles Vgs!",
          "With Vg = 2.0 V < Vth (2.5 V), M1 stays completely off; even at Vg = 8 V, Rs = 470 Ω caps Id around 11 mA.",
          "Raise Vg ≥ 6.0 V (e.g., 8 V) AND lower Rs ≤ 22 Ω (e.g., 10 Ω).",
        ),
        diagnosisOptions = listOf(
          TroubleDiagnosisOption("o1", "Vg (2.0 V) is below Vth AND Rs (470 Ω) introduces heavy negative source feedback", true),
          TroubleDiagnosisOption("o2", "Rd (100 Ω) should be removed from the drain", false),
          TroubleDiagnosisOption("o3", "MOSFET drain and gate must be shorted", false),
        ),
        explanation = "Source degeneration reduces effective gate overdrive Vgs = Vg - Id·Rs. Raising Vg to 8 V and lowering Rs to 10 Ω drives ~100 mA through Rd.",
        verifyFix = { snap, _ ->
          val idMa = abs(snap.componentStates["rd"]?.branchCurrentAmps ?: 0.0) * 1000.0
          if (snap.converged && idMa in 60.0..250.0) {
            true to "High-current MOSFET switch active: Id = %.1f mA!".format(Locale.ROOT, idMa)
          } else {
            false to "Drain load current is %.1f mA (target: 60–250 mA).".format(Locale.ROOT, idMa)
          }
        },
        verifyFixLocalized = { snap, _, bundle ->
          val idMa = abs(snap.componentStates["rd"]?.branchCurrentAmps ?: 0.0) * 1000.0
          val ok = snap.converged && idMa in 60.0..250.0
          val fb = if (ok) "High-current MOSFET switch active: Id = %.1f mA!" else "Drain load current is %.1f mA (target: ≥ 60 mA)."
          ok to (bundle?.challengeVerifyMessage("tb_a6_nmos_multi_degeneration", if (ok) "pass" else "fail", fb, idMa) ?: fb.format(Locale.ROOT, idMa))
        },
      ),
    )
  }
}
