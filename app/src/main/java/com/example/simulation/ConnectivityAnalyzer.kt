package com.example.simulation

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.ConnectivityReport
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.LocalizedCatalogBundle
import com.example.model.PlacedComponent
import com.example.model.SimulationWarning
import com.example.model.UiStrings
import com.example.model.WarningSeverity
import com.example.model.Wire

object ConnectivityAnalyzer {
  fun analyzeProject(
    project: CircuitProject,
    strings: UiStrings? = null,
    catalog: LocalizedCatalogBundle? = null,
    librarySubcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
  ): ConnectivityReport {
    if (project.components.none { it.typeId == HierarchicalSubcircuitDef.TYPE_ID }) {
      return analyze(project.components, project.wires, strings, catalog, project.subcircuitDefinitions + librarySubcircuits)
    }
    val expanded = SubcircuitExpander.expand(project, librarySubcircuits)
    val flatReport = analyze(expanded.flatProject.components, expanded.flatProject.wires, strings, catalog)
    val mappedNets = flatReport.netByTerminal.toMutableMap()
    val mappedConnected = flatReport.connectedTerminals.toMutableSet()
    for ((portKey, virtualKey) in expanded.subcircuitPortBindings) {
      flatReport.netByTerminal[virtualKey]?.let { mappedNets[portKey] = it }
      if (virtualKey in flatReport.connectedTerminals) mappedConnected.add(portKey)
    }
    val allWarnings =
      (expanded.expansionErrors + flatReport.warnings).map { w ->
        val topId = w.componentId?.let { expanded.virtualToTopParentId[it] ?: it }
        w.copy(componentId = topId)
      }
    return flatReport.copy(
      netByTerminal = mappedNets,
      connectedTerminals = mappedConnected,
      warnings = allWarnings,
      floatingComponents = flatReport.floatingComponents.map { expanded.virtualToTopParentId[it] ?: it }.distinct(),
    )
  }

