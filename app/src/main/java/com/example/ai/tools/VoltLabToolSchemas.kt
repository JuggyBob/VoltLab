package com.example.ai.tools

import com.example.ai.network.AiToolSpec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object VoltLabToolSchemas {
  val all: List<AiToolDefinitionEntry> =
    listOf(
      readTool(
        name = "get_circuit_overview",
        description = "Get high-level summary of the active circuit project, component/wire counts, circuitRevision, selected components, connectivity net count, and current simulation status/warnings.",
        properties = {},
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "list_components",
        description = "List placed components in the circuit with id, label, typeId, coordinates, rotation, parameters, pin net IDs, and latest simulated runtime state. Supports filtering and pagination.",
        properties = {
          strProp("category", "Optional ComponentCategory filter such as PASSIVE, SEMICONDUCTORS, INTEGRATED_CIRCUITS, SOURCES, INSTRUMENTS, DIGITAL.")
          strProp("typeId", "Optional exact component typeId filter.")
          strProp("search", "Optional text filter matching label, typeId, or annotation.")
          intProp("limit", "Maximum components to return (1..100, default 40).")
          intProp("offset", "Zero-based pagination offset (default 0).")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "inspect_component",
        description = "Inspect detailed definition, pins, pin net connections, parameter schemas (type/unit/min/max/choices), current values, and simulated electrical readings for one component.",
        properties = {
          strProp("componentId", "Exact PlacedComponent.id (preferred) or unambiguous component label like 'R1'.")
        },
        required = listOf("componentId"),
        parallelSafe = true,
      ),
      readTool(
        name = "list_nets_and_wires",
        description = "List electrical nets, net labels, node voltages, wires, and unconnected/floating terminals.",
        properties = {
          intProp("netId", "Optional net ID filter to inspect wires/terminals on a single net.")
          intProp("limit", "Maximum wires to return (1..100, default 60).")
          intProp("offset", "Zero-based pagination offset for wires (default 0).")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "get_simulation_results",
        description = "Read the latest simulation snapshot including convergence, total power, node voltages, component branch currents/drops/operating regions, oscilloscope waveform statistics, and AC Bode summary.",
        properties = {
          boolProp("includeWaveforms", "If true, include summary min/max/avg/rms statistics for oscilloscope channels (default true).")
          intProp("limit", "Maximum component runtime states to return (1..100, default 40).")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "list_available_component_types",
        description = "Search VoltLab's built-in component library to discover valid typeIds, pin IDs, and parameter schemas before adding components.",
        properties = {
          strProp("query", "Search query such as 'resistor', 'opamp', '555', 'nmos', 'zener', 'voltage'.")
          strProp("category", "Optional ComponentCategory filter.")
          intProp("limit", "Maximum definitions to return (1..50, default 20).")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "run_simulation_analysis",
        description = "Execute a real Modified Nodal Analysis simulation (DC_OP, TRANSIENT, or AC_SWEEP) on the current circuit and return convergence, voltages, currents, power, and waveform/Bode metrics.",
        properties = {
          strProp("analysisMode", "Analysis mode: 'DC_OP', 'TRANSIENT', or 'AC_SWEEP'. Defaults to project's current mode.")
          numProp("durationSec", "Transient duration in seconds (0.0001..60.0). Optional.")
          numProp("timeStepSec", "Transient time step in seconds (1e-6..0.05; must be less than durationSec). Optional.")
          numProp("acStartHz", "AC sweep start frequency in Hz (>= 0.1). Optional.")
          numProp("acStopHz", "AC sweep stop frequency in Hz (> acStartHz). Optional.")
          intProp("acPointsPerDecade", "AC sweep frequency resolution per decade (4..50). Optional.")
        },
        required = emptyList(),
        parallelSafe = false,
      ),
      readTool(
        name = "run_parameter_sweep",
        description = "Run a DC parameter sweep across a Double parameter of a component and return output voltage, current, and total power points.",
        properties = {
          strProp("componentId", "Component ID to sweep.")
          strProp("paramKey", "Exact Double parameter key from the component's definition (e.g., 'resistance', 'voltage', 'capacitance').")
          numProp("startVal", "Starting parameter value.")
          numProp("stopVal", "Ending parameter value.")
          intProp("steps", "Number of sweep points (2..60, default 10).")
          boolProp("logarithmic", "True for logarithmic spacing (requires startVal > 0 and stopVal > 0), false for linear.")
          intProp("probeNetId", "Optional net ID to measure outputVoltage on.")
        },
        required = listOf("componentId", "paramKey", "startVal", "stopVal"),
        parallelSafe = false,
      ),
      readTool(
        name = "compute_thevenin_equivalent",
        description = "Compute the linearized DC operating-point Thevenin voltage (Vth), Thevenin resistance (Rth), and Norton current (In) between two circuit nets netA (+) and netB (-). Nonlinear devices are linearized at DC; capacitor-blocked or floating ports report open-circuit.",
        properties = {
          intProp("netA", "Positive port net ID.")
          intProp("netB", "Negative/reference port net ID (typically 0 for Ground).")
        },
        required = listOf("netA", "netB"),
        parallelSafe = false,
      ),
      readTool(
        name = "analyze_overstress",
        description = "Evaluate electrical power dissipation, voltage, and peak/RMS current stress against component rated limits, returning EXCEEDING, APPROACHING (>=80%), SAFE, or UNKNOWN alerts.",
        properties = {},
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "run_monte_carlo",
        description = "Run a deterministic Monte Carlo component tolerance simulation using each component's configured ComponentToleranceSpec (Uniform or Gaussian distribution; defaults to Uniform) and return mean, sigma, p5/p50/p95 percentiles, and worst-case bounds.",
        properties = {
          intProp("trialCount", "Number of randomized simulation trials (10..200, default 40).")
          intProp("seed", "Deterministic PRNG seed (default 42).")
          strProp("analysisMode", "Analysis mode: 'DC_OP', 'TRANSIENT', or 'AC_SWEEP' (default 'DC_OP').")
          strProp("target", "Output metric: 'NODE_VOLTAGE', 'COMPONENT_CURRENT', or 'COMPONENT_POWER' (default 'NODE_VOLTAGE').")
          intProp("targetNetId", "Optional target net ID when target is NODE_VOLTAGE.")
          strProp("targetComponentId", "Optional target componentId when target is COMPONENT_CURRENT or COMPONENT_POWER.")
          numProp("globalTolerancePercent", "Optional global tolerance override percentage (0.1..50.0) applied across tolerable parts.")
        },
        required = emptyList(),
        parallelSafe = false,
      ),
      readTool(
        name = "diagnose_troubleshooting_coach",
        description = "Run the strictly read-only Troubleshooting Coach diagnostic engine to inspect confirmed faults, possible causes, and 5 progressive hint levels.",
        properties = {},
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "export_spice_netlist",
        description = "Generate the standard SPICE (.cir) netlist text for the active circuit (expanding hierarchical subcircuits automatically).",
        properties = {},
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "inspect_subcircuit",
        description = "Inspect all hierarchical subcircuit definitions in the project, or inspect one specific block's external port mappings and internal components/wires.",
        properties = {
          strProp("subcircuitId", "Optional HierarchicalSubcircuitDef.id to inspect.")
          strProp("componentId", "Optional placed hierarchical_subcircuit componentId or label to resolve and inspect.")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "inspect_breadboard",
        description = "Inspect the synchronized solderless breadboard layout: component pin holes, tie-strip continuity mapping, jumper wires, and any breadboard strip shorts.",
        properties = {},
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "solve_circuit_math",
        description = "Generate a step-by-step analytical mathematical derivation (Ohm's law, series/parallel, voltage divider, KCL nodal, KVL loops, Thevenin/Norton, RC/RL filters) grounded in the actual circuit, with Theory-vs-Simulated comparisons.",
        properties = {
          strProp("topic", "Optional analysis topic: 'AUTO_OVERVIEW', 'OHMS_LAW', 'SERIES_PARALLEL', 'VOLTAGE_DIVIDER', 'KCL_NODAL', 'KVL_LOOPS', 'THEVENIN_NORTON', or 'RC_RL_FILTERS' (default 'AUTO_OVERVIEW').")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "analyze_ac_phasors",
        description = "Compute AC steady-state complex nodal phasors (magnitude and phase angle), component complex impedances Z = R + jX, real/reactive/apparent power (W, VAR, VA, power factor), and RLC resonance frequency at a specified frequency.",
        properties = {
          numProp("frequencyHz", "AC analysis frequency in Hz (default from active AC source or 1000 Hz).")
          strProp("convention", "Phasor magnitude convention: 'RMS' or 'PEAK' (default 'RMS').")
        },
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "get_breadboard_wiring_guide",
        description = "Generate ordered step-by-step physical breadboard wiring instructions with exact hole placements, polarity warnings, jumper wires, and strip-short safety checks.",
        properties = {},
        required = emptyList(),
        parallelSafe = true,
      ),
      readTool(
        name = "electronics_calculator_helper",
        description = "Evaluate electronics design formulas (Ohm's law, voltage divider, LED current-limiting resistor, RC/RL filter cutoff, op-amp gain, 555 timer, AC impedance, or nearest E12/E24 standard resistor matching).",
        properties = {
          strProp("mode", "Calculation mode: 'OHMS_LAW', 'VOLTAGE_DIVIDER', 'LED_RESISTOR', 'RC_RL_FILTER', 'OPAMP_GAIN', 'TIMER_555', 'AC_IMPEDANCE', or 'E_SERIES_MATCH'.")
          numProp("voltageV", "Supply or input voltage in Volts (or resistance in Ohms for E_SERIES_MATCH).")
          numProp("currentA", "Current in Amperes (for OHMS_LAW / LED_RESISTOR).")
          numProp("r1Ohms", "Primary resistance R1 in Ohms.")
          numProp("r2Ohms", "Secondary/feedback resistance R2/Rf in Ohms.")
          numProp("capacitanceF", "Capacitance in Farads.")
          numProp("inductanceH", "Inductance in Henries.")
          numProp("frequencyHz", "Frequency in Hz.")
          numProp("forwardVoltageV", "LED forward voltage Vf in Volts (default 2.0V).")
          boolProp("flag", "Mode flag (e.g., inverting op-amp / astable 555 / RC vs RL).")
        },
        required = listOf("mode"),
        parallelSafe = true,
      ),
      mutTool(
        name = "auto_arrange_circuit",
        description = "Automatically arrange schematic component positions into clean topological layers to minimize wire crossings and eliminate overlaps while preserving 100% of connections.",
        properties = {},
        required = emptyList(),
      ),
      mutTool(
        name = "create_hierarchical_subcircuit",
        description = "Encapsulate a selected group of components into a reusable hierarchical subcircuit block with automatic boundary external pins.",
        properties = {
          strProp("name", "Human-readable name for the hierarchical subcircuit block (e.g., 'Gain Stage').")
          strProp("shortPrefix", "Short 1-4 character schematic reference prefix (default 'BLK').")
          put(
            "componentIds",
            buildJsonObject {
              put("type", "array")
              put("description", "Non-empty list of existing componentIds (or unambiguous labels) to encapsulate into the subcircuit.")
              put("items", buildJsonObject { put("type", "string") })
            },
          )
        },
        required = listOf("name", "componentIds"),
      ),
      mutTool(
        name = "add_component",
        description = "Place a new component from VoltLab's ComponentCatalog onto the schematic canvas.",
        properties = {
          strProp("typeId", "Exact ComponentCatalog typeId (use list_available_component_types to verify).")
          numProp("x", "Optional schematic world X coordinate (grid units).")
          numProp("y", "Optional schematic world Y coordinate (grid units).")
          strProp("label", "Optional custom schematic reference designator (e.g., 'R4').")
          intProp("rotationDeg", "Optional rotation in degrees: 0, 90, 180, or 270.")
          objProp("params", "Optional key-value map of component parameters (supports SI strings like '4.7k' or numeric strings).")
          strProp("annotation", "Optional note on the component.")
        },
        required = listOf("typeId"),
      ),
      mutTool(
        name = "update_component_params",
        description = "Modify parameters, label, or annotation of an existing placed component.",
        properties = {
          strProp("componentId", "Existing component ID to modify.")
          objProp("params", "Map of valid parameter keys to new values (validated against schema).")
          strProp("label", "Optional updated component label.")
          strProp("annotation", "Optional updated annotation text.")
        },
        required = listOf("componentId"),
      ),
      mutTool(
        name = "move_or_rotate_component",
        description = "Move, rotate, or mirror an existing component on the canvas.",
        properties = {
          strProp("componentId", "Existing component ID.")
          numProp("x", "Optional new X grid coordinate.")
          numProp("y", "Optional new Y grid coordinate.")
          intProp("rotationDeg", "Optional rotation in degrees: 0, 90, 180, or 270.")
          boolProp("mirrored", "Optional mirror state.")
        },
        required = listOf("componentId"),
      ),
      mutTool(
        name = "remove_component",
        description = "Delete a component and its attached wires from the circuit.",
        properties = {
          strProp("componentId", "Component ID to remove.")
        },
        required = listOf("componentId"),
      ),
      mutTool(
        name = "connect_wire",
        description = "Create a wire connecting a pin of one component to a pin of another component.",
        properties = {
          strProp("fromComponentId", "Source component ID.")
          strProp("fromPinId", "Exact pin ID on source component.")
          strProp("toComponentId", "Destination component ID.")
          strProp("toPinId", "Exact pin ID on destination component.")
          strProp("colorTag", "Optional wire color tag: 'auto', 'red', 'black', 'blue', 'green', 'amber'.")
        },
        required = listOf("fromComponentId", "fromPinId", "toComponentId", "toPinId"),
      ),
      mutTool(
        name = "remove_wire",
        description = "Remove an existing wire by its wireId.",
        properties = {
          strProp("wireId", "Exact Wire.id to delete.")
        },
        required = listOf("wireId"),
      ),
      mutTool(
        name = "apply_circuit_edits",
        description = "Apply an ordered batch of circuit edits atomically as a single undoable step. New components can declare a 'tempRef' so later wire connections or updates in the same batch can reference them.",
        properties = {
          put(
            "operations",
            buildJsonObject {
              put("type", "array")
              put("description", "Ordered list of edit operations: add_component, update_component_params, move_or_rotate_component, remove_component, connect_wire, remove_wire, set_net_label.")
              put(
                "items",
                buildJsonObject {
                  put("type", "object")
                  put(
                    "properties",
                    buildJsonObject {
                      strProp("op", "Operation type: 'add_component', 'update_component_params', 'move_or_rotate_component', 'remove_component', 'connect_wire', 'remove_wire', or 'set_net_label'.")
                      strProp("tempRef", "For add_component: temporary reference key usable as componentId/fromComponentId/toComponentId in later operations of this batch.")
                      strProp("typeId", "For add_component: exact ComponentCatalog typeId.")
                      strProp("componentId", "Existing componentId or tempRef.")
                      strProp("label", "Component or net label.")
                      strProp("annotation", "Optional component annotation.")
                      numProp("x", "Grid X coordinate.")
                      numProp("y", "Grid Y coordinate.")
                      intProp("rotationDeg", "0, 90, 180, or 270.")
                      boolProp("mirrored", "Mirror flag.")
                      objProp("params", "Component parameters map.")
                      strProp("fromComponentId", "For connect_wire: componentId or tempRef.")
                      strProp("fromPinId", "For connect_wire: exact pin ID.")
                      strProp("toComponentId", "For connect_wire: componentId or tempRef.")
                      strProp("toPinId", "For connect_wire: exact pin ID.")
                      strProp("colorTag", "Optional wire color tag.")
                      strProp("wireId", "For remove_wire: exact Wire.id.")
                      intProp("netId", "For set_net_label: net ID.")
                    },
                  )
                  put("required", JsonArray(listOf(JsonPrimitive("op"))))
                },
              )
            },
          )
        },
        required = listOf("operations"),
      ),
    )

  private val byName = all.associateBy { it.spec.name }

  fun find(name: String): AiToolDefinitionEntry? = byName[name]

  fun specs(allowMutations: Boolean): List<AiToolSpec> =
    all.filter { allowMutations || !it.isMutating }.map { it.spec }

  private fun readTool(
    name: String,
    description: String,
    properties: JsonObjectBuilder.() -> Unit,
    required: List<String>,
    parallelSafe: Boolean,
  ): AiToolDefinitionEntry =
    AiToolDefinitionEntry(
      spec =
        AiToolSpec(
          name = name,
          description = description,
          parametersSchema =
            buildJsonObject {
              put("type", "object")
              put("properties", buildJsonObject(properties))
              put("required", JsonArray(required.map { JsonPrimitive(it) }))
            },
        ),
      isMutating = false,
      isReadOnlyParallelSafe = parallelSafe,
    )

  private fun mutTool(
    name: String,
    description: String,
    properties: JsonObjectBuilder.() -> Unit,
    required: List<String>,
  ): AiToolDefinitionEntry =
    AiToolDefinitionEntry(
      spec =
        AiToolSpec(
          name = name,
          description = description,
          parametersSchema =
            buildJsonObject {
              put("type", "object")
              put("properties", buildJsonObject(properties))
              put("required", JsonArray(required.map { JsonPrimitive(it) }))
            },
        ),
      isMutating = true,
      isReadOnlyParallelSafe = false,
    )

  private fun JsonObjectBuilder.strProp(name: String, description: String) {
    put(
      name,
      buildJsonObject {
        put("type", "string")
        put("description", description)
      },
    )
  }

  private fun JsonObjectBuilder.intProp(name: String, description: String) {
    put(
      name,
      buildJsonObject {
        put("type", "integer")
        put("description", description)
      },
    )
  }

  private fun JsonObjectBuilder.numProp(name: String, description: String) {
    put(
      name,
      buildJsonObject {
        put("type", "number")
        put("description", description)
      },
    )
  }

  private fun JsonObjectBuilder.boolProp(name: String, description: String) {
    put(
      name,
      buildJsonObject {
        put("type", "boolean")
        put("description", description)
      },
    )
  }

  private fun JsonObjectBuilder.objProp(name: String, description: String) {
    put(
      name,
      buildJsonObject {
        put("type", "object")
        put("description", description)
      },
    )
  }
}
