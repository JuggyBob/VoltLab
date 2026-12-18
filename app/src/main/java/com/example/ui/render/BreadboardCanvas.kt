package com.example.ui.render

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.breadboard.BreadboardEngine
import com.example.breadboard.BreadboardWiringGuide
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalStrings
import com.example.model.BreadboardJumperWire
import com.example.model.BreadboardLayoutState
import com.example.model.CircuitProject
import com.example.model.ElectricalOverlayMode
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.StressLevel
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.GroundColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NegativeRailColor
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.mixWith
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

private data class BbHitHole(
  val holeId: String,
  val stripId: String,
  val centerWorld: Offset,
)

private val OffsetSaver =
  listSaver<Offset, Float>(
    save = { listOf(it.x, it.y) },
    restore = { list -> if (list.size >= 2) Offset(list[0], list[1]) else Offset.Zero },
  )

private val NullableStringPairSaver =
  listSaver<Pair<String, String>?, String>(
    save = { pair -> if (pair == null) emptyList() else listOf(pair.first, pair.second) },
    restore = { list -> if (list.size >= 2) list[0] to list[1] else null },
  )

private fun jumperControlWorld(
  p1World: Offset,
  p2World: Offset,
  spacing: Float,
  zoom: Float,
): Offset {
  val safeZoom = zoom.coerceAtLeast(0.1f)
  val liftWorld = maxOf(spacing * 1.15f, 18f / safeZoom)
  return Offset((p1World.x + p2World.x) * 0.5f, minOf(p1World.y, p2World.y) - liftWorld)
}

private val JUMPER_COLORS =
  listOf(
    "red" to Color(0xFFE53935),
    "blue" to Color(0xFF1E88E5),
    "green" to Color(0xFF43A047),
    "amber" to Color(0xFFFB8C00),
    "black" to Color(0xFF2B2D33),
  )

