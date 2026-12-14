package com.example.catalog

import com.example.model.ComponentDefinition
import com.example.model.PinDefinition
import com.example.model.PlacedComponent
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.model.WireRoutingStyle
import kotlin.math.abs
import kotlin.math.hypot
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
    resolveComponent: ((PlacedComponent) -> ComponentDefinition?)? = null,
  ): List<WorldPinPosition> {
    return components.flatMap { comp ->
      val def = resolveComponent?.invoke(comp) ?: catalog(comp.typeId) ?: return@flatMap emptyList()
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
    resolveComponent: ((PlacedComponent) -> ComponentDefinition?)? = null,
  ): List<WirePoint>? {
    val c1 = componentsById[wire.fromComponentId] ?: return null
    val c2 = componentsById[wire.toComponentId] ?: return null
    val d1 = resolveComponent?.invoke(c1) ?: catalog(c1.typeId) ?: return null
    val d2 = resolveComponent?.invoke(c2) ?: catalog(c2.typeId) ?: return null
    val p1 = d1.pins.firstOrNull { it.id == wire.fromPinId } ?: return null
    val p2 = d2.pins.firstOrNull { it.id == wire.toPinId } ?: return null
    val w1 = pinWorldPosition(c1, p1)
    val w2 = pinWorldPosition(c2, p2)
    return computeWirePolyline(WirePoint(w1.x, w1.y), WirePoint(w2.x, w2.y), wire.waypoints)
  }

  data class WireCrossing(
    val wireId: String,
    val x: Float,
    val y: Float,
  )

  private data class PlacedWireSegment(
    val wireId: String,
    val endKeys: Set<Pair<String, String>>,
    val a: WirePoint,
    val b: WirePoint,
    val endpoints: List<WirePoint>,
  ) {
    val isHorizontal: Boolean = abs(a.y - b.y) < 0.05f
    val isVertical: Boolean = abs(a.x - b.x) < 0.05f
    val minX: Float = minOf(a.x, b.x)
    val maxX: Float = maxOf(a.x, b.x)
    val minY: Float = minOf(a.y, b.y)
    val maxY: Float = maxOf(a.y, b.y)
  }

  private data class CachedRoutingComponentKey(
    val id: String,
    val typeId: String,
    val x: Float,
    val y: Float,
    val rotationDeg: Int,
    val mirrored: Boolean,
    val customComponentId: String?,
    val subcircuitParamId: String?,
    val pinSignature: List<Triple<String, Float, Float>>?,
  )

  private data class RoutingCacheKey(
    val routingStyle: WireRoutingStyle,
    val components: List<CachedRoutingComponentKey>,
    val wires: List<Wire>,
  )

  private val routingCache =
    object : java.util.LinkedHashMap<RoutingCacheKey, Map<String, List<WirePoint>>>(64, 0.75f, true) {
      override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<RoutingCacheKey, Map<String, List<WirePoint>>>?
      ): Boolean = size > 64
    }

  /**
   * Globally routes all wires sequentially with shared-obstacle awareness, parallel track
   * separation (preventing stacked/overlapping cables), and minimal bend count.
   * Respects manually edited waypoints while keeping terminal endpoints locked to component pins.
   */
  fun routeAllWires(
    wires: List<Wire>,
    components: List<PlacedComponent>,
    catalog: (String) -> ComponentDefinition?,
    routingStyle: WireRoutingStyle = WireRoutingStyle.ORTHOGONAL,
    resolveComponent: ((PlacedComponent) -> ComponentDefinition?)? = null,
  ): Map<String, List<WirePoint>> {
    val cacheKey =
      RoutingCacheKey(
        routingStyle = routingStyle,
        components =
          components.map { c ->
            val resolvedDef = resolveComponent?.invoke(c)
            CachedRoutingComponentKey(
              id = c.id,
              typeId = c.typeId,
              x = c.x,
              y = c.y,
              rotationDeg = c.rotationDeg,
              mirrored = c.mirrored,
              customComponentId = c.customComponentId,
              subcircuitParamId = c.params["subcircuitId"],
              pinSignature = resolvedDef?.pins?.map { Triple(it.id, it.offsetX, it.offsetY) },
            )
          },
        wires = wires,
      )
    synchronized(routingCache) {
      routingCache[cacheKey]?.let { return it }
    }

    val compMap = components.associateBy { it.id }
    val result = HashMap<String, List<WirePoint>>(wires.size)

    if (routingStyle == WireRoutingStyle.DIRECT) {
      for (w in wires) {
        val startEnd = resolveEndpoints(w, compMap, catalog, resolveComponent) ?: continue
        val pts =
          if (w.waypoints.isNotEmpty()) {
            computeWirePolyline(startEnd.first, startEnd.second, w.waypoints)
          } else {
            listOf(startEnd.first, startEnd.second)
          }
        result[w.id] = pts
      }
      synchronized(routingCache) {
        routingCache[cacheKey] = result
      }
      return result
    }

    val placedSegments = mutableListOf<PlacedWireSegment>()

    // Pass 1: manual waypoint wires lock their paths first so auto-routed wires avoid them
    for (w in wires) {
      if (w.waypoints.isEmpty()) continue
      val endpoints = resolveEndpoints(w, compMap, catalog, resolveComponent) ?: continue
      val pts = computeWirePolyline(endpoints.first, endpoints.second, w.waypoints)
      result[w.id] = pts
      appendPlacedSegments(w, pts, endpoints, placedSegments)
    }

    // Pass 2: auto-route remaining wires with track separation and obstacle avoidance
    for (w in wires) {
      if (w.waypoints.isNotEmpty()) continue
      val endpoints = resolveEndpoints(w, compMap, catalog, resolveComponent) ?: continue
      val pts =
        routedWireInternal(
          wire = w,
          componentsById = compMap,
          allComponents = components,
          catalog = catalog,
          laneOffsetUnits = 0f,
          placedSegments = placedSegments,
          resolveComponent = resolveComponent,
        ) ?: listOf(endpoints.first, endpoints.second)
      result[w.id] = pts
      appendPlacedSegments(w, pts, endpoints, placedSegments)
    }
    synchronized(routingCache) {
      routingCache[cacheKey] = result
    }
    return result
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
    resolveComponent: ((PlacedComponent) -> ComponentDefinition?)? = null,
  ): List<WirePoint>? {
    return routedWireInternal(
      wire = wire,
      componentsById = componentsById,
      allComponents = allComponents,
      catalog = catalog,
      laneOffsetUnits = laneOffsetUnits,
      placedSegments = emptyList(),
      resolveComponent = resolveComponent,
    )
  }

  private fun routedWireInternal(
    wire: Wire,
    componentsById: Map<String, PlacedComponent>,
    allComponents: List<PlacedComponent>,
    catalog: (String) -> ComponentDefinition?,
    laneOffsetUnits: Float,
    placedSegments: List<PlacedWireSegment>,
    resolveComponent: ((PlacedComponent) -> ComponentDefinition?)? = null,
  ): List<WirePoint>? {
    val c1 = componentsById[wire.fromComponentId] ?: return null
    val c2 = componentsById[wire.toComponentId] ?: return null
    val d1 = resolveComponent?.invoke(c1) ?: catalog(c1.typeId) ?: return null
    val d2 = resolveComponent?.invoke(c2) ?: catalog(c2.typeId) ?: return null
    val p1 = d1.pins.firstOrNull { it.id == wire.fromPinId } ?: return null
    val p2 = d2.pins.firstOrNull { it.id == wire.toPinId } ?: return null
    val w1 = pinWorldPosition(c1, p1)
    val w2 = pinWorldPosition(c2, p2)
    val start = WirePoint(w1.x, w1.y)
    val end = WirePoint(w2.x, w2.y)
    if (wire.waypoints.isNotEmpty()) {
      return computeWirePolyline(start, end, wire.waypoints)
    }
    if (hypot(end.x - start.x, end.y - start.y) < 0.05f) {
      return listOf(start, end)
    }

    val baseline = computeWirePolyline(start, end, emptyList())
    val endKeys = setOf(wire.fromComponentId to wire.fromPinId, wire.toComponentId to wire.toPinId)

    val otherObstacles =
      allComponents.mapNotNull { comp ->
        if (comp.id == wire.fromComponentId || comp.id == wire.toComponentId || comp.typeId == "junction") {
          null
        } else {
          val def = resolveComponent?.invoke(comp) ?: catalog(comp.typeId) ?: return@mapNotNull null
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
    val dir1 = outwardPinDirection(c1, p1)
    val dir2 = outwardPinDirection(c2, p2)
    val dist = hypot(end.x - start.x, end.y - start.y)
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

    // Single-wire fast path when no shared wires exist and caller passed explicit laneOffset
    if (placedSegments.isEmpty() && allObstacles.isEmpty()) {
      return applyLaneOffsetIfClear(start, end, baseline, emptyList(), laneOffsetUnits)
    }

    val candidates = buildSimpleRouteCandidates(start, stubStart, stubEnd, end, laneOffsetUnits)
    var bestCandidate: List<WirePoint> = baseline
    var bestScore = Float.MAX_VALUE
    var bestHasHardHitOrOverlap = true

    for (cand in candidates) {
      val eval = scoreCandidate(cand, endKeys, allObstacles, otherObstacles, placedSegments)
      if (eval.totalScore < bestScore) {
        bestScore = eval.totalScore
        bestCandidate = cand
        bestHasHardHitOrOverlap = eval.hasHardHit || eval.overlapLen > 0.35f
      }
    }

    if (!bestHasHardHitOrOverlap) {
      return bestCandidate
    }

    val aStarStub =
      routeAroundObstacles(
        start = stubStart,
        end = stubEnd,
        hardObstacles = allObstacles,
        softProximityObstacles = otherObstacles,
        placedSegments = placedSegments,
        wireEndKeys = endKeys,
      )?.let { stitchWithStubs(start, stubStart, it, stubEnd, end) }

    val aStarDirect =
      if (aStarStub == null || polylineHitsObstacle(aStarStub, allObstacles)) {
        routeAroundObstacles(
          start = start,
          end = end,
          hardObstacles = allObstacles,
          softProximityObstacles = otherObstacles,
          placedSegments = placedSegments,
          wireEndKeys = endKeys,
        ) ?: routeAroundObstacles(
          start = start,
          end = end,
          hardObstacles = otherObstacles,
          softProximityObstacles = otherObstacles,
          placedSegments = placedSegments,
          wireEndKeys = endKeys,
        )
      } else {
        null
      }

    for (extra in listOfNotNull(aStarStub, aStarDirect)) {
      val eval = scoreCandidate(extra, endKeys, allObstacles, otherObstacles, placedSegments)
      if (eval.totalScore < bestScore) {
        bestScore = eval.totalScore
        bestCandidate = extra
      }
    }

    return bestCandidate
  }

  private fun resolveEndpoints(
    wire: Wire,
    componentsById: Map<String, PlacedComponent>,
    catalog: (String) -> ComponentDefinition?,
    resolveComponent: ((PlacedComponent) -> ComponentDefinition?)? = null,
  ): Pair<WirePoint, WirePoint>? {
    val c1 = componentsById[wire.fromComponentId] ?: return null
    val c2 = componentsById[wire.toComponentId] ?: return null
    val d1 = resolveComponent?.invoke(c1) ?: catalog(c1.typeId) ?: return null
    val d2 = resolveComponent?.invoke(c2) ?: catalog(c2.typeId) ?: return null
    val p1 = d1.pins.firstOrNull { it.id == wire.fromPinId } ?: return null
    val p2 = d2.pins.firstOrNull { it.id == wire.toPinId } ?: return null
    val w1 = pinWorldPosition(c1, p1)
    val w2 = pinWorldPosition(c2, p2)
    return WirePoint(w1.x, w1.y) to WirePoint(w2.x, w2.y)
  }

  private fun appendPlacedSegments(
    wire: Wire,
    pts: List<WirePoint>,
    endpoints: Pair<WirePoint, WirePoint>,
    placedSegments: MutableList<PlacedWireSegment>,
  ) {
    if (pts.size < 2) return
    val endKeys = setOf(wire.fromComponentId to wire.fromPinId, wire.toComponentId to wire.toPinId)
    val epList = listOf(endpoints.first, endpoints.second)
    for (i in 0 until pts.size - 1) {
      val a = pts[i]
      val b = pts[i + 1]
      if (hypot(b.x - a.x, b.y - a.y) > 0.02f) {
        placedSegments.add(PlacedWireSegment(wire.id, endKeys, a, b, epList))
      }
    }
  }

  private fun buildSimpleRouteCandidates(
    start: WirePoint,
    stubStart: WirePoint,
    stubEnd: WirePoint,
    end: WirePoint,
    laneOffsetUnits: Float,
  ): List<List<WirePoint>> {
    val list = ArrayList<List<WirePoint>>(20)
    val offsets =
      if (abs(laneOffsetUnits) > 0.05f) listOf(laneOffsetUnits, 0f, 0.5f, -0.5f, 1.0f, -1.0f)
      else listOf(0f, 0.5f, -0.5f, 1.0f, -1.0f, 1.5f, -1.5f)

    // Direct 1-bend L paths & 2-bend Z paths between start and end
    list.add(computeWirePolyline(start, end, emptyList()))
    list.add(simplifyCollinear(listOf(start, WirePoint(end.x, start.y), end)))
    list.add(simplifyCollinear(listOf(start, WirePoint(start.x, end.y), end)))

    for (off in offsets) {
      if (abs(off) > 0.05f) {
        val midX = (start.x + end.x) * 0.5f + off
        val midY = (start.y + end.y) * 0.5f + off
        list.add(simplifyCollinear(listOf(start, WirePoint(midX, start.y), WirePoint(midX, end.y), end)))
        list.add(simplifyCollinear(listOf(start, WirePoint(start.x, midY), WirePoint(end.x, midY), end)))
        // U-channel shifted horizontal/vertical corridor (great for separating return buses)
        val railYStart = start.y + off
        val railYEnd = end.y + off
        val railXStart = start.x + off
        val railXEnd = end.x + off
        list.add(simplifyCollinear(listOf(start, WirePoint(start.x, railYStart), WirePoint(end.x, railYStart), end)))
        list.add(simplifyCollinear(listOf(start, WirePoint(start.x, railYEnd), WirePoint(end.x, railYEnd), end)))
        list.add(simplifyCollinear(listOf(start, WirePoint(railXStart, start.y), WirePoint(railXStart, end.y), end)))
        list.add(simplifyCollinear(listOf(start, WirePoint(railXEnd, start.y), WirePoint(railXEnd, end.y), end)))
      }
    }

    // Stub-stitched variants (keep pin exit stub tidy before bending)
    if (stubStart != start || stubEnd != end) {
      list.add(stitchWithStubs(start, stubStart, simplifyCollinear(listOf(stubStart, WirePoint(stubEnd.x, stubStart.y), stubEnd)), stubEnd, end))
      list.add(stitchWithStubs(start, stubStart, simplifyCollinear(listOf(stubStart, WirePoint(stubStart.x, stubEnd.y), stubEnd)), stubEnd, end))
      for (off in offsets) {
        val midX = (stubStart.x + stubEnd.x) * 0.5f + off
        val midY = (stubStart.y + stubEnd.y) * 0.5f + off
        list.add(
          stitchWithStubs(
            start,
            stubStart,
            simplifyCollinear(listOf(stubStart, WirePoint(midX, stubStart.y), WirePoint(midX, stubEnd.y), stubEnd)),
            stubEnd,
            end,
          )
        )
        list.add(
          stitchWithStubs(
            start,
            stubStart,
            simplifyCollinear(listOf(stubStart, WirePoint(stubStart.x, midY), WirePoint(stubEnd.x, midY), stubEnd)),
            stubEnd,
            end,
          )
        )
        if (abs(off) > 0.05f) {
          val ry1 = stubStart.y + off
          val ry2 = stubEnd.y + off
          val rx1 = stubStart.x + off
          val rx2 = stubEnd.x + off
          list.add(stitchWithStubs(start, stubStart, simplifyCollinear(listOf(stubStart, WirePoint(stubStart.x, ry1), WirePoint(stubEnd.x, ry1), stubEnd)), stubEnd, end))
          list.add(stitchWithStubs(start, stubStart, simplifyCollinear(listOf(stubStart, WirePoint(stubStart.x, ry2), WirePoint(stubEnd.x, ry2), stubEnd)), stubEnd, end))
          list.add(stitchWithStubs(start, stubStart, simplifyCollinear(listOf(stubStart, WirePoint(rx1, stubStart.y), WirePoint(rx1, stubEnd.y), stubEnd)), stubEnd, end))
          list.add(stitchWithStubs(start, stubStart, simplifyCollinear(listOf(stubStart, WirePoint(rx2, stubStart.y), WirePoint(rx2, stubEnd.y), stubEnd)), stubEnd, end))
        }
      }
    }
    return list
  }

  private data class RouteEval(
    val totalScore: Float,
    val hasHardHit: Boolean,
    val overlapLen: Float,
  )

  private fun scoreCandidate(
    poly: List<WirePoint>,
    endKeys: Set<Pair<String, String>>,
    hardObstacles: List<RectObstacle>,
    softObstacles: List<RectObstacle>,
    placedSegments: List<PlacedWireSegment>,
  ): RouteEval {
    if (poly.size < 2) return RouteEval(Float.MAX_VALUE, true, 0f)
    var length = 0f
    var hardPenalty = 0f
    var softPenalty = 0f
    var overlapLen = 0f
    var crossings = 0
    var hasHardHit = false

    val startPt = poly.first()
    val endPt = poly.last()

    for (i in 0 until poly.size - 1) {
      val a = poly[i]
      val b = poly[i + 1]
      val segLen = hypot(b.x - a.x, b.y - a.y)
      length += segLen

      val hardHits = hardObstacles.count { it.intersectsOrthogonalSegment(a, b) }
      if (hardHits > 0) {
        hasHardHit = true
        hardPenalty += hardHits * (600f + segLen * 120f)
      }
      val softHits = softObstacles.count { it.nearMarginContains((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, 0.25f) }
      softPenalty += softHits * 3f

      val isH = abs(a.y - b.y) < 0.05f
      val isV = abs(a.x - b.x) < 0.05f
      val sMinX = minOf(a.x, b.x)
      val sMaxX = maxOf(a.x, b.x)
      val sMinY = minOf(a.y, b.y)
      val sMaxY = maxOf(a.y, b.y)

      for (prev in placedSegments) {
        val sharesTerminal = prev.endKeys.any { it in endKeys }
        val endMargin = if (sharesTerminal) 0.55f else 0.0f
        if (isH && prev.isHorizontal && abs(a.y - prev.a.y) < 0.14f) {
          val ov = minOf(sMaxX, prev.maxX) - maxOf(sMinX, prev.minX)
          val effectiveOv = (ov - endMargin).coerceAtLeast(0f)
          overlapLen += effectiveOv
        } else if (isV && prev.isVertical && abs(a.x - prev.a.x) < 0.14f) {
          val ov = minOf(sMaxY, prev.maxY) - maxOf(sMinY, prev.minY)
          val effectiveOv = (ov - endMargin).coerceAtLeast(0f)
          overlapLen += effectiveOv
        } else if (isH && prev.isVertical) {
          val ix = prev.a.x
          val iy = a.y
          if (ix > sMinX + 0.15f && ix < sMaxX - 0.15f && iy > prev.minY + 0.15f && iy < prev.maxY - 0.15f) {
            val nearEndpoint =
              hypot(ix - startPt.x, iy - startPt.y) < 0.4f || hypot(ix - endPt.x, iy - endPt.y) < 0.4f
            if (!nearEndpoint) crossings++
          }
        } else if (isV && prev.isHorizontal) {
          val ix = a.x
          val iy = prev.a.y
          if (ix > prev.minX + 0.15f && ix < prev.maxX - 0.15f && iy > sMinY + 0.15f && iy < sMaxY - 0.15f) {
            val nearEndpoint =
              hypot(ix - startPt.x, iy - startPt.y) < 0.4f || hypot(ix - endPt.x, iy - endPt.y) < 0.4f
            if (!nearEndpoint) crossings++
          }
        }
      }
    }

    val bendCount = (poly.size - 2).coerceAtLeast(0)
    val totalScore =
      length +
        bendCount * 5.2f +
        crossings * 12f +
        overlapLen * 620f +
        hardPenalty +
        softPenalty
    return RouteEval(totalScore, hasHardHit, overlapLen)
  }

  /**
   * Computes visual bridge-hop locations where a horizontal segment crosses an unrelated
   * perpendicular vertical segment of a different electrical net.
   */
  fun findWireCrossings(
    polylines: Map<String, List<WirePoint>>,
    wires: List<Wire>,
    netByTerminal: Map<Pair<String, String>, Int>,
  ): Map<String, List<WireCrossing>> {
    if (wires.size < 2) return emptyMap()
    data class WireSeg(val wireId: String, val netId: Int?, val endKeys: Set<Pair<String, String>>, val a: WirePoint, val b: WirePoint, val isH: Boolean)

    val hSegs = ArrayList<WireSeg>()
    val vSegs = ArrayList<WireSeg>()

    for (w in wires) {
      val pts = polylines[w.id] ?: continue
      if (pts.size < 2) continue
      val net = netByTerminal[w.fromComponentId to w.fromPinId] ?: netByTerminal[w.toComponentId to w.toPinId]
      val keys = setOf(w.fromComponentId to w.fromPinId, w.toComponentId to w.toPinId)
      for (i in 0 until pts.size - 1) {
        val a = pts[i]
        val b = pts[i + 1]
        if (abs(a.y - b.y) < 0.04f && abs(a.x - b.x) > 0.5f) {
          hSegs.add(WireSeg(w.id, net, keys, a, b, isH = true))
        } else if (abs(a.x - b.x) < 0.04f && abs(a.y - b.y) > 0.5f) {
          vSegs.add(WireSeg(w.id, net, keys, a, b, isH = false))
        }
      }
    }

    val crossings = HashMap<String, MutableList<WireCrossing>>()
    for (h in hSegs) {
      val hMinX = minOf(h.a.x, h.b.x) + 0.35f
      val hMaxX = maxOf(h.a.x, h.b.x) - 0.35f
      if (hMinX >= hMaxX) continue
      val hy = h.a.y
      for (v in vSegs) {
        if (h.wireId == v.wireId) continue
        if (h.netId != null && v.netId != null && h.netId == v.netId) continue
        if (h.endKeys.any { it in v.endKeys }) continue
        val vMinY = minOf(v.a.y, v.b.y) + 0.35f
        val vMaxY = maxOf(v.a.y, v.b.y) - 0.35f
        if (vMinY >= vMaxY) continue
        val vx = v.a.x
        if (vx in hMinX..hMaxX && hy in vMinY..vMaxY) {
          val list = crossings.getOrPut(h.wireId) { mutableListOf() }
          if (list.none { abs(it.x - vx) < 0.35f && abs(it.y - hy) < 0.35f }) {
            list.add(WireCrossing(h.wireId, vx, hy))
          }
        }
      }
    }
    return crossings
  }

  /**
   * Moves an existing interior corner bend at [cornerIndex] (1 until polyline.lastIndex)
   * while preserving orthogonal segments and keeping both terminal endpoints fixed.
   * Returns normalized waypoints ready to store on Wire.waypoints.
   */
  fun moveWireCorner(
    polyline: List<WirePoint>,
    cornerIndex: Int,
    target: WirePoint,
  ): List<WirePoint> {
    if (polyline.size < 3 || cornerIndex !in 1 until polyline.lastIndex) {
      return if (polyline.size > 2) polyline.subList(1, polyline.lastIndex) else emptyList()
    }
    val start = polyline.first()
    val end = polyline.last()
    val interior = polyline.subList(1, polyline.lastIndex).toMutableList()
    val intIdx = cornerIndex - 1
    val oldC = interior[intIdx]

    // Keep adjacent interior corners axis-aligned so orthogonal segments slide cleanly without foldbacks
    val prevPt = polyline[cornerIndex - 1]
    val nextPt = polyline[cornerIndex + 1]
    if (intIdx > 0) {
      if (abs(prevPt.x - oldC.x) < 0.05f) {
        interior[intIdx - 1] = interior[intIdx - 1].copy(x = target.x)
      } else if (abs(prevPt.y - oldC.y) < 0.05f) {
        interior[intIdx - 1] = interior[intIdx - 1].copy(y = target.y)
      }
    }
    if (intIdx < interior.lastIndex) {
      if (abs(nextPt.x - oldC.x) < 0.05f) {
        interior[intIdx + 1] = interior[intIdx + 1].copy(x = target.x)
      } else if (abs(nextPt.y - oldC.y) < 0.05f) {
        interior[intIdx + 1] = interior[intIdx + 1].copy(y = target.y)
      }
    }
    interior[intIdx] = target
    val stitched = computeWirePolyline(start, end, interior)
    return if (stitched.size > 2) stitched.subList(1, stitched.lastIndex) else emptyList()
  }

  /**
   * Slides an interior segment orthogonally or splits a terminal segment at its midpoint
   * into an editable U-jog bend around [target], keeping pin endpoints locked.
   */
  fun moveWireSegmentMidpoint(
    polyline: List<WirePoint>,
    segIndex: Int,
    target: WirePoint,
  ): List<WirePoint> {
    if (polyline.size < 2 || segIndex !in 0 until polyline.lastIndex) {
      return if (polyline.size > 2) polyline.subList(1, polyline.lastIndex) else emptyList()
    }
    val start = polyline.first()
    val end = polyline.last()
    val a = polyline[segIndex]
    val b = polyline[segIndex + 1]
    val isHorizontal = abs(a.y - b.y) <= abs(a.x - b.x)

    if (segIndex in 1 until polyline.lastIndex - 1) {
      // Interior segment: shift both vertices along the perpendicular axis
      val interior = polyline.subList(1, polyline.lastIndex).toMutableList()
      val iA = segIndex - 1
      val iB = segIndex
      if (isHorizontal) {
        interior[iA] = interior[iA].copy(y = target.y)
        interior[iB] = interior[iB].copy(y = target.y)
      } else {
        interior[iA] = interior[iA].copy(x = target.x)
        interior[iB] = interior[iB].copy(x = target.x)
      }
      val stitched = computeWirePolyline(start, end, interior)
      return if (stitched.size > 2) stitched.subList(1, stitched.lastIndex) else emptyList()
    }

    // Endpoint-attached segment: create a clean orthogonal detour jog in the middle span
    val interior = polyline.subList(1, polyline.lastIndex).toMutableList()
    val insertAt = segIndex
    val newPts =
      if (isHorizontal) {
        val minX = minOf(a.x, b.x)
        val maxX = maxOf(a.x, b.x)
        val span = (maxX - minX).coerceAtLeast(0.5f)
        val p1x = (minX + span * 0.25f)
        val p2x = (minX + span * 0.75f)
        if (a.x <= b.x) {
          listOf(WirePoint(p1x, a.y), WirePoint(p1x, target.y), WirePoint(p2x, target.y), WirePoint(p2x, b.y))
        } else {
          listOf(WirePoint(p2x, a.y), WirePoint(p2x, target.y), WirePoint(p1x, target.y), WirePoint(p1x, b.y))
        }
      } else {
        val minY = minOf(a.y, b.y)
        val maxY = maxOf(a.y, b.y)
        val span = (maxY - minY).coerceAtLeast(0.5f)
        val p1y = (minY + span * 0.25f)
        val p2y = (minY + span * 0.75f)
        if (a.y <= b.y) {
          listOf(WirePoint(a.x, p1y), WirePoint(target.x, p1y), WirePoint(target.x, p2y), WirePoint(b.x, p2y))
        } else {
          listOf(WirePoint(a.x, p2y), WirePoint(target.x, p2y), WirePoint(target.x, p1y), WirePoint(b.x, p1y))
        }
      }
    interior.addAll(insertAt, newPts)
    val stitched = computeWirePolyline(start, end, interior)
    return if (stitched.size > 2) stitched.subList(1, stitched.lastIndex) else emptyList()
  }

  /**
   * Removes an interior corner bend at [cornerIndex] (1 until polyline.lastIndex) and
   * simplifies collinear/foldback orthogonal segments cleanly.
   */
  fun removeWireCorner(
    polyline: List<WirePoint>,
    cornerIndex: Int,
  ): List<WirePoint> {
    if (polyline.size < 3 || cornerIndex !in 1 until polyline.lastIndex) {
      return if (polyline.size > 2) polyline.subList(1, polyline.lastIndex) else emptyList()
    }
    if (polyline.size == 3) {
      return emptyList()
    }
    val start = polyline.first()
    val end = polyline.last()
    val prev = polyline[cornerIndex - 1]
    val cur = polyline[cornerIndex]
    val next = polyline[cornerIndex + 1]

    val work = polyline.toMutableList()
    if (abs(prev.x - next.x) < 0.05f || abs(prev.y - next.y) < 0.05f) {
      work.removeAt(cornerIndex)
    } else {
      val altCorner =
        if (abs(cur.x - prev.x) < 0.05f && abs(cur.y - next.y) < 0.05f) {
          WirePoint(next.x, prev.y)
        } else {
          WirePoint(prev.x, next.y)
        }
      work[cornerIndex] = altCorner
    }

    var changed = true
    while (changed && work.size >= 3) {
      changed = false
      // Remove adjacent duplicates
      var i = 0
      while (i < work.lastIndex) {
        if (abs(work[i].x - work[i + 1].x) < 0.02f && abs(work[i].y - work[i + 1].y) < 0.02f) {
          work.removeAt(i + 1)
          changed = true
          break
        }
        i++
      }
      if (changed) continue

      // Collapse 180-degree orthogonal foldbacks where i -> i+1 -> i+2 doubles back onto i
      for (j in 0 until work.size - 2) {
        val a = work[j]
        val b = work[j + 1]
        val c = work[j + 2]
        val sameXFold =
          abs(a.x - b.x) < 0.03f &&
            abs(b.x - c.x) < 0.03f &&
            (b.y - a.y) * (c.y - b.y) < -0.0001f
        val sameYFold =
          abs(a.y - b.y) < 0.03f &&
            abs(b.y - c.y) < 0.03f &&
            (b.x - a.x) * (c.x - b.x) < -0.0001f
        if (sameXFold || sameYFold) {
          work.removeAt(j + 1)
          changed = true
          break
        }
      }
    }

    val cleaned = simplifyCollinear(work)
    if (cleaned.size <= 2) return emptyList()
    val stitched = computeWirePolyline(start, end, cleaned.subList(1, cleaned.lastIndex))
    return if (stitched.size > 2) stitched.subList(1, stitched.lastIndex) else emptyList()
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
    placedSegments: List<PlacedWireSegment> = emptyList(),
    wireEndKeys: Set<Pair<String, String>> = emptySet(),
  ): List<WirePoint>? {
    // Prefer 0.5-unit CAD grid, stepping down to 1.0-unit grid for wide/long spans
    var scale = 2f
    var sx = (start.x * scale).roundToInt()
    var sy = (start.y * scale).roundToInt()
    var ex = (end.x * scale).roundToInt()
    var ey = (end.y * scale).roundToInt()
    val marginUnits = 8
    var minX = minOf(sx, ex) - marginUnits * scale.toInt()
    var maxX = maxOf(sx, ex) + marginUnits * scale.toInt()
    var minY = minOf(sy, ey) - marginUnits * scale.toInt()
    var maxY = maxOf(sy, ey) + marginUnits * scale.toInt()
    if ((maxX - minX + 1).toLong() * (maxY - minY + 1).toLong() > 9000L) {
      scale = 1f
      sx = (start.x * scale).roundToInt()
      sy = (start.y * scale).roundToInt()
      ex = (end.x * scale).roundToInt()
      ey = (end.y * scale).roundToInt()
      minX = minOf(sx, ex) - marginUnits
      maxX = maxOf(sx, ex) + marginUnits
      minY = minOf(sy, ey) - marginUnits
      maxY = maxOf(sy, ey) + marginUnits
    }
    if ((maxX - minX + 1).toLong() * (maxY - minY + 1).toLong() > 25000L) return null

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
    val maxExpansions = if (scale > 1f) 6500 else 12000
    while (open.isNotEmpty() && expansions < maxExpansions) {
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
        val cx = cur.x / scale
        val cy = cur.y / scale
        val midX = (cx + wx) * 0.5f
        val midY = (cy + wy) * 0.5f
        val stepHoriz = d == 0 || d == 1
        val isEndpoint = (nx == ex && ny == ey) || (nx == sx && ny == sy)
        val obstaclePenalty =
          when {
            isEndpoint -> 0
            hardObstacles.any { it.contains(wx, wy) } -> 2000
            softProximityObstacles.any { it.nearMarginContains(wx, wy, 0.3f) } -> 2
            else -> 0
          }
        var wirePenalty = 0
        if (placedSegments.isNotEmpty() && !isEndpoint) {
          val nearSharedPin =
            hypot(midX - start.x, midY - start.y) < 0.6f || hypot(midX - end.x, midY - end.y) < 0.6f
          for (seg in placedSegments) {
            val sharesTerm = seg.endKeys.any { it in wireEndKeys }
            if (stepHoriz && seg.isHorizontal && abs(midY - seg.a.y) < 0.12f && midX in (seg.minX - 0.05f)..(seg.maxX + 0.05f)) {
              if (!sharesTerm || !nearSharedPin) {
                wirePenalty += 30
              }
            } else if (!stepHoriz && seg.isVertical && abs(midX - seg.a.x) < 0.12f && midY in (seg.minY - 0.05f)..(seg.maxY + 0.05f)) {
              if (!sharesTerm || !nearSharedPin) {
                wirePenalty += 30
              }
            } else if (stepHoriz && seg.isVertical && abs(midX - seg.a.x) < 0.28f && midY in seg.minY..seg.maxY) {
              wirePenalty += 4
            } else if (!stepHoriz && seg.isHorizontal && abs(midY - seg.a.y) < 0.28f && midX in seg.minX..seg.maxX) {
              wirePenalty += 4
            }
          }
        }
        val turnPenalty = if (cur.dir < 4 && cur.dir != d) 5 else 0
        val ng = cur.g + 1 + turnPenalty + obstaclePenalty + wirePenalty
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
