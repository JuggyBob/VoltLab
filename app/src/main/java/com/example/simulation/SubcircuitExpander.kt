package com.example.simulation

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.ComponentRuntimeState
import com.example.model.ComponentToleranceSpec
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PinElectricalState
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationWarning
import com.example.model.WarningSeverity
import com.example.model.Wire

/**
 * Flat representation produced by recursively instantiating every [HierarchicalSubcircuitDef]
 * inside a [CircuitProject], with isolated internal node IDs per instance and complete trace
 * maps for projecting solved voltages, currents, power, and overstress back to the top-level
 * subcircuit blocks.
 */
data class ExpandedCircuit(
  val originalProject: CircuitProject,
  val flatProject: CircuitProject,
  val virtualToTopParentId: Map<String, String>,
  val topParentToVirtualIds: Map<String, List<String>>,
  val virtualTolerances: Map<String, ComponentToleranceSpec>,
  val virtualOriginId: Map<String, String>,
  val subcircuitPortBindings: Map<Pair<String, String>, Pair<String, String>>,
  val expansionErrors: List<SimulationWarning> = emptyList(),
)

object SubcircuitExpander {
  private const val MAX_HIERARCHY_DEPTH = 8

  fun expand(
    project: CircuitProject,
    librarySubcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
  ): ExpandedCircuit {
    val defsById = linkedMapOf<String, HierarchicalSubcircuitDef>()
    for (d in librarySubcircuits) defsById[d.id] = d
    for (d in project.subcircuitDefinitions) defsById[d.id] = d

    if (project.components.none { it.typeId == HierarchicalSubcircuitDef.TYPE_ID }) {
      val identityMap = project.components.associate { it.id to it.id }
      return ExpandedCircuit(
        originalProject = project,
        flatProject = project,
        virtualToTopParentId = identityMap,
        topParentToVirtualIds = project.components.associate { it.id to listOf(it.id) },
        virtualTolerances = project.tolerances,
        virtualOriginId = identityMap,
        subcircuitPortBindings = emptyMap(),
      )
    }

    val flatComponents = mutableListOf<PlacedComponent>()
    val flatWires = mutableListOf<Wire>()
    val virtualToTopParent = linkedMapOf<String, String>()
    val topParentToVirtuals = linkedMapOf<String, MutableList<String>>()
    val virtualTolerances = linkedMapOf<String, ComponentToleranceSpec>()
    val virtualOrigin = linkedMapOf<String, String>()
    val portBindings = linkedMapOf<Pair<String, String>, Pair<String, String>>()
    val errors = mutableListOf<SimulationWarning>()

    // Map external wire endpoints connected to hierarchical blocks -> flattened internal endpoints
    val terminalRedirect = mutableMapOf<Pair<String, String>, Pair<String, String>>()

    fun expandNode(
      components: List<PlacedComponent>,
      wires: List<Wire>,
      tolerances: Map<String, ComponentToleranceSpec>,
      prefix: String,
      topParentOverride: String?,
      stackIds: Set<String>,
      depth: Int,
      localRedirectsOut: MutableMap<Pair<String, String>, Pair<String, String>>,
    ) {
      if (depth > MAX_HIERARCHY_DEPTH) {
        errors.add(
          SimulationWarning(
            severity = WarningSeverity.ERROR,
            title = "Subcircuit Depth Limit Exceeded",
            message = "Hierarchical nesting exceeded $MAX_HIERARCHY_DEPTH levels (cycle or excessive recursion).",
          )
        )
        return
      }

      // First pass: register concrete leaf components and expand subcircuit instances
      val idRewrite = mutableMapOf<String, String>()
      for (comp in components) {
        if (comp.typeId != HierarchicalSubcircuitDef.TYPE_ID) {
          val newId = if (prefix.isEmpty()) comp.id else "${prefix}__${comp.id}"
          idRewrite[comp.id] = newId
          val copyComp = comp.copy(id = newId, label = if (prefix.isEmpty()) comp.label else "$prefix:${comp.label}")
          flatComponents.add(copyComp)
          val topId = topParentOverride ?: comp.id
          virtualToTopParent[newId] = topId
          topParentToVirtuals.getOrPut(topId) { mutableListOf() }.add(newId)
          virtualOrigin[newId] = comp.id
          tolerances[comp.id]?.let { tol ->
            virtualTolerances[newId] = tol.copy(componentId = newId)
          }
          continue
        }

        val subId = comp.customComponentId ?: comp.params["subcircuitId"]
        val def = subId?.let { defsById[it] }
        if (def == null) {
          errors.add(
            SimulationWarning(
              severity = WarningSeverity.ERROR,
              title = "Missing Subcircuit Definition",
              message = "Block ${comp.label} references missing subcircuit ID '${subId ?: ""}'.",
              componentId = topParentOverride ?: comp.id,
            )
          )
          continue
        }
        if (def.id in stackIds) {
          errors.add(
            SimulationWarning(
              severity = WarningSeverity.ERROR,
              title = "Recursive Subcircuit Cycle",
              message = "Subcircuit '${def.name}' references itself recursively.",
              componentId = topParentOverride ?: comp.id,
            )
          )
          continue
        }

        val subPrefix = if (prefix.isEmpty()) comp.label else "$prefix/${comp.label}"
        val subRedirects = mutableMapOf<Pair<String, String>, Pair<String, String>>()
        val topId = topParentOverride ?: comp.id
        expandNode(
          components = def.internalComponents,
          wires = def.internalWires,
          tolerances = def.internalTolerances,
          prefix = subPrefix,
          topParentOverride = topId,
          stackIds = stackIds + def.id,
          depth = depth + 1,
          localRedirectsOut = subRedirects,
        )

        // Resolve each declared external pin of `comp` -> flattened leaf `(virtualCompId, pinId)`
        for (pinMap in def.pins) {
          val rawInner = pinMap.internalComponentId to pinMap.internalPinId
          val target =
            subRedirects[rawInner]
              ?: ("${subPrefix}__${pinMap.internalComponentId}" to pinMap.internalPinId)
          val externalKey = comp.id to pinMap.pinId
          localRedirectsOut[externalKey] = target
          if (topParentOverride == null) {
            portBindings[comp.id to pinMap.pinId] = target
          }
        }
      }

      // Second pass: rewrite internal/top wires with any subcircuit redirects resolved
      for ((idx, wire) in wires.withIndex()) {
        val fromKey =
          localRedirectsOut[wire.fromComponentId to wire.fromPinId]
            ?: ((idRewrite[wire.fromComponentId] ?: wire.fromComponentId) to wire.fromPinId)
        val toKey =
          localRedirectsOut[wire.toComponentId to wire.toPinId]
            ?: ((idRewrite[wire.toComponentId] ?: wire.toComponentId) to wire.toPinId)
        val wid = if (prefix.isEmpty()) wire.id else "${prefix}__w_${idx}_${wire.id}"
        flatWires.add(
          wire.copy(
            id = wid,
            fromComponentId = fromKey.first,
            fromPinId = fromKey.second,
            toComponentId = toKey.first,
            toPinId = toKey.second,
          )
        )
      }
    }

    expandNode(
      components = project.components,
      wires = project.wires,
      tolerances = project.tolerances,
      prefix = "",
      topParentOverride = null,
      stackIds = emptySet(),
      depth = 0,
      localRedirectsOut = terminalRedirect,
    )

    val flatComponentIds = flatComponents.mapTo(HashSet(flatComponents.size)) { it.id }
    val validFlatWires =
      flatWires.filter { w ->
        w.fromComponentId in flatComponentIds && w.toComponentId in flatComponentIds
      }

    val flatProject =
      project.copy(
        components = flatComponents,
        wires = validFlatWires,
        tolerances = virtualTolerances,
        subcircuitDefinitions = emptyList(),
        snapshots = emptyList(),
        breadboardState = null,
        netLabels = emptyMap(),
      )

    return ExpandedCircuit(
      originalProject = project,
      flatProject = flatProject,
      virtualToTopParentId = virtualToTopParent,
      topParentToVirtualIds = topParentToVirtuals,
      virtualTolerances = virtualTolerances,
      virtualOriginId = virtualOrigin,
      subcircuitPortBindings = portBindings,
      expansionErrors = errors,
    )
  }

