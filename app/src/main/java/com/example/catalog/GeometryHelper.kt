package com.example.catalog

import com.example.model.ComponentDefinition
import com.example.model.PinDefinition
import com.example.model.PlacedComponent
import com.example.model.Wire
import com.example.model.WirePoint
import kotlin.math.abs
import kotlin.math.roundToInt

data class WorldPinPosition(
  val componentId: String,
  val pin: PinDefinition,
  val x: Float,
  val y: Float,
)

object GeometryHelper {
  fun pinWorldPosition(component: PlacedComponent, pin: PinDefinition): WorldPinPosition {
    val localX = if (component.mirrored) -pin.offsetX else pin.offsetX
    val localY = pin.offsetY
    val normRot = ((component.rotationDeg % 360) + 360) % 360
    val (rx, ry) =
      when (normRot) {
        90 -> -localY to localX
        180 -> -localX to -localY
        270 -> localY to -localX
        else -> localX to localY
      }
    return WorldPinPosition(
      componentId = component.id,
      pin = pin,
      x = component.x + rx,
      y = component.y + ry,
    )
  }

  fun allPinsWorld(
    components: List<PlacedComponent>,
    catalog: (String) -> ComponentDefinition?,
  ): List<WorldPinPosition> {
    return components.flatMap { comp ->
      val def = catalog(comp.typeId) ?: return@flatMap emptyList()
      def.pins.map { pin -> pinWorldPosition(comp, pin) }
    }
  }

  fun rotatedBounds(def: ComponentDefinition, rotationDeg: Int): Pair<Float, Float> {
    val normRot = ((rotationDeg % 360) + 360) % 360
    return if (normRot == 90 || normRot == 270) {
      def.heightUnits to def.widthUnits
    } else {
      def.widthUnits to def.heightUnits
    }
  }

  fun snap(value: Float, enabled: Boolean, step: Float = 1f): Float {
    if (!enabled) return value
    return (value / step).roundToInt() * step
  }

  /**
   * Computes a clean orthogonal Manhattan wire polyline between start and end,
   * using user waypoints when present or intelligent L/Z routing otherwise.
   */
  fun computeWirePolyline(
    start: WirePoint,
    end: WirePoint,
    waypoints: List<WirePoint>,
  ): List<WirePoint> {
    if (waypoints.isNotEmpty()) {
      val pts = mutableListOf(start)
      var prev = start
      for (wp in waypoints) {
        if (abs(prev.x - wp.x) > 0.01f && abs(prev.y - wp.y) > 0.01f) {
          pts.add(WirePoint(wp.x, prev.y))
        }
        pts.add(wp)
        prev = wp
      }
      if (abs(prev.x - end.x) > 0.01f && abs(prev.y - end.y) > 0.01f) {
        pts.add(WirePoint(end.x, prev.y))
      }
      pts.add(end)
      return simplifyCollinear(pts)
    }

    val dx = abs(end.x - start.x)
    val dy = abs(end.y - start.y)
    val pts =
      when {
        dx < 0.01f || dy < 0.01f -> listOf(start, end)
        dx >= dy -> {
          val midX = (start.x + end.x) / 2f
          listOf(start, WirePoint(midX, start.y), WirePoint(midX, end.y), end)
        }
        else -> {
          val midY = (start.y + end.y) / 2f
          listOf(start, WirePoint(start.x, midY), WirePoint(end.x, midY), end)
        }
      }
    return simplifyCollinear(pts)
  }

  fun simplifyCollinear(points: List<WirePoint>): List<WirePoint> {
    if (points.size <= 2) return points
    val result = mutableListOf(points.first())
    for (i in 1 until points.size - 1) {
      val a = result.last()
      val b = points[i]
      val c = points[i + 1]
      val sameX = abs(a.x - b.x) < 0.01f && abs(b.x - c.x) < 0.01f
      val sameY = abs(a.y - b.y) < 0.01f && abs(b.y - c.y) < 0.01f
      if (!sameX && !sameY) {
        result.add(b)
      }
    }
    result.add(points.last())
    return result
  }

  fun distanceToPolyline(px: Float, py: Float, polyline: List<WirePoint>): Float {
    if (polyline.size < 2) return Float.MAX_VALUE
    var minDist = Float.MAX_VALUE
    for (i in 0 until polyline.size - 1) {
      val d = distanceToSegment(px, py, polyline[i], polyline[i + 1])
      if (d < minDist) minDist = d
    }
    return minDist
  }

