package com.example.bom

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.SubcircuitExpander
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class KiCadDiagnostic(
  val severity: Severity,
  val refDes: String,
  val message: String,
) {
  enum class Severity { INFO, WARNING, UNSUPPORTED }
}

data class KiCadNetlistResult(
  val netlistText: String,
  val exportedComponentCount: Int,
  val netCount: Int,
  val skippedComponentCount: Int,
  val missingFootprintCount: Int,
  val diagnostics: List<KiCadDiagnostic>,
  val formatVersion: String = "E",
)

/**
 * Exports a valid KiCad S-expression netlist (`(export (version "E") ...)`) compatible with
 * KiCad 6/7/8/9 PCB Editor ("Update PCB from Netlist" / netlist import tools).
 *
 * NOTE: A netlist conveys electrical connectivity, references, values, pin mappings, and
 * optional footprint fields — it does NOT recreate a graphical KiCad `.kicad_sch` layout
 * or routed `.kicad_pcb` board.
 */
object KiCadNetlistExporter {
  private val skippedNonPhysicalTypes =
    setOf(
      "ground",
      "junction",
      "test_point",
      "voltmeter",
      "ammeter",
      "wattmeter",
      "ohmmeter",
      "oscilloscope_probe",
      "logic_probe",
      "net_label",
    )

  private data class KiCadLibMapping(
    val lib: String,
    val part: String,
    val defaultFootprint: String? = null,
    val pinNumbers: Map<String, String> = emptyMap(),
  )