  /**
   * Projects solved virtual node voltages, port pin states, aggregate power, and warnings back onto
   * the top-level project's component IDs (preserving top-level hierarchical subcircuit visibility).
   */
  fun projectSnapshotBack(
    expanded: ExpandedCircuit,
    flatSnapshot: SimulationSnapshot,
  ): SimulationSnapshot {
    if (expanded.originalProject.components.none { it.typeId == HierarchicalSubcircuitDef.TYPE_ID } &&
      expanded.expansionErrors.isEmpty()
    ) {
      return flatSnapshot
    }

    val compStates = flatSnapshot.componentStates.toMutableMap()
    val pinStates = flatSnapshot.pinStates.toMutableMap()
    val netByTerm = flatSnapshot.netByTerminal.toMutableMap()

    for (topComp in expanded.originalProject.components) {
      if (topComp.typeId != HierarchicalSubcircuitDef.TYPE_ID) continue
      val childIds = expanded.topParentToVirtualIds[topComp.id].orEmpty()
      val totalPower = childIds.sumOf { cid -> flatSnapshot.componentStates[cid]?.powerWatts ?: 0.0 }
      compStates[topComp.id] =
        ComponentRuntimeState(
          componentId = topComp.id,
          branchCurrentAmps = 0.0,
          powerWatts = totalPower,
          operatingRegion = "Subcircuit (${childIds.size} parts)",
        )
    }

    for ((portKey, virtualKey) in expanded.subcircuitPortBindings) {
      flatSnapshot.netByTerminal[virtualKey]?.let { netId ->
        netByTerm[portKey] = netId
      }
      flatSnapshot.pinStates[virtualKey]?.let { st ->
        pinStates[portKey] = st.copy(componentId = portKey.first, pinId = portKey.second)
      }
    }

    val remappedWarnings =
      (expanded.expansionErrors + flatSnapshot.warnings).map { w ->
        val mappedId = w.componentId?.let { expanded.virtualToTopParentId[it] ?: it }
        w.copy(componentId = mappedId)
      }

    return flatSnapshot.copy(
      componentStates = compStates,
      pinStates = pinStates,
      netByTerminal = netByTerm,
      warnings = remappedWarnings,
    )
  }
}