@Composable
fun BreadboardCanvas(
  project: CircuitProject,
  simulation: SimulationSnapshot,
  overstressSummary: CircuitOverstressSummary? = null,
  selectedComponentIds: Set<String> = emptySet(),
  highlightedIds: Set<String> = emptySet(),
  overlayMode: ElectricalOverlayMode = ElectricalOverlayMode.NONE,
  onSelectComponent: (String) -> Unit = {},
  onMoveBreadboardPin: (componentId: String, pinId: String, targetHoleId: String) -> Unit = { _, _, _ -> },
  onAddBreadboardJumper: (fromHole: String, toHole: String, colorTag: String) -> Unit = { _, _, _ -> },
  onRemoveBreadboardJumper: (jumperId: String) -> Unit = {},
  onResetBreadboardLayout: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  val measurer = rememberTextMeasurer()

  val layout: BreadboardLayoutState =
    remember(project, project.breadboardState) {
      BreadboardEngine.ensureSynchronizedLayout(project)
    }
  val stripShorts =
    remember(layout, project, s) {
      BreadboardEngine.detectStripShorts(layout, project, s)
    }

  val density = LocalDensity.current
  var panPx by rememberSaveable(project.id, stateSaver = OffsetSaver) { mutableStateOf(Offset.Zero) }
  var zoom by rememberSaveable(project.id) { mutableFloatStateOf(1.0f) }
  var selectedHoleId by rememberSaveable(project.id) { mutableStateOf<String?>(null) }
  var movingPin by rememberSaveable(project.id, stateSaver = NullableStringPairSaver) { mutableStateOf<Pair<String, String>?>(null) }
  var activeJumperColor by rememberSaveable(project.id) { mutableStateOf("blue") }
  var canvasSize by remember { mutableStateOf(IntSize.Zero) }
  var guideEnabled by rememberSaveable(project.id) { mutableStateOf(false) }
  var guideStepIndex by rememberSaveable(project.id) { mutableIntStateOf(0) }
  var guideShowAll by rememberSaveable(project.id) { mutableStateOf(false) }
  var completedStepCsv by rememberSaveable(project.id) { mutableStateOf("") }

  val wiringPlan =
    remember(project, layout, simulation, overstressSummary) {
      BreadboardWiringGuide.generate(project, layout, simulation, overstressSummary)
    }
  val activeGuideStep =
    if (guideEnabled && wiringPlan.steps.isNotEmpty()) {
      wiringPlan.steps[guideStepIndex.coerceIn(0, wiringPlan.steps.lastIndex)]
    } else null
  val completedStepSet =
    remember(completedStepCsv) {
      completedStepCsv.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }
  val effectiveHighlightedIds =
    remember(highlightedIds, activeGuideStep) {
      if (activeGuideStep == null) highlightedIds
      else highlightedIds + activeGuideStep.highlightComponentIds
    }

  // Build world-coordinate map of all breadboard holes (world unit ~ 1 hole spacing = 26f base)
  val cols = layout.columns.coerceIn(30, 63)
  val spacing = 26f
  val holes: List<BbHitHole> =
    remember(cols) {
      buildList {
        val halfSpan = (cols - 1) * 0.5f * spacing
        fun colX(col: Int) = (col - 1) * spacing - halfSpan
        for (c in 1..cols) {
          val x = colX(c)
          add(BbHitHole("TP$c", BreadboardEngine.stripIdForHole("TP$c", cols) ?: "RAIL_TOP_POS", Offset(x, -7.2f * spacing)))
          add(BbHitHole("TN$c", BreadboardEngine.stripIdForHole("TN$c", cols) ?: "RAIL_TOP_NEG", Offset(x, -6.2f * spacing)))
          BreadboardEngine.topRows.forEachIndexed { idx, row ->
            add(BbHitHole("$row$c", "T_$c", Offset(x, (-4.6f + idx) * spacing)))
          }
          BreadboardEngine.bottomRows.forEachIndexed { idx, row ->
            add(BbHitHole("$row$c", "B_$c", Offset(x, (0.6f + idx) * spacing)))
          }
          add(BbHitHole("BP$c", BreadboardEngine.stripIdForHole("BP$c", cols) ?: "RAIL_BOT_POS", Offset(x, 6.2f * spacing)))
          add(BbHitHole("BN$c", BreadboardEngine.stripIdForHole("BN$c", cols) ?: "RAIL_BOT_NEG", Offset(x, 7.2f * spacing)))
        }
      }
    }
  val holeById = remember(holes) { holes.associateBy { it.holeId } }

  // Map strips -> electrical net voltage if solved, plus conflicting-voltage strips if disagreement exists
  val (stripVoltages, conflictedVoltageStrips, maxAbsVoltage) =
    remember(layout, simulation, project.wires, cols) {
      val map = mutableMapOf<String, Double>()
      val conflicts = mutableSetOf<String>()
      val stripParent = mutableMapOf<String, String>()
      fun findS(s: String): String {
        var cur = stripParent.getOrPut(s) { s }
        while (stripParent[cur] != cur) cur = stripParent[cur] ?: cur
        return cur
      }
      for (j in layout.jumpers) {
        val s1 = BreadboardEngine.stripIdForHole(j.fromHole, cols) ?: continue
        val s2 = BreadboardEngine.stripIdForHole(j.toHole, cols) ?: continue
        val r1 = findS(s1)
        val r2 = findS(s2)
        if (r1 != r2) stripParent[r2] = r1
      }
      val rootVoltages = mutableMapOf<String, Double>()
      val conflictedRoots = mutableSetOf<String>()
      for ((cid, pl) in layout.placements) {
        for ((pid, hole) in pl.pinHoles) {
          val strip = BreadboardEngine.stripIdForHole(hole, cols) ?: continue
          val v = simulation.pinStates[cid to pid]?.voltage?.takeIf { it.isFinite() } ?: continue
          val prevStripV = map[strip]
          if (prevStripV != null && abs(prevStripV - v) > 0.05) {
            conflicts.add(strip)
          }
          map[strip] = v
          val root = findS(strip)
          val prevRootV = rootVoltages[root]
          if (prevRootV != null && abs(prevRootV - v) > 0.05) {
            conflictedRoots.add(root)
          }
          rootVoltages[root] = v
        }
      }
      for (h in holes) {
        val root = findS(h.stripId)
        if (root in conflictedRoots) conflicts.add(h.stripId)
        if (h.stripId !in map) {
          rootVoltages[root]?.let { map[h.stripId] = it }
        }
      }
      val maxV = max(1.0, map.values.filter { it.isFinite() }.maxOfOrNull { abs(it) } ?: 5.0)
      Triple(map, conflicts, maxV)
    }

  val activeHighlightStrip =
    remember(selectedHoleId, movingPin, layout, cols) {
      val h =
        selectedHoleId ?: movingPin?.let { (cid, pid) ->
          layout.placements[cid]?.pinHoles?.get(pid)
        }
      h?.let { BreadboardEngine.stripIdForHole(it, cols) }
    }

  val unplacedComponents =
    remember(project.components, layout, holeById) {
      project.components.filter { comp ->
        if (comp.typeId in setOf("ground", "junction", "breadboard_mini")) {
          false
        } else {
          val pl = layout.placements[comp.id]
          pl == null || pl.pinHoles.values.none { holeById[it] != null }
        }
      }
    }

  val latestLayout by rememberUpdatedState(layout)
  val latestHoles by rememberUpdatedState(holes)
  val latestHoleById by rememberUpdatedState(holeById)
  val latestCols by rememberUpdatedState(cols)
  val latestOnMovePin by rememberUpdatedState(onMoveBreadboardPin)
  val latestOnAddJumper by rememberUpdatedState(onAddBreadboardJumper)
  val latestOnRemoveJumper by rememberUpdatedState(onRemoveBreadboardJumper)
  val latestOnSelectComponent by rememberUpdatedState(onSelectComponent)
  val hitTargetPx = with(density) { 20.dp.toPx() }
  val latestHitTargetPx by rememberUpdatedState(hitTargetPx)

  val primaryColor = MaterialTheme.colorScheme.primary

  Box(modifier = modifier.fillMaxSize().background(tokens.canvasBg)) {
    // Interactive Breadboard Drawing + Touch Gestures
    Canvas(
      modifier =
        Modifier
          .fillMaxSize()
          .testTag("breadboard_canvas")
          .onSizeChanged { canvasSize = it }
          .pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zFactor, _ ->
              val oldZoom = zoom.coerceIn(0.45f, 3.0f)
              val newZoom = (oldZoom * zFactor).coerceIn(0.45f, 3.0f)
              val scaleFactor = newZoom / oldZoom
              val halfCanvas = Offset(size.width * 0.5f, size.height * 0.5f)
              val oldOrigin = halfCanvas + panPx
              val newOrigin = centroid - (centroid - oldOrigin) * scaleFactor + pan
              val rawPan = newOrigin - halfCanvas
              val curCols = latestCols
              val maxPanX = ((curCols + 4) * spacing * 0.5f * newZoom + size.width * 0.35f).coerceAtLeast(160f)
              val maxPanY = (10f * spacing * newZoom + size.height * 0.35f).coerceAtLeast(160f)
              panPx = Offset(rawPan.x.coerceIn(-maxPanX, maxPanX), rawPan.y.coerceIn(-maxPanY, maxPanY))
              zoom = newZoom
            }
          }
          .pointerInput(Unit) {
            detectTapGestures { tapOffset ->
              val currZoom = zoom.coerceIn(0.45f, 3.0f)
              val currLayout = latestLayout
              val currHoles = latestHoles
              val currHoleById = latestHoleById
              val center = Offset(size.width * 0.5f, size.height * 0.5f)
              val worldTap = (tapOffset - center - panPx) / currZoom

              // 1. Check if tapping a placed component pin to start moving lead
              val hitRadiusWorld = maxOf(13f, latestHitTargetPx / currZoom)
              var tappedPin: Pair<String, String>? = null
              var minPinDist = hitRadiusWorld
              for ((cid, pl) in currLayout.placements) {
                for ((pid, hole) in pl.pinHoles) {
                  val pos = currHoleById[hole]?.centerWorld ?: continue
                  val d = hypot(worldTap.x - pos.x, worldTap.y - pos.y)
                  if (d < minPinDist && movingPin == null && selectedHoleId == null) {
                    minPinDist = d
                    tappedPin = cid to pid
                  }
                }
              }

              // 2. Check hole hit
              val hitHole =
                currHoles.minByOrNull { hypot(worldTap.x - it.centerWorld.x, worldTap.y - it.centerWorld.y) }
                  ?.takeIf { hypot(worldTap.x - it.centerWorld.x, worldTap.y - it.centerWorld.y) <= hitRadiusWorld }

              if (movingPin != null && hitHole != null) {
                val (cid, pid) = movingPin!!
                latestOnMovePin(cid, pid, hitHole.holeId)
                movingPin = null
                selectedHoleId = null
                return@detectTapGestures
              }

              if (selectedHoleId != null && hitHole != null) {
                val src = selectedHoleId!!
                if (src != hitHole.holeId) {
                  latestOnAddJumper(src, hitHole.holeId, activeJumperColor)
                }
                selectedHoleId = null
                return@detectTapGestures
              }

              // 3. Check jumper midpoint tap to remove jumper (same arc lift math as drawJumperWire)
              val hitJumper =
                currLayout.jumpers.firstOrNull { j ->
                  val p1 = currHoleById[j.fromHole]?.centerWorld ?: return@firstOrNull false
                  val p2 = currHoleById[j.toHole]?.centerWorld ?: return@firstOrNull false
                  val ctrl = jumperControlWorld(p1, p2, spacing, currZoom)
                  val mid = Offset(0.25f * p1.x + 0.5f * ctrl.x + 0.25f * p2.x, 0.25f * p1.y + 0.5f * ctrl.y + 0.25f * p2.y)
                  hypot(worldTap.x - mid.x, worldTap.y - mid.y) <= (hitRadiusWorld * 1.15f)
                }
              if (hitJumper != null) {
                latestOnRemoveJumper(hitJumper.id)
                return@detectTapGestures
              }

              // 4. Start moving component pin if pin tapped when not already in jumper mode
              if (tappedPin != null) {
                movingPin = tappedPin
                latestOnSelectComponent(tappedPin.first)
                return@detectTapGestures
              }

              // 5. Select component body if tapped inside span
              val hitCompId =
                currLayout.placements.entries.firstOrNull { (_, pl) ->
                  val pts = pl.pinHoles.values.mapNotNull { currHoleById[it]?.centerWorld }
                  if (pts.isEmpty()) false
                  else {
                    val minX = pts.minOf { it.x } - 10f
                    val maxX = pts.maxOf { it.x } + 10f
                    val minY = pts.minOf { it.y } - 12f
                    val maxY = pts.maxOf { it.y } + 12f
                    worldTap.x in minX..maxX && worldTap.y in minY..maxY
                  }
                }?.key
              if (hitCompId != null) {
                latestOnSelectComponent(hitCompId)
                return@detectTapGestures
              }

              // 6. Start jumper from empty hole
              if (hitHole != null) {
                selectedHoleId = hitHole.holeId
              } else {
                movingPin = null
                selectedHoleId = null
              }
            }
          },
    ) {
      val center = Offset(size.width * 0.5f, size.height * 0.5f) + panPx
      val toScreen: (Offset) -> Offset = { w -> center + w * zoom }

      // Board outer body
      val boardLeft = (-(cols - 1) * 0.5f - 1.5f) * spacing
      val boardTop = -8.4f * spacing
      val boardW = (cols + 2f) * spacing
      val boardH = 16.8f * spacing
      val pTL = toScreen(Offset(boardLeft, boardTop))
      val boardSize = Size(boardW * zoom, boardH * zoom)

      val boardColor = if (tokens.isLight) Color(0xFFF6F4EE) else Color(0xFFE7E4DC)
      val boardBorder = if (tokens.isLight) Color(0xFFB8B3A6) else Color(0xFF6D6A62)

      // Drop shadow
      drawRoundRect(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = pTL + Offset(4f * zoom, 6f * zoom),
        size = boardSize,
        cornerRadius = CornerRadius(14f * zoom, 14f * zoom),
      )
      drawRoundRect(
        color = boardColor,
        topLeft = pTL,
        size = boardSize,
        cornerRadius = CornerRadius(14f * zoom, 14f * zoom),
      )
      drawRoundRect(
        color = boardBorder,
        topLeft = pTL,
        size = boardSize,
        cornerRadius = CornerRadius(14f * zoom, 14f * zoom),
        style = Stroke(width = 2f * zoom),
      )

      // Top & bottom rail stripes (+ red, - blue), broken cleanly after col 30 when cols > 30
      val railSegments =
        if (cols > 30) listOf(1 to 30, 31 to cols) else listOf(1 to cols)
      for ((segStart, segEnd) in railSegments) {
        val segLeftX = toScreen(Offset(((segStart - 1) - (cols - 1) * 0.5f) * spacing - spacing * 0.4f, 0f)).x
        val segRightX = toScreen(Offset(((segEnd - 1) - (cols - 1) * 0.5f) * spacing + spacing * 0.4f, 0f)).x
        drawLine(
          color = PositiveRailColor.copy(alpha = 0.78f),
          start = Offset(segLeftX, toScreen(Offset(0f, -7.7f * spacing)).y),
          end = Offset(segRightX, toScreen(Offset(0f, -7.7f * spacing)).y),
          strokeWidth = 2.4f * zoom,
        )
        drawLine(
          color = NegativeRailColor.copy(alpha = 0.78f),
          start = Offset(segLeftX, toScreen(Offset(0f, -5.7f * spacing)).y),
          end = Offset(segRightX, toScreen(Offset(0f, -5.7f * spacing)).y),
          strokeWidth = 2.4f * zoom,
        )
        drawLine(
          color = PositiveRailColor.copy(alpha = 0.78f),
          start = Offset(segLeftX, toScreen(Offset(0f, 5.7f * spacing)).y),
          end = Offset(segRightX, toScreen(Offset(0f, 5.7f * spacing)).y),
          strokeWidth = 2.4f * zoom,
        )
        drawLine(
          color = NegativeRailColor.copy(alpha = 0.78f),
          start = Offset(segLeftX, toScreen(Offset(0f, 7.7f * spacing)).y),
          end = Offset(segRightX, toScreen(Offset(0f, 7.7f * spacing)).y),
          strokeWidth = 2.4f * zoom,
        )
      }

      // Center DIP trench
      val trenchTopLeft = toScreen(Offset(boardLeft + spacing * 0.6f, -0.32f * spacing))
      drawRoundRect(
        color = Color(0xFFCAC5BA),
        topLeft = trenchTopLeft,
        size = Size((boardW - spacing * 1.2f) * zoom, 0.64f * spacing * zoom),
        cornerRadius = CornerRadius(4f * zoom, 4f * zoom),
      )

      // Strip highlight bars (active strip continuity + voltage map overlay + strip shorts!)
      val shortedStripIds = stripShorts.map { it.stripId }.toSet()
      val seenStrips = mutableSetOf<String>()
      for (h in holes) {
        if (!seenStrips.add(h.stripId)) continue
        val isHighlighted = h.stripId == activeHighlightStrip
        val isShorted = h.stripId in shortedStripIds || h.stripId in conflictedVoltageStrips
        val v = stripVoltages[h.stripId]
        val stripTint =
          when {
            isShorted -> ErrorRedColor.copy(alpha = 0.34f)
            isHighlighted -> SuccessGreenColor.copy(alpha = 0.28f)
            overlayMode == ElectricalOverlayMode.VOLTAGE && v != null && v.isFinite() -> {
              val norm = (abs(v) / maxAbsVoltage).toFloat().coerceIn(0f, 1f)
              when {
                abs(v) <= 0.15 -> GroundColor.copy(alpha = 0.18f)
                v > 0.0 -> GroundColor.mixWith(PositiveRailColor, (0.25f + 0.75f * norm).coerceIn(0f, 1f)).copy(alpha = 0.26f)
                else -> GroundColor.mixWith(NegativeRailColor, (0.25f + 0.75f * norm).coerceIn(0f, 1f)).copy(alpha = 0.26f)
              }
            }
            else -> null
          }
        if (stripTint != null) {
          val stripHoles = BreadboardEngine.allHolesInStrip(h.stripId, cols).mapNotNull { holeById[it] }
          if (stripHoles.isNotEmpty()) {
            val minX = stripHoles.minOf { it.centerWorld.x } - spacing * 0.36f
            val maxX = stripHoles.maxOf { it.centerWorld.x } + spacing * 0.36f
            val minY = stripHoles.minOf { it.centerWorld.y } - spacing * 0.36f
            val maxY = stripHoles.maxOf { it.centerWorld.y } + spacing * 0.36f
            drawRoundRect(
              color = stripTint,
              topLeft = toScreen(Offset(minX, minY)),
              size = Size((maxX - minX) * zoom, (maxY - minY) * zoom),
              cornerRadius = CornerRadius(4f * zoom, 4f * zoom),
            )
          }
        }
      }

      // Row and column labels
      if (zoom >= 0.6f) {
        val labelStyle =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (9f * zoom).coerceIn(7f, 15f).sp,
            color = Color(0xFF4C4A43),
          )
        val labelX = toScreen(Offset(-(cols - 1) * 0.5f * spacing - spacing * 0.95f, 0f)).x
        (BreadboardEngine.topRows + BreadboardEngine.bottomRows).forEachIndexed { idx, rowLbl ->
          val wy = if (idx < 5) (-4.6f + idx) * spacing else (0.6f + idx - 5) * spacing
          val y = toScreen(Offset(0f, wy)).y - 6f * zoom
          drawText(measurer, rowLbl, Offset(labelX, y), style = labelStyle)
        }
        val railLabels = listOf("+" to -7.2f, "-" to -6.2f, "+" to 6.2f, "-" to 7.2f)
        railLabels.forEach { (sym, wy) ->
          val colColor = if (sym == "+") PositiveRailColor else NegativeRailColor
          drawText(
            measurer,
            sym,
            Offset(labelX, toScreen(Offset(0f, wy * spacing)).y - 7f * zoom),
            style = labelStyle.copy(color = colColor, fontWeight = FontWeight.Bold),
          )
        }
        for (c in (1..cols).filter { it == 1 || it % 5 == 0 }) {
          val wx = (c - 1) * spacing - (cols - 1) * 0.5f * spacing
          val sp = toScreen(Offset(wx - 4f, -5.25f * spacing))
          drawText(measurer, "$c", sp, style = labelStyle.copy(fontSize = (8f * zoom).coerceIn(6f, 13f).sp))
        }
      }

      // Draw sockets (holes)
      val holeSize = 8.5f * zoom
      for (h in holes) {
        val sc = toScreen(h.centerWorld)
        val isSel = h.holeId == selectedHoleId
        drawRect(
          color = if (isSel) SuccessGreenColor else Color(0xFF23221F),
          topLeft = sc - Offset(holeSize * 0.5f, holeSize * 0.5f),
          size = Size(holeSize, holeSize),
        )
        drawRect(
          color = Color(0xFF9C988D),
          topLeft = sc - Offset(holeSize * 0.5f, holeSize * 0.5f),
          size = Size(holeSize, holeSize),
          style = Stroke(width = 1f * zoom),
        )
      }

      // Draw placed component bodies + metal leads
      for (comp in project.components) {
        val placement = layout.placements[comp.id] ?: continue
        val pts = placement.pinHoles.entries.mapNotNull { (pid, hid) ->
          holeById[hid]?.centerWorld?.let { pos -> pid to pos }
        }
        if (pts.isEmpty()) continue

        val isSelected = comp.id in selectedComponentIds || comp.id in effectiveHighlightedIds
        val stress = overstressSummary?.reportsByComponentId?.get(comp.id)

        // Lead wires to holes
        val avgCenter =
          Offset(
            pts.map { it.second.x }.average().toFloat(),
            pts.map { it.second.y }.average().toFloat(),
          )
        for ((pid, wPos) in pts) {
          val pScreen = toScreen(wPos)
          val cScreen = toScreen(avgCenter)
          drawLine(
            color = Color(0xFF9EA5B0),
            start = pScreen,
            end = cScreen,
            strokeWidth = 2.6f * zoom,
            cap = StrokeCap.Round,
          )
          val isPinMoving = movingPin == (comp.id to pid)
          drawCircle(
            color = if (isPinMoving) WarningAmberColor else Color(0xFFD5DCE6),
            radius = if (isPinMoving) 5.5f * zoom else 3.6f * zoom,
            center = pScreen,
          )
        }

        // Physical body representation
        val scCenter = toScreen(avgCenter)
        val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions)
        if (pts.size >= 3) {
          val minX = pts.minOf { it.second.x }
          val maxX = pts.maxOf { it.second.x }
          val minY = pts.minOf { it.second.y }
          val maxY = pts.maxOf { it.second.y }
          val boxTL = toScreen(Offset(minX - 6f, minY - 4f))
          val boxBR = toScreen(Offset(maxX + 6f, maxY + 4f))
          val boxW = (boxBR.x - boxTL.x).coerceAtLeast(36f * zoom)
          val boxH = (boxBR.y - boxTL.y).coerceAtLeast(24f * zoom)
          val rectTopLeft = Offset(scCenter.x - boxW * 0.5f, scCenter.y - boxH * 0.5f)
          drawRoundRect(
            color = Color(0xFF20232A),
            topLeft = rectTopLeft,
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(4f * zoom, 4f * zoom),
          )
          drawRoundRect(
            color = if (isSelected) primaryColor else Color(0xFF4B5263),
            topLeft = rectTopLeft,
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(4f * zoom, 4f * zoom),
            style = Stroke(width = if (isSelected) 2.5f * zoom else 1.2f * zoom),
          )
        } else {
          val bodyW = 28f * zoom
          val bodyH = 14f * zoom
          val bodyColor =
            when {
              comp.typeId == "resistor" || comp.typeId == "variable_resistor" -> Color(0xFFD6B98C)
              comp.typeId == "led" ->
                SchematicSymbolRenderer.ledPaintColor(
                  if (def != null) UnitFormatter.getString(def, comp.params, "color") else comp.params["color"].orEmpty(),
                )
              comp.typeId.contains("capacitor") -> Color(0xFF2A6F97)
              comp.typeId.contains("voltage") || comp.typeId.contains("battery") -> Color(0xFF334155)
              else -> Color(0xFF374151)
            }
          drawRoundRect(
            color = bodyColor,
            topLeft = scCenter - Offset(bodyW * 0.5f, bodyH * 0.5f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(5f * zoom, 5f * zoom),
          )
          if (isSelected) {
            drawRoundRect(
              color = primaryColor,
              topLeft = scCenter - Offset(bodyW * 0.5f + 2f, bodyH * 0.5f + 2f),
              size = Size(bodyW + 4f, bodyH + 4f),
              cornerRadius = CornerRadius(6f * zoom, 6f * zoom),
              style = Stroke(width = 2.2f * zoom),
            )
          }
        }

        // Overstress badge (non-color-only '!' or '▲')
        if (stress != null && (stress.overallStatus == StressLevel.EXCEEDING || stress.overallStatus == StressLevel.APPROACHING)) {
          val badgeCenter = scCenter + Offset(14f * zoom, -12f * zoom)
          val badgeBg = if (stress.overallStatus == StressLevel.EXCEEDING) ErrorRedColor else WarningAmberColor
          drawCircle(badgeBg, radius = 7.5f * zoom, center = badgeCenter)
          drawText(
            measurer,
            if (stress.overallStatus == StressLevel.EXCEEDING) "!" else "▲",
            badgeCenter - Offset(2.5f * zoom, 6f * zoom),
            style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = (9f * zoom).sp),
          )
        }

        // Label badge
        if (zoom >= 0.55f) {
          drawText(
            measurer,
            comp.label,
            scCenter + Offset(-12f * zoom, -22f * zoom),
            style =
              TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (9.5f * zoom).coerceIn(7f, 15f).sp,
                color = if (isSelected) primaryColor else Color(0xFF1F2329),
                background = Color(0xE8F6F4EE),
              ),
          )
        }
      }

      // Draw Jumper Wires (clean curved Bezier arcs)
      for (j in layout.jumpers) {
        drawJumperWire(j, holeById, toScreen, spacing, zoom)
      }

      // Highlight active Wiring Guide holes and jumper wire
      if (activeGuideStep != null) {
        activeGuideStep.highlightHoles.forEach { holeId ->
          val worldPt = holeById[holeId]?.centerWorld ?: return@forEach
          val sc = toScreen(worldPt)
          drawCircle(
            color = InfoCyanColor.copy(alpha = 0.24f),
            radius = 14f * zoom,
            center = sc,
          )
          drawCircle(
            color = InfoCyanColor,
            radius = 11f * zoom,
            center = sc,
            style = Stroke(width = 3.0f * zoom),
          )
        }
        activeGuideStep.highlightJumperId?.let { jId ->
          layout.jumpers.firstOrNull { it.id == jId }?.let { j ->
            val p1World = holeById[j.fromHole]?.centerWorld
            val p2World = holeById[j.toHole]?.centerWorld
            if (p1World != null && p2World != null) {
              val p1 = toScreen(p1World)
              val p2 = toScreen(p2World)
              val ctrl = toScreen(jumperControlWorld(p1World, p2World, spacing, zoom))
              val haloPath = Path().apply {
                moveTo(p1.x, p1.y)
                quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
              }
              drawPath(haloPath, InfoCyanColor.copy(alpha = 0.65f), style = Stroke(width = 8.5f * zoom, cap = StrokeCap.Round))
              drawJumperWire(j, holeById, toScreen, spacing, zoom)
            }
          }
        }
      }
    }

    // Bottom status & controls bar
    Column(
      modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surfaceCard.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, tokens.borderSubtle),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val promptText =
            when {
              movingPin != null ->
                s.format("bb_hint_move_lead", movingPin!!.second)
              selectedHoleId != null ->
                s.format("bb_hint_jumper_dest", selectedHoleId!!)
              else -> s["bb_hint_idle"]
            }
          Text(
            text = promptText,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          // Jumper color selector dots
          Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            JUMPER_COLORS.forEach { (tag, col) ->
              val sel = activeJumperColor == tag
              val cd = s.format("bb_jumper_color_cd", tag)
              Box(
                modifier =
                  Modifier
                    .size(if (sel) 18.dp else 14.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else tokens.borderStrong, CircleShape)
                    .semantics {
                      contentDescription = cd
                      role = Role.RadioButton
                    }
                    .clickable { activeJumperColor = tag },
              )
            }
          }
          Surface(
            onClick = { guideEnabled = !guideEnabled },
            shape = RoundedCornerShape(8.dp),
            color = if (guideEnabled) tokens.accentSoftFill else tokens.surfaceMuted,
            border = BorderStroke(1.dp, if (guideEnabled) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("bb_guide_toggle_btn"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                Icons.Rounded.FormatListNumbered,
                contentDescription = s["bb_guide_btn"],
                tint = if (guideEnabled) MaterialTheme.colorScheme.primary else tokens.textPrimary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = s["bb_guide_btn"],
                style = MaterialTheme.typography.labelSmall,
                color = if (guideEnabled) MaterialTheme.colorScheme.primary else tokens.textPrimary,
              )
            }
          }
          IconButton(
            onClick = {
              panPx = Offset.Zero
              zoom = 1.0f
            },
            modifier = Modifier.testTag("bb_reset_view_btn"),
          ) {
            Icon(
              Icons.Rounded.CenterFocusStrong,
              contentDescription = s["bb_cd_reset_view"],
              tint = tokens.textPrimary,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = onResetBreadboardLayout,
            modifier = Modifier.testTag("bb_reset_layout_btn"),
          ) {
            Icon(
              Icons.Rounded.Refresh,
              contentDescription = s["bb_cd_reset"],
              tint = tokens.textPrimary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      if (unplacedComponents.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = WarningAmberColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(15.dp))
            Text(
              text = s.format("bb_unplaced_warn", unplacedComponents.joinToString(", ") { it.label }),
              style = MaterialTheme.typography.labelSmall,
              color = WarningAmberColor,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      if (stripShorts.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = ErrorRedColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).heightIn(max = 96.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.Warning, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(16.dp))
              Text(
                text =
                  if (stripShorts.size == 1) stripShorts.first().message
                  else s.format("bb_shorts_summary", stripShorts.size, stripShorts.first().message),
                style = MaterialTheme.typography.labelSmall,
                color = ErrorRedColor,
                modifier = Modifier.weight(1f),
              )
            }
            if (stripShorts.size > 1) {
              stripShorts.drop(1).forEach { warn ->
                Text(
                  text = "• ${warn.message}",
                  style = MaterialTheme.typography.labelSmall,
                  color = ErrorRedColor,
                )
              }
            }
          }
        }
      }
    }

    // Floating Step-by-Step Breadboard Wiring Guide Card
    if (guideEnabled && activeGuideStep != null) {
      val totalSteps = wiringPlan.steps.size
      val isStepDone = activeGuideStep.stepNumber in completedStepSet
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surfaceCard.copy(alpha = 0.97f),
        border = BorderStroke(1.2.dp, InfoCyanColor.copy(alpha = 0.7f)),
        shadowElevation = 6.dp,
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(10.dp)
            .testTag("bb_wiring_guide_card"),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = s.format("bb_guide_step_fmt", activeGuideStep.stepNumber, totalSteps),
              style = MaterialTheme.typography.labelLarge,
              color = InfoCyanColor,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = {
                  val nextSet =
                    if (isStepDone) completedStepSet - activeGuideStep.stepNumber
                    else completedStepSet + activeGuideStep.stepNumber
                  completedStepCsv = nextSet.sorted().joinToString(",")
                },
                modifier = Modifier.testTag("bb_guide_check_btn"),
              ) {
                Icon(
                  imageVector = if (isStepDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                  contentDescription = s["bb_guide_mark_done"],
                  tint = if (isStepDone) SuccessGreenColor else tokens.textSecondary,
                )
              }
              OutlinedButton(
                onClick = { guideShowAll = !guideShowAll },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = if (guideShowAll) s["bb_guide_current_view"] else s["bb_guide_all_steps"],
                  style = MaterialTheme.typography.labelSmall,
                )
              }
              IconButton(onClick = { guideEnabled = false }) {
                Icon(Icons.Rounded.Close, contentDescription = s["common_close"], tint = tokens.textSecondary)
              }
            }
          }

          if (guideShowAll) {
            Column(
              modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              wiringPlan.steps.forEachIndexed { idx, step ->
                val done = step.stepNumber in completedStepSet
                val current = idx == guideStepIndex
                Surface(
                  onClick = {
                    guideStepIndex = idx
                    guideShowAll = false
                  },
                  shape = RoundedCornerShape(8.dp),
                  color = if (current) tokens.accentSoftFill else tokens.surfaceMuted,
                  border = BorderStroke(1.dp, if (current) InfoCyanColor else tokens.borderSubtle),
                  modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                      contentDescription = null,
                      tint = if (done) SuccessGreenColor else tokens.textSecondary,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text = "${step.stepNumber}. ${step.title}",
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
              if (wiringPlan.hardwareNotes.isNotEmpty()) {
                HorizontalDivider(color = tokens.borderSubtle)
                wiringPlan.hardwareNotes.forEach { note ->
                  Text("• $note", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                }
              }
            }
          } else {
            Text(activeGuideStep.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(activeGuideStep.instruction, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)

            if (activeGuideStep.pinToHoleSummary.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                activeGuideStep.pinToHoleSummary.forEach { entry ->
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = tokens.surfaceMuted,
                    border = BorderStroke(1.dp, InfoCyanColor.copy(alpha = 0.5f)),
                  ) {
                    Text(
                      text = entry,
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textPrimary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }

            activeGuideStep.polarityWarning?.let { warn ->
              Text(warn, style = MaterialTheme.typography.labelSmall, color = WarningAmberColor)
            }
            activeGuideStep.safetyNote?.let { note ->
              Text(note, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { if (guideStepIndex > 0) guideStepIndex-- },
                enabled = guideStepIndex > 0,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).testTag("bb_guide_prev_btn"),
              ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(s["bb_guide_prev"])
              }
              Button(
                onClick = {
                  completedStepCsv = (completedStepSet + activeGuideStep.stepNumber).sorted().joinToString(",")
                  if (guideStepIndex < wiringPlan.steps.lastIndex) {
                    guideStepIndex++
                  }
                },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).testTag("bb_guide_next_btn"),
              ) {
                Text(if (guideStepIndex < wiringPlan.steps.lastIndex) s["bb_guide_next"] else s["bb_guide_finish"])
                if (guideStepIndex < wiringPlan.steps.lastIndex) {
                  Spacer(Modifier.width(4.dp))
                  Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun DrawScope.drawJumperWire(
  jumper: BreadboardJumperWire,
  holeById: Map<String, BbHitHole>,
  toScreen: (Offset) -> Offset,
  spacing: Float,
  zoom: Float,
) {
  val p1World = holeById[jumper.fromHole]?.centerWorld ?: return
  val p2World = holeById[jumper.toHole]?.centerWorld ?: return
  val p1 = toScreen(p1World)
  val p2 = toScreen(p2World)
  val ctrl = toScreen(jumperControlWorld(p1World, p2World, spacing, zoom))
  val wireColor =
    JUMPER_COLORS.firstOrNull { it.first.equals(jumper.colorTag, ignoreCase = true) }?.second
      ?: Color(0xFF1E88E5)

  val path =
    Path().apply {
      moveTo(p1.x, p1.y)
      quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
    }
  // Dark casing shadow
  drawPath(
    path = path,
    color = Color.Black.copy(alpha = 0.25f),
    style = Stroke(width = 5.4f * zoom, cap = StrokeCap.Round),
  )
  // Colored insulation
  drawPath(
    path = path,
    color = wireColor,
    style = Stroke(width = 3.6f * zoom, cap = StrokeCap.Round),
  )
  // Exposed metal pin tips
  drawCircle(Color(0xFFD8DEE9), radius = 3.2f * zoom, center = p1)
  drawCircle(Color(0xFFD8DEE9), radius = 3.2f * zoom, center = p2)
}