  private fun mapToKiCadPart(typeId: String): KiCadLibMapping? =
    when (typeId) {
      "resistor" -> KiCadLibMapping("Device", "R", null, mapOf("p1" to "1", "p2" to "2"))
      "variable_resistor", "potentiometer", "trimmer" ->
        KiCadLibMapping("Device", "R_Potentiometer", null, mapOf("p1" to "1", "wiper" to "2", "p2" to "3"))
      "thermistor_ntc" -> KiCadLibMapping("Device", "Thermistor_NTC", null, mapOf("p1" to "1", "p2" to "2"))
      "thermistor_ptc" -> KiCadLibMapping("Device", "Thermistor_PTC", null, mapOf("p1" to "1", "p2" to "2"))
      "ldr" -> KiCadLibMapping("Device", "R_Photo", null, mapOf("p1" to "1", "p2" to "2"))
      "capacitor", "capacitor_ceramic", "capacitor_film" ->
        KiCadLibMapping("Device", "C", null, mapOf("p1" to "1", "p2" to "2"))
      "capacitor_electrolytic" ->
        KiCadLibMapping("Device", "C_Polarized", null, mapOf("p1" to "1", "p2" to "2"))
      "capacitor_variable" ->
        KiCadLibMapping("Device", "C_Variable", null, mapOf("p1" to "1", "p2" to "2"))
      "inductor" -> KiCadLibMapping("Device", "L", null, mapOf("p1" to "1", "p2" to "2"))
      "ferrite_bead" -> KiCadLibMapping("Device", "FerriteBead", null, mapOf("p1" to "1", "p2" to "2"))
      "fuse" -> KiCadLibMapping("Device", "Fuse", null, mapOf("p1" to "1", "p2" to "2"))
      "circuit_breaker" -> KiCadLibMapping("Device", "CircuitBreaker", null, mapOf("p1" to "1", "p2" to "2"))
      "diode", "rectifier_diode" ->
        KiCadLibMapping("Device", "D", if (typeId == "rectifier_diode") "Diode_THT:D_DO-41_SOD81_P10.16mm_Horizontal" else "Diode_THT:D_DO-35_SOD27_P7.62mm_Horizontal", mapOf("cathode" to "1", "anode" to "2"))
      "schottky_diode" ->
        KiCadLibMapping("Device", "D_Schottky", "Diode_THT:D_DO-41_SOD81_P10.16mm_Horizontal", mapOf("cathode" to "1", "anode" to "2"))
      "zener_diode" ->
        KiCadLibMapping("Device", "D_Zener", null, mapOf("cathode" to "1", "anode" to "2"))
      "led" -> KiCadLibMapping("Device", "LED", null, mapOf("cathode" to "1", "anode" to "2"))
      "npn_bjt" ->
        KiCadLibMapping("Device", "Q_NPN_EBC", "Package_TO_SOT_THT:TO-92_Inline", mapOf("e" to "1", "b" to "2", "c" to "3"))
      "pnp_bjt" ->
        KiCadLibMapping("Device", "Q_PNP_EBC", "Package_TO_SOT_THT:TO-92_Inline", mapOf("e" to "1", "b" to "2", "c" to "3"))
      "nmos" ->
        KiCadLibMapping("Device", "Q_NMOS_GDS", "Package_TO_SOT_THT:TO-220-3_Vertical", mapOf("g" to "1", "d" to "2", "s" to "3"))
      "pmos" ->
        KiCadLibMapping("Device", "Q_PMOS_GDS", "Package_TO_SOT_THT:TO-220-3_Vertical", mapOf("g" to "1", "d" to "2", "s" to "3"))
      "vreg_7805" ->
        KiCadLibMapping("Regulator_Linear", "L7805", "Package_TO_SOT_THT:TO-220-3_Vertical", mapOf("vin" to "1", "gnd" to "2", "vout" to "3"))
      "vreg_lm317" ->
        KiCadLibMapping("Regulator_Linear", "LM317_TO-220", "Package_TO_SOT_THT:TO-220-3_Vertical", mapOf("adj" to "1", "vout" to "2", "vin" to "3"))
      "opamp" ->
        KiCadLibMapping("Amplifier_Operational", "LM741", "Package_DIP:DIP-8_W7.62mm", mapOf("inv" to "2", "noninv" to "3", "vee" to "4", "out" to "6", "vcc" to "7"))
      "comparator" ->
        KiCadLibMapping("Comparator", "LM393", "Package_DIP:DIP-8_W7.62mm", mapOf("out" to "1", "inv" to "2", "noninv" to "3", "gnd" to "4", "vcc" to "8"))
      "timer_555" ->
        KiCadLibMapping("Timer", "NE555P", "Package_DIP:DIP-8_W7.62mm", mapOf("gnd" to "1", "trig" to "2", "out" to "3", "reset" to "4", "ctrl" to "5", "thresh" to "6", "disch" to "7", "vcc" to "8"))
      "spst_switch", "push_button", "toggle_switch" ->
        KiCadLibMapping("Switch", "SW_Push", null, mapOf("p1" to "1", "p2" to "2"))
      "spdt_switch" ->
        KiCadLibMapping("Switch", "SW_SPDT", null, mapOf("a" to "1", "com" to "2", "b" to "3"))
      "dc_voltage_source", "battery" ->
        KiCadLibMapping("Simulation_SPICE", "VDC", null, mapOf("pos" to "1", "neg" to "2"))
      "crystal" ->
        KiCadLibMapping("Device", "Crystal", "Crystal:Crystal_HC49-U_Horizontal", mapOf("p1" to "1", "p2" to "2"))
      "transformer_ct" ->
        KiCadLibMapping("Device", "Transformer_1P_SS", null, mapOf("p1" to "1", "p2" to "2", "s1" to "3", "ct" to "4", "s2" to "5"))
      "tvs_diode" ->
        KiCadLibMapping("Device", "D_TVS", null, mapOf("p1" to "1", "p2" to "2"))
      "varistor" ->
        KiCadLibMapping("Device", "Varistor", null, mapOf("p1" to "1", "p2" to "2"))
      "polyfuse" ->
        KiCadLibMapping("Device", "Polyfuse", null, mapOf("p1" to "1", "p2" to "2"))
      "varactor_diode" ->
        KiCadLibMapping("Device", "D_Capacitance", null, mapOf("cathode" to "1", "anode" to "2"))
      "pjfet" ->
        KiCadLibMapping("Device", "Q_PJFET_GDS", "Package_TO_SOT_THT:TO-92_Inline", mapOf("g" to "1", "d" to "2", "s" to "3"))
      "darlington_npn" ->
        KiCadLibMapping("Device", "Q_NPN_BCE", "Package_TO_SOT_THT:TO-220-3_Vertical", mapOf("b" to "1", "c" to "2", "e" to "3"))
      "phototransistor" ->
        KiCadLibMapping("Device", "Q_Photo_NPN", null, mapOf("c" to "1", "e" to "2", "b" to "3"))
      "solar_cell" ->
        KiCadLibMapping("Device", "Solar_Cell", null, mapOf("pos" to "1", "neg" to "2"))
      "vcvs" ->
        KiCadLibMapping("Simulation_SPICE", "VCVS", null, mapOf("ctrl_p" to "1", "ctrl_n" to "2", "out_p" to "3", "out_n" to "4"))
      "vccs" ->
        KiCadLibMapping("Simulation_SPICE", "VCCS", null, mapOf("ctrl_p" to "1", "ctrl_n" to "2", "out_p" to "3", "out_n" to "4"))
      "ccvs" ->
        KiCadLibMapping("Simulation_SPICE", "CCVS", null, mapOf("ctrl_p" to "1", "ctrl_n" to "2", "out_p" to "3", "out_n" to "4"))
      "cccs" ->
        KiCadLibMapping("Simulation_SPICE", "CCCS", null, mapOf("ctrl_p" to "1", "ctrl_n" to "2", "out_p" to "3", "out_n" to "4"))
      "vreg_7905" ->
        KiCadLibMapping("Regulator_Linear", "L7905", "Package_TO_SOT_THT:TO-220-3_Vertical", mapOf("gnd" to "1", "vin" to "2", "vout" to "3"))
      "tl431" ->
        KiCadLibMapping("Reference_Voltage", "TL431LP", "Package_TO_SOT_THT:TO-92_Inline", mapOf("ref" to "1", "anode" to "2", "cathode" to "3"))
      "ina_amp" ->
        KiCadLibMapping("Amplifier_Instrumentation", "INA128", "Package_DIP:DIP-8_W7.62mm", mapOf("rg1" to "1", "in_n" to "2", "in_p" to "3", "vee" to "4", "ref" to "5", "out" to "6", "vcc" to "7", "rg2" to "8"))
      "dip_switch_4" ->
        KiCadLibMapping("Switch", "SW_DIP_x04", "Button_Switch_THT:SW_DIP_SPSTx04_Slide_9.78x12.34mm_W7.62mm_P2.54mm", mapOf("a1" to "1", "a2" to "2", "a3" to "3", "a4" to "4", "b4" to "5", "b3" to "6", "b2" to "7", "b1" to "8"))
      "rotary_switch" ->
        KiCadLibMapping("Switch", "SW_Rotary4", null, mapOf("com" to "1", "p1" to "2", "p2" to "3", "p3" to "4", "p4" to "5"))
      "rgb_led" ->
        KiCadLibMapping("Device", "LED_RGBC", "LED_THT:LED_D5.0mm-4_RGB_Staggered_Pins", mapOf("r" to "1", "cathode" to "2", "g" to "3", "b" to "4"))
      "ssr_relay" ->
        KiCadLibMapping("Relay_SolidState", "CPC1017N", null, mapOf("in_p" to "1", "in_n" to "2", "out1" to "3", "out2" to "4"))
      "schmitt_inverter" ->
        KiCadLibMapping("74xx", "74HC14", "Package_DIP:DIP-14_W7.62mm", mapOf("a" to "1", "y" to "2"))
      else -> null
    }

