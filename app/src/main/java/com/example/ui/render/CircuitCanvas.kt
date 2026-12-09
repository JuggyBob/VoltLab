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
import com.example.catalog.GeometryHelper
import com.example.catalog.WorldPinPosition
import com.example.i18n.LocalStrings
import com.example.model.CanvasAnnotation
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.model.WireRoutingStyle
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
import kotlin.math.log10
import kotlin.math.max

enum class EditorTool {
  INTERACT,
  BOX_SELECT,
}

private sealed interface ActiveDragGesture {
  data class Panning(val startedOnEmpty: Boolean) : ActiveDragGesture
  data class MovingComponents(val startWorld: Offset, val initialPositions: Map<String, Pair<Float, Float>>) : ActiveDragGesture
  data class DrawingWire(val fromPin: WorldPinPosition, val currentWorld: Offset) : ActiveDragGesture
  data class BoxSelecting(val startWorld: Offset, val currentWorld: Offset) : ActiveDragGesture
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
  autoFitKey: String? = null,
  onAutoFitViewport: ((Float, Float, Float) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val density = LocalDensity.current
  val baseCellPx = with(density) { preferences.gridSpacingDp.dp.toPx() }
  val textMeasurer = rememberTextMeasurer()

  val isAnimatingFlow =
    (simulation.status == SimulationStatus.RUNNING || overlayMode == ElectricalOverlayMode.CURRENT) &&
      (preferences.animateCurrentFlow || overlayMode == ElectricalOverlayMode.CURRENT)
  val animPhase =
    if (isAnimatingFlow) {
      val inf = rememberInfiniteTransition(label = "circuit_anim")
      val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "current_phase",
      )
      phase
    } else {
      0f
    }