  fun distanceToSegment(px: Float, py: Float, a: WirePoint, b: WirePoint): Float {
    val vx = b.x - a.x
    val vy = b.y - a.y
    val wx = px - a.x
    val wy = py - a.y
    val lenSq = vx * vx + vy * vy
    if (lenSq < 1e-6f) {
      return kotlin.math.hypot(px - a.x, py - a.y)
    }
    val t = ((wx * vx + wy * vy) / lenSq).coerceIn(0f, 1f)
    val projX = a.x + t * vx
    val projY = a.y + t * vy
    return kotlin.math.hypot(px - projX, py - projY)
  }

  fun wirePointsFor(
    wire: Wire,
    componentsById: Map<String, PlacedComponent>,
    catalog: (String) -> ComponentDefinition?,
  ): List<WirePoint>? {
    val c1 = componentsById[wire.fromComponentId] ?: return null
    val c2 = componentsById[wire.toComponentId] ?: return null
    val d1 = catalog(c1.typeId) ?: return null
    val d2 = catalog(c2.typeId) ?: return null
    val p1 = d1.pins.firstOrNull { it.id == wire.fromPinId } ?: return null
    val p2 = d2.pins.firstOrNull { it.id == wire.toPinId } ?: return null
    val w1 = pinWorldPosition(c1, p1)
    val w2 = pinWorldPosition(c2, p2)
    return computeWirePolyline(WirePoint(w1.x, w1.y), WirePoint(w2.x, w2.y), wire.waypoints)
  }

  /**
   * Obstacle-avoiding orthogonal CAD router. Falls back cleanly to standard Manhattan routing
   * if waypoints are manually specified or endpoints are coincident.
   */
  fun routedWirePointsFor(
    wire: Wire,
    componentsById: Map<String, PlacedComponent>,
    allComponents: List<PlacedComponent>,
    catalog: (String) -> ComponentDefinition?,
    laneOffsetUnits: Float = 0f,
  ): List<WirePoint>? {
    val c1 = componentsById[wire.fromComponentId] ?: return null
    val c2 = componentsById[wire.toComponentId] ?: return null
    val d1 = catalog(c1.typeId) ?: return null
    val d2 = catalog(c2.typeId) ?: return null
    val p1 = d1.pins.firstOrNull { it.id == wire.fromPinId } ?: return null
    val p2 = d2.pins.firstOrNull { it.id == wire.toPinId } ?: return null
    val w1 = pinWorldPosition(c1, p1)
    val w2 = pinWorldPosition(c2, p2)
    val start = WirePoint(w1.x, w1.y)
    val end = WirePoint(w2.x, w2.y)
    if (wire.waypoints.isNotEmpty()) {
      return computeWirePolyline(start, end, wire.waypoints)
    }
    if (kotlin.math.hypot(end.x - start.x, end.y - start.y) < 0.05f) {
      return listOf(start, end)
    }

    val baseline = computeWirePolyline(start, end, emptyList())

    val otherObstacles =
      allComponents.mapNotNull { comp ->
        if (comp.id == wire.fromComponentId || comp.id == wire.toComponentId || comp.typeId == "junction") {
          null
        } else {
          val def = catalog(comp.typeId) ?: return@mapNotNull null
          val (bw, bh) = rotatedBounds(def, comp.rotationDeg)
          val hw = (bw * 0.5f + 0.12f).coerceAtLeast(0.55f)
          // Extra top clearance avoids running wires right across component designators/values
          val hhTop = (bh * 0.5f + 0.42f).coerceAtLeast(0.75f)
          val hhBottom = (bh * 0.5f + 0.12f).coerceAtLeast(0.55f)
          RectObstacle(comp.x - hw, comp.y - hhTop, comp.x + hw, comp.y + hhBottom)
        }
      }

    // Inner core obstacles for source/target bodies so wires never slice back through their own artwork
    val selfCoreObstacles =
      listOf(c1 to d1, c2 to d2).mapNotNull { (comp, def) ->
        if (comp.typeId == "junction") return@mapNotNull null
        val (bw, bh) = rotatedBounds(def, comp.rotationDeg)
        val hw = (bw * 0.5f - 0.32f)
        val hh = (bh * 0.5f - 0.32f)
        if (hw >= 0.25f && hh >= 0.25f) {
          RectObstacle(comp.x - hw, comp.y - hh, comp.x + hw, comp.y + hh)
        } else null
      }

    val allObstacles = otherObstacles + selfCoreObstacles
    if (allObstacles.isEmpty()) {
      return applyLaneOffsetIfClear(start, end, baseline, emptyList(), laneOffsetUnits)
    }

    val dir1 = outwardPinDirection(c1, p1)
    val dir2 = outwardPinDirection(c2, p2)
    val dist = kotlin.math.hypot(end.x - start.x, end.y - start.y)
    val stubDist = if (dist > 1.4f) 0.5f else 0f

    val stubStart =
      if (stubDist > 0f && c1.typeId != "junction" && (dir1.first != 0f || dir1.second != 0f)) {
        val candidate = WirePoint(start.x + dir1.first * stubDist, start.y + dir1.second * stubDist)
        if (otherObstacles.none { it.contains(candidate.x, candidate.y) }) candidate else start
      } else start

    val stubEnd =
      if (stubDist > 0f && c2.typeId != "junction" && (dir2.first != 0f || dir2.second != 0f)) {
        val candidate = WirePoint(end.x + dir2.first * stubDist, end.y + dir2.second * stubDist)
        if (otherObstacles.none { it.contains(candidate.x, candidate.y) }) candidate else end
      } else end

    val spine = computeWirePolyline(stubStart, stubEnd, emptyList())
    val hasDirectObstruction =
      polylineHitsObstacle(baseline, allObstacles) || polylineHitsObstacle(spine, allObstacles)

    if (!hasDirectObstruction) {
      val stitched = stitchWithStubs(start, stubStart, spine, stubEnd, end)
      if (!polylineHitsObstacle(stitched, otherObstacles)) {
        return if (stubStart == start && stubEnd == end) {
          applyLaneOffsetIfClear(start, end, stitched, allObstacles, laneOffsetUnits)
        } else {
          stitched
        }
      }
    }

    val routedSpine =
      routeAroundObstacles(stubStart, stubEnd, allObstacles, otherObstacles)
        ?: routeAroundObstacles(start, end, otherObstacles, otherObstacles)

    return if (routedSpine != null) {
      val result = stitchWithStubs(start, stubStart, routedSpine, stubEnd, end)
      result
    } else {
      baseline
    }
  }

