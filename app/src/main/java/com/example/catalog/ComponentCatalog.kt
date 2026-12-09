package com.example.catalog

import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.LocalizedCatalogBundle

object ComponentCatalog {
  val all: List<ComponentDefinition> =
    PassiveCatalog.items +
      SemiconductorCatalog.items +
      IcAndSourceCatalog.items +
      ElectroDigitalMcuCatalog.items

  private val byId: Map<String, ComponentDefinition> = all.associateBy { it.typeId }

  fun find(typeId: String): ComponentDefinition? = byId[typeId]

  fun byCategory(category: ComponentCategory): List<ComponentDefinition> =
    all.filter { it.category == category }

  private val searchAliases: Map<String, List<String>> =
    mapOf(
      "resistor" to listOf("ohm", "res", "load", "pullup", "pulldown"),
      "variable_resistor" to listOf("rheostat", "var", "trim"),
      "potentiometer" to listOf("pot", "knob", "wiper", "divider"),
      "capacitor" to listOf("cap", "farad", "uf", "nf", "pf", "filter", "decoupling"),
      "capacitor_electrolytic" to listOf("ecap", "polarized", "bulk", "uf"),
      "inductor" to listOf("coil", "choke", "henry", "mh", "uh"),
      "diode" to listOf("1n4148", "rectifier", "pn"),
      "schottky_diode" to listOf("1n5819", "low drop"),
      "zener_diode" to listOf("vz", "clamp", "reference"),
      "led" to listOf("light", "lamp", "indicator"),
      "npn_bjt" to listOf("bjt", "transistor", "2n2222", "2n3904", "npn"),
      "pnp_bjt" to listOf("bjt", "transistor", "2n3906", "pnp"),
      "nmos" to listOf("mosfet", "nfet", "fet", "irf540"),
      "pmos" to listOf("mosfet", "pfet", "fet"),
      "opamp" to listOf("op-amp", "lm358", "tl072", "amplifier", "amp"),
      "comparator" to listOf("lm393", "schmitt", "cmp"),
      "timer_555" to listOf("555", "ne555", "oscillator", "astable", "monostable"),
      "vreg_7805" to listOf("7805", "ldo", "regulator", "5v"),
      "vreg_lm317" to listOf("lm317", "adjustable regulator"),
      "dc_voltage_source" to listOf("vdc", "supply", "power", "bench", "psu"),
      "ac_voltage_source" to listOf("vac", "sine", "mains", "ac"),
      "function_generator" to listOf("siggen", "wave", "square", "triangle", "sawtooth", "pulse"),
      "power_rail" to listOf("vcc", "vdd", "5v", "3.3v", "rail"),
      "ground" to listOf("gnd", "0v", "earth", "vss"),
      "multimeter" to listOf("dmm", "volt", "amp", "ohm", "continuity"),
      "oscilloscope" to listOf("scope", "waveform", "dso"),
      "logic_analyzer" to listOf("la", "timing", "digital"),
      "ldr" to listOf("photoresistor", "light sensor", "cds"),
      "arduino_uno" to listOf("mcu", "microcontroller", "uno"),
    )

  fun search(
    query: String,
    category: ComponentCategory? = null,
    bundle: LocalizedCatalogBundle? = null,
  ): List<ComponentDefinition> {
    val q = query.trim().lowercase()
    return all.filter { def ->
      val catMatch = category == null || def.category == category
      if (!catMatch) return@filter false
      if (q.isEmpty()) return@filter true
      val locName = bundle?.componentName(def)?.lowercase().orEmpty()
      val locSummary = bundle?.componentSummary(def)?.lowercase().orEmpty()
      val locCategory = bundle?.ui?.componentCategory(def.category)?.lowercase().orEmpty()
      def.name.lowercase().contains(q) ||
        def.typeId.lowercase().contains(q) ||
        def.summary.lowercase().contains(q) ||
        def.category.displayName.lowercase().contains(q) ||
        locName.contains(q) ||
        locSummary.contains(q) ||
        locCategory.contains(q) ||
        (searchAliases[def.typeId]?.any { it.contains(q) || q.contains(it) } == true)
    }
  }
}