  fun analyze(
    components: List<PlacedComponent>,
    wires: List<Wire>,
    strings: UiStrings? = null,
    catalog: LocalizedCatalogBundle? = null,
    subcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
  ): ConnectivityReport {
    val terminals = mutableListOf<Pair<String, String>>()
    val terminalIndex = mutableMapOf<Pair<String, String>, Int>()

    for (comp in components) {
      val def = ComponentCatalog.resolve(comp, subcircuits) ?: continue
      for (pin in def.pins) {
        val key = comp.id to pin.id
        terminalIndex[key] = terminals.size
        terminals.add(key)
      }
    }

    if (terminals.isEmpty()) {
      return ConnectivityReport(
        netByTerminal = emptyMap(),
        groundNetId = null,
        floatingComponents = emptyList(),
        unconnectedPins = emptyList(),
        warnings =
          listOf(
            SimulationWarning(
              WarningSeverity.INFO,
              strings?.get("conn_empty_title") ?: "Empty Circuit",
              strings?.get("conn_empty_msg") ?: "Place components and connect wires to begin simulating.",
            )
          ),
        netCount = 0,
      )
    }

    val parent = IntArray(terminals.size) { it }
    fun find(x: Int): Int {
      var curr = x
      while (parent[curr] != curr) {
        parent[curr] = parent[parent[curr]]
        curr = parent[curr]
      }
      return curr
    }

    fun union(a: Int, b: Int) {
      val ra = find(a)
      val rb = find(b)
      if (ra != rb) parent[rb] = ra
    }

    val connectedTerminalSet = mutableSetOf<Pair<String, String>>()

    // Union terminals joined by wires
    for (wire in wires) {
      val k1 = wire.fromComponentId to wire.fromPinId
      val k2 = wire.toComponentId to wire.toPinId
      val i1 = terminalIndex[k1]
      val i2 = terminalIndex[k2]
      if (i1 != null && i2 != null) {
        union(i1, i2)
        connectedTerminalSet.add(k1)
        connectedTerminalSet.add(k2)
      }
    }

    // Union internal pins of solderless breadboard 5-tie strips
    for (comp in components) {
      if (comp.typeId == "breadboard_mini") {
        val def = ComponentCatalog.find(comp.typeId) ?: continue
        val firstPin = def.pins.firstOrNull()?.let { terminalIndex[comp.id to it.id] } ?: continue
        for (pin in def.pins.drop(1)) {
          val idx = terminalIndex[comp.id to pin.id] ?: continue
          union(firstPin, idx)
        }
      }
    }

    // Union all explicit Ground symbols together
    val explicitGroundIndices = mutableListOf<Int>()
    for (comp in components) {
      if (comp.typeId == "ground") {
        terminalIndex[comp.id to "gnd"]?.let { explicitGroundIndices.add(it) }
      }
    }
    if (explicitGroundIndices.size > 1) {
      val base = explicitGroundIndices.first()
      for (idx in explicitGroundIndices.drop(1)) {
        union(base, idx)
      }
    }

    val warnings = mutableListOf<SimulationWarning>()
    var implicitPowerRailGround = false
    val groundRoot: Int? =
      if (explicitGroundIndices.isNotEmpty()) {
        find(explicitGroundIndices.first())
      } else {
        // Fallback: choose negative terminal of first voltage source or battery or MCU gnd
        val fallbackPair =
          components.firstNotNullOfOrNull { comp ->
            val idx =
              when (comp.typeId) {
                "dc_voltage_source",
                "ac_voltage_source",
                "battery",
                "battery_pack",
                "function_generator",
                "pulse_generator" -> terminalIndex[comp.id to "neg"]
                "clock_generator",
                "arduino_uno",
                "arduino_nano",
                "arduino_mega",
                "esp32",
                "rpi_pico",
                "generic_mcu",
                "timer_555" -> terminalIndex[comp.id to "gnd"]
                else -> null
              }
            idx?.let { comp to it }
          }
        if (fallbackPair != null) {
          val (fallbackComp, fallbackIdx) = fallbackPair
          val sourceLabel = fallbackComp.label.ifBlank { strings?.get("conn_source_noun") ?: "source" }
          warnings.add(
            SimulationWarning(
              WarningSeverity.WARNING,
              strings?.get("conn_auto_gnd_title") ?: "No Explicit Ground",
              strings?.format("conn_auto_gnd_msg", sourceLabel)
                ?: "Add a Ground (GND) component for standard nodal reference. Temporarily referencing $sourceLabel negative terminal as 0 V.",
            )
          )
          find(fallbackIdx)
        } else {
          val powerRails = components.filter { it.typeId == "power_rail" }
          val zeroRailPair =
            powerRails.firstNotNullOfOrNull { rail ->
              val def = ComponentCatalog.find(rail.typeId) ?: return@firstNotNullOfOrNull null
              val v = com.example.model.UnitFormatter.getDouble(def, rail.params, "voltage")
              if (kotlin.math.abs(v) < 1e-6) terminalIndex[rail.id to "vcc"]?.let { rail to it } else null
            }
          if (zeroRailPair != null) {
            val (zeroRail, zeroRailIdx) = zeroRailPair
            val railLabel = zeroRail.label.ifBlank { strings?.get("conn_source_noun") ?: "power rail" }
            warnings.add(
              SimulationWarning(
                WarningSeverity.WARNING,
                strings?.get("conn_auto_gnd_title") ?: "No Explicit Ground",
                strings?.format("conn_auto_gnd_msg", railLabel)
                  ?: "Add a Ground (GND) component for standard nodal reference. Temporarily referencing $railLabel as 0 V.",
              )
            )
            find(zeroRailIdx)
          } else if (powerRails.isNotEmpty()) {
            val railLabel = powerRails.first().label
            implicitPowerRailGround = true
            warnings.add(
              SimulationWarning(
                WarningSeverity.WARNING,
                strings?.get("conn_auto_gnd_title") ?: "No Explicit Ground",
                strings?.format("conn_auto_gnd_msg", railLabel)
                  ?: "Add a Ground (GND) component for standard nodal reference. Temporarily referencing $railLabel return as 0 V.",
              )
            )
            null
          } else {
            val internalGndComp =
              components.firstOrNull {
                it.typeId in setOf(
                  "logic_switch",
                  "digital_io_pin",
                  "gate_and",
                  "gate_or",
                  "gate_not",
                  "gate_nand",
                  "gate_nor",
                  "gate_xor",
                  "gate_xnor",
                  "gate_buffer",
                  "gate_tristate",
                )
              }
            if (internalGndComp != null) {
              implicitPowerRailGround = true
              null
            } else {
              warnings.add(
                SimulationWarning(
                  WarningSeverity.ERROR,
                  strings?.get("conn_no_gnd_title") ?: "Missing Ground Reference",
                  strings?.get("conn_no_gnd_msg")
                    ?: "Place a Ground (GND) symbol and connect it to your circuit's return node.",
                )
              )
              null
            }
          }
        }
      }

    // Assign net IDs: 0 for ground, 1..N for other nets
    val rootToNet = mutableMapOf<Int, Int>()
    if (groundRoot != null) {
      rootToNet[groundRoot] = 0
    }
    var nextNetId = 1
    for (i in terminals.indices) {
      val r = find(i)
      if (!rootToNet.containsKey(r)) {
        rootToNet[r] = nextNetId++
      }
    }

    val netByTerminal = mutableMapOf<Pair<String, String>, Int>()
    for ((idx, key) in terminals.withIndex()) {
      netByTerminal[key] = rootToNet.getValue(find(idx))
    }

    // Identify unconnected pins and completely floating components
    val unconnectedPins = mutableListOf<Pair<String, String>>()
    val floatingComponents = mutableListOf<String>()

    for (comp in components) {
      val def = ComponentCatalog.resolve(comp, subcircuits) ?: continue
      if (comp.typeId == "ground" || comp.typeId == "junction") continue

      var connectedCount = 0
      for (pin in def.pins) {
        val key = comp.id to pin.id
        if (key in connectedTerminalSet) {
          connectedCount++
        } else {
          unconnectedPins.add(key)
        }
      }
      if (connectedCount == 0 && def.pins.isNotEmpty()) {
        floatingComponents.add(comp.id)
        val displayName = catalog?.componentName(def) ?: def.name
        warnings.add(
          SimulationWarning(
            WarningSeverity.WARNING,
            strings?.get("conn_floating_title") ?: "Unconnected Component",
            strings?.format("conn_floating_msg", comp.label, displayName)
              ?: "${comp.label} ($displayName) is not wired to the circuit.",
            componentId = comp.id,
          )
        )
      }
    }

    // Detect shorted 2-terminal components (both pins on same net)
    for (comp in components) {
      val def = ComponentCatalog.resolve(comp, subcircuits) ?: continue
      if (def.pins.size == 2) {
        val n1 = netByTerminal[comp.id to def.pins[0].id]
        val n2 = netByTerminal[comp.id to def.pins[1].id]
        if (n1 != null && n1 == n2 && comp.typeId in setOf("dc_voltage_source", "ac_voltage_source", "battery", "battery_pack", "function_generator", "pulse_generator")) {
          warnings.add(
            SimulationWarning(
              WarningSeverity.ERROR,
              strings?.get("conn_short_title") ?: "Shorted Source",
              strings?.format("conn_short_msg", comp.label)
                ?: "${comp.label} has both terminals connected to the same electrical node.",
              componentId = comp.id,
            )
          )
        }
      }
    }

    return ConnectivityReport(
      netByTerminal = netByTerminal,
      groundNetId = if (groundRoot != null || implicitPowerRailGround) 0 else null,
      floatingComponents = floatingComponents,
      unconnectedPins = unconnectedPins,
      warnings = warnings,
      netCount = nextNetId - 1,
      connectedTerminals = connectedTerminalSet,
    )
  }
}