  fun export(
    project: CircuitProject,
    footprintOverrides: Map<String, String> = emptyMap(),
  ): KiCadNetlistResult {
    val expanded = SubcircuitExpander.expand(project)
    val flat = expanded.flatProject
    val conn = ConnectivityAnalyzer.analyze(flat.components, flat.wires)
    val diagnostics = mutableListOf<KiCadDiagnostic>()
    val exportedComps = mutableListOf<Triple<PlacedComponent, KiCadLibMapping, String>>()
    val usedLibParts = linkedMapOf<String, Pair<KiCadLibMapping, List<Pair<String, String>>>>()
    var skipped = 0
    var missingFootprints = 0

    for (comp in flat.components) {
      if (comp.typeId in skippedNonPhysicalTypes) {
        if (comp.typeId != "ground" && comp.typeId != "junction") {
          diagnostics += KiCadDiagnostic(KiCadDiagnostic.Severity.INFO, comp.label, "Virtual/probe item '${comp.typeId}' omitted from PCB netlist.")
        }
        skipped++
        continue
      }
      val def = ComponentCatalog.find(comp.typeId)
      val mapping = mapToKiCadPart(comp.typeId)
      if (def == null || mapping == null) {
        diagnostics +=
          KiCadDiagnostic(
            KiCadDiagnostic.Severity.UNSUPPORTED,
            comp.label,
            "No built-in KiCad symbol mapping for '${comp.typeId}'. Exported as generic connector placeholder.",
          )
        val fallbackPins = def?.pins.orEmpty().mapIndexed { idx, p -> p.id to "${idx + 1}" }.toMap()
        val fallbackMap = KiCadLibMapping("Connector_Generic", "Conn_01x${fallbackPins.size.coerceAtLeast(1)}", null, fallbackPins)
        val fp = footprintOverrides[comp.id].orEmpty()
        if (fp.isBlank()) missingFootprints++
        exportedComps += Triple(comp, fallbackMap, fp)
        usedLibParts.putIfAbsent("${fallbackMap.lib}:${fallbackMap.part}", fallbackMap to def?.pins.orEmpty().mapIndexed { idx, p -> "${idx + 1}" to p.name })
        continue
      }

      val fp = footprintOverrides[comp.id]?.takeIf { it.isNotBlank() } ?: mapping.defaultFootprint.orEmpty()
      if (fp.isBlank()) {
        missingFootprints++
        diagnostics +=
          KiCadDiagnostic(
            KiCadDiagnostic.Severity.WARNING,
            comp.label,
            "Footprint not assigned — assign in KiCad before PCB layout.",
          )
      }
      exportedComps += Triple(comp, mapping, fp)
      val pinList = def.pins.mapIndexed { idx, pin ->
        val num = mapping.pinNumbers[pin.id] ?: "${idx + 1}"
        num to pin.name
      }
      usedLibParts.putIfAbsent("${mapping.lib}:${mapping.part}", mapping to pinList)
    }

    // Build nets from real ConnectivityAnalyzer output (ground = code 1 / name GND)
    val netNodes = linkedMapOf<Int, MutableList<Pair<String, String>>>()
    val refLookup = exportedComps.associate { it.first.id to it }
    for ((term, netId) in conn.netByTerminal) {
      val entry = refLookup[term.first] ?: continue
      val (comp, mapping, _) = entry
      val def = ComponentCatalog.find(comp.typeId)
      val pinIdx = def?.pins?.indexOfFirst { it.id == term.second } ?: -1
      val pinNum = mapping.pinNumbers[term.second] ?: if (pinIdx >= 0) "${pinIdx + 1}" else "1"
      netNodes.getOrPut(netId) { mutableListOf() }.add(comp.label to pinNum)
    }

    val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
    val sb = StringBuilder()
    sb.appendLine("(export (version \"E\")")
    sb.appendLine("  (design")
    sb.appendLine("    (source ${q(project.name.ifBlank { "VoltLabCircuit" })})")
    sb.appendLine("    (date ${q(timestamp)})")
    sb.appendLine("    (tool \"VoltLab Android KiCad Netlist Exporter\")")
    sb.appendLine("  )")
    sb.appendLine("  (components")
    exportedComps.forEach { (comp, mapping, fp) ->
      val def = ComponentCatalog.find(comp.typeId)
      val firstParam = def?.params?.firstOrNull()
      val valueStr =
        if (firstParam != null) {
          val raw = comp.params[firstParam.key] ?: firstParam.defaultValue
          val num = UnitFormatter.parseSI(raw)
          if (num != null && num.isFinite() && firstParam.unit.isNotBlank()) UnitFormatter.formatSI(num, firstParam.unit, 3)
          else raw.ifBlank { def.name }
        } else {
          def?.name ?: comp.typeId
        }
      sb.appendLine("    (comp (ref ${q(comp.label)})")
      sb.appendLine("      (value ${q(valueStr)})")
      if (fp.isNotBlank()) {
        sb.appendLine("      (footprint ${q(fp)})")
      }
      sb.appendLine("      (libsource (lib ${q(mapping.lib)}) (part ${q(mapping.part)}))")
      sb.appendLine("      (property (name \"VoltLabType\") (value ${q(comp.typeId)}))")
      if (comp.annotation.isNotBlank()) {
        sb.appendLine("      (property (name \"Notes\") (value ${q(comp.annotation)}))")
      }
      sb.appendLine("    )")
    }
    sb.appendLine("  )")

    sb.appendLine("  (libparts")
    usedLibParts.values.forEach { (mapping, pins) ->
      sb.appendLine("    (libpart (lib ${q(mapping.lib)}) (part ${q(mapping.part)})")
      sb.appendLine("      (pins")
      pins.forEach { (num, name) ->
        sb.appendLine("        (pin (num ${q(num)}) (name ${q(name)}) (type \"passive\"))")
      }
      sb.appendLine("      )")
      sb.appendLine("    )")
    }
    sb.appendLine("  )")

    sb.appendLine("  (nets")
    val sortedNetIds = netNodes.keys.sorted()
    sortedNetIds.forEachIndexed { idx, netId ->
      val code = idx + 1
      val netName = if (netId == 0) "GND" else "Net_${netId.toString().padStart(3, '0')}"
      sb.appendLine("    (net (code \"$code\") (name ${q(netName)})")
      netNodes[netId].orEmpty().distinct().sortedWith(compareBy({ it.first }, { it.second })).forEach { (ref, pin) ->
        sb.appendLine("      (node (ref ${q(ref)}) (pin ${q(pin)}))")
      }
      sb.appendLine("    )")
    }
    sb.appendLine("  )")
    sb.appendLine(")")

    return KiCadNetlistResult(
      netlistText = sb.toString(),
      exportedComponentCount = exportedComps.size,
      netCount = sortedNetIds.size,
      skippedComponentCount = skipped,
      missingFootprintCount = missingFootprints,
      diagnostics = diagnostics,
      formatVersion = "E",
    )
  }

  private fun q(value: String): String {
    val esc = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "")
    return "\"$esc\""
  }
}
