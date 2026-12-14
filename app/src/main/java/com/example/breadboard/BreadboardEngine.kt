package com.example.breadboard

import com.example.catalog.ComponentCatalog
import com.example.model.BreadboardJumperWire
import com.example.model.BreadboardLayoutState
import com.example.model.BreadboardPartPlacement
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.UiStrings
import com.example.model.Wire
import com.example.simulation.ConnectivityAnalyzer
import java.util.Locale
import kotlin.math.abs

/**
 * Interactive solderless breadboard engine mapped 1:1 to [CircuitProject] electrical topology.
 * Standard layout:
 * - Top power rails: `TP<col>` (+), `TN<col>` (-) (connected continuously along the horizontal rail)
 * - Top tie-strips: rows `A..E`, cols `1..columns` -> strip ID `T_<col>`
 * - Center DIP isolation trench between rows `E` and `F`
 * - Bottom tie-strips: rows `F..J`, cols `1..columns` -> strip ID `B_<col>`
 * - Bottom power rails: `BP<col>` (+), `BN<col>` (-)
 */
data class BreadboardHole(
  val id: String,
  val stripId: String,
  val rowLabel: String,
  val col: Int,
  val isPowerRail: Boolean,
  val isPositiveRail: Boolean = false,
)

data class BreadboardStripShortWarning(
  val componentId: String,
  val componentLabel: String,
  val stripId: String,
  val message: String,
)

object BreadboardEngine {
  val topRows = listOf("A", "B", "C", "D", "E")
  val bottomRows = listOf("F", "G", "H", "I", "J")

  private fun railStripId(base: String, col: Int, columns: Int): String =
    if (columns > 30 && col > 30) "${base}_R" else base

  fun parseHole(holeId: String, columns: Int = 30): BreadboardHole? {
    val clean = holeId.trim().uppercase(Locale.ROOT)
    if (clean.length < 3 && !clean.firstOrNull().let { it != null && it in "ABCDEFGHIJ" }) return null
    if (clean.length < 2) return null
    return when {
      clean.startsWith("TP") -> {
        val c = clean.drop(2).toIntOrNull()?.takeIf { it in 1..columns } ?: return null
        BreadboardHole("TP$c", railStripId("RAIL_TOP_POS", c, columns), "TP", c, isPowerRail = true, isPositiveRail = true)
      }
      clean.startsWith("TN") -> {
        val c = clean.drop(2).toIntOrNull()?.takeIf { it in 1..columns } ?: return null
        BreadboardHole("TN$c", railStripId("RAIL_TOP_NEG", c, columns), "TN", c, isPowerRail = true, isPositiveRail = false)
      }
      clean.startsWith("BP") -> {
        val c = clean.drop(2).toIntOrNull()?.takeIf { it in 1..columns } ?: return null
        BreadboardHole("BP$c", railStripId("RAIL_BOT_POS", c, columns), "BP", c, isPowerRail = true, isPositiveRail = true)
      }
      clean.startsWith("BN") -> {
        val c = clean.drop(2).toIntOrNull()?.takeIf { it in 1..columns } ?: return null
        BreadboardHole("BN$c", railStripId("RAIL_BOT_NEG", c, columns), "BN", c, isPowerRail = true, isPositiveRail = false)
      }
      else -> {
        val row = clean.take(1)
        val col = clean.drop(1).toIntOrNull() ?: return null
        if (col !in 1..columns) return null
        when (row) {
          in topRows -> BreadboardHole("$row$col", "T_$col", row, col, isPowerRail = false)
          in bottomRows -> BreadboardHole("$row$col", "B_$col", row, col, isPowerRail = false)
          else -> null
        }
      }
    }
  }

  fun stripIdForHole(holeId: String, columns: Int = 30): String? =
    parseHole(holeId, columns)?.stripId

