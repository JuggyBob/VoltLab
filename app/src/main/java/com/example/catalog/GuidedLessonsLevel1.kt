package com.example.catalog

import com.example.model.AnalysisMode
import com.example.model.GuidedLesson
import com.example.model.LearningLevel
import com.example.model.VisualizationMode

object GuidedLessonsLevel1 {
  val lessons: List<GuidedLesson> by lazy {
    listOf(
      buildLesson(
        id = "l1_01",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 1,
        title = "Electric Charge & Closed Loops",
        minutes = 5,
        summary = "Understand why current only flows when electrons have a complete return path back to the source.",
        objectives = listOf(
          "Distinguish an open circuit from a closed loop",
          "Observe current flowing around a complete DC path",
          "Identify source positive (+) and negative (-) terminals",
        ),
        intro = "Electricity powers devices only when charges travel in an unbroken loop from the source, through a load, and back to the source negative terminal.",
        theory = "An electric battery creates an electromotive force (EMF) pushing charge carriers from higher to lower electric potential. Break the loop anywhere and current drops to zero everywhere in that series path.",
        equations = listOf(
          lEq("Charge & Current", "I = ΔQ / Δt", "1 Ampere equals 1 Coulomb of charge passing per second."),
        ),
        project = lProject(
          id = "gl_l1_01",
          name = "Closed Loop Basics",
          desc = "6V battery powering a 6V filament lamp through an inline ammeter.",
          vis = VisualizationMode.REALISTIC,
          components = listOf(
            lComp("v1", "battery", "BAT1", -5f, 0f, params = mapOf("voltage" to "6.0")),
            lComp("am", "ammeter", "AM1", 0f, -3f),
            lComp("lp", "lamp", "LP1", 5f, 0f, rot = 90, params = mapOf("ratedV" to "6.0", "ratedW" to "1.5")),
            lComp("gnd", "ground", "GND", -5f, 4f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "am", "pos"),
            lWire("w2", "am", "neg", "lp", "p1"),
            lWire("w3", "lp", "p2", "v1", "neg"),
            lWire("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        starter = lProject(
          id = "gl_l1_01_start",
          name = "Starter: Wire the Loop",
          desc = "Connect the return wire from LP1.2 back to BAT1.- to close the loop.",
          vis = VisualizationMode.REALISTIC,
          components = listOf(
            lComp("v1", "battery", "BAT1", -5f, 0f, params = mapOf("voltage" to "6.0")),
            lComp("am", "ammeter", "AM1", 0f, -3f),
            lComp("lp", "lamp", "LP1", 5f, 0f, rot = 90, params = mapOf("ratedV" to "6.0", "ratedW" to "1.5")),
            lComp("gnd", "ground", "GND", -5f, 4f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "am", "pos"),
            lWire("w2", "am", "neg", "lp", "p1"),
            lWire("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Inspect the Battery", "Tap BAT1 to see its 6.0 V EMF pushing charge from + toward AM1.", "6 V pushes ~250 mA through this filament lamp.", comps = listOf("v1")),
          lStep(2, "Trace the Path", "Current leaves BAT1.+, passes through Ammeter AM1, and enters Lamp LP1.", "Ammeters sit in series so every electron passes through.", comps = listOf("am", "lp"), pins = listOf("lp" to "p2", "v1" to "neg")),
          lStep(3, "Run Live Simulation", "Tap Simulate in the toolbar and watch the filament glow and current particles flow.", "Try Load Starter if you want to wire the final return leg yourself!", comps = listOf("lp"), requireSim = true),
        ),
        experiments = listOf(
          "Delete wire w3 (or load Starter) and simulate—notice current drops to 0.00 A immediately.",
          "Tap BAT1 -> Value and raise voltage from 6 V to 7.5 V (or 9 V briefly) to observe brighter lamp glow—watch the overstress alert when exceeding the 6 V rating.",
        ),
        quiz = listOf(
          lQuiz("q1_01a", "What happens when a single wire in a single-loop circuit is disconnected?", listOf("Current halves", "Current stops completely (0 A)", "Voltage doubles", "Lamp glows brighter"), 1, "Charges cannot accumulate indefinitely; breaking the loop halts current everywhere in the series path."),
          lQuiz("q1_01b", "Which unit measures electric current?", listOf("Volt (V)", "Ohm (Ω)", "Ampere (A)", "Watt (W)"), 2, "Electric current is charge flow rate measured in Amperes (Coulombs per second)."),
        ),
        conclusion = "Every functional circuit forms a complete path from source to load and back to ground reference.",
        relatedTypes = listOf("battery", "lamp", "ammeter", "ground"),
      ),

      buildLesson(
        id = "l1_02",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 2,
        title = "Voltage Sources & Ground Reference",
        minutes = 5,
        summary = "Learn why nodal simulators require a 0 V Ground (GND) reference node to define all voltages.",
        objectives = listOf(
          "Place and connect a Ground (GND) symbol",
          "Interpret node voltages relative to 0.0 V",
          "Read multi-node potentials with Voltmeters",
        ),
        intro = "Voltage is always a potential difference between two points. Defining one node as Ground (0.0 V) gives every other point in your schematic an unambiguous voltage number.",
        theory = "Modified Nodal Analysis (MNA) solves KCL at every node relative to Ground (Net 0). Without at least one Ground component, node potentials can float anywhere mathematically and the solver cannot compute unique answers.",
        equations = listOf(
          lEq("Potential Difference", "ΔV_AB = V_A - V_B", "Voltage measured across A and B."),
          lEq("Ground Reference", "V_GND ≡ 0.000 V", "All probe voltages reference GND."),
        ),
        project = lProject(
          id = "gl_l1_02",
          name = "Ground Reference Lab",
          desc = "12V DC source across two equal 1kΩ resistors showing 12V top, 6V mid, and 0V ground.",
          components = listOf(
            lComp("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "12.0")),
            lComp("r1", "resistor", "R1", 1f, -2f, rot = 90, params = mapOf("resistance" to "1000")),
            lComp("r2", "resistor", "R2", 1f, 2f, rot = 90, params = mapOf("resistance" to "1000")),
            lComp("vp1", "voltage_probe", "V_TOP", 1f, -5f),
            lComp("vp2", "voltage_probe", "V_MID", 4f, 0f),
            lComp("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "r1", "p1"),
            lWire("w2", "v1", "pos", "vp1", "p"),
            lWire("w3", "r1", "p2", "r2", "p1"),
            lWire("w4", "r1", "p2", "vp2", "p"),
            lWire("w5", "r2", "p2", "v1", "neg"),
            lWire("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Locate Ground (GND)", "Notice GND tied directly to the negative terminal of V1.", "This assigns V(-) = 0.00 V.", comps = listOf("gnd", "v1")),
          lStep(2, "Check Voltage Probes", "V_TOP measures +12.0 V and V_MID measures half at +6.0 V.", "Probes automatically measure against GND.", comps = listOf("vp1", "vp2"), requireSim = true),
        ),
        experiments = listOf(
          "Change V1 to 5 V via Quick Value and see V_MID become 2.50 V.",
        ),
        quiz = listOf(
          lQuiz("q1_02a", "What potential does the GND symbol always represent in nodal analysis?", listOf("+5.0 V", "-5.0 V", "0.0 V reference", "Battery midpoint"), 2, "GND defines the 0.0 V reference net so all node voltages are measured relative to it."),
          lQuiz("q1_02b", "If V1 = 12 V and R1 = R2 = 1 kΩ, what is V_MID relative to GND?", listOf("12 V", "6 V", "3 V", "0 V"), 1, "Half the total resistance leaves half the total voltage drop: 6.0 V."),
        ),
        conclusion = "Always include a Ground symbol on your return bus so probes and ICs share a common 0 V reference.",
        relatedTypes = listOf("ground", "dc_voltage_source", "voltage_probe"),
      ),

      buildLesson(
        id = "l1_03",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 3,
        title = "Resistors & Ohm's Law (V = I·R)",
        minutes = 6,
        summary = "Master electronics' most important equation relating voltage, current, and resistance.",
        objectives = listOf(
          "Calculate current using I = V / R",
          "Observe doubling R cuts current in half",
          "Verify resistor power dissipation P = V · I",
        ),
        intro = "Resistors restrict current flow predictably. George Ohm discovered that current through a resistor rises linearly with applied voltage and drops inversely with resistance.",
        theory = "When a voltage V sits across resistance R, the steady current is I = V / R. Raising resistance from 1 kΩ to 2 kΩ at 10 V drops current from 10 mA to 5 mA.",
        equations = listOf(
          lEq("Ohm's Law", "V = I · R   |   I = V / R", "Fundamental linear resistor relationship."),
          lEq("Joule Heating Power", "P = V · I = I² · R", "Electrical power converted to heat in Watts."),
        ),
        project = lProject(
          id = "gl_l1_03",
          name = "Ohm's Law Bench",
          desc = "10V DC supply driving a 1 kΩ resistor with Ammeter and Voltmeter.",
          components = listOf(
            lComp("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10.0")),
            lComp("am", "ammeter", "AM1", -1f, -3f),
            lComp("r1", "resistor", "R1", 4f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            lComp("vm", "voltmeter", "VM1", 8f, 0f, rot = 90),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "am", "pos"),
            lWire("w2", "am", "neg", "r1", "p1"),
            lWire("w3", "r1", "p1", "vm", "pos"),
            lWire("w4", "r1", "p2", "v1", "neg"),
            lWire("w5", "vm", "neg", "v1", "neg"),
            lWire("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Run Simulation at 10 V / 1 kΩ", "Simulate to confirm AM1 reads 10.0 mA and VM1 reads 10.0 V.", "I = 10 V / 1000 Ω = 0.010 A = 10 mA.", comps = listOf("r1", "am"), requireSim = true),
          lStep(2, "Test 2 kΩ via Quick Value", "Tap R1 -> Value, choose 2 and kΩ, then Apply.", "Observe AM1 drop cleanly to 5.00 mA!", comps = listOf("r1")),
        ),
        experiments = listOf(
          "Try R1 = 500 Ω and verify AM1 doubles to 20.0 mA.",
          "Tap Nodes in the bottom dock to view power dissipation: P = 10 V × 10 mA = 100 mW.",
        ),
        quiz = listOf(
          lQuiz("q1_03a", "If 12 V is placed across a 4 kΩ resistor, how much current flows?", listOf("48 mA", "3.0 mA", "0.33 mA", "12 mA"), 1, "I = V / R = 12 V / 4000 Ω = 0.003 A = 3.0 mA."),
          lQuiz("q1_03b", "How much power does R1 dissipate at 10 V and 10 mA?", listOf("1.0 W", "10 mW", "100 mW", "100 W"), 2, "P = V · I = 10 V × 0.010 A = 0.10 W = 100 mW."),
        ),
        conclusion = "Ohm's Law (I = V / R) lets you size resistors confidently before building any real hardware.",
        relatedTypes = listOf("resistor", "dc_voltage_source", "ammeter"),
      ),

      buildLesson(
        id = "l1_04",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 4,
        title = "Controlling Power with Switches",
        minutes = 5,
        summary = "Control current paths manually using SPST and SPDT switches in live simulation.",
        objectives = listOf(
          "Toggle an SPST switch open and closed live",
          "Route power between two loads using an SPDT selector",
          "Understand contact resistance vs open isolation",
        ),
        intro = "Switches mechanically insert either a near-zero resistance short (closed) or a huge air-gap insulator (open) to turn circuits on, off, or select paths.",
        theory = "An SPST switch has 2 terminals (single-pole, single-throw). An SPDT switch routes a Common (COM) pin exclusively to either Throw A (NO) or Throw B (NC).",
        equations = listOf(
          lEq("Switch Model", "R_closed ≈ 10 mΩ  |  R_open > 100 MΩ", "Two-state ideal contact."),
        ),
        project = lProject(
          id = "gl_l1_04",
          name = "Switch Control Lab",
          desc = "6V battery with SPDT selector switching between Green and Red LEDs.",
          vis = VisualizationMode.REALISTIC,
          components = listOf(
            lComp("bat", "battery", "BAT1", -7f, 0f, params = mapOf("voltage" to "6.0")),
            lComp("sw", "spdt_switch", "SW1", -2f, 0f, params = mapOf("position" to "A")),
            lComp("r1", "resistor", "R1", 3f, -2f, params = mapOf("resistance" to "220")),
            lComp("r2", "resistor", "R2", 3f, 2f, params = mapOf("resistance" to "220")),
            lComp("l1", "led", "LED_A", 7f, -2f, params = mapOf("color" to "Green", "forwardVoltage" to "2.1")),
            lComp("l2", "led", "LED_B", 7f, 2f, params = mapOf("color" to "Red", "forwardVoltage" to "2.0")),
            lComp("gnd", "ground", "GND", -7f, 5f),
          ),
          wires = listOf(
            lWire("w1", "bat", "pos", "sw", "com"),
            lWire("w2", "sw", "a", "r1", "p1"),
            lWire("w3", "sw", "b", "r2", "p1"),
            lWire("w4", "r1", "p2", "l1", "anode"),
            lWire("w5", "r2", "p2", "l2", "anode"),
            lWire("w6", "l1", "cathode", "bat", "neg"),
            lWire("w7", "l2", "cathode", "bat", "neg"),
            lWire("w8", "bat", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Simulate Position A", "Run simulation to see Green LED_A light up while LED_B stays dark.", "COM connects to NO (pin A).", comps = listOf("sw", "l1"), requireSim = true),
          lStep(2, "Double-Tap SW1", "Double-tap SW1 (or select it and tap Toggle) to switch to Throw B.", "Watch LED_B illuminate instantly!", comps = listOf("sw", "l2")),
        ),
        experiments = listOf(
          "Try placing an SPST switch in series with BAT1.+ as a master power cutoff.",
        ),
        quiz = listOf(
          lQuiz("q1_04a", "What does 'SPDT' stand for?", listOf("Single-Phase Direct Terminal", "Single-Pole Double-Throw", "Series-Parallel Dual Transistor", "Solid-Power Diode Trigger"), 1, "SPDT means 1 moving contact (Single-Pole) that connects to 2 possible outputs (Double-Throw)."),
        ),
        conclusion = "Switches give safe, lossless mechanical control over power and signal routing.",
        relatedTypes = listOf("spst_switch", "spdt_switch", "push_button"),
      ),

      buildLesson(
        id = "l1_05",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 5,
        title = "Safe LED Current Limiting",
        minutes = 6,
        summary = "Calculate the exact series resistor needed to light an LED brightly without burning it out.",
        objectives = listOf(
          "Identify LED Anode (+) and Cathode (-)",
          "Use R = (V_supply - V_f) / I_led",
          "See why connecting an LED without a resistor overloads it",
        ),
        intro = "Unlike incandescent bulbs, LEDs are semiconductors whose current skyrockets exponentially once voltage passes their forward drop Vf (~2.0 V for Red, ~3.2 V for Blue).",
        theory = "To hold LED current safely around 10–20 mA from a 9 V battery, place a series resistor that absorbs the extra (9 V - 2 V) = 7 V drop: R = 7 V / 0.02 A = 350 Ω (330 Ω standard).",
        equations = listOf(
          lEq("Series Resistor Sizing", "R = (V_supply - V_f) / I_target", "Standard Red Vf ≈ 2.0 V, target 15–20 mA."),
        ),
        project = lProject(
          id = "gl_l1_05",
          name = "LED Current Limiter",
          desc = "9V battery + 330Ω resistor + Red LED + inline ammeter.",
          vis = VisualizationMode.REALISTIC,
          components = listOf(
            lComp("v1", "battery", "BAT1", -6f, 0f, params = mapOf("voltage" to "9.0")),
            lComp("r1", "resistor", "R_LIM", -1f, -3f, params = mapOf("resistance" to "330")),
            lComp("led", "led", "LED1", 5f, -1f, rot = 90, params = mapOf("color" to "Red", "forwardVoltage" to "2.0")),
            lComp("am", "ammeter", "AM1", 0f, 3f),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "r1", "p1"),
            lWire("w2", "r1", "p2", "led", "anode"),
            lWire("w3", "led", "cathode", "am", "neg"),
            lWire("w4", "am", "pos", "v1", "neg"),
            lWire("w5", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Simulate with 330 Ω", "Run simulation and read AM1 (~21 mA).", "LED1 glows brightly without overcurrent.", comps = listOf("r1", "led", "am"), requireSim = true),
          lStep(2, "Try 1 kΩ Resistor", "Use Quick Value on R_LIM to switch to 1 kΩ.", "Current drops to ~7 mA and LED dims gently.", comps = listOf("r1")),
        ),
        experiments = listOf(
          "Swap BAT1 to 5 V and set R_LIM to 220 Ω for ~13.6 mA.",
          "Inspect LED color bands on R_LIM in Realistic view!",
        ),
        quiz = listOf(
          lQuiz("q1_05a", "You have a 5 V supply and a Red LED (Vf = 2.0 V). What resistor limits current to 15 mA?", listOf("100 Ω", "200 Ω", "470 Ω", "1 kΩ"), 1, "R = (5.0 - 2.0) / 0.015 = 3.0 / 0.015 = 200 Ω (use 220 Ω standard)."),
          lQuiz("q1_05b", "Which LED terminal connects toward the more positive supply voltage?", listOf("Cathode (K)", "Anode (A)", "Gate (G)", "Base (B)"), 1, "Forward current enters the Anode (A) and exits the Cathode (K)."),
        ),
        conclusion = "Always pair LEDs with a calculated series resistor to protect both the diode and your power rail.",
        relatedTypes = listOf("led", "resistor", "battery"),
      ),

      buildLesson(
        id = "l1_06",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 6,
        title = "Series Circuits & Total Resistance",
        minutes = 5,
        summary = "See how series components share the same current while dividing supply voltage across each part.",
        objectives = listOf(
          "Compute equivalent series resistance R_total = R1 + R2",
          "Observe identical current everywhere in a series chain",
          "Measure partial voltage drops summing to Vin",
        ),
        intro = "In a series chain, components sit end-to-end along one single path. Every electron flowing through R1 must also flow through R2.",
        theory = "Because current is identical through all series elements, resistances add directly (R_eq = R1 + R2 + ...), and each resistor takes a share of the voltage proportional to its resistance.",
        equations = listOf(
          lEq("Series Resistance", "R_eq = R₁ + R₂ + ... + R_n", "Resistances add along one chain."),
          lEq("Same Current", "I_total = I₁ = I₂", "Only one path exists."),
        ),
        project = lProject(
          id = "gl_l1_06",
          name = "Series Resistor Chain",
          desc = "9V supply across three 1kΩ resistors with probes between stages.",
          components = listOf(
            lComp("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9.0")),
            lComp("am", "ammeter", "AM1", -2f, -3f),
            lComp("r1", "resistor", "R1", 2f, -3f, params = mapOf("resistance" to "1000")),
            lComp("r2", "resistor", "R2", 5f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            lComp("r3", "resistor", "R3", 1f, 3f, params = mapOf("resistance" to "1000")),
            lComp("vp", "voltage_probe", "V_after_R1", 5f, -3f),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "am", "pos"),
            lWire("w2", "am", "neg", "r1", "p1"),
            lWire("w3", "r1", "p2", "r2", "p1"),
            lWire("w4", "r1", "p2", "vp", "p"),
            lWire("w5", "r2", "p2", "r3", "p1"),
            lWire("w6", "r3", "p2", "v1", "neg"),
            lWire("w7", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Sum the Chain", "Three 1 kΩ resistors in series equal R_eq = 3 kΩ.", "Total current is 9 V / 3 kΩ = 3.0 mA.", comps = listOf("r1", "r2", "r3")),
          lStep(2, "Simulate & Verify", "Tap Simulate to read AM1 = 3.00 mA and V_after_R1 = 6.00 V.", "Each 1 kΩ resistor drops 3.0 V.", comps = listOf("am", "vp"), requireSim = true),
        ),
        experiments = listOf(
          "Change R3 to 3 kΩ so R_eq becomes 5 kΩ—verify total current becomes 1.80 mA.",
        ),
        quiz = listOf(
          lQuiz("q1_06a", "Two resistors (470 Ω and 530 Ω) are wired in series. What is R_eq?", listOf("250 Ω", "500 Ω", "1000 Ω (1 kΩ)", "60 Ω"), 2, "Series resistances add directly: 470 + 530 = 1000 Ω."),
        ),
        conclusion = "Series wiring sums resistances and shares a single common current.",
        relatedTypes = listOf("resistor", "ammeter", "voltage_probe"),
      ),

      buildLesson(
        id = "l1_07",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 7,
        title = "Parallel Branches & Equal Voltage",
        minutes = 6,
        summary = "Discover why household outlets and parallel loads share full source voltage while dividing current.",
        objectives = listOf(
          "Compute parallel resistance 1/Req = 1/R1 + 1/R2",
          "Observe independent branch currents",
          "Verify total parallel R_eq is always smaller than the smallest branch",
        ),
        intro = "In a parallel circuit, every branch connects directly across the same two voltage rails—just like lamps plugged into wall outlets in a home.",
        theory = "Adding another parallel path gives charge carriers an extra highway, so equivalent resistance DROPS and total current RISES while each branch keeps the full supply voltage.",
        equations = listOf(
          lEq("Two Parallel Resistors", "R_eq = (R₁ · R₂) / (R₁ + R₂)", "For equal resistors R, R_eq = R / 2."),
          lEq("Branch Currents", "I_total = I₁ + I₂", "Total supply current is the sum of all branches."),
        ),
        project = lProject(
          id = "gl_l1_07",
          name = "Parallel Branches Lab",
          desc = "10V source feeding parallel 1kΩ and 2kΩ branches with total Ammeter.",
          components = listOf(
            lComp("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10.0")),
            lComp("am", "ammeter", "AM_TOT", -2f, -3f),
            lComp("j1", "junction", "J1", 2f, -3f),
            lComp("r1", "resistor", "R1", 2f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            lComp("r2", "resistor", "R2", 6f, 0f, rot = 90, params = mapOf("resistance" to "2000")),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "am", "pos"),
            lWire("w2", "am", "neg", "j1", "node"),
            lWire("w3", "j1", "node", "r1", "p1"),
            lWire("w4", "j1", "node", "r2", "p1"),
            lWire("w5", "r1", "p2", "v1", "neg"),
            lWire("w6", "r2", "p2", "v1", "neg"),
            lWire("w7", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Inspect Parallel Rails", "Both R1 (1 kΩ) and R2 (2 kΩ) see the full 10.0 V across them.", "R1 draws 10 mA and R2 draws 5 mA.", comps = listOf("r1", "r2")),
          lStep(2, "Simulate Total Current", "Tap Simulate to see AM_TOT read 15.0 mA (= 10 mA + 5 mA).", "R_eq = (1k·2k)/(3k) = 666.7 Ω.", comps = listOf("am"), requireSim = true),
        ),
        experiments = listOf(
          "Change R2 to 1 kΩ—watch total current jump to 20.0 mA (R_eq = 500 Ω).",
        ),
        quiz = listOf(
          lQuiz("q1_07a", "What is the equivalent resistance of two 1 kΩ resistors wired in parallel?", listOf("2 kΩ", "1 kΩ", "500 Ω", "250 Ω"), 2, "Two equal 1 kΩ branches give R_eq = 1000 / 2 = 500 Ω."),
        ),
        conclusion = "Parallel wiring preserves full voltage across each load while sharing total current.",
        relatedTypes = listOf("resistor", "junction", "ammeter"),
      ),

      buildLesson(
        id = "l1_08",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 8,
        title = "Measuring Voltage Safely (Parallel)",
        minutes = 5,
        summary = "Learn proper Voltmeter connection technique in parallel with very high 10 MΩ input impedance.",
        objectives = listOf(
          "Wire a Voltmeter in parallel across a component",
          "Understand why Voltmeters have ~10 MΩ input resistance",
          "Read signed polarity (+ vs - lead)",
        ),
        intro = "To measure voltage across any component, a Voltmeter touches both ends in PARALLEL so it samples potential difference without stealing current from the circuit.",
        theory = "An ideal Voltmeter has infinite impedance. VoltLab's Voltmeter uses a realistic 10 MΩ input impedance—drawing less than 1 µA at 10 V.",
        equations = listOf(
          lEq("Voltmeter Rule", "Connect in PARALLEL: V_meter = V(+) - V(-)", "High 10 MΩ R_in avoids circuit loading."),
        ),
        project = lProject(
          id = "gl_l1_08",
          name = "Voltmeter Parallel Probe",
          desc = "9V battery across R1=3kΩ and R2=6kΩ with Voltmeter across R2.",
          components = listOf(
            lComp("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9.0")),
            lComp("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "3000")),
            lComp("r2", "resistor", "R2", 3f, 0f, rot = 90, params = mapOf("resistance" to "6000")),
            lComp("vm", "voltmeter", "VM1", 8f, 0f, rot = 90),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "r1", "p1"),
            lWire("w2", "r1", "p2", "r2", "p1"),
            lWire("w3", "r2", "p1", "vm", "pos"),
            lWire("w4", "r2", "p2", "v1", "neg"),
            lWire("w5", "vm", "neg", "v1", "neg"),
            lWire("w6", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Verify Parallel Leads", "VM1.+ connects above R2 and VM1.- connects below R2.", "Parallel across R2!", comps = listOf("vm", "r2"), pins = listOf("vm" to "pos", "vm" to "neg")),
          lStep(2, "Simulate & Read 6.00 V", "Run simulation to see VM1 measure 6.00 V across the 6 kΩ resistor.", "The remaining 3.00 V drops across R1.", comps = listOf("vm"), requireSim = true),
        ),
        experiments = listOf(
          "Move VM1 across R1 (tap R1.p1 and R1.p2) using Tap-to-Connect to measure 3.00 V directly.",
        ),
        quiz = listOf(
          lQuiz("q1_08a", "Why must a Voltmeter have a very high internal resistance (~10 MΩ)?", listOf("To increase circuit current", "To avoid diverting current and altering the measured voltage", "To generate heat", "To act as a fuse"), 1, "High impedance ensures negligible current flows into the meter, preserving true circuit voltages."),
        ),
        conclusion = "Voltmeters always connect in PARALLEL across two points whose potential difference you want to inspect.",
        relatedTypes = listOf("voltmeter", "multimeter"),
      ),

      buildLesson(
        id = "l1_09",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 9,
        title = "Measuring Current Safely (Series)",
        minutes = 5,
        summary = "Learn proper in-line series connection for Ammeters and Current Probes.",
        objectives = listOf(
          "Break a branch and insert an Ammeter in series",
          "Understand why Ammeters have near-zero shunt resistance (~5 mΩ)",
          "Know why shorting a Volt/Ammeter across a battery is dangerous",
        ),
        intro = "To count how many cars pass a lane, a tollbooth sits IN LINE with the road. Likewise, an Ammeter must be inserted IN SERIES inside the branch being measured.",
        theory = "Because an Ammeter uses a tiny ~5 mΩ shunt resistor, accidentally connecting an Ammeter in parallel across a voltage source creates a near-dead short circuit!",
        equations = listOf(
          lEq("Shunt Measurement", "I = V_shunt / R_shunt", "R_shunt ≈ 5 mΩ creates almost zero voltage burden."),
        ),
        project = lProject(
          id = "gl_l1_09",
          name = "Series Ammeter Lab",
          desc = "5V source through inline Ammeter into 250Ω load resistor.",
          components = listOf(
            lComp("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "5.0")),
            lComp("am", "ammeter", "AM1", -1f, -3f),
            lComp("r1", "resistor", "R_LOAD", 4f, 0f, rot = 90, params = mapOf("resistance" to "250")),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "am", "pos"),
            lWire("w2", "am", "neg", "r1", "p1"),
            lWire("w3", "r1", "p2", "v1", "neg"),
            lWire("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Inspect Series Path", "All current leaving V1.+ must enter AM1.IN+ and leave AM1.OUT- into R_LOAD.", "AM1 adds only 5 mΩ = 0.005 Ω to the 250 Ω loop.", comps = listOf("am")),
          lStep(2, "Run Simulation", "Tap Simulate to verify AM1 displays 20.0 mA.", "5.0 V / 250 Ω = 0.020 A.", comps = listOf("am", "r1"), requireSim = true),
        ),
        experiments = listOf(
          "Place a Current Probe inline on another leg using + Add Part -> Connect.",
        ),
        quiz = listOf(
          lQuiz("q1_09a", "What happens if you mistakenly connect an Ammeter directly across a 9 V battery in parallel?", listOf("It reads 9 V accurately", "Zero current flows", "Huge short-circuit current surges through the 5 mΩ shunt (blowing fuses!)", "Resistance rises to 10 MΩ"), 2, "Ammeters have near-zero internal resistance, so placing one across a stiff voltage rail causes a dangerous short circuit."),
        ),
        conclusion = "Voltmeter = Parallel (High R); Ammeter = Series (Near-Zero R).",
        relatedTypes = listOf("ammeter", "current_probe"),
      ),

      buildLesson(
        id = "l1_10",
        level = LearningLevel.LEVEL_1_BEGINNER,
        order = 10,
        title = "DC Motor Speed & Polarity Reversal",
        minutes = 6,
        summary = "Power a permanent-magnet DC motor and reverse its spin direction by swapping polarity.",
        objectives = listOf(
          "Drive a DC motor and observe live RPM",
          "Scale motor speed by changing supply voltage",
          "Reverse motor rotation CW ↔ CCW using a DPDT or negative voltage",
        ),
        intro = "DC motors convert electrical current into spinning mechanical torque. Reversing the voltage polarity flips the Lorentz force and spins the shaft in the opposite direction.",
        theory = "An unloaded permanent-magnet DC motor turns at speed proportional to its speed constant Kv (RPM/V) times terminal voltage: RPM ≈ Kv · (V - I·Ra).",
        equations = listOf(
          lEq("Motor Speed", "RPM ≈ K_v · (V_term - I · R_a)", "Positive V spins CW; negative V reverses to CCW."),
        ),
        project = lProject(
          id = "gl_l1_10",
          name = "DC Motor & Polarity",
          desc = "6V battery pack + switch spinning a 300 RPM/V DC motor.",
          vis = VisualizationMode.REALISTIC,
          mode = AnalysisMode.TRANSIENT,
          dt = 0.01,
          dur = 1.0,
          components = listOf(
            lComp("v1", "dc_voltage_source", "V_PWR", -6f, 0f, params = mapOf("voltage" to "6.0")),
            lComp("sw", "spst_switch", "SW1", -1f, -3f, params = mapOf("closed" to "true")),
            lComp("m1", "dc_motor", "M1", 5f, 0f, rot = 90, params = mapOf("armatureR" to "12.0", "kv" to "300.0")),
            lComp("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            lWire("w1", "v1", "pos", "sw", "p1"),
            lWire("w2", "sw", "p2", "m1", "p1"),
            lWire("w3", "m1", "p2", "v1", "neg"),
            lWire("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
        steps = listOf(
          lStep(1, "Simulate Forward Spin", "Tap Simulate to watch M1 spin smoothly and check its live RPM reading.", "At 6 V, speed sits near ~1800 RPM.", comps = listOf("m1"), requireSim = true),
          lStep(2, "Reverse Polarity!", "Use Quick Value on V_PWR and set Voltage to -6 V.", "Watch the live rotor arrow reverse direction!", comps = listOf("v1", "m1")),
        ),
        experiments = listOf(
          "Lower V_PWR to 3.0 V and verify RPM halves cleanly.",
        ),
        quiz = listOf(
          lQuiz("q1_10a", "How do you reverse the spin direction of a permanent-magnet brushed DC motor?", listOf("Add a series resistor", "Reverse the polarity of the applied DC voltage", "Attach a ground wire to the shaft", "Double the voltage"), 1, "Flipping voltage polarity reverses armature current and magnetic torque direction."),
        ),
        conclusion = "You finished Level 1 Foundations! Next up: Level 2 explores KVL, KCL, dividers, capacitors, and inductors.",
        relatedTypes = listOf("dc_motor", "dpdt_switch", "battery_pack"),
      ),
    )
  }
}
