package com.example.layout

import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.model.CircuitProject
import com.example.model.ComponentCategory
import com.example.model.PlacedComponent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class AutoLayoutPlan(
  val updatedProject: CircuitProject,
  val movedComponents: Int,
  val crossCountBefore: Int,
  val crossCountAfter: Int,
  val overlapsBefore: Int,
  val overlapsAfter: Int,
  val layerCount: Int,
)

/**
 * Topology-aware schematic auto-arrangement engine.
 * Organizes sources on the left, signal/processing stages in the center, and grounds/loads cleanly
 * along columns while minimizing wire crossings and resolving bounding-box collisions.
 * Pure transformation: preserves 100% of component IDs, parameters, and electrical connections.
 */
object AutoLayoutEngine {
  fun plan(project: CircuitProject): AutoLayoutPlan {
    val comps = project.components
    if (comps.isEmpty()) {
      return AutoLayoutPlan(project, 0, 0, 0, 0, 0, 0)
    }

    val compById = comps.associateBy { it.id }
    val defs = comps.associate { it.id to ComponentCatalog.resolve(it, project.subcircuitDefinitions) }

    val beforeRouted = GeometryHelper.routeAllWires(project.wires, comps, { tid ->
      project.subcircuitDefinitions.firstOrNull { it.id == tid }?.let { ComponentCatalog.buildSubcircuitDefinition(it) }
        ?: ComponentCatalog.find(tid)
    })
    val netMapBefore =
      com.example.simulation.ConnectivityAnalyzer.analyze(
        comps,
        project.wires,
        subcircuits = project.subcircuitDefinitions,
      ).netByTerminal
    val crossBefore = GeometryHelper.findWireCrossings(beforeRouted, project.wires, netMapBefore).values.sumOf { it.size }
    val overlapsBefore = countOverlaps(comps, defs)

    // Build undirected adjacency graph between components via wires
    val adj = comps.associate { it.id to linkedSetOf<String>() }
    for (w in project.wires) {
      if (w.fromComponentId != w.toComponentId && w.fromComponentId in compById && w.toComponentId in compById) {
        adj[w.fromComponentId]?.add(w.toComponentId)
        adj[w.toComponentId]?.add(w.fromComponentId)
      }
    }

    // Assign base topological rank: sources = 0, intermediate components by BFS distance, grounds = bottom/right
    val rank = mutableMapOf<String, Int>()
    val seeds =
      comps.filter { c ->
        val cat = defs[c.id]?.category
        cat == ComponentCategory.SOURCES || c.typeId == "power_rail"
      }
    val queue = ArrayDeque<String>()
    for (s in seeds) {
      rank[s.id] = 0
      queue.addLast(s.id)
    }
    if (queue.isEmpty()) {
      // Fall back to leftmost component as topological anchor
      val first = comps.minByOrNull { it.x }
      if (first != null) {
        rank[first.id] = 0
        queue.addLast(first.id)
      }
    }

    while (queue.isNotEmpty()) {
      val cur = queue.removeFirst()
      val nextRank = (rank[cur] ?: 0) + 1
      for (nb in adj[cur].orEmpty()) {
        val nbComp = compById[nb] ?: continue
        if (nbComp.typeId == "ground") continue
        if (nb !in rank) {
          rank[nb] = nextRank
          queue.addLast(nb)
        }
      }
    }

    val maxAssigned = rank.values.maxOrNull() ?: 1
    // Assign any remaining disconnected non-ground parts & place grounds below their attached nodes or at bottom layer
    for (c in comps) {
      if (c.id !in rank) {
        rank[c.id] = if (c.typeId == "ground") maxAssigned + 1 else maxAssigned
      }
    }

    // Group non-ground components by column rank and order via 2-pass barycenter heuristic
    val nonGround = comps.filter { it.typeId != "ground" }
    val layerIndices = nonGround.map { rank[it.id] ?: 0 }.distinct().sorted()
    val layerLists = linkedMapOf<Int, MutableList<PlacedComponent>>()
    for (l in layerIndices) {
      layerLists[l] = nonGround.filter { rank[it.id] == l }.sortedBy { it.y }.toMutableList()
    }

    repeat(2) {
      for (li in 1 until layerIndices.size) {
        val l = layerIndices[li]
        val prevList = layerLists[layerIndices[li - 1]].orEmpty()
        val prevYPos = prevList.mapIndexed { idx, c -> c.id to idx.toDouble() }.toMap()
        layerLists[l] =
          layerLists[l]
            .orEmpty()
            .sortedBy { c ->
              val nbs = adj[c.id].orEmpty().mapNotNull { prevYPos[it] }
              if (nbs.isEmpty()) 1e6 else nbs.average()
            }.toMutableList()
      }
    }

    val placedMap = linkedMapOf<String, PlacedComponent>()
    var curX = -((layerIndices.size - 1) * 5.0f)
    for (l in layerIndices) {
      val list = layerLists[l].orEmpty()
      val desiredRotations =
        list.associate { c ->
          c.id to
            if (c.typeId in setOf("dc_voltage_source", "ac_voltage_source", "battery", "battery_pack", "ground")) 0
            else c.rotationDeg
        }
      val maxWidthInLayer =
        list.maxOfOrNull { c ->
          val def = defs[c.id]
          if (def != null) GeometryHelper.rotatedBounds(def, desiredRotations[c.id] ?: c.rotationDeg).first else 4f
        } ?: 4f
      val rowCount = list.size
      var curY = -((rowCount - 1) * 3.5f)
      for (c in list) {
        val def = defs[c.id]
        val desiredRot = desiredRotations[c.id] ?: c.rotationDeg
        val h = if (def != null) GeometryHelper.rotatedBounds(def, desiredRot).second else 2f
        val snappedX = curX.roundToInt().toFloat()
        val snappedY = curY.roundToInt().toFloat()
        placedMap[c.id] = c.copy(x = snappedX, y = snappedY, rotationDeg = desiredRot)
        curY += max(6f, h + 4f)
      }
      curX += max(8f, maxWidthInLayer + 5f)
    }

    // Place grounds cleanly beneath their connected components (without colliding with existing parts)
    val grounds = comps.filter { it.typeId == "ground" }
    val maxNonGroundY = placedMap.values.maxOfOrNull { it.y } ?: 4f
    var groundFallbackX = -((grounds.size - 1) * 3f)
    val usedGndSlots = mutableListOf<Pair<Float, Float>>()
    for (g in grounds) {
      val attached = adj[g.id].orEmpty().mapNotNull { placedMap[it] }
      val targetX =
        if (attached.isNotEmpty()) attached.map { it.x }.average().toFloat().roundToInt().toFloat()
        else groundFallbackX.also { groundFallbackX += 6f }
      var targetY = ((attached.maxOfOrNull { it.y } ?: maxNonGroundY) + 5f).roundToInt().toFloat()
      var resolvedX = targetX
      while (usedGndSlots.any { abs(it.first - resolvedX) < 3.5f && abs(it.second - targetY) < 3.5f } ||
        placedMap.values.any { abs(it.x - resolvedX) < 3.5f && abs(it.y - targetY) < 3.5f }
      ) {
        resolvedX += 4f
      }
      usedGndSlots.add(resolvedX to targetY)
      placedMap[g.id] = g.copy(x = resolvedX, y = targetY, rotationDeg = 0)
    }

    // Re-center whole layout around origin (0, 0) cleanly
    val orderedPlaced = comps.map { placedMap[it.id] ?: it }
    val avgX = orderedPlaced.map { it.x }.average().toFloat().roundToInt().toFloat()
    val avgY = orderedPlaced.map { it.y }.average().toFloat().roundToInt().toFloat()
    val centered =
      orderedPlaced.map { c ->
        c.copy(
          x = (c.x - avgX).roundToInt().toFloat(),
          y = (c.y - avgY).roundToInt().toFloat(),
        )
      }

    // Clear stale manual waypoints only for wires whose connected components actually moved/rotated
    val movedIds =
      centered.filter { c ->
        val old = compById[c.id]
        old != null && (abs(old.x - c.x) > 0.25f || abs(old.y - c.y) > 0.25f || old.rotationDeg != c.rotationDeg)
      }.map { it.id }.toSet()
    val cleanedWires =
      project.wires.map { w ->
        if (w.fromComponentId in movedIds || w.toComponentId in movedIds) w.copy(waypoints = emptyList()) else w
      }
    val updatedProject = project.copy(components = centered, wires = cleanedWires)

    val afterRouted =
      GeometryHelper.routeAllWires(cleanedWires, centered, { tid ->
        project.subcircuitDefinitions.firstOrNull { it.id == tid }?.let { ComponentCatalog.buildSubcircuitDefinition(it) }
          ?: ComponentCatalog.find(tid)
      })
    val crossAfter = GeometryHelper.findWireCrossings(afterRouted, cleanedWires, netMapBefore).values.sumOf { it.size }
    val overlapsAfter = countOverlaps(centered, defs)
    val movedCount = movedIds.size

    return AutoLayoutPlan(
      updatedProject = updatedProject,
      movedComponents = movedCount,
      crossCountBefore = crossBefore,
      crossCountAfter = crossAfter,
      overlapsBefore = overlapsBefore,
      overlapsAfter = overlapsAfter,
      layerCount = layerIndices.size,
    )
  }

  private fun countOverlaps(
    comps: List<PlacedComponent>,
    defs: Map<String, com.example.model.ComponentDefinition?>,
  ): Int {
    var count = 0
    for (i in comps.indices) {
      val a = comps[i]
      val dA = defs[a.id] ?: continue
      val (wa, ha) = GeometryHelper.rotatedBounds(dA, a.rotationDeg)
      for (j in i + 1 until comps.size) {
        val b = comps[j]
        val dB = defs[b.id] ?: continue
        val (wb, hb) = GeometryHelper.rotatedBounds(dB, b.rotationDeg)
        val overlapX = abs(a.x - b.x) < (wa + wb) * 0.5f
        val overlapY = abs(a.y - b.y) < (ha + hb) * 0.5f
        if (overlapX && overlapY) count++
      }
    }
    return count
  }
}
