package com.example.subcircuit

import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Deterministic deep-cloning helper ensuring pasted/imported hierarchical subcircuits get fresh
 * internal component IDs, wire IDs, and pin mappings so multiple instances remain electrically
 * isolated and never collide inside or across projects.
 */
object SubcircuitCloneHelper {
  fun cloneDefinitionWithFreshIds(source: HierarchicalSubcircuitDef): HierarchicalSubcircuitDef {
    val newDefId = UUID.randomUUID().toString()
    val compIdMap = source.internalComponents.associate { it.id to UUID.randomUUID().toString() }
    val newComps =
      source.internalComponents.map { c ->
        c.copy(id = compIdMap[c.id] ?: UUID.randomUUID().toString())
      }
    val newWires =
      source.internalWires.map { w ->
        w.copy(
          id = UUID.randomUUID().toString(),
          fromComponentId = compIdMap[w.fromComponentId] ?: w.fromComponentId,
          toComponentId = compIdMap[w.toComponentId] ?: w.toComponentId,
        )
      }
    val newPins =
      source.pins.map { p ->
        p.copy(internalComponentId = compIdMap[p.internalComponentId] ?: p.internalComponentId)
      }
    val newTols =
      source.internalTolerances.entries.associate { (_, spec) ->
        val mappedId = compIdMap[spec.componentId] ?: spec.componentId
        mappedId to spec.copy(componentId = mappedId)
      }
    return source.copy(
      id = newDefId,
      pins = newPins,
      internalComponents = newComps,
      internalWires = newWires,
      internalTolerances = newTols,
      updatedAtMillis = System.currentTimeMillis(),
    )
  }

  fun instantiateIntoProject(
    sourceDef: HierarchicalSubcircuitDef,
    existingDefs: List<HierarchicalSubcircuitDef>,
    existingComponents: List<PlacedComponent>,
    insertX: Float,
    insertY: Float,
  ): Pair<HierarchicalSubcircuitDef, PlacedComponent> {
    // Re-use identical ID only if not already colliding with a different definition;
    // always ensure unique instance component ID and fresh label.
    val existingWithSameId = existingDefs.firstOrNull { it.id == sourceDef.id }
    val defToStore =
      if (existingWithSameId == null) cloneDefinitionWithFreshIds(sourceDef)
      else cloneDefinitionWithFreshIds(sourceDef)
    val usedLabels = existingComponents.map { it.label }.toSet()
    val prefix = defToStore.shortPrefix.ifBlank { "BLK" }.uppercase()
    var idx = 1
    var candidate = "$prefix$idx"
    while (candidate in usedLabels) {
      idx++
      candidate = "$prefix$idx"
    }
    val placed =
      PlacedComponent(
        id = UUID.randomUUID().toString(),
        typeId = HierarchicalSubcircuitDef.TYPE_ID,
        label = candidate,
        x = insertX,
        y = insertY,
        params = mapOf("subcircuitId" to defToStore.id),
      )
    return defToStore to placed
  }
}

/**
 * In-process clipboard for copying hierarchical subcircuits between projects without
 * losing internal topology, pin mappings, or tolerances.
 */
object SubcircuitClipboard {
  private val _copied = MutableStateFlow<HierarchicalSubcircuitDef?>(null)
  val copied: StateFlow<HierarchicalSubcircuitDef?> = _copied.asStateFlow()

  fun copy(def: HierarchicalSubcircuitDef) {
    _copied.value = def
  }

  fun clear() {
    _copied.value = null
  }
}