  fun allHolesInStrip(stripId: String, columns: Int = 30): List<String> {
    val clean = stripId.trim().uppercase(Locale.ROOT)
    return when {
      clean == "RAIL_TOP_POS" -> (1..minOf(columns, 30)).map { "TP$it" }
      clean == "RAIL_TOP_POS_R" && columns > 30 -> (31..columns).map { "TP$it" }
      clean == "RAIL_TOP_NEG" -> (1..minOf(columns, 30)).map { "TN$it" }
      clean == "RAIL_TOP_NEG_R" && columns > 30 -> (31..columns).map { "TN$it" }
      clean == "RAIL_BOT_POS" -> (1..minOf(columns, 30)).map { "BP$it" }
      clean == "RAIL_BOT_POS_R" && columns > 30 -> (31..columns).map { "BP$it" }
      clean == "RAIL_BOT_NEG" -> (1..minOf(columns, 30)).map { "BN$it" }
      clean == "RAIL_BOT_NEG_R" && columns > 30 -> (31..columns).map { "BN$it" }
      clean.startsWith("T_") -> {
        val col = clean.drop(2).toIntOrNull()?.takeIf { it in 1..columns } ?: return emptyList()
        topRows.map { "$it$col" }
      }
      clean.startsWith("B_") -> {
        val col = clean.drop(2).toIntOrNull()?.takeIf { it in 1..columns } ?: return emptyList()
        bottomRows.map { "$it$col" }
      }
      else -> emptyList()
    }
  }