  var activeGesture by remember { mutableStateOf<ActiveDragGesture?>(null) }
  var canvasSize by remember { mutableStateOf(Size.Zero) }
  var lastAutoFittedKey by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(autoFitKey, canvasSize.width, canvasSize.height, baseCellPx) {
    if (autoFitKey != null &&
      onAutoFitViewport != null &&
      canvasSize.width > 0f &&
      canvasSize.height > 0f &&
      lastAutoFittedKey != autoFitKey
    ) {
      lastAutoFittedKey = autoFitKey
      onAutoFitViewport(canvasSize.width, canvasSize.height, baseCellPx)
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
      max(1.0, simulation.nodeVoltages.values.maxOfOrNull { abs(it) } ?: 5.0)
    }
  val maxAbsPower =
    remember(simulation.componentStates) {
      max(0.05, simulation.componentStates.values.maxOfOrNull { abs(it.powerWatts) } ?: 0.25)
    }
  val routedWirePolys =
    remember(wires, components, preferences.wireRoutingStyle) {
      val sharedCounts = mutableMapOf<Pair<String, String>, Int>()
      wires.associate { w ->
        val pts =
          if (preferences.wireRoutingStyle == WireRoutingStyle.DIRECT && w.waypoints.isEmpty()) {
            val base = GeometryHelper.wirePointsFor(w, componentsById, ComponentCatalog::find)
            if (base != null && base.size >= 2) listOf(base.first(), base.last()) else base
          } else {
            val key = w.fromComponentId to w.fromPinId
            val laneIdx = sharedCounts[key] ?: 0
            sharedCounts[key] = laneIdx + 1
            val laneOffset = if (laneIdx == 0) 0f else ((laneIdx + 1) / 2) * 0.28f * (if (laneIdx % 2 == 1) 1f else -1f)
            GeometryHelper.routedWirePointsFor(w, componentsById, components, ComponentCatalog::find, laneOffset)
          }
        w.id to pts
      }
    }

  fun screenToWorld(screenPos: Offset, size: Size, pan: Offset, z: Float): Offset {
    val cell = baseCellPx * z
    val originX = size.width * 0.5f + pan.x
    val originY = size.height * 0.5f + pan.y
    return Offset((screenPos.x - originX) / cell, (screenPos.y - originY) / cell)
  }

  var lastTapTime by remember { mutableStateOf(0L) }
  var lastTapCompId by remember { mutableStateOf<String?>(null) }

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

              val currPan = latestPan
              val currZoom = latestZoom
              val worldStart = screenToWorld(startPos, canvasSize, currPan, currZoom)
              val comps = latestComponents
              val compMap = comps.associateBy { it.id }

              val hitPin = findNearestPin(worldStart, comps, maxRadius = 0.85f)
              val hitComp = if (hitPin == null) findHitComponent(worldStart, comps) else null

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
                  hitPin != null && latestConnectSource != null -> null
                  hitPin != null -> ActiveDragGesture.DrawingWire(hitPin, worldStart)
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
                  activeGesture = null
                  val zoomChange = event.calculateZoom()
                  val panChange = event.calculatePan()
                  val centroid = event.calculateCentroid(useCurrent = true)
                  val newZoom = (latestZoom * zoomChange).coerceIn(0.35f, 3.2f)
                  val oldCenter = Offset(canvasSize.width * 0.5f + latestPan.x, canvasSize.height * 0.5f + latestPan.y)
                  val scaleFactor = newZoom / latestZoom
                  val newOrigin = centroid - (centroid - oldCenter) * scaleFactor + panChange
                  val newPan = Offset(newOrigin.x - canvasSize.width * 0.5f, newOrigin.y - canvasSize.height * 0.5f)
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
                  val currWorld = screenToWorld(pos, canvasSize, latestPan, latestZoom)
                  when (val g = localDrag) {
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
                    is ActiveDragGesture.BoxSelecting -> {
                      val updated = g.copy(currentWorld = currWorld)
                      localDrag = updated
                      activeGesture = updated
                    }
                    is ActiveDragGesture.Panning -> {
                      if (totalDragDist > 6f) {
                        onPanZoomChange(latestPan + delta, latestZoom)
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
                    is ActiveDragGesture.DrawingWire -> {
                      if (!isTap) {
                        val targetPin =
                          findNearestPin(g.currentWorld, latestComponents, maxRadius = 0.95f)
                            ?.takeIf { !(it.componentId == g.fromPin.componentId && it.pin.id == g.fromPin.pin.id) }
                        if (targetPin != null) {
                          onCreateWire(g.fromPin.componentId, g.fromPin.pin.id, targetPin.componentId, targetPin.pin.id)
                        } else {
                          val hitWire = findNearestWire(g.currentWorld, latestWires, compMap, maxDist = 0.75f)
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
                        onSelectComponents(setOf(g.fromPin.componentId), null)
                      }
                    }
                    is ActiveDragGesture.MovingComponents -> {
                      if (movingStarted) {
                        onCommitComponentMove()
                      } else if (isTap && hitComp != null) {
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
                    is ActiveDragGesture.BoxSelecting -> {
                      val minX = minOf(g.startWorld.x, g.currentWorld.x)
                      val maxX = maxOf(g.startWorld.x, g.currentWorld.x)
                      val minY = minOf(g.startWorld.y, g.currentWorld.y)
                      val maxY = maxOf(g.startWorld.y, g.currentWorld.y)
                      val inside =
                        latestComponents
                          .filter { it.x in minX..maxX && it.y in minY..maxY }
                          .map { it.id }
                          .toSet()
                      onBoxSelectComplete(inside)
                    }
                    is ActiveDragGesture.Panning -> {
                      if (isTap) {
                        val hitAnn =
                          latestAnnotations.lastOrNull { ann ->
                            abs(worldStart.x - ann.x) <= 2.6f && abs(worldStart.y - ann.y) <= 1.0f
                          }
                        if (hitAnn != null && onTapAnnotation != null) {
                          onTapAnnotation(hitAnn)
                        } else {
                          val hitWire = findNearestWire(worldStart, latestWires, compMap, maxDist = 0.6f)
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
    val cellPx = baseCellPx * zoom
    val originX = size.width * 0.5f + panOffsetPx.x
    val originY = size.height * 0.5f + panOffsetPx.y

    // 1. Subtle Engineering Grid + Origin Crosshair
    if (preferences.showGrid) {
      drawEngineeringGrid(size, originX, originY, cellPx, gridMinorColor, gridMajorColor, originCrossColor)
    }

    translate(left = originX, top = originY) {
      val isSimActive =
        simulation.status == SimulationStatus.RUNNING ||
          simulation.status == SimulationStatus.PAUSED ||
          simulation.nodeVoltages.isNotEmpty()

      // 2. Wires with voltage gradient, directional current particles, and net labels
      val labeledNetsDrawn = mutableSetOf<Int>()
      for (wire in wires) {
        val pts = routedWirePolys[wire.id] ?: GeometryHelper.wirePointsFor(wire, componentsById, ComponentCatalog::find) ?: continue
        if (pts.size < 2) continue
        val isSelected = wire.id == selectedWireId
        val netId = simulation.netByTerminal[wire.fromComponentId to wire.fromPinId]
        val netVoltage = netId?.let { simulation.nodeVoltages[it] } ?: 0.0
        val wireColor =
          when {
            isSelected -> accentColor
            overlayMode == ElectricalOverlayMode.VOLTAGE && isSimActive ->
              voltageHeatmapColor(netVoltage, maxAbsVoltage)
            wire.colorTag != "auto" -> parseWireTagColor(wire.colorTag, accentColor)
            isSimActive && netId == 0 -> GroundColor
            isSimActive && netVoltage > 0.4 -> PositiveRailColor.copy(alpha = 0.88f)
            isSimActive && netVoltage < -0.4 -> NegativeRailColor.copy(alpha = 0.88f)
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
        if (isSelected) {
          val endR = (wireStrokeW * 1.15f).coerceIn(3.5f, 6.5f)
          pts.forEachIndexed { idx, wp ->
            val ptPx = Offset(wp.x * cellPx, wp.y * cellPx)
            val isEnd = idx == 0 || idx == pts.lastIndex
            drawCircle(surfaceBg, radius = if (isEnd) endR else endR * 0.85f, center = ptPx)
            drawCircle(accentColor, radius = if (isEnd) endR * 0.65f else endR * 0.5f, center = ptPx)
          }
        }

        // Directional current particles (true pin current + voltage polarity)
        val shouldShowFlow =
          isSimActive &&
            (overlayMode == ElectricalOverlayMode.CURRENT ||
              (preferences.animateCurrentFlow && simulation.status == SimulationStatus.RUNNING))
        if (shouldShowFlow) {
          val signedCurrent = computeWireSignedCurrent(wire, simulation)
          val currentMag = abs(signedCurrent)
          if (currentMag > 1e-6) {
            val speedScale = (1f + log10(currentMag * 1000.0 + 1.0).toFloat() * 0.65f).coerceIn(0.6f, 2.8f)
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

      // 3. Components + Power Heatmap Overlay
      for (comp in components) {
        val def = ComponentCatalog.find(comp.typeId) ?: continue
        val isSelected = comp.id in selectedComponentIds
        val isLessonHighlight = comp.id in highlightedComponentIds
        val runtime = simulation.componentStates[comp.id]

        translate(left = comp.x * cellPx, top = comp.y * cellPx) {
          // Power Heatmap Aura
          if (overlayMode == ElectricalOverlayMode.POWER && isSimActive && runtime != null) {
            val pw = runtime.powerWatts
            if (abs(pw) > 1e-5 || runtime.blown) {
              val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
              val pad = 0.56f * cellPx
              val ratio = (abs(pw) / maxAbsPower).toFloat().coerceIn(0.15f, 1f)
              val heatColor =
                when {
                  runtime.blown -> ErrorRedColor
                  pw < -1e-4 -> SuccessGreenColor // Supplying power
                  pw > 0.5 -> ErrorRedColor // High thermal dissipation
                  else -> WarningAmberColor.mixWith(ErrorRedColor, ratio)
                }
              drawRoundRect(
                color = heatColor.copy(alpha = 0.14f + 0.18f * ratio),
                topLeft = Offset(-bw * 0.5f * cellPx - pad, -bh * 0.5f * cellPx - pad),
                size = Size(bw * cellPx + pad * 2f, bh * cellPx + pad * 2f),
                cornerRadius = CornerRadius(cellPx * 0.3f),
              )
              drawRoundRect(
                color = heatColor.copy(alpha = 0.8f),
                topLeft = Offset(-bw * 0.5f * cellPx - pad, -bh * 0.5f * cellPx - pad),
                size = Size(bw * cellPx + pad * 2f, bh * cellPx + pad * 2f),
                cornerRadius = CornerRadius(cellPx * 0.3f),
                style = Stroke(width = if (pw > 0.5 || runtime.blown) 2.5f else 1.6f),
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
      for (ann in annotations) {
        drawCanvasAnnotation(ann, cellPx, tokens.surfaceElevated, symbolStroke, textMeasurer)
      }

      // 5. Active Wire Preview during drag
      val gesture = activeGesture
      if (gesture is ActiveDragGesture.DrawingWire) {
        val snapTarget = findNearestPin(gesture.currentWorld, components, maxRadius = 0.95f)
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
        val poly =
          GeometryHelper.computeWirePolyline(
            WirePoint(gesture.fromPin.x, gesture.fromPin.y),
            endPt,
            emptyList(),
          )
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

private fun voltageHeatmapColor(voltage: Double, maxAbsV: Double): Color {
  val norm = (voltage / maxAbsV.coerceAtLeast(1.0)).toFloat().coerceIn(-1f, 1f)
  return when {
    abs(norm) < 0.04f -> GroundColor
    norm > 0f -> {
      if (norm < 0.5f) GroundColor.mixWith(WarningAmberColor, norm * 2f)
      else WarningAmberColor.mixWith(PositiveRailColor, (norm - 0.5f) * 2f)
    }
    else -> GroundColor.mixWith(NegativeRailColor, -norm)
  }
}

private fun computeWireSignedCurrent(wire: Wire, sim: SimulationSnapshot): Double {
  val p1 = sim.pinStates[wire.fromComponentId to wire.fromPinId]
  val p2 = sim.pinStates[wire.toComponentId to wire.toPinId]
  if (p1 != null && abs(p1.currentIntoPin) > 1e-7) {
    // Current leaving fromPin into wire is -currentIntoPin
    return -p1.currentIntoPin
  }
  if (p2 != null && abs(p2.currentIntoPin) > 1e-7) {
    return p2.currentIntoPin
  }
  val c1 = sim.componentStates[wire.fromComponentId]?.branchCurrentAmps ?: 0.0
  val c2 = sim.componentStates[wire.toComponentId]?.branchCurrentAmps ?: 0.0
  val mag = max(abs(c1), abs(c2))
  if (mag <= 1e-7) return 0.0
  val v1 = p1?.voltage ?: 0.0
  val v2 = p2?.voltage ?: 0.0
  return if (v1 >= v2) mag else -mag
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
  textMeasurer: TextMeasurer,
) {
  val accent = parseWireTagColor(ann.colorTag, WarningAmberColor)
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
  drawRoundRect(color = cardBg.copy(alpha = 0.94f), topLeft = tl, size = Size(w, h), cornerRadius = CornerRadius(7f))
  drawRoundRect(color = accent.copy(alpha = 0.6f), topLeft = tl, size = Size(w, h), cornerRadius = CornerRadius(7f), style = Stroke(1.3f))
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
): WorldPinPosition? {
  var best: WorldPinPosition? = null
  var bestDist = maxRadius
  for (c in components) {
    val def = ComponentCatalog.find(c.typeId) ?: continue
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

private fun findHitComponent(worldPos: Offset, components: List<PlacedComponent>): PlacedComponent? {
  return components.lastOrNull { comp ->
    val def = ComponentCatalog.find(comp.typeId) ?: return@lastOrNull false
    val (bw, bh) = GeometryHelper.rotatedBounds(def, comp.rotationDeg)
    val hw = maxOf(bw * 0.5f, 0.9f)
    val hh = maxOf(bh * 0.5f, 0.9f)
    abs(worldPos.x - comp.x) <= hw && abs(worldPos.y - comp.y) <= hh
  }
}

private fun findNearestWire(
  worldPos: Offset,
  wires: List<Wire>,
  componentsById: Map<String, PlacedComponent>,
  maxDist: Float,
): Wire? {
  var best: Wire? = null
  var bestD = maxDist
  for (w in wires) {
    val poly = GeometryHelper.wirePointsFor(w, componentsById, ComponentCatalog::find) ?: continue
    val d = GeometryHelper.distanceToPolyline(worldPos.x, worldPos.y, poly)
    if (d < bestD) {
      bestD = d
      best = w
    }
  }
  return best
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