  private fun outwardPinDirection(
    component: PlacedComponent,
    pin: PinDefinition,
  ): Pair<Float, Float> {
    val lx = if (component.mirrored) -pin.offsetX else pin.offsetX
    val ly = pin.offsetY
    val (dx, dy) =
      when {
        abs(lx) >= abs(ly) && abs(lx) > 0.1f -> (if (lx > 0f) 1f else -1f) to 0f
        abs(ly) > 0.1f -> 0f to (if (ly > 0f) 1f else -1f)
        else -> 0f to 0f
      }
    if (dx == 0f && dy == 0f) return 0f to 0f
    val normRot = ((component.rotationDeg % 360) + 360) % 360
    return when (normRot) {
      90 -> -dy to dx
      180 -> -dx to -dy
      270 -> dy to -dx
      else -> dx to dy
    }
  }

  private fun stitchWithStubs(
    start: WirePoint,
    stubStart: WirePoint,
    spine: List<WirePoint>,
    stubEnd: WirePoint,
    end: WirePoint,
  ): List<WirePoint> {
    val pts = ArrayList<WirePoint>(spine.size + 4)
    pts.add(start)
    if (stubStart != start) pts.add(stubStart)
    for (p in spine) {
      val last = pts.last()
      if (abs(last.x - p.x) > 0.01f || abs(last.y - p.y) > 0.01f) {
        pts.add(p)
      }
    }
    if (stubEnd != end) {
      val last = pts.last()
      if (abs(last.x - stubEnd.x) > 0.01f || abs(last.y - stubEnd.y) > 0.01f) {
        pts.add(stubEnd)
      }
    }
    val last = pts.last()
    if (abs(last.x - end.x) > 0.01f || abs(last.y - end.y) > 0.01f) {
      pts.add(end)
    }
    return simplifyCollinear(pts)
  }

  private fun applyLaneOffsetIfClear(
    start: WirePoint,
    end: WirePoint,
    poly: List<WirePoint>,
    obstacles: List<RectObstacle>,
    laneOffsetUnits: Float,
  ): List<WirePoint> {
    if (abs(laneOffsetUnits) <= 0.05f || poly.size != 4) return poly
    val candidate =
      if (abs(poly[1].x - poly[2].x) < 0.05f) {
        val ox = poly[1].x + laneOffsetUnits
        simplifyCollinear(listOf(start, WirePoint(ox, start.y), WirePoint(ox, end.y), end))
      } else {
        val oy = poly[1].y + laneOffsetUnits
        simplifyCollinear(listOf(start, WirePoint(start.x, oy), WirePoint(end.x, oy), end))
      }
    return if (obstacles.isEmpty() || !polylineHitsObstacle(candidate, obstacles)) candidate else poly
  }

  private data class RectObstacle(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
  ) {
    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    fun nearMarginContains(x: Float, y: Float, margin: Float): Boolean =
      x in (left - margin)..(right + margin) && y in (top - margin)..(bottom + margin)

    fun intersectsOrthogonalSegment(a: WirePoint, b: WirePoint): Boolean {
      val minX = minOf(a.x, b.x)
      val maxX = maxOf(a.x, b.x)
      val minY = minOf(a.y, b.y)
      val maxY = maxOf(a.y, b.y)
      return maxX >= left && minX <= right && maxY >= top && minY <= bottom
    }
  }