  /**
   * Synchronizes or auto-generates a clean [BreadboardLayoutState] matching [project]'s components
   * and electrical nets so switching between Schematic, Realistic, and Breadboard shares the exact
   * same underlying circuit topology.
   */
  fun ensureSynchronizedLayout(project: CircuitProject): BreadboardLayoutState {
    val existing = project.breadboardState
    val cols = (existing?.columns ?: 30).coerceIn(30, 63)
    val placements = linkedMapOf<String, BreadboardPartPlacement>()
    val occupiedHoles = mutableSetOf<String>()
    val validDefs = project.components.associate { it.id to ComponentCatalog.resolve(it, project.subcircuitDefinitions) }

    // Filter valid existing jumpers up front so their sockets are reserved
    val jumpers =
      existing?.jumpers?.filter { j ->
        val h1 = parseHole(j.fromHole, cols)
        val h2 = parseHole(j.toHole, cols)
        h1 != null && h2 != null && h1.id != h2.id
      }.orEmpty().map { j ->
        val normFrom = parseHole(j.fromHole, cols)!!.id
        val normTo = parseHole(j.toHole, cols)!!.id
        j.copy(fromHole = normFrom, toHole = normTo)
      }.toMutableList()
    jumpers.forEach { j ->
      occupiedHoles.add(j.fromHole)
      occupiedHoles.add(j.toHole)
    }

    // Preserve valid existing placements first
    existing?.placements?.forEach { (cid, pl) ->
      val def = validDefs[cid] ?: return@forEach
      val validPinIds = def.pins.map { it.id }.toSet()
      val validMap = linkedMapOf<String, String>()
      pl.pinHoles.forEach { (pid, rawHole) ->
        if (pid in validPinIds) {
          val parsed = parseHole(rawHole, cols)
          if (parsed != null && parsed.id !in occupiedHoles) {
            validMap[pid] = parsed.id
            occupiedHoles.add(parsed.id)
          }
        }
      }
      if (validMap.isNotEmpty()) {
        placements[cid] = BreadboardPartPlacement(cid, validMap)
      }
    }

    val conn = ConnectivityAnalyzer.analyzeProject(project)
    val netStrips = linkedMapOf<Int, String>()
    conn.groundNetId?.let { netStrips[it] = "RAIL_BOT_NEG" }

    val positiveSupplyNetId =
      project.components.firstNotNullOfOrNull { comp ->
        when (comp.typeId) {
          "power_rail" -> conn.netByTerminal[comp.id to "vcc"]
          "dc_voltage_source", "battery", "battery_pack" -> conn.netByTerminal[comp.id to "pos"]
          else -> null
        }
      }?.takeIf { it != conn.groundNetId }
    positiveSupplyNetId?.let { netStrips[it] = "RAIL_TOP_POS" }

    // Record strips already used by preserved placements
    for ((cid, pl) in placements) {
      for ((pid, hole) in pl.pinHoles) {
        val netId = conn.netByTerminal[cid to pid] ?: continue
        val strip = stripIdForHole(hole, cols) ?: continue
        if (!strip.startsWith("RAIL_")) {
          netStrips.putIfAbsent(netId, strip)
        }
      }
    }

    var nextFreeCol = 2
    fun tryAllocateInStrip(stripId: String): String? {
      val free = allHolesInStrip(stripId, cols).firstOrNull { it !in occupiedHoles } ?: return null
      occupiedHoles.add(free)
      return free
    }

    fun allocateFreeHole(preferredCol: Int, rowCandidates: List<String>, avoidStrips: Set<String> = emptySet()): String? {
      val col = preferredCol.coerceIn(1, cols)
      for (attempt in 0 until cols) {
        val c = ((col - 1 + attempt) % cols) + 1
        for (r in rowCandidates) {
          val h = "$r$c"
          val s = stripIdForHole(h, cols)
          if (h !in occupiedHoles && (s == null || s !in avoidStrips)) {
            occupiedHoles.add(h)
            return h
          }
        }
      }
      val allRows = topRows + bottomRows
      for (attempt in 0 until cols) {
        val c = ((col - 1 + attempt) % cols) + 1
        for (r in allRows) {
          val h = "$r$c"
          val s = stripIdForHole(h, cols)
          if (h !in occupiedHoles && (s == null || s !in avoidStrips)) {
            occupiedHoles.add(h)
            return h
          }
        }
      }
      for (attempt in 0 until cols) {
        val c = ((col - 1 + attempt) % cols) + 1
        for (r in allRows) {
          val h = "$r$c"
          if (h !in occupiedHoles) {
            occupiedHoles.add(h)
            return h
          }
        }
      }
      return null
    }

    fun placeRemainingPins(comp: PlacedComponent, def: com.example.model.ComponentDefinition, seedMap: MutableMap<String, String>) {
      val missingPins = def.pins.filter { it.id !in seedMap }
      if (missingPins.isEmpty()) return
      val usedStripsForComp =
        seedMap.values.mapNotNull { stripIdForHole(it, cols) }.toMutableSet()

      fun allocPinHole(pinId: String, col: Int, rows: List<String>): String? {
        val netId = conn.netByTerminal[comp.id to pinId]
        val preferredStrip = netId?.let { netStrips[it] }
        if (preferredStrip != null && !preferredStrip.startsWith("RAIL_") && preferredStrip !in usedStripsForComp) {
          tryAllocateInStrip(preferredStrip)?.let { h ->
            usedStripsForComp.add(preferredStrip)
            return h
          }
        }
        val h = allocateFreeHole(col, rows, usedStripsForComp) ?: return null
        stripIdForHole(h, cols)?.let { s ->
          usedStripsForComp.add(s)
          if (netId != null) netStrips.putIfAbsent(netId, s)
        }
        return h
      }

      if (def.pins.size == 2 && seedMap.isEmpty()) {
        val leftCol = nextFreeCol.coerceIn(2, cols - 4)
        val rightCol = (leftCol + 4).coerceIn(leftCol + 2, cols - 1)
        allocPinHole(def.pins[0].id, leftCol, listOf("D", "C", "B"))?.let { seedMap[def.pins[0].id] = it }
        allocPinHole(def.pins[1].id, rightCol, listOf("D", "C", "B"))?.let { seedMap[def.pins[1].id] = it }
        nextFreeCol = (rightCol + 2).coerceAtMost(cols - 5)
        if (nextFreeCol >= cols - 5) nextFreeCol = 2
      } else if (def.pins.size <= 8 && seedMap.isEmpty()) {
        val startCol = nextFreeCol.coerceIn(2, cols - 6)
        val half = (def.pins.size + 1) / 2
        def.pins.forEachIndexed { idx, p ->
          val col = if (idx < half) startCol + idx else startCol + (idx - half)
          val rows = if (idx < half) listOf("E", "D") else listOf("F", "G")
          allocPinHole(p.id, col, rows)?.let { seedMap[p.id] = it }
        }
        nextFreeCol = (startCol + half + 2).coerceAtMost(cols - 6)
      } else {
        missingPins.forEachIndexed { idx, p ->
          val col = ((nextFreeCol + idx) % (cols - 1) + 1).coerceIn(1, cols)
          val rowList = if (idx % 2 == 0) topRows else bottomRows
          allocPinHole(p.id, col, rowList)?.let { seedMap[p.id] = it }
        }
        nextFreeCol = (nextFreeCol + missingPins.size + 1).coerceAtMost(cols - 3)
      }
    }

    // Place unplaced OR partially placed components across strips cleanly
    for (comp in project.components) {
      if (comp.typeId in setOf("ground", "junction", "breadboard_mini")) continue
      val def = validDefs[comp.id] ?: continue
      if (def.pins.isEmpty()) continue
      val existingPinMap = placements[comp.id]?.pinHoles?.toMutableMap() ?: linkedMapOf()
      if (existingPinMap.size < def.pins.size) {
        placeRemainingPins(comp, def, existingPinMap)
        if (existingPinMap.isNotEmpty()) {
          placements[comp.id] = BreadboardPartPlacement(comp.id, existingPinMap)
        }
      }
    }

    // Track bridged strip components with union-find over existing jumpers
    val stripParent = mutableMapOf<String, String>()
    fun findStrip(s: String): String {
      var cur = stripParent.getOrPut(s) { s }
      while (stripParent[cur] != cur) {
        stripParent[cur] = stripParent[stripParent[cur] ?: cur] ?: cur
        cur = stripParent[cur] ?: cur
      }
      return cur
    }
    fun unionStrips(a: String, b: String) {
      val ra = findStrip(a)
      val rb = findStrip(b)
      if (ra != rb) stripParent[rb] = ra
    }
    for (j in jumpers) {
      val s1 = stripIdForHole(j.fromHole, cols) ?: continue
      val s2 = stripIdForHole(j.toHole, cols) ?: continue
      unionStrips(s1, s2)
    }

    // For each electrical net in the project, ensure strips of pins on that net are bridged by rails/jumpers
    val pinsByNet = linkedMapOf<Int, MutableList<String>>()
    for ((cid, pl) in placements) {
      for ((pid, hole) in pl.pinHoles) {
        val netId = conn.netByTerminal[cid to pid] ?: continue
        pinsByNet.getOrPut(netId) { mutableListOf() }.add(hole)
      }
    }

    val usedJumperIds = jumpers.map { it.id }.toMutableSet()
    fun nextDeterministicJumperId(color: String, fromHole: String, toHole: String): String {
      val base = "bb_j_${color}_${fromHole}_${toHole}"
      if (usedJumperIds.add(base)) return base
      var suffix = 2
      while (true) {
        val candidate = "${base}_$suffix"
        if (usedJumperIds.add(candidate)) return candidate
        suffix++
      }
    }

    val railCursors =
      mutableMapOf(
        "BN" to 2,
        "TP" to 2,
      )

    fun nextRailHole(prefix: String): String? {
      val start = railCursors[prefix] ?: 2
      val maxCol = minOf(cols, 30)
      for (c in start..maxCol) {
        val h = "$prefix$c"
        if (h !in occupiedHoles) {
          railCursors[prefix] = c + 1
          occupiedHoles.add(h)
          return h
        }
      }
      for (c in 1..maxCol) {
        val h = "$prefix$c"
        if (h !in occupiedHoles) {
          occupiedHoles.add(h)
          return h
        }
      }
      return null
    }

    fun freeHoleInStripOrCluster(stripId: String): String? {
      val directFree = allHolesInStrip(stripId, cols).firstOrNull { it !in occupiedHoles }
      if (directFree != null) {
        occupiedHoles.add(directFree)
        return directFree
      }
      val clusterRoot = findStrip(stripId)
      val alternateFree =
        stripParent.keys
          .asSequence()
          .filter { !it.startsWith("RAIL_") && findStrip(it) == clusterRoot }
          .mapNotNull { candidateStrip -> allHolesInStrip(candidateStrip, cols).firstOrNull { it !in occupiedHoles } }
          .firstOrNull()
      if (alternateFree != null) {
        occupiedHoles.add(alternateFree)
      }
      return alternateFree
    }

    for ((netId, holesOnNet) in pinsByNet) {
      val distinctStrips = holesOnNet.mapNotNull { stripIdForHole(it, cols) }.distinct()
      if (netId == conn.groundNetId) {
        for (h in holesOnNet) {
          val s = stripIdForHole(h, cols) ?: continue
          if (findStrip(s) != findStrip("RAIL_BOT_NEG")) {
            val freeSrc = freeHoleInStripOrCluster(s) ?: continue
            val destHole = nextRailHole("BN") ?: continue
            jumpers.add(
              BreadboardJumperWire(
                id = nextDeterministicJumperId("black", freeSrc, destHole),
                fromHole = freeSrc,
                toHole = destHole,
                colorTag = "black",
              )
            )
            unionStrips(s, "RAIL_BOT_NEG")
          }
        }
      } else if (netId == positiveSupplyNetId && (distinctStrips.size >= 2 || distinctStrips.any { it != "RAIL_TOP_POS" })) {
        for (h in holesOnNet) {
          val s = stripIdForHole(h, cols) ?: continue
          if (findStrip(s) != findStrip("RAIL_TOP_POS")) {
            val freeSrc = freeHoleInStripOrCluster(s) ?: continue
            val destHole = nextRailHole("TP") ?: continue
            jumpers.add(
              BreadboardJumperWire(
                id = nextDeterministicJumperId("red", freeSrc, destHole),
                fromHole = freeSrc,
                toHole = destHole,
                colorTag = "red",
              )
            )
            unionStrips(s, "RAIL_TOP_POS")
          }
        }
      } else if (distinctStrips.size >= 2) {
        val anchorStrip = distinctStrips.first()
        for (i in 1 until distinctStrips.size) {
          val sA = anchorStrip
          val sB = distinctStrips[i]
          if (findStrip(sA) != findStrip(sB)) {
            val hA = freeHoleInStripOrCluster(sA) ?: continue
            val hB = freeHoleInStripOrCluster(sB) ?: continue
            jumpers.add(
              BreadboardJumperWire(
                id = nextDeterministicJumperId("blue", hA, hB),
                fromHole = hA,
                toHole = hB,
                colorTag = "blue",
              )
            )
            unionStrips(sA, sB)
          }
        }
      }
    }

    return BreadboardLayoutState(
      columns = cols,
      placements = placements,
      jumpers = jumpers,
    )
  }

