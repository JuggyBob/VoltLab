package com.example.ui.render

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.catalog.ComponentCatalog
import com.example.catalog.ComponentRatingsCatalog
import com.example.catalog.GeometryHelper
import com.example.catalog.WorldPinPosition
import com.example.i18n.LocalStrings
import com.example.model.CanvasAnnotation
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.model.WireRoutingStyle
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.StressLevel
import com.example.ui.theme.ActiveCurrentColor
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.GroundColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NegativeRailColor
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.mixWith
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max

enum class EditorTool {
  INTERACT,
  BOX_SELECT,
}

private sealed interface ActiveDragGesture {
  data class Panning(val startedOnEmpty: Boolean) : ActiveDragGesture
  data class MovingComponents(val startWorld: Offset, val initialPositions: Map<String, Pair<Float, Float>>) : ActiveDragGesture
  data class MovingAnnotation(
    val annotationId: String,
    val startWorld: Offset,
    val initialPos: Pair<Float, Float>,
    val startedDrag: Boolean = false,
  ) : ActiveDragGesture
  data class DrawingWire(val fromPin: WorldPinPosition, val currentWorld: Offset) : ActiveDragGesture
  data class BoxSelecting(val startWorld: Offset, val currentWorld: Offset) : ActiveDragGesture
  data class DraggingWireCorner(
    val wireId: String,
    val basePolyline: List<WirePoint>,
    val cornerIndex: Int,
    val startedDrag: Boolean = false,
  ) : ActiveDragGesture
  data class DraggingWireMidpoint(
    val wireId: String,
    val basePolyline: List<WirePoint>,
    val segIndex: Int,
    val startedDrag: Boolean = false,
  ) : ActiveDragGesture
}

