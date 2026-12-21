package com.example.catalog

import com.example.model.ComponentCategory
import com.example.model.ComponentDefinition
import com.example.model.EducationalInfo
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.LocalizedCatalogBundle
import com.example.model.ParamDefinition
import com.example.model.ParamType
import com.example.model.PinDefinition
import com.example.model.PlacedComponent
import com.example.model.SimulationFidelity
import com.example.model.SubcircuitPortSide
import java.util.Locale

object ComponentCatalog {
  val all: List<ComponentDefinition> =
    PassiveCatalog.items +
      SemiconductorCatalog.items +
      IcAndSourceCatalog.items +
      ElectroDigitalMcuCatalog.items

  private val byId: Map<String, ComponentDefinition> = all.associateBy { it.typeId }

  fun find(typeId: String): ComponentDefinition? = byId[typeId]

  fun resolve(
    comp: PlacedComponent,
    projectSubcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
    librarySubcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
  ): ComponentDefinition? {
    if (comp.typeId != HierarchicalSubcircuitDef.TYPE_ID) {
      return find(comp.typeId)
    }
    val subId = comp.customComponentId ?: comp.params["subcircuitId"]
    val def =
      projectSubcircuits.firstOrNull { it.id == subId }
        ?: librarySubcircuits.firstOrNull { it.id == subId }
        ?: return fallbackSubcircuitDefinition(comp)
    return buildSubcircuitDefinition(def)
  }

  fun buildSubcircuitDefinition(def: HierarchicalSubcircuitDef): ComponentDefinition {
    val leftPins = def.pins.filter { it.side == SubcircuitPortSide.LEFT }
    val rightPins = def.pins.filter { it.side == SubcircuitPortSide.RIGHT }
    val topPins = def.pins.filter { it.side == SubcircuitPortSide.TOP }
    val bottomPins = def.pins.filter { it.side == SubcircuitPortSide.BOTTOM }
    val maxVertCount = maxOf(leftPins.size, rightPins.size, 1)
    val maxHorizCount = maxOf(topPins.size, bottomPins.size, 0)
    val heightUnits = maxOf(maxVertCount * 1.2f + 0.8f, 3f)
    val widthUnits = maxOf(maxHorizCount * 1.4f + 1.4f, 6f)
    val halfW = widthUnits * 0.5f
    val halfH = heightUnits * 0.5f

    val pinDefs = mutableListOf<PinDefinition>()
    leftPins.forEachIndexed { idx, p ->
      val span = if (leftPins.size == 1) 0f else (idx - (leftPins.size - 1) / 2f) * 1.2f
      pinDefs.add(PinDefinition(p.pinId, p.pinName, -halfW, span.coerceIn(-halfH + 0.5f, halfH - 0.5f)))
    }
    rightPins.forEachIndexed { idx, p ->
      val span = if (rightPins.size == 1) 0f else (idx - (rightPins.size - 1) / 2f) * 1.2f
      pinDefs.add(PinDefinition(p.pinId, p.pinName, halfW, span.coerceIn(-halfH + 0.5f, halfH - 0.5f)))
    }
    topPins.forEachIndexed { idx, p ->
      val span = if (topPins.size == 1) 0f else (idx - (topPins.size - 1) / 2f) * 1.4f
      pinDefs.add(PinDefinition(p.pinId, p.pinName, span.coerceIn(-halfW + 0.7f, halfW - 0.7f), -halfH))
    }
    bottomPins.forEachIndexed { idx, p ->
      val span = if (bottomPins.size == 1) 0f else (idx - (bottomPins.size - 1) / 2f) * 1.4f
      pinDefs.add(PinDefinition(p.pinId, p.pinName, span.coerceIn(-halfW + 0.7f, halfW - 0.7f), halfH))
    }
    return ComponentDefinition(
      typeId = HierarchicalSubcircuitDef.TYPE_ID,
      name = def.name,
      defaultPrefix = def.shortPrefix.ifBlank { "BLK" },
      category = ComponentCategory.INTEGRATED_CIRCUITS,
      summary = def.description.ifBlank { "Hierarchical subcircuit module (${def.internalComponents.size} internal parts)." },
      fidelity = SimulationFidelity.FULL_ELECTRICAL,
      widthUnits = widthUnits,
      heightUnits = heightUnits,
      pins = pinDefs,
      params =
        listOf(
          ParamDefinition("subcircuitId", "Subcircuit Definition", ParamType.CHOICE, def.id),
        ),
      educationalInfo =
        EducationalInfo(
          purpose = def.description.ifBlank { "Reusable hierarchical subcircuit encapsulating ${def.internalComponents.size} components." },
          operatingPrinciple = "Expanded per instance into isolated internal nodes and components bridged at the block ports during MNA solving.",
          characteristics = listOf("${def.pins.size} external terminals", "${def.internalComponents.size} internal parts"),
          applications = listOf("Modular circuit reuse", "Amplifier stages", "Reusable filters & drivers"),
          advantagesAndLimitations = "Encapsulates complexity while preserving full node-accurate simulation.",
          equations = emptyList(),
          practicalExample = "Double-tap or inspect to step inside the subcircuit schematic.",
        ),
      supportsRealisticMode = false,
      supportsMirror = true,
    )
  }