  fun detectStripShorts(
    layout: BreadboardLayoutState,
    project: CircuitProject,
    strings: UiStrings? = null,
  ): List<BreadboardStripShortWarning> {
    val warnings = mutableListOf<BreadboardStripShortWarning>()
    val cols = layout.columns
    val holeOccupants = linkedMapOf<String, MutableList<Pair<String, String>>>()

    // Union-find across jumper-bridged strips to detect transitive component shorts
    val stripParent = mutableMapOf<String, String>()
    fun findStrip(s: String): String {
      var cur = stripParent.getOrPut(s) { s }
      while (stripParent[cur] != cur) {
        stripParent[cur] = stripParent[stripParent[cur] ?: cur] ?: cur
        cur = stripParent[cur] ?: cur
      }
      return cur
    }
    fun unionStrips(a: String, b: String) {
      val ra = findStrip(a)
      val rb = findStrip(b)
      if (ra != rb) stripParent[rb] = ra
    }

    for (j in layout.jumpers) {
      val s1 = stripIdForHole(j.fromHole, cols)
      val s2 = stripIdForHole(j.toHole, cols)
      if (s1 != null && s2 != null) unionStrips(s1, s2)
      parseHole(j.fromHole, cols)?.id?.let { h ->
        holeOccupants.getOrPut(h) { mutableListOf() }.add(j.id to "Jumper ${j.fromHole}→${j.toHole}")
      }
      parseHole(j.toHole, cols)?.id?.let { h ->
        holeOccupants.getOrPut(h) { mutableListOf() }.add(j.id to "Jumper ${j.fromHole}→${j.toHole}")
      }
    }

    for ((cid, pl) in layout.placements) {
      val comp = project.components.firstOrNull { it.id == cid } ?: continue
      val clustersSeen = mutableMapOf<String, MutableList<Pair<String, String>>>()
      for ((pinId, hole) in pl.pinHoles) {
        val norm = parseHole(hole, cols)?.id ?: continue
        holeOccupants.getOrPut(norm) { mutableListOf() }.add(cid to "${comp.label}.$pinId")
        val strip = stripIdForHole(norm, cols) ?: continue
        val root = findStrip(strip)
        clustersSeen.getOrPut(root) { mutableListOf() }.add(pinId to strip)
      }
      for ((root, entries) in clustersSeen) {
        if (entries.size > 1) {
          val pinList = entries.joinToString(", ") { it.first }
          val distinctStrips = entries.map { it.second }.distinct()
          val msg =
            if (distinctStrips.size == 1) {
              strings?.format("bb_warn_strip_short", comp.label, pinList, distinctStrips.first())
                ?: "${comp.label} pins $pinList are shorted together on strip ${distinctStrips.first()}."
            } else {
              strings?.format("bb_warn_jumper_short", comp.label, pinList, distinctStrips.joinToString(" & "))
                ?: "${comp.label} pins $pinList are shorted together via jumper across strips ${distinctStrips.joinToString(" & ")}."
            }
          warnings.add(
            BreadboardStripShortWarning(
              componentId = cid,
              componentLabel = comp.label,
              stripId = root,
              message = msg,
            )
          )
        }
      }
    }

    // Physical hole collisions (pin-vs-pin, pin-vs-jumper, jumper-vs-jumper)
    for ((holeId, occupants) in holeOccupants) {
      if (occupants.size > 1) {
        val strip = stripIdForHole(holeId, cols) ?: holeId
        val firstId = occupants.first().first
        val firstComp = project.components.firstOrNull { it.id == firstId }
        val occupantList = occupants.joinToString(" & ") { it.second }
        warnings.add(
          BreadboardStripShortWarning(
            componentId = firstId,
            componentLabel = firstComp?.label ?: "Board",
            stripId = strip,
            message =
              strings?.format("bb_warn_hole_collision", holeId, occupantList)
                ?: "Hole $holeId has colliding connections ($occupantList).",
          )
        )
      }
    }

    // Redundant / self-shorting jumpers within the exact same conductive strip
    for (j in layout.jumpers) {
      val s1 = stripIdForHole(j.fromHole, cols) ?: continue
      val s2 = stripIdForHole(j.toHole, cols) ?: continue
      if (s1 == s2) {
        warnings.add(
          BreadboardStripShortWarning(
            componentId = j.id,
            componentLabel = "Jumper",
            stripId = s1,
            message =
              strings?.format("bb_warn_self_jumper", j.fromHole, j.toHole, s1)
                ?: "Jumper ${j.fromHole} → ${j.toHole} connects strip $s1 to itself.",
          )
        )
      }
    }

    return warnings
  }