@Composable
fun CircuitCanvas(
  components: List<PlacedComponent>,
  wires: List<Wire>,
  visualizationMode: VisualizationMode,
  preferences: EditorPreferences,
  simulation: SimulationSnapshot,
  selectedComponentIds: Set<String>,
  selectedWireId: String?,
  activeTool: EditorTool,
  panOffsetPx: Offset,
  zoom: Float,
  onPanZoomChange: (Offset, Float) -> Unit,
  onSelectComponents: (Set<String>, String?) -> Unit,
  onDoubleTapComponent: (PlacedComponent) -> Unit,
  onMoveComponentsLive: (Map<String, Pair<Float, Float>>, Boolean) -> Unit,
  onCommitComponentMove: () -> Unit,
  onCreateWire: (fromCompId: String, fromPinId: String, toCompId: String, toPinId: String) -> Unit,
  onTapWireToBranch: (fromCompId: String, fromPinId: String, targetWire: Wire, splitPoint: WirePoint) -> Unit,
  onBoxSelectComplete: (Set<String>) -> Unit,
  wireConnectSource: WorldPinPosition? = null,
  highlightedComponentIds: Set<String> = emptySet(),
  highlightedPinPairs: Set<Pair<String, String>> = emptySet(),
  onLongPressComponent: (PlacedComponent) -> Unit = {},
  onTapPinForConnect: (WorldPinPosition) -> Unit = {},
  overlayMode: ElectricalOverlayMode = ElectricalOverlayMode.NONE,
  annotations: List<CanvasAnnotation> = emptyList(),
  netLabels: Map<String, String> = emptyMap(),
  onTapAnnotation: ((CanvasAnnotation) -> Unit)? = null,
  selectedAnnotationId: String? = null,
  onSelectAnnotation: ((String?) -> Unit)? = null,
  onMoveAnnotationLive: ((String, Float, Float) -> Unit)? = null,
  onCommitAnnotationMove: (() -> Unit)? = null,
  autoFitKey: String? = null,
  onAutoFitViewport: ((Float, Float, Float) -> Unit)? = null,
  onStartWireBendEdit: () -> Unit = {},
  onUpdateWireWaypointsLive: (wireId: String, waypoints: List<WirePoint>) -> Unit = { _, _ -> },
  onCommitWireBendEdit: () -> Unit = {},
  onRemoveWireCorner: (wireId: String, cornerIndex: Int) -> Unit = { _, _ -> },
  subcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
  overstressSummary: CircuitOverstressSummary? = null,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val density = LocalDensity.current
  val safeGridSpacingDp = preferences.gridSpacingDp.takeIf { it.isFinite() && it >= 8f } ?: 24f
  val baseCellPx = with(density) { safeGridSpacingDp.dp.toPx() }.coerceAtLeast(8f)
  val textMeasurer = rememberTextMeasurer()

  val isAnimatingFlow =
    overlayMode == ElectricalOverlayMode.CURRENT ||
      (simulation.status == SimulationStatus.RUNNING && preferences.animateCurrentFlow)
  val inf = rememberInfiniteTransition(label = "circuit_anim")
  val animPhaseState =
    inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
      label = "current_phase",
    )

  var activeGesture by remember { mutableStateOf<ActiveDragGesture?>(null) }
  var canvasSize by remember { mutableStateOf(Size.Zero) }
  var lastAutoFittedKey by rememberSaveable { mutableStateOf<String?>(null) }
  val latestOnAutoFitViewport by rememberUpdatedState(onAutoFitViewport)

  LaunchedEffect(autoFitKey, canvasSize.width, canvasSize.height, baseCellPx) {
    val cb = latestOnAutoFitViewport
    if (autoFitKey != null &&
      cb != null &&
      canvasSize.width > 0f &&
      canvasSize.height > 0f &&
      lastAutoFittedKey != autoFitKey
    ) {
      cb(canvasSize.width, canvasSize.height, baseCellPx)
      lastAutoFittedKey = autoFitKey
    }
  }

  val latestComponents by rememberUpdatedState(components)
  val latestWires by rememberUpdatedState(wires)
  val latestPan by rememberUpdatedState(panOffsetPx)
  val latestZoom by rememberUpdatedState(zoom)
  val latestSelectedIds by rememberUpdatedState(selectedComponentIds)
  val latestTool by rememberUpdatedState(activeTool)
  val latestPrefs by rememberUpdatedState(preferences)
  val latestConnectSource by rememberUpdatedState(wireConnectSource)
  val latestAnnotations by rememberUpdatedState(annotations)
  val latestOnTapAnnotation by rememberUpdatedState(onTapAnnotation)
  val latestOnSelectAnnotation by rememberUpdatedState(onSelectAnnotation)
  val latestOnMoveAnnotationLive by rememberUpdatedState(onMoveAnnotationLive)
  val latestOnCommitAnnotationMove by rememberUpdatedState(onCommitAnnotationMove)
  val latestSubcircuits by rememberUpdatedState(subcircuits)
  val latestTextMeasurer by rememberUpdatedState(textMeasurer)
  val resolveDef: (PlacedComponent) -> com.example.model.ComponentDefinition? =
    remember(subcircuits) {
      { comp -> ComponentCatalog.resolve(comp, subcircuits) }
    }
  val latestResolveDef by rememberUpdatedState(resolveDef)

  val surfaceBg = tokens.canvasBg
  val gridMinorColor = tokens.canvasGridMinor
  val gridMajorColor = tokens.canvasGridMajor
  val originCrossColor = tokens.canvasOriginCrosshair
  val symbolStroke = tokens.textPrimary
  val wireIdleStroke = tokens.wireIdleColor
  val accentColor = MaterialTheme.colorScheme.primary
  val labelColor = tokens.textSecondary

  val connectedTerminalSet =
    remember(wires) {
      buildSet {
        for (w in wires) {
          add(w.fromComponentId to w.fromPinId)
          add(w.toComponentId to w.toPinId)
        }
      }
    }

  val componentsById = remember(components) { components.associateBy { it.id } }
  val maxAbsVoltage =
    remember(simulation.nodeVoltages) {
      max(1.0, simulation.nodeVoltages.values.filter { it.isFinite() }.maxOfOrNull { abs(it) } ?: 5.0)
    }
  val maxAbsPower =
    remember(simulation.componentStates) {
      max(0.05, simulation.componentStates.values.map { it.powerWatts }.filter { it.isFinite() }.maxOfOrNull { abs(it) } ?: 0.25)
    }
  val routedWirePolys =
    remember(wires, components, subcircuits, preferences.wireRoutingStyle) {
      GeometryHelper.routeAllWires(
        wires = wires,
        components = components,
        catalog = ComponentCatalog::find,
        routingStyle = preferences.wireRoutingStyle,
        resolveComponent = resolveDef,
      )
    }
  val wireCrossings =
    remember(routedWirePolys, wires, simulation.netByTerminal, preferences.wireRoutingStyle) {
      if (preferences.wireRoutingStyle == WireRoutingStyle.ORTHOGONAL) {
        GeometryHelper.findWireCrossings(routedWirePolys, wires, simulation.netByTerminal)
      } else {
        emptyMap()
      }
    }

  val latestRoutedPolys by rememberUpdatedState(routedWirePolys)
  val latestSelectedWireId by rememberUpdatedState(selectedWireId)

  fun screenToWorld(screenPos: Offset, size: Size, pan: Offset, z: Float): Offset {
    val safeZoom = if (z.isFinite() && z > 0.05f) z else 1f
    val cell = (baseCellPx * safeZoom).takeIf { it.isFinite() && it > 1f } ?: return screenPos
    val originX = size.width * 0.5f + pan.x
    val originY = size.height * 0.5f + pan.y
    return Offset((screenPos.x - originX) / cell, (screenPos.y - originY) / cell)
  }

  var lastTapTime by remember { mutableStateOf(0L) }
  var lastTapCompId by remember { mutableStateOf<String?>(null) }
  var lastTapCorner by remember { mutableStateOf<Triple<String, Int, Long>?>(null) }

  Canvas(
    modifier =
      modifier
        .fillMaxSize()
        .clipToBounds()
        .onSizeChanged { canvasSize = Size(it.width.toFloat(), it.height.toFloat()) }
        .background(surfaceBg)
        .pointerInput(baseCellPx) {
          coroutineScope {
            awaitEachGesture {
              val firstDown = awaitFirstDown(requireUnconsumed = false)
              val startTime = System.currentTimeMillis()
              val startPos = firstDown.position
              var totalDragDist = 0f
              var didMultiTouch = false
              var longPressFired = false

              var gesturePan = latestPan
              var gestureZoom = latestZoom.takeIf { it.isFinite() && it >= 0.35f } ?: 1f
              val currCellPx = (baseCellPx * gestureZoom).coerceAtLeast(8f)
              val wireHitRadius = maxOf(0.75f, with(density) { 22.dp.toPx() } / currCellPx)
              val handleHitRadius = maxOf(0.55f, with(density) { 20.dp.toPx() } / currCellPx)
              val pinHitRadius = maxOf(0.55f, with(density) { (if (latestConnectSource != null) 26.dp else 22.dp).toPx() } / currCellPx)
              val coreAdjacentWireHitRadius = maxOf(0.45f, with(density) { 16.dp.toPx() } / currCellPx)
              val worldStart = screenToWorld(startPos, canvasSize, gesturePan, gestureZoom)
              val comps = latestComponents
              val compMap = comps.associateBy { it.id }

              // Check selected wire corner / midpoint bend handles first when a wire is active
              val selWireId = latestSelectedWireId
              val selPoly = if (selWireId != null && latestConnectSource == null) latestRoutedPolys[selWireId] else null
              val hitCornerIdx =
                if (selPoly != null && selPoly.size >= 3) {
                  findNearestCornerIndex(worldStart, selPoly, handleHitRadius)
                } else null
              val hitMidSegIdx =
                if (hitCornerIdx == null && selPoly != null && selPoly.size >= 2) {
                  findNearestMidpointSegIndex(worldStart, selPoly, handleHitRadius)
                } else null

              val hitPin =
                if (hitCornerIdx == null && hitMidSegIdx == null) {
                  findNearestPin(worldStart, comps, maxRadius = pinHitRadius, subcircuits = latestSubcircuits)
                } else null
              val hitAnn =
                if (hitCornerIdx == null && hitMidSegIdx == null && hitPin == null && latestConnectSource == null && latestTool == EditorTool.INTERACT) {
                  latestAnnotations.lastOrNull { ann ->
                    isPointInAnnotationBounds(worldStart, ann, currCellPx, latestTextMeasurer)
                  }
                } else null
              val hitComp =
                if (hitCornerIdx == null && hitMidSegIdx == null && hitPin == null && hitAnn == null) {
                  findHitComponent(worldStart, comps, latestSubcircuits)
                } else null

              val longPressJob =
                if (hitComp != null && latestConnectSource == null) {
                  launch {
                    delay(440L)
                    if (totalDragDist < 12f && !didMultiTouch) {
                      longPressFired = true
                      activeGesture = null
                      onLongPressComponent(hitComp)
                    }
                  }
                } else null

              var localDrag: ActiveDragGesture? =
                when {
                  selWireId != null && selPoly != null && hitCornerIdx != null ->
                    ActiveDragGesture.DraggingWireCorner(selWireId, selPoly, hitCornerIdx)
                  selWireId != null && selPoly != null && hitMidSegIdx != null ->
                    ActiveDragGesture.DraggingWireMidpoint(selWireId, selPoly, hitMidSegIdx)
                  hitPin != null && latestConnectSource != null -> null
                  hitPin != null -> ActiveDragGesture.DrawingWire(hitPin, worldStart)
                  hitAnn != null && latestOnMoveAnnotationLive != null ->
                    ActiveDragGesture.MovingAnnotation(hitAnn.id, worldStart, hitAnn.x to hitAnn.y)
                  hitComp != null -> {
                    val sel =
                      if (hitComp.id in latestSelectedIds) latestSelectedIds
                      else setOf(hitComp.id)
                    val initPos = sel.mapNotNull { id -> compMap[id]?.let { id to (it.x to it.y) } }.toMap()
                    ActiveDragGesture.MovingComponents(worldStart, initPos)
                  }
                  latestTool == EditorTool.BOX_SELECT -> ActiveDragGesture.BoxSelecting(worldStart, worldStart)
                  else -> ActiveDragGesture.Panning(startedOnEmpty = true)
                }
              activeGesture = localDrag

              var movingStarted = false

              do {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressedCount = event.changes.count { it.pressed }

                if (pressedCount >= 2) {
                  didMultiTouch = true
                  longPressJob?.cancel()
                  when (val g = localDrag) {
                    is ActiveDragGesture.MovingComponents -> {
                      if (movingStarted) {
                        movingStarted = false
                        onCommitComponentMove()
                      }
                    }
                    is ActiveDragGesture.MovingAnnotation -> {
                      if (g.startedDrag) latestOnCommitAnnotationMove?.invoke()
                    }
                    is ActiveDragGesture.DraggingWireCorner -> {
                      if (g.startedDrag) onCommitWireBendEdit()
                    }
                    is ActiveDragGesture.DraggingWireMidpoint -> {
                      if (g.startedDrag) onCommitWireBendEdit()
                    }
                    else -> {}
                  }
                  localDrag = null
                  activeGesture = null
                  val zoomChange = event.calculateZoom()
                  val panChange = event.calculatePan()
                  val centroid = event.calculateCentroid(useCurrent = true)
                  val safeOldZoom = gestureZoom.coerceIn(0.35f, 3.2f)
                  val newZoom = (safeOldZoom * zoomChange).coerceIn(0.35f, 3.2f)
                  val oldCenter = Offset(canvasSize.width * 0.5f + gesturePan.x, canvasSize.height * 0.5f + gesturePan.y)
                  val scaleFactor = newZoom / safeOldZoom
                  val newOrigin = centroid - (centroid - oldCenter) * scaleFactor + panChange
                  val newPan = Offset(newOrigin.x - canvasSize.width * 0.5f, newOrigin.y - canvasSize.height * 0.5f)
                  gesturePan = newPan
                  gestureZoom = newZoom
                  onPanZoomChange(newPan, newZoom)
                  event.changes.forEach { if (it.positionChanged()) it.consume() }
                  continue
                }

                val change = event.changes.firstOrNull() ?: break
                val pos = change.position
                val delta = pos - change.previousPosition
                totalDragDist += hypot(delta.x, delta.y)
                if (totalDragDist > 12f) {
                  longPressJob?.cancel()
                }

                if (change.pressed && !didMultiTouch && !longPressFired) {
                  val currWorld = screenToWorld(pos, canvasSize, gesturePan, gestureZoom)
                  when (val g = localDrag) {
                    is ActiveDragGesture.DraggingWireCorner -> {
                      if (totalDragDist > 6f) {
                        if (!g.startedDrag) {
                          onStartWireBendEdit()
                          val updated = g.copy(startedDrag = true)
                          localDrag = updated
                          activeGesture = updated
                        }
                        val snapped = latestPrefs.snapToGrid
                        val tx = GeometryHelper.snap(currWorld.x, snapped, 0.5f)
                        val ty = GeometryHelper.snap(currWorld.y, snapped, 0.5f)
                        val nextWps = GeometryHelper.moveWireCorner(g.basePolyline, g.cornerIndex, WirePoint(tx, ty))
                        onUpdateWireWaypointsLive(g.wireId, nextWps)
                      }
                    }
                    is ActiveDragGesture.DraggingWireMidpoint -> {
                      if (totalDragDist > 6f) {
                        if (!g.startedDrag) {
                          onStartWireBendEdit()
                          val updated = g.copy(startedDrag = true)
                          localDrag = updated
                          activeGesture = updated
                        }
                        val snapped = latestPrefs.snapToGrid
                        val tx = GeometryHelper.snap(currWorld.x, snapped, 0.5f)
                        val ty = GeometryHelper.snap(currWorld.y, snapped, 0.5f)
                        val nextWps = GeometryHelper.moveWireSegmentMidpoint(g.basePolyline, g.segIndex, WirePoint(tx, ty))
                        onUpdateWireWaypointsLive(g.wireId, nextWps)
                      }
                    }
                    is ActiveDragGesture.DrawingWire -> {
                      val updated = g.copy(currentWorld = currWorld)
                      localDrag = updated
                      activeGesture = updated
                    }
                    is ActiveDragGesture.MovingComponents -> {
                      if (totalDragDist > 8f) {
                        movingStarted = true
                        val dx = currWorld.x - g.startWorld.x
                        val dy = currWorld.y - g.startWorld.y
                        val snapped = latestPrefs.snapToGrid
                        val newMap =
                          g.initialPositions.mapValues { (_, orig) ->
                            GeometryHelper.snap(orig.first + dx, snapped, 1f) to
                              GeometryHelper.snap(orig.second + dy, snapped, 1f)
                          }
                        onMoveComponentsLive(newMap, false)
                      }
                    }
                    is ActiveDragGesture.MovingAnnotation -> {
                      if (totalDragDist > 6f) {
                        if (!g.startedDrag) {
                          val updated = g.copy(startedDrag = true)
                          localDrag = updated
                          activeGesture = updated
                          latestOnSelectAnnotation?.invoke(g.annotationId)
                        }
                        val dx = currWorld.x - g.startWorld.x
                        val dy = currWorld.y - g.startWorld.y
                        val snapped = latestPrefs.snapToGrid
                        val nx = GeometryHelper.snap(g.initialPos.first + dx, snapped, 0.5f)
                        val ny = GeometryHelper.snap(g.initialPos.second + dy, snapped, 0.5f)
                        latestOnMoveAnnotationLive?.invoke(g.annotationId, nx, ny)
                      }
                    }
                    is ActiveDragGesture.BoxSelecting -> {
                      val updated = g.copy(currentWorld = currWorld)
                      localDrag = updated
                      activeGesture = updated
                    }
                    is ActiveDragGesture.Panning -> {
                      if (totalDragDist > 6f) {
                        gesturePan += delta
                        onPanZoomChange(gesturePan, gestureZoom)
                      }
                    }
                    null -> {}
                  }
                  if (totalDragDist > 6f) change.consume()
                }
              } while (event.changes.any { it.pressed })

              longPressJob?.cancel()

              if (!didMultiTouch && !longPressFired) {
                val isTap = totalDragDist < 14f && (System.currentTimeMillis() - startTime) < 420L
                if (hitPin != null && latestConnectSource != null && isTap) {
                  onTapPinForConnect(hitPin)
                } else {
                  when (val g = localDrag) {
                    is ActiveDragGesture.DraggingWireCorner -> {
                      if (g.startedDrag) {
                        onCommitWireBendEdit()
                      } else if (isTap) {
                        val now = System.currentTimeMillis()
                        val prev = lastTapCorner
                        if (prev != null && prev.first == g.wireId && prev.second == g.cornerIndex && (now - prev.third) < 380L) {
                          onRemoveWireCorner(g.wireId, g.cornerIndex)
                          lastTapCorner = null
                        } else {
                          lastTapCorner = Triple(g.wireId, g.cornerIndex, now)
                        }
                      }
                    }
                    is ActiveDragGesture.DraggingWireMidpoint -> {
                      if (g.startedDrag) {
                        onCommitWireBendEdit()
                      } else if (isTap) {
                        val a = g.basePolyline[g.segIndex]
                        val b = g.basePolyline[g.segIndex + 1]
                        val isH = abs(a.y - b.y) <= abs(a.x - b.x)
                        val midX = (a.x + b.x) * 0.5f
                        val midY = (a.y + b.y) * 0.5f
                        val target = if (isH) WirePoint(midX, midY + 0.5f) else WirePoint(midX + 0.5f, midY)
                        onStartWireBendEdit()
                        onUpdateWireWaypointsLive(g.wireId, GeometryHelper.moveWireSegmentMidpoint(g.basePolyline, g.segIndex, target))
                        onCommitWireBendEdit()
                      }
                    }
                    is ActiveDragGesture.DrawingWire -> {
                      if (!isTap) {
                        val targetPin =
                          findNearestPin(g.currentWorld, latestComponents, maxRadius = pinHitRadius, subcircuits = latestSubcircuits)
                            ?.takeIf { !(it.componentId == g.fromPin.componentId && it.pin.id == g.fromPin.pin.id) }
                        if (targetPin != null) {
                          onCreateWire(g.fromPin.componentId, g.fromPin.pin.id, targetPin.componentId, targetPin.pin.id)
                        } else {
                          val hitWire = findNearestWire(g.currentWorld, latestWires, latestRoutedPolys, compMap, maxDist = wireHitRadius, cycleFromWireId = null, subcircuits = latestSubcircuits)
                          if (hitWire != null) {
                            val snapPt =
                              WirePoint(
                                GeometryHelper.snap(g.currentWorld.x, latestPrefs.snapToGrid, 1f),
                                GeometryHelper.snap(g.currentWorld.y, latestPrefs.snapToGrid, 1f),
                              )
                            onTapWireToBranch(g.fromPin.componentId, g.fromPin.pin.id, hitWire, snapPt)
                          }
                        }
                      } else {
                        val distToPin = hypot(worldStart.x - g.fromPin.x, worldStart.y - g.fromPin.y)
                        val nearbyWire =
                          if (distToPin > 0.34f) {
                            findNearestWire(worldStart, latestWires, latestRoutedPolys, compMap, maxDist = wireHitRadius, cycleFromWireId = latestSelectedWireId, subcircuits = latestSubcircuits)
                          } else null
                        if (nearbyWire != null) {
                          onSelectComponents(emptySet(), nearbyWire.id)
                        } else {
                          onSelectComponents(setOf(g.fromPin.componentId), null)
                        }
                      }
                    }
                    is ActiveDragGesture.MovingComponents -> {
                      if (movingStarted) {
                        onCommitComponentMove()
                      } else if (isTap && hitComp != null) {
                        val coreHit = isInsideComponentCore(worldStart, hitComp, latestSubcircuits)
                        val nearbyWire =
                          if (!coreHit) {
                            findNearestWire(worldStart, latestWires, latestRoutedPolys, compMap, maxDist = coreAdjacentWireHitRadius, cycleFromWireId = latestSelectedWireId, subcircuits = latestSubcircuits)
                          } else null
                        if (nearbyWire != null) {
                          onSelectComponents(emptySet(), nearbyWire.id)
                        } else {
                          val now = System.currentTimeMillis()
                          if (lastTapCompId == hitComp.id && (now - lastTapTime) < 350L) {
                            onDoubleTapComponent(hitComp)
                            lastTapCompId = null
                          } else {
                            onSelectComponents(setOf(hitComp.id), null)
                            lastTapTime = now
                            lastTapCompId = hitComp.id
                          }
                        }
                      }
                    }
                    is ActiveDragGesture.MovingAnnotation -> {
                      if (g.startedDrag) {
                        latestOnCommitAnnotationMove?.invoke()
                      } else if (isTap) {
                        val tapped = latestAnnotations.firstOrNull { it.id == g.annotationId }
                        latestOnSelectAnnotation?.invoke(g.annotationId)
                        if (tapped != null) {
                          latestOnTapAnnotation?.invoke(tapped)
                        }
                      }
                    }
                    is ActiveDragGesture.BoxSelecting -> {
                      val minX = minOf(g.startWorld.x, g.currentWorld.x)
                      val maxX = maxOf(g.startWorld.x, g.currentWorld.x)
                      val minY = minOf(g.startWorld.y, g.currentWorld.y)
                      val maxY = maxOf(g.startWorld.y, g.currentWorld.y)
                      val inside =
                        latestComponents
                          .filter { comp ->
                            val def = latestResolveDef(comp)
                            if (def == null) {
                              comp.x in minX..maxX && comp.y in minY..maxY
                            } else {
                              val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
                              val cMinX = comp.x - bw * 0.5f
                              val cMaxX = comp.x + bw * 0.5f
                              val cMinY = comp.y - bh * 0.5f
                              val cMaxY = comp.y + bh * 0.5f
                              cMaxX >= minX && cMinX <= maxX && cMaxY >= minY && cMinY <= maxY
                            }
                          }
                          .map { it.id }
                          .toSet()
                      onBoxSelectComplete(inside)
                    }
                    is ActiveDragGesture.Panning -> {
                      if (isTap) {
                        val tappedAnn =
                          latestAnnotations.lastOrNull { ann ->
                            isPointInAnnotationBounds(worldStart, ann, currCellPx, latestTextMeasurer)
                          }
                        if (tappedAnn != null && latestOnTapAnnotation != null) {
                          latestOnSelectAnnotation?.invoke(tappedAnn.id)
                          latestOnTapAnnotation?.invoke(tappedAnn)
                        } else {
                          latestOnSelectAnnotation?.invoke(null)
                          val hitWire =
                            findNearestWire(
                              worldPos = worldStart,
                              wires = latestWires,
                              routedPolys = latestRoutedPolys,
                              componentsById = compMap,
                              maxDist = wireHitRadius,
                              cycleFromWireId = latestSelectedWireId,
                              subcircuits = latestSubcircuits,
                            )
                          if (hitWire != null) {
                            onSelectComponents(emptySet(), hitWire.id)
                          } else {
                            onSelectComponents(emptySet(), null)
                          }
                        }
                      }
                    }
                    null -> {}
                  }
                }
              }
              activeGesture = null
            }
          }
        },
  ) {
    val safeZoom = if (zoom.isFinite() && zoom > 0.05f) zoom else 1f
    val cellPx = (baseCellPx * safeZoom).coerceAtLeast(8f)
    val originX = size.width * 0.5f + panOffsetPx.x
    val originY = size.height * 0.5f + panOffsetPx.y
    val animPhase = if (isAnimatingFlow) animPhaseState.value else 0f

    // 1. Subtle Engineering Grid + Origin Crosshair
    if (preferences.showGrid) {
      drawEngineeringGrid(size, originX, originY, cellPx, gridMinorColor, gridMajorColor, originCrossColor)
    }

    translate(left = originX, top = originY) {
      val isSimActive =
        simulation.status == SimulationStatus.RUNNING ||
          simulation.status == SimulationStatus.PAUSED

      // 2. Wires with voltage gradient, directional current particles, and net labels
      val labeledNetsDrawn = mutableSetOf<Int>()
      for (wire in wires) {
        val pts = routedWirePolys[wire.id] ?: GeometryHelper.wirePointsFor(wire, componentsById, ComponentCatalog::find, resolveDef) ?: continue
        if (pts.size < 2) continue
        val isSelected = wire.id == selectedWireId
        val netId = simulation.netByTerminal[wire.fromComponentId to wire.fromPinId]
        val rawVoltage = netId?.let { simulation.nodeVoltages[it] } ?: 0.0
        val netVoltage = if (rawVoltage.isFinite()) rawVoltage else 0.0
        val wireColor =
          when {
            isSelected -> accentColor
            overlayMode == ElectricalOverlayMode.VOLTAGE && isSimActive ->
              voltageHeatmapColor(netVoltage, maxAbsVoltage)
            wire.colorTag != "auto" -> parseWireTagColor(wire.colorTag, accentColor)
            isSimActive && netId == 0 -> GroundColor
            isSimActive && abs(netVoltage) > 0.05 -> {
              val alpha = (0.38f + 0.52f * (abs(netVoltage) / maxAbsVoltage).toFloat().coerceIn(0f, 1f)).coerceIn(0.38f, 0.90f)
              if (netVoltage > 0.0) PositiveRailColor.copy(alpha = alpha) else NegativeRailColor.copy(alpha = alpha)
            }
            else -> wireIdleStroke.copy(alpha = 0.78f)
          }

        val path = Path().apply {
          moveTo(pts.first().x * cellPx, pts.first().y * cellPx)
          for (p in pts.drop(1)) lineTo(p.x * cellPx, p.y * cellPx)
        }
        val wireStrokeW =
          (cellPx * if (isSelected) 0.13f else if (overlayMode == ElectricalOverlayMode.VOLTAGE) 0.11f else 0.082f)
            .coerceIn(2f, 5.5f)
        if (isSelected) {
          drawPath(
            path = path,
            color = accentColor.copy(alpha = 0.24f),
            style = Stroke(width = wireStrokeW * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        } else if (overlayMode == ElectricalOverlayMode.VOLTAGE && isSimActive) {
          drawPath(
            path = path,
            color = wireColor.copy(alpha = 0.22f),
            style = Stroke(width = wireStrokeW * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
        drawPath(
          path = path,
          color = wireColor,
          style = Stroke(width = wireStrokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Bridge hop arcs at perpendicular crossings of unrelated wires
        val crossings = wireCrossings[wire.id].orEmpty()
        if (crossings.isNotEmpty()) {
          val hopR = (cellPx * 0.14f).coerceIn(4.5f, 8.5f)
          for (cross in crossings) {
            val cx = cross.x * cellPx
            val cy = cross.y * cellPx
            drawLine(
              color = surfaceBg,
              start = Offset(cx - hopR, cy),
              end = Offset(cx + hopR, cy),
              strokeWidth = wireStrokeW * 1.9f,
              cap = StrokeCap.Butt,
            )
            drawArc(
              color = wireColor,
              startAngle = 180f,
              sweepAngle = 180f,
              useCenter = false,
              topLeft = Offset(cx - hopR, cy - hopR),
              size = Size(hopR * 2f, hopR * 2f),
              style = Stroke(width = wireStrokeW, cap = StrokeCap.Round),
            )
          }
        }
        if (isSelected) {
          val endR = (wireStrokeW * 1.15f).coerceIn(3.5f, 6.5f)
          val bendR = (cellPx * 0.21f).coerceIn(6.5f, 11f)
          // Midpoint '+' ghost bend handles on sufficiently long segments
          for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            if (hypot(b.x - a.x, b.y - a.y) >= 1.2f) {
              val mx = ((a.x + b.x) * 0.5f) * cellPx
              val my = ((a.y + b.y) * 0.5f) * cellPx
              val ghostR = (bendR * 0.72f).coerceIn(5f, 8.5f)
              drawCircle(surfaceBg, radius = ghostR, center = Offset(mx, my))
              drawCircle(accentColor.copy(alpha = 0.78f), radius = ghostR, center = Offset(mx, my), style = Stroke(width = 1.6f))
              val arm = ghostR * 0.48f
              drawLine(accentColor, Offset(mx - arm, my), Offset(mx + arm, my), strokeWidth = 1.6f, cap = StrokeCap.Round)
              drawLine(accentColor, Offset(mx, my - arm), Offset(mx, my + arm), strokeWidth = 1.6f, cap = StrokeCap.Round)
            }
          }
          // Terminal dots + draggable corner handles
          pts.forEachIndexed { idx, wp ->
            val ptPx = Offset(wp.x * cellPx, wp.y * cellPx)
            val isEnd = idx == 0 || idx == pts.lastIndex
            if (isEnd) {
              drawCircle(surfaceBg, radius = endR, center = ptPx)
              drawCircle(accentColor, radius = endR * 0.65f, center = ptPx)
            } else {
              drawCircle(accentColor.copy(alpha = 0.22f), radius = bendR * 1.45f, center = ptPx)
              drawCircle(surfaceBg, radius = bendR, center = ptPx)
              drawCircle(accentColor, radius = bendR, center = ptPx, style = Stroke(width = 2.2f))
              drawCircle(accentColor, radius = bendR * 0.36f, center = ptPx)
            }
          }
        }

        // Directional current particles (true pin current + voltage polarity)
        val shouldShowFlow =
          isSimActive &&
            (overlayMode == ElectricalOverlayMode.CURRENT ||
              (preferences.animateCurrentFlow && simulation.status == SimulationStatus.RUNNING))
        if (shouldShowFlow) {
          val signedCurrent = computeWireSignedCurrent(wire, simulation)
          val currentMag = if (signedCurrent.isFinite()) abs(signedCurrent) else 0.0
          if (currentMag > 1e-6) {
            val speedScale = (1f + log10(currentMag * 1000.0 + 1.0).toFloat() * 0.65f).let { if (it.isFinite()) it else 1f }.coerceIn(0.6f, 2.8f)
            val particleColor =
              if (overlayMode == ElectricalOverlayMode.CURRENT) {
                if (currentMag > 0.15) WarningAmberColor else ActiveCurrentColor
              } else {
                ActiveCurrentColor
              }
            drawWireCurrentParticles(
              pts = pts,
              cellPx = cellPx,
              phase = animPhase,
              particleColor = particleColor,
              forwardDirection = signedCurrent >= 0.0,
              speedScale = speedScale,
              radiusScale = if (overlayMode == ElectricalOverlayMode.CURRENT) (0.9f + speedScale * 0.2f) else 1f,
            )
            if (overlayMode == ElectricalOverlayMode.CURRENT && zoom >= 0.65f) {
              val midPt = pts[pts.size / 2]
              drawSmallOverlayPill(
                text = UnitFormatter.formatSI(currentMag, "A", 1),
                center = Offset(midPt.x * cellPx, midPt.y * cellPx - cellPx * 0.45f),
                fg = particleColor,
                bg = surfaceBg.copy(alpha = 0.88f),
                textMeasurer = textMeasurer,
              )
            }
          }
        }

        // Voltage pill or Net label on wire midpoint
        if (isSimActive && overlayMode == ElectricalOverlayMode.VOLTAGE && netId != null && zoom >= 0.65f && labeledNetsDrawn.add(netId)) {
          val midPt = pts[pts.size / 2]
          val customNetName = netLabels[netId.toString()]
          val vTxt =
            if (customNetName != null) "$customNetName ${UnitFormatter.formatSI(netVoltage, "V", 2)}"
            else UnitFormatter.formatSI(netVoltage, "V", 2)
          drawSmallOverlayPill(
            text = vTxt,
            center = Offset(midPt.x * cellPx, midPt.y * cellPx - cellPx * 0.42f),
            fg = wireColor,
            bg = surfaceBg.copy(alpha = 0.9f),
            textMeasurer = textMeasurer,
          )
        }
      }

      // 3. Components + Power Heatmap Overlay + Overstress Badges
      for (comp in components) {
        val def = resolveDef(comp) ?: continue
        val isSelected = comp.id in selectedComponentIds
        val isLessonHighlight = comp.id in highlightedComponentIds
        val runtime = simulation.componentStates[comp.id]
        val stressRep = overstressSummary?.reportsByComponentId?.get(comp.id)

        translate(left = comp.x * cellPx, top = comp.y * cellPx) {
          // Power Heatmap Aura
          if (overlayMode == ElectricalOverlayMode.POWER && isSimActive && runtime != null) {
            val pw = runtime.powerWatts.takeIf { it.isFinite() } ?: 0.0
            if (abs(pw) > 1e-5 || runtime.blown) {
              val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
              val pad = 0.56f * cellPx
              val ratedMax = ComponentRatingsCatalog.ratingFor(comp)?.maxPowerWatts?.takeIf { it > 0.0 && it.isFinite() }
              val ratio =
                if (ratedMax != null) (abs(pw) / ratedMax).toFloat().coerceIn(0.12f, 1f)
                else (abs(pw) / maxAbsPower).toFloat().coerceIn(0.15f, 1f)
              val isOverRated = runtime.blown || (ratedMax != null && pw >= ratedMax) || (ratedMax == null && pw > 0.5)
              val heatColor =
                when {
                  runtime.blown -> ErrorRedColor
                  pw < -1e-4 -> SuccessGreenColor // Supplying power
                  isOverRated -> ErrorRedColor // Exceeding rated thermal limit
                  else -> WarningAmberColor.mixWith(ErrorRedColor, ratio)
                }
              drawRoundRect(
                color = heatColor.copy(alpha = (0.14f + 0.18f * ratio).coerceIn(0f, 1f)),
                topLeft = Offset(-bw * 0.5f * cellPx - pad, -bh * 0.5f * cellPx - pad),
                size = Size(bw * cellPx + pad * 2f, bh * cellPx + pad * 2f),
                cornerRadius = CornerRadius(cellPx * 0.3f),
              )
              drawRoundRect(
                color = heatColor.copy(alpha = 0.8f),
                topLeft = Offset(-bw * 0.5f * cellPx - pad, -bh * 0.5f * cellPx - pad),
                size = Size(bw * cellPx + pad * 2f, bh * cellPx + pad * 2f),
                cornerRadius = CornerRadius(cellPx * 0.3f),
                style = Stroke(width = if (isOverRated) 2.5f else 1.6f),
              )
            }
          }

          if (isLessonHighlight && !isSelected) {
            val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
            val pad = 0.52f * cellPx
            drawRoundRect(
              color = WarningAmberColor.copy(alpha = 0.14f),
              topLeft = Offset(-bw * 0.5f * cellPx - pad, -bh * 0.5f * cellPx - pad),
              size = Size(bw * cellPx + pad * 2f, bh * cellPx + pad * 2f),
              cornerRadius = CornerRadius(cellPx * 0.28f),
            )
            drawRoundRect(
              color = WarningAmberColor,
              topLeft = Offset(-bw * 0.5f * cellPx - pad, -bh * 0.5f * cellPx - pad),
              size = Size(bw * cellPx + pad * 2f, bh * cellPx + pad * 2f),
              cornerRadius = CornerRadius(cellPx * 0.28f),
              style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
            )
          }
          if (isSelected) {
            val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
            val pad = 0.42f * cellPx
            val left = -bw * 0.5f * cellPx - pad
            val top = -bh * 0.5f * cellPx - pad
            val rectW = bw * cellPx + pad * 2f
            val rectH = bh * cellPx + pad * 2f
            drawRoundRect(
              color = accentColor.copy(alpha = 0.08f),
              topLeft = Offset(left, top),
              size = Size(rectW, rectH),
              cornerRadius = CornerRadius(cellPx * 0.24f),
            )
            drawRoundRect(
              color = accentColor,
              topLeft = Offset(left, top),
              size = Size(rectW, rectH),
              cornerRadius = CornerRadius(cellPx * 0.24f),
              style = Stroke(width = 1.8f),
            )
            // Crisp CAD corner brackets
            val arm = (cellPx * 0.34f).coerceIn(6f, 12f)
            val right = left + rectW
            val bottom = top + rectH
            val bracketStroke = 2.4f
            // Top-left
            drawLine(accentColor, Offset(left, top + arm), Offset(left, top), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            drawLine(accentColor, Offset(left, top), Offset(left + arm, top), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            // Top-right
            drawLine(accentColor, Offset(right - arm, top), Offset(right, top), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            drawLine(accentColor, Offset(right, top), Offset(right, top + arm), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            // Bottom-left
            drawLine(accentColor, Offset(left, bottom - arm), Offset(left, bottom), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            drawLine(accentColor, Offset(left, bottom), Offset(left + arm, bottom), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            // Bottom-right
            drawLine(accentColor, Offset(right - arm, bottom), Offset(right, bottom), strokeWidth = bracketStroke, cap = StrokeCap.Round)
            drawLine(accentColor, Offset(right, bottom - arm), Offset(right, bottom), strokeWidth = bracketStroke, cap = StrokeCap.Round)
          }

          if (visualizationMode == VisualizationMode.REALISTIC && def.supportsRealisticMode) {
            with(RealisticComponentRenderer) {
              drawRealisticComponent(comp, def, cellPx, symbolStroke, accentColor, runtime, animPhase)
            }
          } else {
            with(SchematicSymbolRenderer) {
              drawSchematicComponent(comp, def, cellPx, symbolStroke, accentColor, runtime, animPhase)
            }
          }

          if (comp.typeId != "junction") {
            drawComponentTextOverlay(
              comp = comp,
              def = def,
              cellPx = cellPx,
              zoom = zoom,
              runtime = runtime,
              isSimActive = isSimActive,
              isSelected = isSelected,
              overlayMode = overlayMode,
              showLiveValues = preferences.showLiveValues,
              decimals = preferences.measurementDecimals,
              supPrefix = strings["canvas_sup_prefix"],
              regionLabel = runtime?.operatingRegion?.let { strings.operatingRegionLabel(it) }.orEmpty(),
              labelColor = labelColor,
              accentColor = accentColor,
              textMeasurer = textMeasurer,
            )
          }

          // Non-color-only overstress warning badge ("!" exceeding, "▲" approaching)
          if (stressRep != null && (stressRep.overallStatus == StressLevel.EXCEEDING || stressRep.overallStatus == StressLevel.APPROACHING)) {
            val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
            val isExceeding = stressRep.overallStatus == StressLevel.EXCEEDING
            val badgeColor = if (isExceeding) ErrorRedColor else WarningAmberColor
            val badgeCenter = Offset(bw * 0.5f * cellPx + cellPx * 0.16f, -bh * 0.5f * cellPx - cellPx * 0.16f)
            val badgeR = (cellPx * 0.30f).coerceIn(7f, 13f)
            drawCircle(badgeColor, radius = badgeR, center = badgeCenter)
            drawCircle(surfaceBg, radius = badgeR, center = badgeCenter, style = Stroke(width = 1.6f))
            val badgeTxt =
              textMeasurer.measure(
                text = if (isExceeding) "!" else "▲",
                style =
                  TextStyle(
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = (badgeR * 1.15f).coerceIn(7.5f, 12f).sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                  ),
              )
            drawText(
              badgeTxt,
              topLeft = Offset(badgeCenter.x - badgeTxt.size.width * 0.5f, badgeCenter.y - badgeTxt.size.height * 0.5f),
            )
          }
        }

        // 4. Terminals / Pins
        if (comp.typeId != "junction") {
          for (pin in def.pins) {
            val wp = GeometryHelper.pinWorldPosition(comp, pin)
            val isConnected = (comp.id to pin.id) in connectedTerminalSet
            val isConnectSrc =
              wireConnectSource != null &&
                wireConnectSource.componentId == comp.id &&
                wireConnectSource.pin.id == pin.id
            val isStepPinHighlight = (comp.id to pin.id) in highlightedPinPairs
            val pinCenter = Offset(wp.x * cellPx, wp.y * cellPx)
            val radius = (cellPx * 0.15f).coerceIn(3f, 6.5f)
            if (isConnectSrc) {
              drawCircle(accentColor.copy(alpha = 0.28f), radius = radius * 2.4f, center = pinCenter)
              drawCircle(accentColor, radius = radius * 1.2f, center = pinCenter)
            } else if (wireConnectSource != null) {
              drawCircle(SuccessGreenColor.copy(alpha = 0.18f), radius = radius * 2.0f, center = pinCenter)
              drawCircle(SuccessGreenColor, radius = radius * 1.05f, center = pinCenter, style = Stroke(width = 1.8f))
            } else if (isStepPinHighlight) {
              drawCircle(WarningAmberColor.copy(alpha = 0.25f), radius = radius * 2.3f, center = pinCenter)
              drawCircle(WarningAmberColor, radius = radius * 1.15f, center = pinCenter)
            } else if (isConnected) {
              drawCircle(SuccessGreenColor, radius = radius * 0.9f, center = pinCenter)
            } else {
              drawCircle(surfaceBg, radius = radius, center = pinCenter)
              drawCircle(WarningAmberColor.copy(alpha = 0.85f), radius = radius, center = pinCenter, style = Stroke(width = 1.6f))
            }
            if (preferences.showPinLabels && zoom >= 0.78f) {
              drawPinLabel(pin.name, pinCenter, cellPx, labelColor, textMeasurer)
            }
          }
        }
      }

      // 4b. Canvas Annotations
      val draggingAnnId = (activeGesture as? ActiveDragGesture.MovingAnnotation)?.takeIf { it.startedDrag }?.annotationId
      for (ann in annotations) {
        val isAnnSelected = ann.id == selectedAnnotationId || ann.id == draggingAnnId
        drawCanvasAnnotation(ann, cellPx, tokens.surfaceElevated, symbolStroke, accentColor, isAnnSelected, textMeasurer)
      }

      // 5. Active Wire Preview during drag
      val gesture = activeGesture
      if (gesture is ActiveDragGesture.DrawingWire) {
        val drawPinSnapRadius = maxOf(0.55f, with(density) { 24.dp.toPx() } / cellPx)
        val snapTarget = findNearestPin(gesture.currentWorld, components, maxRadius = drawPinSnapRadius, subcircuits = subcircuits)
        val endPt =
          if (snapTarget != null) {
            drawCircle(
              color = SuccessGreenColor.copy(alpha = 0.28f),
              radius = cellPx * 0.45f,
              center = Offset(snapTarget.x * cellPx, snapTarget.y * cellPx),
            )
            drawCircle(
              color = SuccessGreenColor,
              radius = cellPx * 0.22f,
              center = Offset(snapTarget.x * cellPx, snapTarget.y * cellPx),
              style = Stroke(width = 2f),
            )
            WirePoint(snapTarget.x, snapTarget.y)
          } else {
            WirePoint(gesture.currentWorld.x, gesture.currentWorld.y)
          }
        val startPt = WirePoint(gesture.fromPin.x, gesture.fromPin.y)
        val poly =
          if (preferences.wireRoutingStyle == WireRoutingStyle.DIRECT) {
            listOf(startPt, endPt)
          } else {
            GeometryHelper.computeWirePolyline(startPt, endPt, emptyList())
          }
        val previewPath = Path().apply {
          moveTo(poly.first().x * cellPx, poly.first().y * cellPx)
          for (p in poly.drop(1)) lineTo(p.x * cellPx, p.y * cellPx)
        }
        drawPath(
          previewPath,
          color = accentColor,
          style = Stroke(width = 2.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f)), cap = StrokeCap.Round),
        )
      }

      // 6. Box Selection Marquee
      if (gesture is ActiveDragGesture.BoxSelecting) {
        val minX = minOf(gesture.startWorld.x, gesture.currentWorld.x) * cellPx
        val minY = minOf(gesture.startWorld.y, gesture.currentWorld.y) * cellPx
        val w = abs(gesture.currentWorld.x - gesture.startWorld.x) * cellPx
        val h = abs(gesture.currentWorld.y - gesture.startWorld.y) * cellPx
        drawRect(accentColor.copy(alpha = 0.12f), Offset(minX, minY), Size(w, h))
        drawRect(accentColor, Offset(minX, minY), Size(w, h), style = Stroke(1.8f))
      }
    }
  }
}

private fun DrawScope.drawEngineeringGrid(
  size: Size,
  originX: Float,
  originY: Float,
  cellPx: Float,
  minorColor: Color,
  majorColor: Color,
  originCrossColor: Color,
) {
  if (cellPx < 6f) return
  val startCol = floor((-originX) / cellPx).toInt() - 1
  val endCol = floor((size.width - originX) / cellPx).toInt() + 1
  val startRow = floor((-originY) / cellPx).toInt() - 1
  val endRow = floor((size.height - originY) / cellPx).toInt() + 1

  // Minor grid lines (ultra-subtle), major grid every 5 units
  for (col in startCol..endCol) {
    val x = originX + col * cellPx
    val isMajor = col % 5 == 0
    if (isMajor || cellPx >= 14f) {
      drawLine(
        color = if (isMajor) majorColor else minorColor,
        start = Offset(x, 0f),
        end = Offset(x, size.height),
        strokeWidth = if (isMajor) 1.1f else 0.65f,
      )
    }
  }
  for (row in startRow..endRow) {
    val y = originY + row * cellPx
    val isMajor = row % 5 == 0
    if (isMajor || cellPx >= 14f) {
      drawLine(
        color = if (isMajor) majorColor else minorColor,
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = if (isMajor) 1.1f else 0.65f,
      )
    }
  }

  // Subtle origin marker (0,0)
  if (originX in 0f..size.width && originY in 0f..size.height) {
    val arm = 10f
    drawLine(originCrossColor, Offset(originX - arm, originY), Offset(originX + arm, originY), strokeWidth = 1.6f)
    drawLine(originCrossColor, Offset(originX, originY - arm), Offset(originX, originY + arm), strokeWidth = 1.6f)
  }
}

private fun isPointInAnnotationBounds(
  worldPos: Offset,
  ann: CanvasAnnotation,
  cellPx: Float,
  textMeasurer: TextMeasurer,
): Boolean {
  val safeCell = cellPx.coerceAtLeast(8f)
  val measured =
    textMeasurer.measure(
      text = ann.text,
      style = TextStyle(fontFamily = PlusJakartaSansFontFamily, fontSize = ann.fontSizeSp.sp, fontWeight = FontWeight.Medium),
    )
  val padH = 10f
  val padV = 6f
  val touchSlopPx = 8f
  val wPx = measured.size.width + padH * 2f + 6f + touchSlopPx * 2f
  val hPx = measured.size.height + padV * 2f + touchSlopPx * 2f
  val halfW = maxOf(wPx * 0.5f / safeCell, 0.55f)
  val halfH = maxOf(hPx * 0.5f / safeCell, 0.45f)
  return abs(worldPos.x - ann.x) <= halfW && abs(worldPos.y - ann.y) <= halfH
}

private fun voltageHeatmapColor(voltage: Double, maxAbsV: Double): Color {
  if (!voltage.isFinite() || !maxAbsV.isFinite()) return GroundColor
  val safeMax = maxAbsV.coerceAtLeast(1.0)
  // Compress dynamic range logarithmically when maxAbsV is high so low-voltage logic rails remain distinct from ground
  val norm =
    if (safeMax > 12.0) {
      val logFrac = (ln(1.0 + abs(voltage)) / ln(1.0 + safeMax)).toFloat().coerceIn(0f, 1f)
      if (voltage >= 0.0) logFrac else -logFrac
    } else {
      (voltage / safeMax).toFloat().coerceIn(-1f, 1f)
    }
  return when {
    abs(voltage) <= 0.05 || abs(norm) < 0.04f -> GroundColor
    norm > 0f -> {
      if (norm < 0.5f) GroundColor.mixWith(WarningAmberColor, (norm * 2f).coerceIn(0f, 1f))
      else WarningAmberColor.mixWith(PositiveRailColor, ((norm - 0.5f) * 2f).coerceIn(0f, 1f))
    }
    else -> GroundColor.mixWith(NegativeRailColor, (-norm).coerceIn(0f, 1f))
  }
}

private fun computeWireSignedCurrent(wire: Wire, sim: SimulationSnapshot): Double {
  val p1 = sim.pinStates[wire.fromComponentId to wire.fromPinId]
  val p2 = sim.pinStates[wire.toComponentId to wire.toPinId]
  if (p1 != null && p1.currentIntoPin.isFinite() && abs(p1.currentIntoPin) > 1e-7) {
    // Current leaving fromPin into wire is -currentIntoPin
    return -p1.currentIntoPin
  }
  if (p2 != null && p2.currentIntoPin.isFinite() && abs(p2.currentIntoPin) > 1e-7) {
    return p2.currentIntoPin
  }
  return 0.0
}

private fun DrawScope.drawWireCurrentParticles(
  pts: List<WirePoint>,
  cellPx: Float,
  phase: Float,
  particleColor: Color,
  forwardDirection: Boolean = true,
  speedScale: Float = 1f,
  radiusScale: Float = 1f,
) {
  val stepWorld = 2.0f
  val effPhase = ((phase * speedScale) % 1f).let { if (forwardDirection) it else 1f - it }
  val radius = ((cellPx * 0.12f) * radiusScale).coerceIn(2.2f, 5.4f)
  for (i in 0 until pts.size - 1) {
    val a = pts[i]
    val b = pts[i + 1]
    val len = hypot(b.x - a.x, b.y - a.y)
    if (len < 0.2f) continue
    var t = (effPhase * stepWorld) % len
    while (t < len) {
      val frac = t / len
      val px = (a.x + (b.x - a.x) * frac) * cellPx
      val py = (a.y + (b.y - a.y) * frac) * cellPx
      drawCircle(particleColor.copy(alpha = 0.28f), radius = radius * 1.55f, center = Offset(px, py))
      drawCircle(particleColor, radius = radius, center = Offset(px, py))
      t += stepWorld
    }
  }
}

private fun DrawScope.drawSmallOverlayPill(
  text: String,
  center: Offset,
  fg: Color,
  bg: Color,
  textMeasurer: TextMeasurer,
) {
  val measured =
    textMeasurer.measure(
      text = text,
      style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = fg),
    )
  val padX = 5f
  val padY = 2f
  val w = measured.size.width + padX * 2f
  val h = measured.size.height + padY * 2f
  val tl = Offset(center.x - w * 0.5f, center.y - h * 0.5f)
  drawRoundRect(color = bg, topLeft = tl, size = Size(w, h), cornerRadius = CornerRadius(4f))
  drawRoundRect(color = fg.copy(alpha = 0.45f), topLeft = tl, size = Size(w, h), cornerRadius = CornerRadius(4f), style = Stroke(1f))
  drawText(measured, topLeft = Offset(tl.x + padX, tl.y + padY))
}

private fun DrawScope.drawCanvasAnnotation(
  ann: CanvasAnnotation,
  cellPx: Float,
  cardBg: Color,
  textColor: Color,
  selectionAccent: Color,
  isSelected: Boolean,
  textMeasurer: TextMeasurer,
) {
  val accent = noteTagColor(ann.colorTag)
  val measured =
    textMeasurer.measure(
      text = ann.text,
      style = TextStyle(fontFamily = PlusJakartaSansFontFamily, fontSize = ann.fontSizeSp.sp, fontWeight = FontWeight.Medium, color = textColor),
    )
  val padH = 10f
  val padV = 6f
  val w = measured.size.width + padH * 2f + 6f
  val h = measured.size.height + padV * 2f
  val tl = Offset(ann.x * cellPx - w * 0.5f, ann.y * cellPx - h * 0.5f)
  if (isSelected) {
    drawRoundRect(
      color = selectionAccent.copy(alpha = 0.24f),
      topLeft = Offset(tl.x - 4f, tl.y - 4f),
      size = Size(w + 8f, h + 8f),
      cornerRadius = CornerRadius(9f),
      style = Stroke(width = 2.4f),
    )
  }
  drawRoundRect(color = cardBg.copy(alpha = 0.94f), topLeft = tl, size = Size(w, h), cornerRadius = CornerRadius(7f))
  drawRoundRect(
    color = if (isSelected) selectionAccent else accent.copy(alpha = 0.65f),
    topLeft = tl,
    size = Size(w, h),
    cornerRadius = CornerRadius(7f),
    style = Stroke(if (isSelected) 1.8f else 1.3f),
  )
  drawRoundRect(color = accent, topLeft = tl, size = Size(4f, h), cornerRadius = CornerRadius(2f))
  drawText(measured, topLeft = Offset(tl.x + padH + 4f, tl.y + padV))
}

private fun DrawScope.drawComponentTextOverlay(
  comp: PlacedComponent,
  def: com.example.model.ComponentDefinition,
  cellPx: Float,
  zoom: Float,
  runtime: com.example.model.ComponentRuntimeState?,
  isSimActive: Boolean,
  isSelected: Boolean,
  overlayMode: ElectricalOverlayMode,
  showLiveValues: Boolean,
  decimals: Int,
  supPrefix: String,
  regionLabel: String,
  labelColor: Color,
  accentColor: Color,
  textMeasurer: TextMeasurer,
) {
  if (zoom < 0.45f) return
  val (_, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
  val fontSize = (10f * zoom).coerceIn(8f, 12.5f).sp
  val dec = decimals.coerceIn(1, 3)

  val valueTag =
    when {
      isSimActive && overlayMode == ElectricalOverlayMode.POWER && runtime != null -> {
        val dir = if (runtime.powerWatts < -1e-4) supPrefix else ""
        "$dir${UnitFormatter.formatSI(abs(runtime.powerWatts), "W", dec)}"
      }
      isSimActive && showLiveValues && runtime?.meterReading?.isNotBlank() == true -> runtime.meterReading
      comp.typeId in setOf("custom_subcircuit_2pin", "custom_subcircuit_3pin") && comp.annotation.isNotBlank() -> comp.annotation
      comp.typeId == "resistor" -> UnitFormatter.formatSI(UnitFormatter.getDouble(def, comp.params, "resistance"), "Ω", dec)
      comp.typeId in setOf("capacitor", "capacitor_electrolytic", "capacitor_ceramic", "capacitor_film") ->
        UnitFormatter.formatSI(UnitFormatter.getDouble(def, comp.params, "capacitance"), "F", dec)
      comp.typeId == "inductor" -> UnitFormatter.formatSI(UnitFormatter.getDouble(def, comp.params, "inductance"), "H", dec)
      comp.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "power_rail") ->
        UnitFormatter.formatSI(UnitFormatter.getDouble(def, comp.params, "voltage"), "V", dec)
      comp.typeId == "ac_voltage_source" ->
        "${UnitFormatter.formatSI(UnitFormatter.getDouble(def, comp.params, "amplitude"), "V", dec)} ${UnitFormatter.formatSI(UnitFormatter.getDouble(def, comp.params, "frequency"), "Hz", dec)}"
      else -> ""
    }

  val extraSelectedInfo =
    if (isSelected && isSimActive && runtime != null) {
      buildList {
        if (regionLabel.isNotBlank()) add(regionLabel)
        if (runtime.storedEnergyJoules > 1e-10) add("E=${UnitFormatter.formatSI(runtime.storedEnergyJoules, "J", 2)}")
      }.joinToString(" • ")
    } else ""

  val topText =
    listOfNotNull(
      if (valueTag.isNotEmpty()) "${comp.label} · $valueTag" else comp.label,
      extraSelectedInfo.takeIf { it.isNotEmpty() },
    ).joinToString(" | ")

  val measured =
    textMeasurer.measure(
      text = topText,
      style =
        TextStyle(
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = fontSize,
          fontWeight = FontWeight.Medium,
          color = if (isSimActive && runtime?.meterReading?.isNotBlank() == true) accentColor else labelColor,
        ),
    )
  val ty = -(bh * 0.5f * cellPx) - measured.size.height - 4f
  val tx = -measured.size.width * 0.5f
  if (ty.isFinite() && tx.isFinite()) {
    drawText(measured, topLeft = Offset(tx, ty))
  }
}

private fun DrawScope.drawPinLabel(
  text: String,
  pinPos: Offset,
  cellPx: Float,
  color: Color,
  textMeasurer: TextMeasurer,
) {
  if (text.isBlank()) return
  val measured =
    textMeasurer.measure(
      text = text,
      style = TextStyle(fontFamily = PlusJakartaSansFontFamily, fontSize = 8.5.sp, color = color.copy(alpha = 0.80f)),
    )
  drawText(measured, topLeft = Offset(pinPos.x + cellPx * 0.22f, pinPos.y - measured.size.height * 0.9f))
}

private fun findNearestPin(
  worldPos: Offset,
  components: List<PlacedComponent>,
  maxRadius: Float,
  subcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
): WorldPinPosition? {
  var best: WorldPinPosition? = null
  var bestDist = maxRadius
  for (c in components) {
    val def = ComponentCatalog.resolve(c, subcircuits) ?: continue
    for (p in def.pins) {
      val wp = GeometryHelper.pinWorldPosition(c, p)
      val d = hypot(worldPos.x - wp.x, worldPos.y - wp.y)
      if (d < bestDist) {
        bestDist = d
        best = wp
      }
    }
  }
  return best
}

private fun findHitComponent(
  worldPos: Offset,
  components: List<PlacedComponent>,
  subcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
): PlacedComponent? {
  return components.lastOrNull { comp ->
    val def = ComponentCatalog.resolve(comp, subcircuits) ?: return@lastOrNull false
    val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
    val hw = maxOf(bw * 0.5f + 0.1f, 0.72f)
    val hh = maxOf(bh * 0.5f + 0.1f, 0.72f)
    abs(worldPos.x - comp.x) <= hw && abs(worldPos.y - comp.y) <= hh
  }
}

private fun isInsideComponentCore(
  worldPos: Offset,
  comp: PlacedComponent,
  subcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
): Boolean {
  val def = ComponentCatalog.resolve(comp, subcircuits) ?: return false
  val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
  val hw = (bw * 0.5f - 0.3f).coerceAtLeast(0.4f)
  val hh = (bh * 0.5f - 0.25f).coerceAtLeast(0.4f)
  return abs(worldPos.x - comp.x) <= hw && abs(worldPos.y - comp.y) <= hh
}

private fun findNearestCornerIndex(
  worldPos: Offset,
  poly: List<WirePoint>,
  maxRadius: Float,
): Int? {
  var bestIdx: Int? = null
  var bestD = maxRadius
  for (i in 1 until poly.lastIndex) {
    val d = hypot(worldPos.x - poly[i].x, worldPos.y - poly[i].y)
    if (d < bestD) {
      bestD = d
      bestIdx = i
    }
  }
  return bestIdx
}

private fun findNearestMidpointSegIndex(
  worldPos: Offset,
  poly: List<WirePoint>,
  maxRadius: Float,
): Int? {
  var bestIdx: Int? = null
  var bestD = maxRadius
  for (i in 0 until poly.lastIndex) {
    val a = poly[i]
    val b = poly[i + 1]
    if (hypot(b.x - a.x, b.y - a.y) < 1.2f) continue
    val mx = (a.x + b.x) * 0.5f
    val my = (a.y + b.y) * 0.5f
    val d = hypot(worldPos.x - mx, worldPos.y - my)
    if (d < bestD) {
      bestD = d
      bestIdx = i
    }
  }
  return bestIdx
}

private fun findNearestWire(
  worldPos: Offset,
  wires: List<Wire>,
  routedPolys: Map<String, List<WirePoint>>,
  componentsById: Map<String, PlacedComponent>,
  maxDist: Float,
  cycleFromWireId: String? = null,
  subcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
): Wire? {
  val resolveComp: (PlacedComponent) -> com.example.model.ComponentDefinition? = {
    ComponentCatalog.resolve(it, subcircuits)
  }
  val hits =
    wires.mapNotNull { w ->
      val poly = routedPolys[w.id] ?: GeometryHelper.wirePointsFor(w, componentsById, ComponentCatalog::find, resolveComp) ?: return@mapNotNull null
      val d = GeometryHelper.distanceToPolyline(worldPos.x, worldPos.y, poly)
      if (d < maxDist) w to d else null
    }.sortedBy { it.second }
  if (hits.isEmpty()) return null
  if (cycleFromWireId != null && hits.size > 1 && hits.first().first.id == cycleFromWireId) {
    val second = hits[1]
    if (second.second <= maxDist * 0.9f) {
      return second.first
    }
  }
  return hits.first().first
}

private fun noteTagColor(tag: String): Color =
  when (tag.lowercase()) {
    "amber", "yellow" -> WarningAmberColor
    "blue" -> Color(0xFF58A6FF)
    "green" -> Color(0xFF3FB950)
    "red" -> Color(0xFFF85149)
    "slate", "black" -> Color(0xFF6E7681)
    else -> WarningAmberColor
  }

private fun parseWireTagColor(tag: String, fallback: Color): Color =
  when (tag.lowercase()) {
    "red" -> Color(0xFFF85149)
    "black" -> Color(0xFF6E7681)
    "blue" -> Color(0xFF58A6FF)
    "green" -> Color(0xFF3FB950)
    "yellow" -> Color(0xFFD29922)
    else -> fallback
  }
