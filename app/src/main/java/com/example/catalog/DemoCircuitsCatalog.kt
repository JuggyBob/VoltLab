package com.example.catalog

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.DemoCircuit
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.VisualizationMode
import com.example.model.Wire

object DemoCircuitsCatalog {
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

  val all: List<DemoCircuit> by lazy {
    listOf(
      // 1. Voltage Divider & Multimeter
      DemoCircuit(
        id = "demo_voltage_divider",
        title = "Resistive Voltage Divider",
        category = "DC Fundamentals",
        difficulty = "Beginner",
        description = "Classic 9V series divider with 1 kΩ and 2 kΩ resistors producing an exact 6.0 V midpoint.",
        learningObjectives = listOf("Apply Ohm's Law and Kirchhoff's Voltage Law", "Verify Vout = Vin · R2 / (R1 + R2)"),
        whatToObserve = "The Voltmeter reads exactly 6.00 V at the midpoint node and current is 3.00 mA.",
        project =
          CircuitProject(
            id = "demo_voltage_divider",
            name = "Voltage Divider (9V → 6V)",
            description = "9 V DC source across 1 kΩ + 2 kΩ with Voltmeter and Ammeter.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "9.0")),
                c("am1", "ammeter", "AM1", -2f, -4f),
                c("r1", "resistor", "R1", 2f, -2f, rot = 90, params = mapOf("resistance" to "1000")),
                c("j1", "junction", "J1", 2f, 1f),
                c("r2", "resistor", "R2", 2f, 4f, rot = 90, params = mapOf("resistance" to "2000")),
                c("vm1", "voltmeter", "VM1", 7f, 3f, rot = 90),
                c("gnd", "ground", "GND", -6f, 7f),
              ),
            wires =
              listOf(
                w("w1", "v1", "pos", "am1", "pos"),
                w("w2", "am1", "neg", "r1", "p1"),
                w("w3", "r1", "p2", "j1", "node"),
                w("w4", "j1", "node", "r2", "p1"),
                w("w5", "j1", "node", "vm1", "pos"),
                w("w6", "r2", "p2", "v1", "neg"),
                w("w7", "vm1", "neg", "v1", "neg"),
                w("w8", "v1", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 2. Series & Parallel Resistor Network
      DemoCircuit(
        id = "demo_series_parallel",
        title = "Series & Parallel Network",
        category = "DC Fundamentals",
        difficulty = "Beginner",
        description = "1 kΩ series resistor feeding two parallel 2 kΩ branches (1 kΩ equivalent) on 10 V.",
        learningObjectives = listOf("Compute parallel equivalent R_p = (R2·R3)/(R2+R3)", "Observe KCL current splitting"),
        whatToObserve = "Total current is 5.00 mA splitting into 2.50 mA per parallel branch; midpoint sits at 5.00 V.",
        project =
          CircuitProject(
            id = "demo_series_parallel",
            name = "Series-Parallel Network",
            description = "10 V source into 1 kΩ + (2 kΩ || 2 kΩ).",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("v1", "dc_voltage_source", "V1", -7f, 0f, params = mapOf("voltage" to "10.0")),
                c("r1", "resistor", "R1", -2f, -3f, params = mapOf("resistance" to "1000")),
                c("j1", "junction", "J1", 2f, -3f),
                c("r2", "resistor", "R2", 2f, 1f, rot = 90, params = mapOf("resistance" to "2000")),
                c("r3", "resistor", "R3", 6f, 1f, rot = 90, params = mapOf("resistance" to "2000")),
                c("vp1", "voltage_probe", "Vmid", 2f, -5f),
                c("gnd", "ground", "GND", -7f, 5f),
              ),
            wires =
              listOf(
                w("w1", "v1", "pos", "r1", "p1"),
                w("w2", "r1", "p2", "j1", "node"),
                w("w3", "j1", "node", "vp1", "p"),
                w("w4", "j1", "node", "r2", "p1"),
                w("w5", "j1", "node", "r3", "p1"),
                w("w6", "r2", "p2", "v1", "neg"),
                w("w7", "r3", "p2", "v1", "neg"),
                w("w8", "v1", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 3. LED Current Limiting & Realistic View
      DemoCircuit(
        id = "demo_led_circuit",
        title = "LED & Current-Limiting Resistor",
        category = "DC Fundamentals",
        difficulty = "Beginner",
        description = "9 V battery, toggle switch, 330 Ω resistor, and bright Red LED shown in Realistic mode.",
        learningObjectives = listOf("Size series resistor using R = (Vbat - Vf)/I", "Toggle switch live"),
        whatToObserve = "Current stabilizes near ~20 mA and the LED glows brightly. Open the switch to turn it off.",
        project =
          CircuitProject(
            id = "demo_led_circuit",
            name = "Battery + Switch + LED",
            description = "Classic Tinkercad-style 9 V battery, switch, 330 Ω resistor, and Red LED.",
            isDemo = true,
            preferredVisualization = VisualizationMode.REALISTIC,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("bat", "battery", "BAT1", -6f, 0f, params = mapOf("voltage" to "9.0", "preset" to "9V Alkaline")),
                c("sw", "spst_switch", "SW1", -1f, -3f, params = mapOf("closed" to "true")),
                c("r1", "resistor", "R1", 4f, -3f, params = mapOf("resistance" to "330")),
                c("led", "led", "LED1", 7f, 1f, rot = 90, params = mapOf("color" to "Red", "forwardVoltage" to "2.0")),
                c("am", "ammeter", "AM1", 0f, 4f),
                c("gnd", "ground", "GND", -6f, 5f),
              ),
            wires =
              listOf(
                w("w1", "bat", "pos", "sw", "p1"),
                w("w2", "sw", "p2", "r1", "p1"),
                w("w3", "r1", "p2", "led", "anode"),
                w("w4", "led", "cathode", "am", "pos"),
                w("w5", "am", "neg", "bat", "neg"),
                w("w6", "bat", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 4. Switch-Controlled Lamp
      DemoCircuit(
        id = "demo_switch_lamp",
        title = "Two-Lamp Switch Control",
        category = "Electromechanical",
        difficulty = "Beginner",
        description = "SPDT selector toggling between a single 6 V lamp and a parallel pair of lamps.",
        learningObjectives = listOf("Compare parallel lamp brightness", "Operate an SPDT selector switch"),
        whatToObserve = "Both throws receive full 6 V so all energized lamps glow at rated brightness.",
        project =
          CircuitProject(
            id = "demo_switch_lamp",
            name = "Switch-Controlled Lamps",
            description = "6 V battery pack + SPDT switch controlling filament lamps.",
            isDemo = true,
            preferredVisualization = VisualizationMode.REALISTIC,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("bp", "battery_pack", "BP1", -7f, 0f, params = mapOf("voltage" to "6.0")),
                c("sw", "spdt_switch", "SW1", -2f, -2f, params = mapOf("position" to "A")),
                c("lp1", "lamp", "LP1", 4f, -3f, params = mapOf("ratedV" to "6.0", "ratedW" to "1.5")),
                c("lp2", "lamp", "LP2", 4f, 1f, params = mapOf("ratedV" to "6.0", "ratedW" to "1.5")),
                c("lp3", "lamp", "LP3", 4f, 5f, params = mapOf("ratedV" to "6.0", "ratedW" to "1.5")),
                c("gnd", "ground", "GND", -7f, 5f),
              ),
            wires =
              listOf(
                w("w1", "bp", "pos", "sw", "com"),
                w("w2", "sw", "a", "lp1", "p1"),
                w("w3", "sw", "b", "lp2", "p1"),
                w("w3b", "sw", "b", "lp3", "p1"),
                w("w4", "lp1", "p2", "bp", "neg"),
                w("w5", "lp2", "p2", "bp", "neg"),
                w("w5b", "lp3", "p2", "bp", "neg"),
                w("w6", "bp", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 5. RC Charging & Discharging Transient
      DemoCircuit(
        id = "demo_rc_transient",
        title = "RC Charge & Square Filter",
        category = "Transients & Filters",
        difficulty = "Beginner",
        description = "10 kΩ + 1 µF RC network driven by a 25 Hz square wave with dual-channel Oscilloscope.",
        learningObjectives = listOf("Observe τ = R·C = 10 ms exponential charging", "Compare Vin vs Vcap on Scope"),
        whatToObserve = "Open the Oscilloscope drawer to see the crisp square input (CH1) and smooth exponential capacitor trace (CH2).",
        project =
          CircuitProject(
            id = "demo_rc_transient",
            name = "RC Transient & Scope",
            description = "Square wave RC charge/discharge with 2-channel Oscilloscope.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0005, durationSec = 0.12),
            components =
              listOf(
                c("fg", "function_generator", "FG1", -7f, 0f, params = mapOf("waveform" to "Square", "amplitude" to "5.0", "frequency" to "25.0", "offset" to "5.0")),
                c("r1", "resistor", "R1", -2f, -3f, params = mapOf("resistance" to "10000")),
                c("j1", "junction", "J1", 2f, -3f),
                c("c1", "capacitor", "C1", 2f, 1f, rot = 90, params = mapOf("capacitance" to "1e-6")),
                c("osc", "oscilloscope", "OSC1", 7f, 0f),
                c("gnd", "ground", "GND", -7f, 5f),
              ),
            wires =
              listOf(
                w("w1", "fg", "pos", "r1", "p1"),
                w("w2", "fg", "pos", "osc", "ch1"),
                w("w3", "r1", "p2", "j1", "node"),
                w("w4", "j1", "node", "c1", "p1"),
                w("w5", "j1", "node", "osc", "ch2"),
                w("w6", "c1", "p2", "fg", "neg"),
                w("w7", "osc", "gnd", "fg", "neg"),
                w("w8", "fg", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 6. RL Step Response
      DemoCircuit(
        id = "demo_rl_transient",
        title = "RL Inductor Step Response",
        category = "Transients & Filters",
        difficulty = "Intermediate",
        description = "100 mH inductor + 100 Ω resistor driven by a 5 V pulse generator (τ = L/R = 1 ms).",
        learningObjectives = listOf("Inspect inductive current ramp and counter-EMF voltage spikes"),
        whatToObserve = "Check the Current Probe & Oscilloscope (CH1 before L1, CH2 across R1; VL = CH1 - CH2) to see exponential current rise and inductive kick across L1.",
        project =
          CircuitProject(
            id = "demo_rl_transient",
            name = "RL Step Response",
            description = "100 mH inductor and 100 Ω resistor pulse response.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0002, durationSec = 0.05),
            components =
              listOf(
                c("pls", "pulse_generator", "PLS1", -7f, 0f, params = mapOf("vLow" to "0.0", "vHigh" to "5.0", "frequency" to "100.0", "dutyCycle" to "50.0")),
                c("ip", "current_probe", "IP1", -2f, -3f),
                c("l1", "inductor", "L1", 3f, -3f, params = mapOf("inductance" to "0.1", "seriesResistance" to "2.0")),
                c("r1", "resistor", "R1", 5f, 1f, rot = 90, params = mapOf("resistance" to "100")),
                c("vp", "voltage_probe", "V_R1", 5f, -3f),
                c("osc", "oscilloscope", "OSC1", 9f, 0f),
                c("gnd", "ground", "GND", -7f, 5f),
              ),
            wires =
              listOf(
                w("w1", "pls", "pos", "ip", "p1"),
                w("w2", "ip", "p2", "l1", "p1"),
                w("w3", "l1", "p2", "r1", "p1"),
                w("w4", "l1", "p2", "vp", "p"),
                w("w5", "l1", "p1", "osc", "ch1"),
                w("w6", "l1", "p2", "osc", "ch2"),
                w("w7", "r1", "p2", "pls", "neg"),
                w("w8", "osc", "gnd", "pls", "neg"),
                w("w9", "pls", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 7. RLC Bandpass / Resonant Circuit (AC & Transient)
      DemoCircuit(
        id = "demo_rlc_resonance",
        title = "Series RLC Resonance",
        category = "Transients & Filters",
        difficulty = "Intermediate",
        description = "Underdamped RLC tank (10 mH, 1 µF, 22 Ω) resonant at f₀ ≈ 1.59 kHz — great for AC Sweep & Transient!",
        learningObjectives = listOf("Run AC Frequency Sweep to view the resonant Bode peak", "Observe underdamped ringing in Transient mode"),
        whatToObserve = "Switch to AC Frequency Sweep to see resonance peak at ~1.6 kHz, or run Transient for damped sinusoidal ringing.",
        project =
          CircuitProject(
            id = "demo_rlc_resonance",
            name = "RLC Resonant Tank",
            description = "Series RLC network tuned to ~1.59 kHz.",
            isDemo = true,
            simulationSettings =
              SimulationSettings(
                AnalysisMode.TRANSIENT,
                timeStepSec = 0.00005,
                durationSec = 0.02,
                acStartHz = 50.0,
                acStopHz = 100000.0,
              ),
            components =
              listOf(
                c("fg", "function_generator", "FG1", -7f, 0f, params = mapOf("waveform" to "Square", "amplitude" to "5.0", "frequency" to "200.0", "offset" to "0.0")),
                c("l1", "inductor", "L1", -2f, -3f, params = mapOf("inductance" to "10e-3", "seriesResistance" to "2.0")),
                c("c1", "capacitor", "C1", 3f, -3f, params = mapOf("capacitance" to "1e-6")),
                c("r1", "resistor", "R1", 5f, 1f, rot = 90, params = mapOf("resistance" to "22.0")),
                c("vp", "voltage_probe", "Vout", 5f, -3f),
                c("gnd", "ground", "GND", -7f, 5f),
              ),
            wires =
              listOf(
                w("w1", "fg", "pos", "l1", "p1"),
                w("w2", "l1", "p2", "c1", "p1"),
                w("w3", "c1", "p2", "r1", "p1"),
                w("w4", "c1", "p2", "vp", "p"),
                w("w5", "r1", "p2", "fg", "neg"),
                w("w6", "fg", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 8. Full-Wave Bridge Rectifier + Smoothing Cap
      DemoCircuit(
        id = "demo_bridge_rectifier",
        title = "Full-Wave Bridge Rectifier",
        category = "Power Electronics",
        difficulty = "Intermediate",
        description = "12 Vpk 50 Hz AC source rectified by a 4-diode bridge into a 100 µF filter capacitor and 1 kΩ load.",
        learningObjectives = listOf("Observe 100 Hz full-wave ripple voltage", "See ~1.4 V dual-diode forward drop"),
        whatToObserve = "CH1 shows the ±12 V AC sine wave; CH2 shows smoothed ~10.5 V DC with slight ripple.",
        project =
          CircuitProject(
            id = "demo_bridge_rectifier",
            name = "Full-Wave Bridge Rectifier",
            description = "AC-to-DC bridge rectifier with capacitive smoothing.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0005, durationSec = 0.08),
            components =
              listOf(
                c("ac", "ac_voltage_source", "VAC1", -8f, 0f, params = mapOf("amplitude" to "12.0", "frequency" to "50.0")),
                c("br", "bridge_rectifier", "BR1", -2f, 0f),
                c("c1", "capacitor_electrolytic", "C1", 3f, 0f, rot = 90, params = mapOf("capacitance" to "100e-6")),
                c("r1", "resistor", "Rload", 7f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
                c("osc", "oscilloscope", "OSC1", 3f, -5f),
                c("gnd", "ground", "GND", 3f, 5f),
              ),
            wires =
              listOf(
                w("w1", "ac", "pos", "br", "ac1"),
                w("w2", "ac", "neg", "br", "ac2"),
                w("w3", "ac", "pos", "osc", "ch1"),
                w("w4", "br", "pos", "c1", "p1"),
                w("w5", "br", "pos", "r1", "p1"),
                w("w6", "br", "pos", "osc", "ch2"),
                w("w7", "br", "neg", "c1", "p2"),
                w("w8", "br", "neg", "r1", "p2"),
                w("w9", "br", "neg", "gnd", "gnd"),
                w("w10", "osc", "gnd", "gnd", "gnd"),
              ),
          ),
      ),

      // 9. Zener Diode Voltage Regulator
      DemoCircuit(
        id = "demo_zener_regulator",
        title = "Zener 5.1 V Voltage Regulator",
        category = "Power Electronics",
        difficulty = "Beginner",
        description = "Shunt regulation clamping a 12 V input down to ~5.1 V across a 1 kΩ load.",
        learningObjectives = listOf("Understand reverse Zener breakdown clamping", "Calculate series resistor dissipation"),
        whatToObserve = "Voltmeter reads ~5.1 V across ZD1 and Rload even though the input supply is 12 V.",
        project =
          CircuitProject(
            id = "demo_zener_regulator",
            name = "Zener 5.1V Regulator",
            description = "12 V DC → 220 Ω → 5.1 V Zener + 1 kΩ load.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("v1", "dc_voltage_source", "V1", -7f, 0f, params = mapOf("voltage" to "12.0")),
                c("r1", "resistor", "Rs", -2f, -3f, params = mapOf("resistance" to "220")),
                c("zd", "zener_diode", "ZD1", 2f, 0f, rot = 270, params = mapOf("zenerVoltage" to "5.1")),
                c("rl", "resistor", "Rload", 6f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
                c("vm", "voltmeter", "VM1", 6f, -5f),
                c("gnd", "ground", "GND", -7f, 5f),
              ),
            wires =
              listOf(
                w("w1", "v1", "pos", "r1", "p1"),
                w("w2", "r1", "p2", "zd", "cathode"),
                w("w3", "r1", "p2", "rl", "p1"),
                w("w4", "r1", "p2", "vm", "pos"),
                w("w5", "zd", "anode", "v1", "neg"),
                w("w6", "rl", "p2", "v1", "neg"),
                w("w7", "vm", "neg", "v1", "neg"),
                w("w8", "v1", "neg", "gnd", "gnd"),
              ),
          ),
      ),

      // 10. NPN Transistor Switch (LDR Night Light)
      DemoCircuit(
        id = "demo_npn_switch",
        title = "NPN Transistor LED Switch",
        category = "Semiconductors",
        difficulty = "Intermediate",
        description = "2N2222 NPN BJT saturated by a logic switch through a 4.7 kΩ base resistor to drive a 9 V LED.",
        learningObjectives = listOf("Verify Vbe ≈ 0.7 V and saturated Vce < 0.2 V", "Observe current gain Ic ≈ β·Ib"),
        whatToObserve = "Toggle Logic Switch IN1 between 1 and 0 to watch Q1 saturate and illuminate LED1.",
        project =
          CircuitProject(
            id = "demo_npn_switch",
            name = "NPN Transistor Switch",
            description = "Low-side 2N2222 NPN switch driving LED load.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("sw", "logic_switch", "IN1", -7f, 0f, params = mapOf("state" to "true", "vHigh" to "5.0")),
                c("rb", "resistor", "Rb", -2f, 0f, params = mapOf("resistance" to "4700")),
                c("q1", "npn_bjt", "Q1", 3f, 0f, params = mapOf("beta" to "150")),
                c("vcc", "power_rail", "VCC", 4f, -7f, params = mapOf("voltage" to "9.0")),
                c("rc", "resistor", "Rc", 4f, -5f, rot = 90, params = mapOf("resistance" to "330")),
                c("led", "led", "LED1", 4f, -3f, rot = 90, params = mapOf("color" to "Green", "forwardVoltage" to "2.1")),
                c("gnd", "ground", "GND", 4f, 4f),
              ),
            wires =
              listOf(
                w("w1", "sw", "out", "rb", "p1"),
                w("w2", "rb", "p2", "q1", "b"),
                w("w3", "vcc", "vcc", "rc", "p1"),
                w("w4", "rc", "p2", "led", "anode"),
                w("w5", "led", "cathode", "q1", "c"),
                w("w6", "q1", "e", "gnd", "gnd"),
              ),
          ),
      ),

      // 11. Common-Emitter BJT Amplifier
      DemoCircuit(
        id = "demo_ce_amplifier",
        title = "Common-Emitter Amplifier",
        category = "Analog & Amplifiers",
        difficulty = "Advanced",
        description = "Class-A voltage-divider biased NPN amplifier boosting a 20 mV sine signal with inverted gain.",
        learningObjectives = listOf("Observe DC bias point & AC voltage gain", "Inspect inverted output waveform on Scope"),
        whatToObserve = "CH1 shows the tiny 20 mV input sine wave; CH2 shows the amplified, 180°-inverted collector waveform.",
        project =
          CircuitProject(
            id = "demo_ce_amplifier",
            name = "Common-Emitter Amplifier",
            description = "Voltage-divider biased NPN Class-A audio amplifier.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0001, durationSec = 0.02),
            components =
              listOf(
                c("vcc", "power_rail", "VCC", 4f, -7f, params = mapOf("voltage" to "12.0")),
                c("fg", "function_generator", "VIN", -9f, 0f, params = mapOf("waveform" to "Sine", "amplitude" to "0.02", "frequency" to "200.0")),
                c("cin", "capacitor", "Cin", -5f, 0f, params = mapOf("capacitance" to "10e-6")),
                c("r1", "resistor", "R1", -1f, -4f, rot = 90, params = mapOf("resistance" to "47000")),
                c("r2", "resistor", "R2", -1f, 4f, rot = 90, params = mapOf("resistance" to "10000")),
                c("q1", "npn_bjt", "Q1", 3f, 0f, params = mapOf("beta" to "180")),
                c("rc", "resistor", "Rc", 4f, -4f, rot = 90, params = mapOf("resistance" to "2200")),
                c("re", "resistor", "Re", 4f, 4f, rot = 90, params = mapOf("resistance" to "470")),
                c("cout", "capacitor", "Cout", 7f, -2f, params = mapOf("capacitance" to "10e-6")),
                c("rl", "resistor", "RL", 10f, 1f, rot = 90, params = mapOf("resistance" to "10000")),
                c("osc", "oscilloscope", "OSC1", 10f, -5f),
                c("gnd", "ground", "GND", 0f, 8f),
              ),
            wires =
              listOf(
                w("w1", "fg", "pos", "cin", "p1"),
                w("w2", "fg", "pos", "osc", "ch1"),
                w("w3", "cin", "p2", "q1", "b"),
                w("w4", "r1", "p2", "q1", "b"),
                w("w5", "r2", "p1", "q1", "b"),
                w("w6", "vcc", "vcc", "r1", "p1"),
                w("w7", "vcc", "vcc", "rc", "p1"),
                w("w8", "rc", "p2", "q1", "c"),
                w("w9", "q1", "c", "cout", "p1"),
                w("w10", "cout", "p2", "rl", "p1"),
                w("w11", "cout", "p2", "osc", "ch2"),
                w("w12", "q1", "e", "re", "p1"),
                w("w13", "fg", "neg", "gnd", "gnd"),
                w("w14", "r2", "p2", "gnd", "gnd"),
                w("w15", "re", "p2", "gnd", "gnd"),
                w("w16", "rl", "p2", "gnd", "gnd"),
                w("w17", "osc", "gnd", "gnd", "gnd"),
              ),
          ),
      ),

      // 12. Op-Amp Inverting Amplifier
      DemoCircuit(
        id = "demo_opamp_inverting",
        title = "Op-Amp Inverting Amplifier (Av = -5)",
        category = "Analog & Amplifiers",
        difficulty = "Intermediate",
        description = "Precision operational amplifier with Rin = 1 kΩ and Rf = 5 kΩ amplifying a 1 V sine by -5×.",
        learningObjectives = listOf("Verify virtual ground at the '-' input", "Confirm Av = -Rf / Rin = -5"),
        whatToObserve = "1 Vpk input (CH1) is inverted and amplified to 5 Vpk output (CH2).",
        project =
          CircuitProject(
            id = "demo_opamp_inverting",
            name = "Op-Amp Inverting Amp (-5x)",
            description = "Op-amp inverting gain stage with dual ±12 V rails.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0002, durationSec = 0.05),
            components =
              listOf(
                c("vp", "power_rail", "+12V", 1f, -6f, params = mapOf("voltage" to "12.0")),
                c("vn", "power_rail", "-12V", 1f, 6f, params = mapOf("voltage" to "-12.0")),
                c("fg", "function_generator", "VIN", -8f, 1f, params = mapOf("waveform" to "Sine", "amplitude" to "1.0", "frequency" to "50.0")),
                c("rin", "resistor", "Rin", -4f, 1f, params = mapOf("resistance" to "1000")),
                c("rf", "resistor", "Rf", 1f, -4f, params = mapOf("resistance" to "5000")),
                c("u1", "opamp", "U1", 1f, 0f),
                c("osc", "oscilloscope", "OSC1", 7f, 0f),
                c("gnd", "ground", "GND", -8f, 5f),
              ),
            wires =
              listOf(
                w("w1", "fg", "pos", "rin", "p1"),
                w("w2", "fg", "pos", "osc", "ch1"),
                w("w3", "rin", "p2", "u1", "in_n"),
                w("w4", "rf", "p1", "u1", "in_n"),
                w("w5", "rf", "p2", "u1", "out"),
                w("w6", "u1", "out", "osc", "ch2"),
                w("w7", "u1", "in_p", "gnd", "gnd"),
                w("w8", "fg", "neg", "gnd", "gnd"),
                w("w9", "osc", "gnd", "gnd", "gnd"),
                w("w10", "vp", "vcc", "u1", "vcc"),
                w("w11", "vn", "vcc", "u1", "vee"),
              ),
          ),
      ),

      // 13. 555 Timer Astable Oscillator
      DemoCircuit(
        id = "demo_555_astable",
        title = "555 Timer Astable Oscillator",
        category = "Oscillators & Timers",
        difficulty = "Intermediate",
        description = "Classic NE555 astable multivibrator generating continuous square pulses to flash an LED.",
        learningObjectives = listOf("Verify f = 1.44 / ((R1+2·R2)·C)", "Inspect capacitor sawtooth & OUT square wave"),
        whatToObserve = "CH1 shows the 555 square output; CH2 shows the capacitor charging between 1/3 Vcc (1.67 V) and 2/3 Vcc (3.33 V)!",
        project =
          CircuitProject(
            id = "demo_555_astable",
            name = "555 Astable Oscillator",
            description = "NE555 oscillator with R1=1k, R2=10k, C=10µF.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.002, durationSec = 0.8),
            components =
              listOf(
                c("vcc", "power_rail", "VCC", -4f, -8f, params = mapOf("voltage" to "5.0")),
                c("r1", "resistor", "R1", -4f, -5f, rot = 90, params = mapOf("resistance" to "1000")),
                c("r2", "resistor", "R2", -4f, -2f, rot = 90, params = mapOf("resistance" to "10000")),
                c("c1", "capacitor", "C1", -4f, 3f, rot = 90, params = mapOf("capacitance" to "10e-6")),
                c("u1", "timer_555", "U1", 2f, 0f),
                c("rled", "resistor", "Rled", 6f, 0f, params = mapOf("resistance" to "220")),
                c("led", "led", "LED1", 10f, 2f, rot = 90, params = mapOf("color" to "Amber", "forwardVoltage" to "2.0")),
                c("osc", "oscilloscope", "OSC1", 8f, -5f),
                c("gnd", "ground", "GND", 2f, 7f),
              ),
            wires =
              listOf(
                w("w1", "vcc", "vcc", "r1", "p1"),
                w("w2", "vcc", "vcc", "u1", "vcc"),
                w("w3", "vcc", "vcc", "u1", "reset"),
                w("w4", "r1", "p2", "r2", "p1"),
                w("w5", "r1", "p2", "u1", "disch"),
                w("w6", "r2", "p2", "c1", "p1"),
                w("w7", "r2", "p2", "u1", "thresh"),
                w("w8", "r2", "p2", "u1", "trig"),
                w("w9", "r2", "p2", "osc", "ch2"),
                w("w10", "u1", "out", "rled", "p1"),
                w("w11", "u1", "out", "osc", "ch1"),
                w("w12", "rled", "p2", "led", "anode"),
                w("w13", "c1", "p2", "gnd", "gnd"),
                w("w14", "u1", "gnd", "gnd", "gnd"),
                w("w15", "led", "cathode", "gnd", "gnd"),
                w("w16", "osc", "gnd", "gnd", "gnd"),
              ),
          ),
      ),

      // 14. Logic Gates Half-Adder (XOR + AND)
      DemoCircuit(
        id = "demo_half_adder",
        title = "Digital Half-Adder (XOR + AND)",
        category = "Digital Logic",
        difficulty = "Beginner",
        description = "Adds two 1-bit binary inputs A and B using an XOR gate (Sum) and AND gate (Carry).",
        learningObjectives = listOf("Verify binary addition truth table 0+0=00, 1+0=01, 1+1=10"),
        whatToObserve = "Toggle inputs A and B: when both are 1, Sum turns 0 and Carry turns 1!",
        project =
          CircuitProject(
            id = "demo_half_adder",
            name = "1-Bit Half Adder",
            description = "Combinational Sum (XOR) + Carry (AND) circuit.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("inA", "logic_switch", "A", -7f, -2f, params = mapOf("state" to "true")),
                c("inB", "logic_switch", "B", -7f, 2f, params = mapOf("state" to "true")),
                c("xor1", "gate_xor", "SUM_XOR", 0f, -2f),
                c("and1", "gate_and", "CARRY_AND", 0f, 3f),
                c("indS", "logic_indicator", "SUM", 6f, -2f),
                c("indC", "logic_indicator", "CARRY", 6f, 3f),
                c("gnd", "ground", "GND", -7f, 6f),
              ),
            wires =
              listOf(
                w("w1", "inA", "out", "xor1", "a"),
                w("w2", "inA", "out", "and1", "a"),
                w("w3", "inB", "out", "xor1", "b"),
                w("w4", "inB", "out", "and1", "b"),
                w("w5", "xor1", "y", "indS", "in"),
                w("w6", "and1", "y", "indC", "in"),
              ),
          ),
      ),

      // 15. D Flip-Flop Frequency Divider
      DemoCircuit(
        id = "demo_dff_divider",
        title = "D Flip-Flop Divide-by-2",
        category = "Digital Logic",
        difficulty = "Intermediate",
        description = "Rising-edge D Flip-Flop with Q' wired back to D, dividing the input clock frequency by 2.",
        learningObjectives = listOf("Understand sequential edge-triggered feedback", "Verify 50% duty cycle output"),
        whatToObserve = "Scope CH1 shows the 8 Hz clock; CH2 shows Q toggling cleanly at 4 Hz!",
        project =
          CircuitProject(
            id = "demo_dff_divider",
            name = "D Flip-Flop Toggle Divider",
            description = "Sequential divide-by-2 frequency divider.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.002, durationSec = 0.8),
            components =
              listOf(
                c("clk", "clock_generator", "CLK", -6f, 1f, params = mapOf("frequency" to "8.0")),
                c("dff", "flipflop_d", "FF1", 0f, 0f),
                c("ind", "logic_indicator", "Q_OUT", 6f, -1f),
                c("osc", "oscilloscope", "OSC1", 6f, 3f),
                c("gnd", "ground", "GND", -6f, 5f),
              ),
            wires =
              listOf(
                w("w1", "clk", "out", "dff", "clk"),
                w("w2", "clk", "out", "osc", "ch1"),
                w("w3", "dff", "qn", "dff", "d"),
                w("w4", "dff", "q", "ind", "in"),
                w("w5", "dff", "q", "osc", "ch2"),
                w("w6", "clk", "gnd", "gnd", "gnd"),
                w("w7", "osc", "gnd", "gnd", "gnd"),
              ),
          ),
      ),

      // 16. 4-Bit Binary Counter + LED Bar
      DemoCircuit(
        id = "demo_4bit_counter",
        title = "4-Bit Binary Counter & LED Bar",
        category = "Digital Logic",
        difficulty = "Intermediate",
        description = "Clocked 4-bit counter driving a 4-LED bar graph through 220 Ω resistors plus Logic Analyzer.",
        learningObjectives = listOf("Watch 0000 → 1111 binary counting live", "Inspect Q0..Q3 timing on Scope"),
        whatToObserve = "LEDs count 0 to 15 in binary at 4 Hz while Logic Analyzer records all 4 bits.",
        project =
          CircuitProject(
            id = "demo_4bit_counter",
            name = "4-Bit Binary Counter",
            description = "Clock → 4-bit Counter → 4-LED Bar + Logic Analyzer.",
            isDemo = true,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.005, durationSec = 2.5),
            components =
              listOf(
                c("clk", "clock_generator", "CLK", -8f, -1f, params = mapOf("frequency" to "4.0")),
                c("rst", "logic_switch", "RST", -8f, 2f, params = mapOf("state" to "false")),
                c("cnt", "counter_4bit", "CNT1", -3f, 0f),
                c("r0", "resistor", "R0", 2f, -3f, params = mapOf("resistance" to "220")),
                c("r1", "resistor", "R1", 2f, -1f, params = mapOf("resistance" to "220")),
                c("r2", "resistor", "R2", 2f, 1f, params = mapOf("resistance" to "220")),
                c("r3", "resistor", "R3", 2f, 3f, params = mapOf("resistance" to "220")),
                c("bar", "led_array", "BAR1", 7f, 0f),
                c("la", "logic_analyzer", "LA1", 7f, -6f),
                c("gnd", "ground", "GND", -8f, 5f),
              ),
            wires =
              listOf(
                w("w1", "clk", "out", "cnt", "clk"),
                w("w2", "rst", "out", "cnt", "rst"),
                w("w3", "cnt", "q0", "r0", "p1"),
                w("w3b", "r0", "p2", "bar", "d0"),
                w("w4", "cnt", "q1", "r1", "p1"),
                w("w4b", "r1", "p2", "bar", "d1"),
                w("w5", "cnt", "q2", "r2", "p1"),
                w("w5b", "r2", "p2", "bar", "d2"),
                w("w6", "cnt", "q3", "r3", "p1"),
                w("w6b", "r3", "p2", "bar", "d3"),
                w("w7", "cnt", "q0", "la", "d0"),
                w("w8", "cnt", "q1", "la", "d1"),
                w("w9", "cnt", "q2", "la", "d2"),
                w("w10", "cnt", "q3", "la", "d3"),
                w("w11", "clk", "gnd", "gnd", "gnd"),
                w("w12", "bar", "com", "gnd", "gnd"),
              ),
          ),
      ),

      // 17. H-Bridge Motor Control (PWM + L293D)
      DemoCircuit(
        id = "demo_motor_hbridge",
        title = "H-Bridge DC Motor Drive",
        category = "Electromechanical",
        difficulty = "Intermediate",
        description = "L293D H-Bridge reversing and driving a permanent-magnet DC motor via two logic switches.",
        learningObjectives = listOf("Control motor direction CW / CCW / Brake", "Observe RPM & armature current"),
        whatToObserve = "IN1=1, IN2=0 spins the motor forward; flip IN1=0, IN2=1 to reverse spin direction!",
        project =
          CircuitProject(
            id = "demo_motor_hbridge",
            name = "H-Bridge Motor Control",
            description = "L293D bidirectional DC motor controller.",
            isDemo = true,
            preferredVisualization = VisualizationMode.REALISTIC,
            simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
            components =
              listOf(
                c("in1", "logic_switch", "IN1", -7f, -2f, params = mapOf("state" to "true")),
                c("in2", "logic_switch", "IN2", -7f, 2f, params = mapOf("state" to "false")),
                c("vm", "power_rail", "VM_9V", 0f, -6f, params = mapOf("voltage" to "9.0")),
                c("drv", "hbridge_driver", "L293D", 0f, 0f),
                c("mot", "dc_motor", "M1", 7f, 0f, rot = 90),
                c("gnd", "ground", "GND", 0f, 6f),
              ),
            wires =
              listOf(
                w("w1", "in1", "out", "drv", "in1"),
                w("w2", "in2", "out", "drv", "in2"),
                w("w3", "vm", "vcc", "drv", "vcc"),
                w("w4", "drv", "gnd", "gnd", "gnd"),
                w("w5", "drv", "out1", "mot", "p1"),
                w("w6", "drv", "out2", "mot", "p2"),
              ),
          ),
      ),

      // 18. Arduino Uno Behavioral Blink & PWM Fade
      DemoCircuit(
        id = "demo_arduino_blink",
        title = "Arduino Uno Blink & LED (Behavioral)",
        category = "Microcontrollers",
        difficulty = "Beginner",
        description = "Behavioral Arduino Uno running 'Blink (D13)' driving a real 220 Ω resistor and LED.",
        learningObjectives = listOf("Wire GPIO D13 through current-limiting resistor to GND", "Experiment with PWM Fade & Button sketches"),
        whatToObserve = "LED1 blinks on and off in sync with the behavioral Blink firmware while Ammeter/Oscilloscope show real GPIO current.",
        project =
          CircuitProject(
            id = "demo_arduino_blink",
            name = "Arduino Uno Blink Lab",
            description = "Behavioral Arduino Uno driving D13 → 220 Ω → Red LED.",
            isDemo = true,
            preferredVisualization = VisualizationMode.REALISTIC,
            simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.01, durationSec = 2.0),
            components =
              listOf(
                c("mcu", "arduino_uno", "UNO1", -3f, 0f, params = mapOf("firmware" to "Blink (D13)", "blinkHz" to "2.0")),
                c("r1", "resistor", "R1", 4f, 2f, params = mapOf("resistance" to "220")),
                c("led", "led", "LED1", 8f, 4f, rot = 90, params = mapOf("color" to "Red", "forwardVoltage" to "2.0")),
                c("vp", "voltage_probe", "V_D13", 2f, 4f),
                c("gnd", "ground", "GND", -6f, 5f),
              ),
            wires =
              listOf(
                w("w1", "mcu", "d13", "r1", "p1"),
                w("w2", "mcu", "d13", "vp", "p"),
                w("w3", "r1", "p2", "led", "anode"),
                w("w4", "led", "cathode", "gnd", "gnd"),
                w("w5", "mcu", "gnd", "gnd", "gnd"),
              ),
          ),
      ),
    )
  }
}