  private fun polylineHitsObstacle(poly: List<WirePoint>, obstacles: List<RectObstacle>): Boolean {
    for (i in 0 until poly.size - 1) {
      val a = poly[i]
      val b = poly[i + 1]
      if (obstacles.any { it.intersectsOrthogonalSegment(a, b) }) return true
    }
    return false
  }

  private fun routeAroundObstacles(
    start: WirePoint,
    end: WirePoint,
    hardObstacles: List<RectObstacle>,
    softProximityObstacles: List<RectObstacle>,
  ): List<WirePoint>? {
    // 0.5-unit CAD grid lets routes slip cleanly between adjacent components & labels
    val scale = 2f
    val sx = (start.x * scale).roundToInt()
    val sy = (start.y * scale).roundToInt()
    val ex = (end.x * scale).roundToInt()
    val ey = (end.y * scale).roundToInt()
    val marginUnits = 8
    val minX = minOf(sx, ex) - marginUnits * 2
    val maxX = maxOf(sx, ex) + marginUnits * 2
    val minY = minOf(sy, ey) - marginUnits * 2
    val maxY = maxOf(sy, ey) + marginUnits * 2
    val width = maxX - minX + 1
    val height = maxY - minY + 1
    if (width * height > 9000) return null

    data class Node(val x: Int, val y: Int, val dir: Int, val g: Int, val f: Int)

    val dirs = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    val open = java.util.PriorityQueue<Node>(compareBy { it.f })
    val bestG = HashMap<Long, Int>()
    val parent = HashMap<Long, Long>()

    fun key(x: Int, y: Int, d: Int): Long =
      ((x + 2000).toLong() shl 20) or ((y + 2000).toLong() shl 4) or (d.toLong() and 0xF)

    fun h(x: Int, y: Int): Int = abs(x - ex) + abs(y - ey)

    open.add(Node(sx, sy, 4, 0, h(sx, sy)))
    bestG[key(sx, sy, 4)] = 0

    var goalKey: Long? = null
    var expansions = 0
    while (open.isNotEmpty() && expansions < 5500) {
      val cur = open.poll() ?: break
      expansions++
      if (cur.x == ex && cur.y == ey) {
        goalKey = key(cur.x, cur.y, cur.dir)
        break
      }
      val curK = key(cur.x, cur.y, cur.dir)
      if (cur.g > (bestG[curK] ?: Int.MAX_VALUE)) continue

      for (d in 0..3) {
        val nx = cur.x + dirs[d].first
        val ny = cur.y + dirs[d].second
        if (nx !in minX..maxX || ny !in minY..maxY) continue
        val wx = nx / scale
        val wy = ny / scale
        val isEndpoint = (nx == ex && ny == ey) || (nx == sx && ny == sy)
        val penalty =
          when {
            isEndpoint -> 0
            hardObstacles.any { it.contains(wx, wy) } -> 140
            softProximityObstacles.any { it.nearMarginContains(wx, wy, 0.3f) } -> 2
            else -> 0
          }
        val turnPenalty = if (cur.dir < 4 && cur.dir != d) 3 else 0
        val ng = cur.g + 1 + turnPenalty + penalty
        val nk = key(nx, ny, d)
        if (ng < (bestG[nk] ?: Int.MAX_VALUE)) {
          bestG[nk] = ng
          parent[nk] = curK
          open.add(Node(nx, ny, d, ng, ng + h(nx, ny)))
        }
      }
    }

    val endK = goalKey ?: return null
    val path = mutableListOf<WirePoint>()
    var k: Long? = endK
    while (k != null) {
      val x = ((k shr 20) and 0xFFFF).toInt() - 2000
      val y = ((k shr 4) and 0xFFFF).toInt() - 2000
      path.add(WirePoint(x / scale, y / scale))
      k = parent[k]
    }
    path.reverse()
    if (path.size >= 2) {
      val s0 = path[1]
      if (abs(start.x - s0.x) > 0.01f && abs(start.y - s0.y) > 0.01f) {
        path[0] = WirePoint(s0.x, start.y)
        path.add(0, start)
      } else {
        path[0] = start
      }
      val ePrev = path[path.lastIndex - 1]
      if (abs(end.x - ePrev.x) > 0.01f && abs(end.y - ePrev.y) > 0.01f) {
        path[path.lastIndex] = WirePoint(ePrev.x, end.y)
        path.add(end)
      } else {
        path[path.lastIndex] = end
      }
    } else if (path.isNotEmpty()) {
      path[0] = start
      path[path.lastIndex] = end
    }
    return simplifyCollinear(path)
  }
}
