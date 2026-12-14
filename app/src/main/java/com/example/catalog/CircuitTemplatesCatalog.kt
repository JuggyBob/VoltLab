package com.example.catalog

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.Wire

data class CircuitTemplate(
  val id: String,
  val title: String,
  val category: String,
  val summary: String,
  val project: CircuitProject,
)

object CircuitTemplatesCatalog {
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

  val all: List<CircuitTemplate> by lazy {
    listOf(
      CircuitTemplate(
        id = "tpl_divider",
        title = "Voltage Divider (9V → 4.5V)",
        category = "DC Basics",
        summary = "Two equal 1 kΩ resistors dividing a 9 V supply with Ground.",
        project = CircuitProject(
          id = "tpl_divider",
          name = "Voltage Divider",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "9")),
            c("r1", "resistor", "R1", 2f, -2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("r2", "resistor", "R2", 2f, 2f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -4f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "r2", "p1"),
            w("w3", "r2", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
      ),
      CircuitTemplate(
        id = "tpl_led_driver",
        title = "Current-Limited LED Driver",
        category = "DC Basics",
        summary = "5 V source with 220 Ω current-limiting resistor and red LED.",
        project = CircuitProject(
          id = "tpl_led_driver",
          name = "LED Driver",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "5")),
            c("r1", "resistor", "R1", -1f, -3f, params = mapOf("resistance" to "220")),
            c("d1", "led", "D1", 3f, 0f, rot = 90, params = mapOf("color" to "red")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "d1", "anode"),
            w("w3", "d1", "cathode", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
        ),
      ),
      CircuitTemplate(
        id = "tpl_rc_lowpass",
        title = "RC Low-Pass Filter (1 kHz)",
        category = "Filters & AC",
        summary = "1 kΩ resistor and 150 nF capacitor driven by a Function Generator.",
        project = CircuitProject(
          id = "tpl_rc_lowpass",
          name = "RC Low-Pass Filter",
          simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.00005, durationSec = 0.01),
          components = listOf(
            c("fg1", "function_generator", "FG1", -5f, 0f, params = mapOf("waveform" to "Sine", "amplitude" to "5", "frequency" to "500")),
            c("r1", "resistor", "R1", 0f, -3f, params = mapOf("resistance" to "1000")),
            c("c1", "capacitor", "C1", 4f, 0f, rot = 90, params = mapOf("capacitance" to "1.5e-7")),
            c("gnd", "ground", "GND", -5f, 5f),
          ),
          wires = listOf(
            w("w1", "fg1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "c1", "p1"),
            w("w3", "c1", "p2", "fg1", "neg"),
            w("w4", "fg1", "neg", "gnd", "gnd"),
          ),
        ),
      ),
      CircuitTemplate(
        id = "tpl_bjt_switch",
        title = "NPN Transistor Switch",
        category = "Semiconductors",
        summary = "NPN BJT low-side driver with 4.7 kΩ base resistor and 330 Ω collector load.",
        project = CircuitProject(
          id = "tpl_bjt_switch",
          name = "NPN Switch",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("v1", "dc_voltage_source", "VCC", -7f, 0f, params = mapOf("voltage" to "9")),
            c("sw1", "spst_switch", "SW1", -3f, -4f, params = mapOf("closed" to "true")),
            c("rb", "resistor", "Rb", -2f, 0f, params = mapOf("resistance" to "4700")),
            c("rc", "resistor", "Rc", 3f, -3f, rot = 90, params = mapOf("resistance" to "330")),
            c("q1", "npn_bjt", "Q1", 2f, 1f),
            c("gnd", "ground", "GND", -7f, 5f),
          ),
          wires = listOf(
            w("w1", "v1", "pos", "sw1", "p1"),
            w("w2", "sw1", "p2", "rb", "p1"),
            w("w3", "rb", "p2", "q1", "b"),
            w("w4", "v1", "pos", "rc", "p1"),
            w("w5", "rc", "p2", "q1", "c"),
            w("w6", "q1", "e", "v1", "neg"),
            w("w7", "v1", "neg", "gnd", "gnd"),
          ),
        ),
      ),
      CircuitTemplate(
        id = "tpl_opamp_noninv",
        title = "Non-Inverting Op-Amp (Gain 3x)",
        category = "Analog & Op-Amp",
        summary = "Closed-loop op-amp with 2 kΩ feedback and 1 kΩ ground resistor (G = 1 + Rf/Rg = 3).",
        project = CircuitProject(
          id = "tpl_opamp_noninv",
          name = "Non-Inverting Op-Amp",
          simulationSettings = SimulationSettings(AnalysisMode.DC_OP),
          components = listOf(
            c("vp", "power_rail", "+12V", 0f, -5f, params = mapOf("voltage" to "12.0")),
            c("vn", "power_rail", "-12V", 2f, 5f, params = mapOf("voltage" to "-12.0")),
            c("vin", "dc_voltage_source", "Vin", -7f, -2f, params = mapOf("voltage" to "2")),
            c("u1", "opamp", "U1", 0f, 0f),
            c("rf", "resistor", "Rf", 0f, 4f, params = mapOf("resistance" to "2000")),
            c("rg", "resistor", "Rg", -5f, 4f, params = mapOf("resistance" to "1000")),
            c("rl", "resistor", "RL", 6f, 2f, rot = 90, params = mapOf("resistance" to "4700")),
            c("gnd", "ground", "GND", -7f, 6f),
          ),
          wires = listOf(
            w("w1", "vin", "pos", "u1", "in_p"),
            w("w2", "u1", "out", "rf", "p2"),
            w("w3", "rf", "p1", "u1", "in_n"),
            w("w4", "u1", "in_n", "rg", "p2"),
            w("w5", "rg", "p1", "gnd", "gnd"),
            w("w6", "vin", "neg", "gnd", "gnd"),
            w("w7", "u1", "out", "rl", "p1"),
            w("w8", "rl", "p2", "gnd", "gnd"),
            w("w9", "vp", "vcc", "u1", "vcc"),
            w("w10", "vn", "vcc", "u1", "vee"),
          ),
        ),
      ),
      CircuitTemplate(
        id = "tpl_half_rectifier",
        title = "Half-Wave Rectifier + Filter",
        category = "Power Electronics",
        summary = "AC sine source rectified by 1N4007 diode into RC smoothing load.",
        project = CircuitProject(
          id = "tpl_half_rectifier",
          name = "Half-Wave Rectifier",
          simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0002, durationSec = 0.05),
          components = listOf(
            c("vac", "ac_voltage_source", "Vac", -6f, 0f, params = mapOf("amplitude" to "10", "frequency" to "60")),
            c("d1", "rectifier_diode", "D1", -1f, -3f),
            c("c1", "capacitor_electrolytic", "C1", 3f, 0f, rot = 90, params = mapOf("capacitance" to "1e-4")),
            c("rl", "resistor", "RL", 7f, 0f, rot = 90, params = mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND", -6f, 5f),
          ),
          wires = listOf(
            w("w1", "vac", "pos", "d1", "anode"),
            w("w2", "d1", "cathode", "c1", "p1"),
            w("w3", "c1", "p1", "rl", "p1"),
            w("w4", "c1", "p2", "vac", "neg"),
            w("w5", "rl", "p2", "vac", "neg"),
            w("w6", "vac", "neg", "gnd", "gnd"),
          ),
        ),
      ),
    )
  }
}