  private fun fallbackSubcircuitDefinition(comp: PlacedComponent): ComponentDefinition {
    val subId = comp.customComponentId ?: comp.params["subcircuitId"].orEmpty()
    val rawPins =
      comp.params["pinIds"]
        ?.split(',')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty()
        .ifEmpty { listOf("p1", "p2") }
    val half = (rawPins.size + 1) / 2
    val leftPins = rawPins.take(half)
    val rightPins = rawPins.drop(half)
    val heightUnits = maxOf(maxOf(leftPins.size, rightPins.size, 1) * 1.2f + 0.8f, 3f)
    val halfH = heightUnits * 0.5f
    val pinDefs =
      buildList {
        leftPins.forEachIndexed { idx, pid ->
          val span = if (leftPins.size == 1) 0f else (idx - (leftPins.size - 1) / 2f) * 1.2f
          add(PinDefinition(pid, pid.uppercase(Locale.ROOT), -3f, span.coerceIn(-halfH + 0.5f, halfH - 0.5f)))
        }
        rightPins.forEachIndexed { idx, pid ->
          val span = if (rightPins.size == 1) 0f else (idx - (rightPins.size - 1) / 2f) * 1.2f
          add(PinDefinition(pid, pid.uppercase(Locale.ROOT), 3f, span.coerceIn(-halfH + 0.5f, halfH - 0.5f)))
        }
      }
    return ComponentDefinition(
      typeId = HierarchicalSubcircuitDef.TYPE_ID,
      name = comp.annotation.ifBlank { comp.label },
      defaultPrefix = "BLK",
      category = ComponentCategory.INTEGRATED_CIRCUITS,
      summary = "Missing subcircuit definition${if (subId.isNotBlank()) " '$subId'" else ""}",
      fidelity = SimulationFidelity.FULL_ELECTRICAL,
      widthUnits = 6f,
      heightUnits = heightUnits,
      pins = pinDefs,
      params =
        listOf(
          ParamDefinition("subcircuitId", "Subcircuit Definition", ParamType.CHOICE, subId),
        ),
      educationalInfo =
        EducationalInfo(
          purpose = "Hierarchical subcircuit instance (definition missing).",
          operatingPrinciple = "Restore or re-import the referenced subcircuit definition in this project.",
          characteristics = listOf("${pinDefs.size} fallback terminals"),
          applications = emptyList(),
          advantagesAndLimitations = "",
          equations = emptyList(),
          practicalExample = "",
        ),
      supportsRealisticMode = false,
      supportsMirror = true,
    )
  }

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
      "crystal" to listOf("xtal", "quartz", "oscillator", "resonator", "mhz", "khz"),
      "transformer_ct" to listOf("center tap", "split rail", "xfmr", "bipolar"),
      "tvs_diode" to listOf("surge", "esd", "clamp", "transient"),
      "varistor" to listOf("mov", "surge", "overvoltage"),
      "polyfuse" to listOf("ptc", "pptc", "resettable", "fuse"),
      "varactor_diode" to listOf("varicap", "tuning", "vco", "diode"),
      "pjfet" to listOf("jfet", "fet", "p-channel", "j175", "j177"),
      "darlington_npn" to listOf("tip120", "tip122", "darlington", "bjt", "power transistor"),
      "phototransistor" to listOf("optical", "lux", "ir", "sensor", "bjt"),
      "solar_cell" to listOf("pv", "photovoltaic", "panel", "sun"),
      "vcvs" to listOf("dependent", "controlled", "spice e", "voltage gain"),
      "vccs" to listOf("dependent", "controlled", "spice g", "ota", "gm"),
      "ccvs" to listOf("dependent", "controlled", "spice h", "transresistance"),
      "cccs" to listOf("dependent", "controlled", "spice f", "current gain"),
      "vreg_7905" to listOf("7905", "7912", "negative regulator", "ldo", "-5v"),
      "tl431" to listOf("shunt reference", "2.5v", "bandgap", "zener"),
      "ina_amp" to listOf("ina128", "ad620", "instrumentation", "differential", "bridge"),
      "dip_switch_4" to listOf("dip", "switch", "switches", "4-way", "binary"),
      "rotary_switch" to listOf("rotary", "selector", "1p4t", "dial", "switch"),
      "rgb_led" to listOf("rgb", "tricolor", "color", "led"),
      "ssr_relay" to listOf("ssr", "solid state relay", "opto", "triac"),
      "schmitt_inverter" to listOf("74hc14", "schmitt", "hysteresis", "inverter", "not"),
    )

  fun search(
    query: String,
    category: ComponentCategory? = null,
    bundle: LocalizedCatalogBundle? = null,
  ): List<ComponentDefinition> {
    val q = query.trim().lowercase(Locale.ROOT)
    val qTokens = q.split(' ', '-', '/').filter { it.length >= 2 }
    return all.filter { def ->
      val catMatch = category == null || def.category == category
      if (!catMatch) return@filter false
      if (q.isEmpty()) return@filter true
      val locName = bundle?.componentName(def)?.lowercase(Locale.ROOT).orEmpty()
      val locSummary = bundle?.componentSummary(def)?.lowercase(Locale.ROOT).orEmpty()
      val locCategory = bundle?.ui?.componentCategory(def.category)?.lowercase(Locale.ROOT).orEmpty()
      def.name.lowercase(Locale.ROOT).contains(q) ||
        def.typeId.lowercase(Locale.ROOT).contains(q) ||
        def.summary.lowercase(Locale.ROOT).contains(q) ||
        def.category.displayName.lowercase(Locale.ROOT).contains(q) ||
        locName.contains(q) ||
        locSummary.contains(q) ||
        locCategory.contains(q) ||
        (
          q.length >= 2 &&
            searchAliases[def.typeId]?.any { rawAlias ->
              val alias = rawAlias.lowercase(Locale.ROOT)
              val aliasTokens = alias.split(' ', '-', '/')
              alias == q ||
                alias.startsWith(q) ||
                aliasTokens.any { it.startsWith(q) } ||
                qTokens.any { it == alias }
            } == true
        )
    }
  }
}