  /**
   * Reconciles canonical [CircuitProject.wires] cleanly from an updated [BreadboardLayoutState]:
   * terminals sharing the same tie strip or connected by [BreadboardLayoutState.jumpers] are wired
   * in spanning chains while preserving existing schematic wires, colors, waypoints, non-breadboard
   * connections, and all ground symbols.
   */
  fun syncProjectWiresFromBreadboard(
    project: CircuitProject,
    layout: BreadboardLayoutState,
  ): CircuitProject {
    val cols = layout.columns
    val allStrips = linkedSetOf<String>()
    layout.placements.values.forEach { pl ->
      pl.pinHoles.values.mapNotNull { stripIdForHole(it, cols) }.forEach { allStrips.add(it) }
    }
    layout.jumpers.forEach { j ->
      stripIdForHole(j.fromHole, cols)?.let { allStrips.add(it) }
      stripIdForHole(j.toHole, cols)?.let { allStrips.add(it) }
    }

    val parent = allStrips.associateWith { it }.toMutableMap()
    fun find(s: String): String {
      var cur = s
      while (parent[cur] != cur) {
        parent[cur] = parent[parent[cur] ?: cur] ?: cur
        cur = parent[cur] ?: cur
      }
      return cur
    }
    fun union(a: String, b: String) {
      val ra = find(a)
      val rb = find(b)
      if (ra != rb) parent[rb] = ra
    }

    for (j in layout.jumpers) {
      val s1 = stripIdForHole(j.fromHole, cols) ?: continue
      val s2 = stripIdForHole(j.toHole, cols) ?: continue
      union(s1, s2)
    }

    // Group placed component terminals by root strip cluster
    val clusterTerms = linkedMapOf<String, MutableList<Pair<String, String>>>()
    val placedTerminals = mutableSetOf<Pair<String, String>>()
    val terminalCluster = mutableMapOf<Pair<String, String>, String>()
    for ((cid, pl) in layout.placements) {
      for ((pinId, hole) in pl.pinHoles) {
        val strip = stripIdForHole(hole, cols) ?: continue
        val root = find(strip)
        val term = cid to pinId
        placedTerminals.add(term)
        terminalCluster[term] = root
        clusterTerms.getOrPut(root) { mutableListOf() }.add(term)
      }
    }

    // Attach ALL existing ground components (or create one if missing) to EVERY used negative rail cluster
    var updatedComps = project.components
    val negRailRoots =
      listOf("RAIL_BOT_NEG", "RAIL_TOP_NEG", "RAIL_BOT_NEG_R", "RAIL_TOP_NEG_R")
        .filter { it in parent }
        .map { find(it) }
        .distinct()
        .filter { clusterTerms[it]?.isNotEmpty() == true }
    val groundIds = updatedComps.filter { it.typeId == "ground" }.map { it.id }.toSet()
    if (negRailRoots.isNotEmpty()) {
      val targetGrounds =
        if (groundIds.isNotEmpty()) {
          updatedComps.filter { it.typeId == "ground" }
        } else {
          val existingIds = updatedComps.map { it.id }.toSet()
          var gndId = "gnd_bb"
          var idx = 2
          while (gndId in existingIds) {
            gndId = "gnd_bb_${idx++}"
          }
          val newGnd =
            PlacedComponent(
              id = gndId,
              typeId = "ground",
              label = "GND1",
              x = 0f,
              y = 8f,
            )
          updatedComps = updatedComps + newGnd
          listOf(newGnd)
        }
      for (root in negRailRoots) {
        for (gnd in targetGrounds) {
          val gndTerm = gnd.id to "gnd"
          placedTerminals.add(gndTerm)
          terminalCluster[gndTerm] = root
          clusterTerms.getOrPut(root) { mutableListOf() }.add(gndTerm)
        }
      }
    }

    val jumperColorByRoot = mutableMapOf<String, String>()
    for (j in layout.jumpers) {
      val s = stripIdForHole(j.fromHole, cols) ?: continue
      jumperColorByRoot.putIfAbsent(find(s), j.colorTag)
    }

    // Preserve non-breadboard wires and existing matching-cluster wires (keeping waypoints & colors)
    val preservedWires = mutableListOf<Wire>()
    val existingEdgesByRoot = mutableMapOf<String, MutableList<Pair<Pair<String, String>, Pair<String, String>>>>()
    for (w in project.wires) {
      val a = w.fromComponentId to w.fromPinId
      val b = w.toComponentId to w.toPinId
      if (a !in placedTerminals && b !in placedTerminals) {
        preservedWires.add(w)
      } else if (a in placedTerminals && b in placedTerminals) {
        val ca = terminalCluster[a]
        val cb = terminalCluster[b]
        if (ca != null && ca == cb) {
          preservedWires.add(w)
          existingEdgesByRoot.getOrPut(ca) { mutableListOf() }.add(a to b)
        }
      } else {
        // Keep wires connecting a placed pin to an unplaced/schematic-only node (e.g. junction/test_point), except stale grounds handled via negRailRoots
        val nonPlacedId = if (a !in placedTerminals) a.first else b.first
        val isGround = updatedComps.any { it.id == nonPlacedId && it.typeId == "ground" }
        if (!isGround) {
          preservedWires.add(w)
        }
      }
    }

    val addedWires = mutableListOf<Wire>()
    val usedWireIds = preservedWires.map { it.id }.toMutableSet()
    fun nextDeterministicWireId(a: Pair<String, String>, b: Pair<String, String>): String {
      val base = "bbw_${a.first}_${a.second}_${b.first}_${b.second}"
      if (usedWireIds.add(base)) return base
      var suffix = 2
      while (true) {
        val candidate = "${base}_$suffix"
        if (usedWireIds.add(candidate)) return candidate
        suffix++
      }
    }
    for ((root, terms) in clusterTerms) {
      val distinctTerms = terms.distinct()
      if (distinctTerms.size < 2) continue
      val tParent = distinctTerms.associateWith { it }.toMutableMap()
      fun findT(t: Pair<String, String>): Pair<String, String> {
        var cur = t
        while (tParent[cur] != cur) {
          tParent[cur] = tParent[tParent[cur] ?: cur] ?: cur
          cur = tParent[cur] ?: cur
        }
        return cur
      }
      fun unionT(a: Pair<String, String>, b: Pair<String, String>): Boolean {
        val ra = findT(a)
        val rb = findT(b)
        if (ra == rb) return false
        tParent[rb] = ra
        return true
      }

      existingEdgesByRoot[root].orEmpty().forEach { (a, b) -> unionT(a, b) }
      val color = jumperColorByRoot[root] ?: "auto"
      val anchor = distinctTerms.first()
      for (i in 1 until distinctTerms.size) {
        val candidate = distinctTerms[i]
        if (unionT(anchor, candidate)) {
          addedWires.add(
            Wire(
              id = nextDeterministicWireId(anchor, candidate),
              fromComponentId = anchor.first,
              fromPinId = anchor.second,
              toComponentId = candidate.first,
              toPinId = candidate.second,
              colorTag = color,
            )
          )
        }
      }
    }

    return project.copy(
      components = updatedComps,
      wires = preservedWires + addedWires,
      breadboardState = layout,
    )
  }
}
