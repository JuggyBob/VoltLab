package com.example.ui.render

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LinearProgressIndicator
import com.example.ui.components.VoltLabMotion
import com.example.breadboard.BreadboardEngine
import com.example.breadboard.BreadboardWiringGuide
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalStrings
import com.example.model.BreadboardJumperWire
import com.example.model.BreadboardLayoutState
import com.example.model.CircuitProject
import com.example.model.ComponentDefinition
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
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.mixWith
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private data class BbHitHole(
  val holeId: String,
  val stripId: String,
  val centerWorld: Offset,
)

private data class BbComponentRenderData(
  val componentId: String,
  val typeId: String,
  val label: String,
  val definition: ComponentDefinition?,
  val pins: List<Pair<String, Offset>>,
  val avgCenter: Offset,
  val boundsWorld: Rect,
  val bodyColor: Color,
)

private val OffsetSaver =
  listSaver<Offset, Float>(
    save = { listOf(it.x, it.y) },
    restore = { list ->
      if (list.size >= 2) BreadboardViewportMath.safeOffset(Offset(list[0], list[1]))
      else Offset.Zero
    },
  )

private val NullableStringPairSaver =
  listSaver<Pair<String, String>?, String>(
    save = { pair -> if (pair == null) emptyList() else listOf(pair.first, pair.second) },
    restore = { list -> if (list.size >= 2) list[0] to list[1] else null },
  )

internal object BreadboardViewportMath {
  const val MIN_ZOOM = 0.45f
  const val MAX_ZOOM = 3.0f

  fun safeZoom(raw: Float): Float =
    if (raw.isFinite() && raw > 0f) raw.coerceIn(MIN_ZOOM, MAX_ZOOM) else 1.0f

  fun safeOffset(raw: Offset): Offset {
    val sx = if (raw.x.isFinite()) raw.x else 0f
    val sy = if (raw.y.isFinite()) raw.y else 0f
    return Offset(sx, sy)
  }

  fun quantizedFontSizeSp(
    baseSp: Float,
    zoom: Float,
    minSp: Float,
    maxSp: Float,
  ): Float {
    val safeZ = safeZoom(zoom)
    val raw = (baseSp * safeZ).coerceIn(minSp, maxSp)
    return raw.roundToInt().coerceIn(minSp.roundToInt(), maxSp.roundToInt()).toFloat()
  }

  fun clampPan(
    rawPan: Offset,
    zoom: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    cols: Int,
    spacing: Float,
  ): Offset {
    val z = safeZoom(zoom)
    val w = if (canvasWidth.isFinite() && canvasWidth > 0f) canvasWidth else 0f
    val h = if (canvasHeight.isFinite() && canvasHeight > 0f) canvasHeight else 0f
    val maxPanX = ((cols + 4) * spacing * 0.5f * z + w * 0.35f).coerceAtLeast(160f)
    val maxPanY = (10f * spacing * z + h * 0.35f).coerceAtLeast(160f)
    val safe = safeOffset(rawPan)
    return Offset(
      safe.x.coerceIn(-maxPanX, maxPanX),
      safe.y.coerceIn(-maxPanY, maxPanY),
    )
  }

  fun applyTransformGesture(
    currentZoom: Float,
    currentPan: Offset,
    centroid: Offset,
    panDelta: Offset,
    zoomFactor: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    cols: Int,
    spacing: Float,
  ): Pair<Float, Offset> {
    val oldZoom = safeZoom(currentZoom)
    val oldPan = safeOffset(currentPan)
    if (!canvasWidth.isFinite() || !canvasHeight.isFinite() || canvasWidth <= 0f || canvasHeight <= 0f) {
      return oldZoom to oldPan
    }
    val validFactor = if (zoomFactor.isFinite() && zoomFactor > 0f) zoomFactor else 1f
    val newZoom = safeZoom(oldZoom * validFactor)
    val scaleFactor = newZoom / oldZoom
    val halfCanvas = Offset(canvasWidth * 0.5f, canvasHeight * 0.5f)
    val safeCentroid = if (centroid.x.isFinite() && centroid.y.isFinite()) centroid else halfCanvas
    val safePanDelta = safeOffset(panDelta)
    val oldOrigin = halfCanvas + oldPan
    val newOrigin = safeCentroid - (safeCentroid - oldOrigin) * scaleFactor + safePanDelta
    val rawPan = newOrigin - halfCanvas
    val clampedPan = clampPan(rawPan, newZoom, canvasWidth, canvasHeight, cols, spacing)
    return newZoom to clampedPan
  }

  fun isRectVisible(
    topLeft: Offset,
    size: Size,
    viewWidth: Float,
    viewHeight: Float,
    marginPx: Float = 24f,
  ): Boolean {
    if (!topLeft.x.isFinite() || !topLeft.y.isFinite() || !size.width.isFinite() || !size.height.isFinite()) {
      return false
    }
    val right = topLeft.x + size.width
    val bottom = topLeft.y + size.height
    return right >= -marginPx &&
      topLeft.x <= viewWidth + marginPx &&
      bottom >= -marginPx &&
      topLeft.y <= viewHeight + marginPx
  }

  fun jumperControlWorld(
    p1World: Offset,
    p2World: Offset,
    spacing: Float,
    zoom: Float,
  ): Offset {
    val safeP1 = safeOffset(p1World)
    val safeP2 = safeOffset(p2World)
    val safeZoom = safeZoom(zoom)
    val safeSpacing = if (spacing.isFinite() && spacing > 0f) spacing else 26f
    val liftWorld = maxOf(safeSpacing * 1.15f, 18f / safeZoom)
    return Offset((safeP1.x + safeP2.x) * 0.5f, minOf(safeP1.y, safeP2.y) - liftWorld)
  }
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
  onClearSelection: () -> Unit = {},
  onMoveBreadboardPin: (componentId: String, pinId: String, targetHoleId: String) -> Unit = { _, _, _ -> },
  onAddBreadboardJumper: (fromHole: String, toHole: String, colorTag: String) -> Unit = { _, _, _ -> },
  onRemoveBreadboardJumper: (jumperId: String) -> Unit = {},
  onResetBreadboardLayout: () -> Unit = {},
  bottomOverlayInset: Dp = 0.dp,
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
  LaunchedEffect(wiringPlan.steps.size) {
    guideStepIndex =
      if (wiringPlan.steps.isEmpty()) 0
      else guideStepIndex.coerceIn(0, wiringPlan.steps.lastIndex)
  }
  LaunchedEffect(layout.placements, movingPin) {
    val active = movingPin
    if (active != null && active.first !in layout.placements) {
      movingPin = null
    }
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
  val stripBoundsById: Map<String, Rect> =
    remember(holes, spacing) {
      val pad = spacing * 0.36f
      holes.groupBy { it.stripId }.mapValues { (_, stripHoles) ->
        val minX = stripHoles.minOf { it.centerWorld.x } - pad
        val maxX = stripHoles.maxOf { it.centerWorld.x } + pad
        val minY = stripHoles.minOf { it.centerWorld.y } - pad
        val maxY = stripHoles.maxOf { it.centerWorld.y } + pad
        Rect(minX, minY, maxX, maxY)
      }
    }
  val shortedStripIds = remember(stripShorts) { stripShorts.map { it.stripId }.toSet() }
  val componentRenderList: List<BbComponentRenderData> =
    remember(project.components, project.subcircuitDefinitions, layout, holeById) {
      project.components.mapNotNull { comp ->
        val placement = layout.placements[comp.id] ?: return@mapNotNull null
        val pts = placement.pinHoles.entries.mapNotNull { (pid, hid) ->
          holeById[hid]?.centerWorld?.let { pos -> pid to pos }
        }
        if (pts.isEmpty()) return@mapNotNull null
        var sumX = 0f
        var sumY = 0f
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for ((_, p) in pts) {
          sumX += p.x
          sumY += p.y
          if (p.x < minX) minX = p.x
          if (p.x > maxX) maxX = p.x
          if (p.y < minY) minY = p.y
          if (p.y > maxY) maxY = p.y
        }
        val avg = Offset(sumX / pts.size, sumY / pts.size)
        val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions)
        val bodyColor =
          when {
            comp.typeId == "resistor" || comp.typeId == "variable_resistor" -> Color(0xFFD6B98C)
            comp.typeId == "led" ->
              SchematicSymbolRenderer.ledPaintColor(
                if (def != null) UnitFormatter.getString(def, comp.params, "color") else comp.params["color"].orEmpty(),
              )
            comp.typeId == "crystal" -> Color(0xFFCBD5E1)
            comp.typeId == "varistor" -> Color(0xFF1D4ED8)
            comp.typeId == "polyfuse" -> Color(0xFFD97706)
            comp.typeId == "tvs_diode" || comp.typeId == "varactor_diode" -> Color(0xFF1E293B)
            comp.typeId == "dip_switch_4" -> Color(0xFFDC2626)
            comp.typeId == "solar_cell" -> Color(0xFF1E3A8A)
            comp.typeId.contains("capacitor") -> Color(0xFF2A6F97)
            comp.typeId.contains("voltage") || comp.typeId.contains("battery") -> Color(0xFF334155)
            else -> Color(0xFF374151)
          }
        BbComponentRenderData(
          componentId = comp.id,
          typeId = comp.typeId,
          label = comp.label,
          definition = def,
          pins = pts,
          avgCenter = avg,
          boundsWorld = Rect(minX - 24f, minY - 30f, maxX + 24f, maxY + 24f),
          bodyColor = bodyColor,
        )
      }
    }

  // Reusable Path instances so zooming/panning allocates zero Path objects per frame
  val reusedJumperPath = remember { Path() }
  val reusedHaloPath = remember { Path() }

  // Map strips -> electrical net voltage if solved, plus conflicting-voltage strips if disagreement exists
  val (stripVoltages, conflictedVoltageStrips, maxAbsVoltage) =
    remember(layout, simulation, project.wires, cols, holes) {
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

  val safeZoomValue = BreadboardViewportMath.safeZoom(zoom)
  val safePanValue = BreadboardViewportMath.safeOffset(panPx)

  // Quantize font sizes to integer sp buckets so TextMeasurer caches <= 10 sizes instead of
  // allocating a brand new TextLayoutResult on every single continuous pinch-zoom frame.
  val rowLabelFontSp = BreadboardViewportMath.quantizedFontSizeSp(9f, safeZoomValue, 7f, 15f)
  val colLabelFontSp = BreadboardViewportMath.quantizedFontSizeSp(8f, safeZoomValue, 6f, 13f)
  val compLabelFontSp = BreadboardViewportMath.quantizedFontSizeSp(9.5f, safeZoomValue, 7f, 15f)
  val badgeFontSp = BreadboardViewportMath.quantizedFontSizeSp(9f, safeZoomValue, 7f, 13f)

  val rowLabelLayouts: List<TextLayoutResult> =
    remember(measurer, rowLabelFontSp) {
      val style =
        TextStyle(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = rowLabelFontSp.sp,
          color = Color(0xFF4C4A43),
        )
      (BreadboardEngine.topRows + BreadboardEngine.bottomRows).map { lbl ->
        measurer.measure(lbl, style = style, maxLines = 1, softWrap = false)
      }
    }
  val plusRailLayout: TextLayoutResult =
    remember(measurer, rowLabelFontSp) {
      measurer.measure(
        "+",
        style =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = rowLabelFontSp.sp,
            color = PositiveRailColor,
          ),
        maxLines = 1,
        softWrap = false,
      )
    }
  val minusRailLayout: TextLayoutResult =
    remember(measurer, rowLabelFontSp) {
      measurer.measure(
        "-",
        style =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = rowLabelFontSp.sp,
            color = NegativeRailColor,
          ),
        maxLines = 1,
        softWrap = false,
      )
    }
  val colLabelLayouts: List<Pair<Int, TextLayoutResult>> =
    remember(measurer, cols, colLabelFontSp) {
      val style =
        TextStyle(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = colLabelFontSp.sp,
          color = Color(0xFF4C4A43),
        )
      (1..cols).filter { it == 1 || it % 5 == 0 }.map { c ->
        c to measurer.measure("$c", style = style, maxLines = 1, softWrap = false)
      }
    }
  val exceedingBadgeLayout: TextLayoutResult =
    remember(measurer, badgeFontSp) {
      measurer.measure(
        "!",
        style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = badgeFontSp.sp),
        maxLines = 1,
        softWrap = false,
      )
    }
  val approachingBadgeLayout: TextLayoutResult =
    remember(measurer, badgeFontSp) {
      measurer.measure(
        "▲",
        style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = badgeFontSp.sp),
        maxLines = 1,
        softWrap = false,
      )
    }
  val primaryColor = MaterialTheme.colorScheme.primary
  val compLabelLayouts: Map<String, TextLayoutResult> =
    remember(measurer, componentRenderList, compLabelFontSp, selectedComponentIds, effectiveHighlightedIds, primaryColor) {
      componentRenderList.associate { data ->
        val isSelected = data.componentId in selectedComponentIds || data.componentId in effectiveHighlightedIds
        val style =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = compLabelFontSp.sp,
            color = if (isSelected) primaryColor else Color(0xFF1F2329),
            background = Color(0xE8F6F4EE),
          )
        data.componentId to measurer.measure(data.label, style = style, maxLines = 1, softWrap = false)
      }
    }

  val latestLayout by rememberUpdatedState(layout)
  val latestHoles by rememberUpdatedState(holes)
  val latestHoleById by rememberUpdatedState(holeById)
  val latestCols by rememberUpdatedState(cols)
  val latestZoom by rememberUpdatedState(safeZoomValue)
  val latestPan by rememberUpdatedState(safePanValue)
  val latestCompRender by rememberUpdatedState(componentRenderList)
  val latestOnMovePin by rememberUpdatedState(onMoveBreadboardPin)
  val latestOnAddJumper by rememberUpdatedState(onAddBreadboardJumper)
  val latestOnRemoveJumper by rememberUpdatedState(onRemoveBreadboardJumper)
  val latestOnSelectComponent by rememberUpdatedState(onSelectComponent)
  val latestOnClearSelection by rememberUpdatedState(onClearSelection)
  val latestSelectedComponentIds by rememberUpdatedState(selectedComponentIds)
  val hitTargetPx = with(density) { 20.dp.toPx() }
  val latestHitTargetPx by rememberUpdatedState(hitTargetPx)

  fun adjustBreadboardZoom(multiplier: Float) {
    val (nextZoom, nextPan) =
      BreadboardViewportMath.applyTransformGesture(
        currentZoom = zoom,
        currentPan = panPx,
        centroid = Offset(canvasSize.width * 0.5f, canvasSize.height * 0.5f),
        panDelta = Offset.Zero,
        zoomFactor = multiplier,
        canvasWidth = canvasSize.width.toFloat(),
        canvasHeight = canvasSize.height.toFloat(),
        cols = cols,
        spacing = spacing,
      )
    zoom = nextZoom
    panPx = nextPan
  }

  Box(modifier = modifier.fillMaxSize().clipToBounds().background(tokens.canvasBg)) {
    // Interactive Breadboard Drawing + Touch Gestures
    Canvas(
      modifier =
        Modifier
          .fillMaxSize()
          .clipToBounds()
          .testTag("breadboard_canvas")
          .onSizeChanged { canvasSize = it }
          .pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zFactor, _ ->
              val (nextZoom, nextPan) =
                BreadboardViewportMath.applyTransformGesture(
                  currentZoom = latestZoom,
                  currentPan = latestPan,
                  centroid = centroid,
                  panDelta = pan,
                  zoomFactor = zFactor,
                  canvasWidth = size.width.toFloat(),
                  canvasHeight = size.height.toFloat(),
                  cols = latestCols,
                  spacing = spacing,
                )
              panPx = nextPan
              zoom = nextZoom
            }
          }
          .pointerInput(Unit) {
            detectTapGestures { tapOffset ->
              if (size.width <= 0 || size.height <= 0) return@detectTapGestures
              if (!tapOffset.x.isFinite() || !tapOffset.y.isFinite()) return@detectTapGestures
              val currZoom = BreadboardViewportMath.safeZoom(latestZoom)
              val currPan = BreadboardViewportMath.safeOffset(latestPan)
              val currLayout = latestLayout
              val currHoles = latestHoles
              val currHoleById = latestHoleById
              val center = Offset(size.width * 0.5f, size.height * 0.5f)
              val worldTap = (tapOffset - center - currPan) / currZoom
              if (!worldTap.x.isFinite() || !worldTap.y.isFinite()) return@detectTapGestures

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

              val activeMovingPin = movingPin
              if (activeMovingPin != null && hitHole != null) {
                val (cid, pid) = activeMovingPin
                latestOnMovePin(cid, pid, hitHole.holeId)
                movingPin = null
                selectedHoleId = null
                return@detectTapGestures
              }

              val activeSrcHole = selectedHoleId
              if (activeSrcHole != null && hitHole != null) {
                if (activeSrcHole != hitHole.holeId) {
                  latestOnAddJumper(activeSrcHole, hitHole.holeId, activeJumperColor)
                }
                selectedHoleId = null
                return@detectTapGestures
              }

              // 3. Check jumper midpoint tap to remove jumper (same arc lift math as drawJumperWire)
              val hitJumper =
                currLayout.jumpers.firstOrNull { j ->
                  val p1 = currHoleById[j.fromHole]?.centerWorld ?: return@firstOrNull false
                  val p2 = currHoleById[j.toHole]?.centerWorld ?: return@firstOrNull false
                  val ctrl = BreadboardViewportMath.jumperControlWorld(p1, p2, spacing, currZoom)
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
                latestCompRender.firstOrNull { data ->
                  worldTap.x in data.boundsWorld.left..data.boundsWorld.right &&
                    worldTap.y in data.boundsWorld.top..data.boundsWorld.bottom
                }?.componentId
              if (hitCompId != null) {
                latestOnSelectComponent(hitCompId)
                return@detectTapGestures
              }

              // 6. Tapping empty hole or empty canvas area
              if (hitHole != null) {
                if (latestSelectedComponentIds.isNotEmpty() && selectedHoleId == null && movingPin == null) {
                  latestOnClearSelection()
                } else {
                  selectedHoleId = if (selectedHoleId == hitHole.holeId) null else hitHole.holeId
                }
              } else {
                movingPin = null
                selectedHoleId = null
                if (latestSelectedComponentIds.isNotEmpty()) {
                  latestOnClearSelection()
                }
              }
            }
          },
    ) {
      val vw = size.width
      val vh = size.height
      if (!vw.isFinite() || !vh.isFinite() || vw <= 0f || vh <= 0f) return@Canvas

      val z = safeZoomValue
      val center = Offset(vw * 0.5f, vh * 0.5f) + safePanValue
      val toScreen: (Offset) -> Offset = { w -> center + w * z }

      // Board outer body
      val boardLeft = (-(cols - 1) * 0.5f - 1.5f) * spacing
      val boardTop = -8.4f * spacing
      val boardW = (cols + 2f) * spacing
      val boardH = 16.8f * spacing
      val pTL = toScreen(Offset(boardLeft, boardTop))
      val boardSize = Size(boardW * z, boardH * z)

      val boardColor = if (tokens.isLight) Color(0xFFF6F4EE) else Color(0xFFE7E4DC)
      val boardBorder = if (tokens.isLight) Color(0xFFB8B3A6) else Color(0xFF6D6A62)

      // Drop shadow
      drawRoundRect(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = pTL + Offset(4f * z, 6f * z),
        size = boardSize,
        cornerRadius = CornerRadius(14f * z, 14f * z),
      )
      drawRoundRect(
        color = boardColor,
        topLeft = pTL,
        size = boardSize,
        cornerRadius = CornerRadius(14f * z, 14f * z),
      )
      drawRoundRect(
        color = boardBorder,
        topLeft = pTL,
        size = boardSize,
        cornerRadius = CornerRadius(14f * z, 14f * z),
        style = Stroke(width = 2f * z),
      )

      // Top & bottom rail stripes (+ red, - blue), broken cleanly after col 30 when cols > 30
      val railSegments =
        if (cols > 30) listOf(1 to 30, 31 to cols) else listOf(1 to cols)
      for ((segStart, segEnd) in railSegments) {
        val segLeftX = toScreen(Offset(((segStart - 1) - (cols - 1) * 0.5f) * spacing - spacing * 0.4f, 0f)).x
        val segRightX = toScreen(Offset(((segEnd - 1) - (cols - 1) * 0.5f) * spacing + spacing * 0.4f, 0f)).x
        val railYs = listOf(
          PositiveRailColor.copy(alpha = 0.78f) to -7.7f * spacing,
          NegativeRailColor.copy(alpha = 0.78f) to -5.7f * spacing,
          PositiveRailColor.copy(alpha = 0.78f) to 5.7f * spacing,
          NegativeRailColor.copy(alpha = 0.78f) to 7.7f * spacing,
        )
        for ((col, wy) in railYs) {
          val sy = toScreen(Offset(0f, wy)).y
          if (sy in -20f..(vh + 20f)) {
            drawLine(
              color = col,
              start = Offset(segLeftX, sy),
              end = Offset(segRightX, sy),
              strokeWidth = 2.4f * z,
            )
          }
        }
      }

      // Center DIP trench
      val trenchTopLeft = toScreen(Offset(boardLeft + spacing * 0.6f, -0.32f * spacing))
      val trenchSize = Size((boardW - spacing * 1.2f) * z, 0.64f * spacing * z)
      if (BreadboardViewportMath.isRectVisible(trenchTopLeft, trenchSize, vw, vh)) {
        drawRoundRect(
          color = Color(0xFFCAC5BA),
          topLeft = trenchTopLeft,
          size = trenchSize,
          cornerRadius = CornerRadius(4f * z, 4f * z),
        )
      }

      // Strip highlight bars (precomputed bounds + viewport culled)
      for ((stripId, worldRect) in stripBoundsById) {
        val isHighlighted = stripId == activeHighlightStrip
        val isShorted = stripId in shortedStripIds || stripId in conflictedVoltageStrips
        val v = stripVoltages[stripId]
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
          val sTL = toScreen(worldRect.topLeft)
          val sSize = Size(worldRect.width * z, worldRect.height * z)
          if (BreadboardViewportMath.isRectVisible(sTL, sSize, vw, vh)) {
            drawRoundRect(
              color = stripTint,
              topLeft = sTL,
              size = sSize,
              cornerRadius = CornerRadius(4f * z, 4f * z),
            )
          }
        }
      }

      // Row and column labels using pre-measured TextLayoutResults (zero layout allocations on zoom!)
      if (z >= 0.6f) {
        val labelX = toScreen(Offset(-(cols - 1) * 0.5f * spacing - spacing * 0.95f, 0f)).x
        if (labelX in -60f..(vw + 60f)) {
          rowLabelLayouts.forEachIndexed { idx, layoutResult ->
            val wy = if (idx < 5) (-4.6f + idx) * spacing else (0.6f + idx - 5) * spacing
            val y = toScreen(Offset(0f, wy)).y - layoutResult.size.height * 0.5f
            if (y in -32f..(vh + 32f)) {
              drawText(layoutResult, topLeft = Offset(labelX, y))
            }
          }
          val railLabels = listOf(
            plusRailLayout to -7.2f,
            minusRailLayout to -6.2f,
            plusRailLayout to 6.2f,
            minusRailLayout to 7.2f,
          )
          railLabels.forEach { (layoutResult, wy) ->
            val y = toScreen(Offset(0f, wy * spacing)).y - layoutResult.size.height * 0.5f
            if (y in -32f..(vh + 32f)) {
              drawText(layoutResult, topLeft = Offset(labelX, y))
            }
          }
        }
        val colLabelY = toScreen(Offset(0f, -5.25f * spacing)).y
        if (colLabelY in -32f..(vh + 32f)) {
          for ((c, layoutResult) in colLabelLayouts) {
            val wx = (c - 1) * spacing - (cols - 1) * 0.5f * spacing
            val sx = toScreen(Offset(wx, 0f)).x - layoutResult.size.width * 0.5f
            if (sx in -32f..(vw + 32f)) {
              drawText(layoutResult, topLeft = Offset(sx, colLabelY))
            }
          }
        }
      }

      // Draw visible sockets (holes) — viewport culled!
      val holeSize = 8.5f * z
      val halfHole = holeSize * 0.5f
      val holeRectSize = Size(holeSize, holeSize)
      val holeStroke = Stroke(width = (1f * z).coerceAtLeast(0.5f))
      val holeFillColor = Color(0xFF23221F)
      val holeBorderColor = Color(0xFF9C988D)
      val cullMargin = holeSize + 8f
      for (h in holes) {
        val sc = toScreen(h.centerWorld)
        if (sc.x < -cullMargin || sc.x > vw + cullMargin || sc.y < -cullMargin || sc.y > vh + cullMargin) continue
        val tl = Offset(sc.x - halfHole, sc.y - halfHole)
        val isSel = h.holeId == selectedHoleId
        drawRect(
          color = if (isSel) SuccessGreenColor else holeFillColor,
          topLeft = tl,
          size = holeRectSize,
        )
        drawRect(
          color = if (isSel) Color.White else holeBorderColor,
          topLeft = tl,
          size = holeRectSize,
          style = if (isSel) Stroke(width = (2f * z).coerceAtLeast(1f)) else holeStroke,
        )
      }

      // Draw placed component bodies + metal leads (precomputed geometry + viewport culled)
      val leadColor = Color(0xFF9EA5B0)
      val pinTipColor = Color(0xFFD5DCE6)
      for (data in componentRenderList) {
        val boundsTL = toScreen(data.boundsWorld.topLeft)
        val boundsSize = Size(data.boundsWorld.width * z, data.boundsWorld.height * z)
        if (!BreadboardViewportMath.isRectVisible(boundsTL, boundsSize, vw, vh, marginPx = 64f * z)) continue

        val isSelected = data.componentId in selectedComponentIds || data.componentId in effectiveHighlightedIds
        val stress = overstressSummary?.reportsByComponentId?.get(data.componentId)
        val cScreen = toScreen(data.avgCenter)

        for ((pid, wPos) in data.pins) {
          val pScreen = toScreen(wPos)
          drawLine(
            color = leadColor,
            start = pScreen,
            end = cScreen,
            strokeWidth = 2.6f * z,
            cap = StrokeCap.Round,
          )
          val isPinMoving = movingPin == (data.componentId to pid)
          drawCircle(
            color = if (isPinMoving) WarningAmberColor else pinTipColor,
            radius = if (isPinMoving) 5.5f * z else 3.6f * z,
            center = pScreen,
          )
        }

        if (data.typeId == "rgb_led") {
          val rt = simulation.componentStates[data.componentId]
          val rGlow = rt?.redGlow?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          val gGlow = rt?.greenGlow?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          val bGlow = rt?.blueGlow?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
          val maxGlow = maxOf(rGlow, gGlow, bGlow)
          val glowColor =
            if (maxGlow > 0.04f) {
              Color((rGlow / maxGlow).coerceIn(0f, 1f), (gGlow / maxGlow).coerceIn(0f, 1f), (bGlow / maxGlow).coerceIn(0f, 1f), 1f)
            } else {
              Color(0xFFE2E8F0)
            }
          val domeRadius = 11.5f * z
          if (maxGlow > 0.04f) {
            drawCircle(
              color = glowColor.copy(alpha = (0.38f * maxGlow).coerceIn(0.08f, 0.45f)),
              radius = domeRadius * 1.85f,
              center = cScreen,
            )
          }
          drawCircle(
            color = glowColor.copy(alpha = (0.45f + 0.55f * maxGlow).coerceIn(0.45f, 1f)),
            radius = domeRadius,
            center = cScreen,
          )
          drawCircle(
            color = if (isSelected) primaryColor else if (maxGlow > 0.04f) glowColor else Color(0xFF64748B),
            radius = domeRadius,
            center = cScreen,
            style = Stroke(width = if (isSelected) 2.5f * z else 1.4f * z),
          )
        } else if (data.pins.size >= 3) {
          var minX = Float.POSITIVE_INFINITY
          var maxX = Float.NEGATIVE_INFINITY
          var minY = Float.POSITIVE_INFINITY
          var maxY = Float.NEGATIVE_INFINITY
          for ((_, pt) in data.pins) {
            if (pt.x < minX) minX = pt.x
            if (pt.x > maxX) maxX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.y > maxY) maxY = pt.y
          }
          val boxTL = toScreen(Offset(minX - 6f, minY - 4f))
          val boxBR = toScreen(Offset(maxX + 6f, maxY + 4f))
          val boxW = (boxBR.x - boxTL.x).coerceAtLeast(36f * z)
          val boxH = (boxBR.y - boxTL.y).coerceAtLeast(24f * z)
          val rectTopLeft = Offset(cScreen.x - boxW * 0.5f, cScreen.y - boxH * 0.5f)
          val multiPinFill =
            when (data.typeId) {
              "dip_switch_4" -> Color(0xFFB91C1C)
              "solar_cell" -> Color(0xFF1E3A8A)
              "rotary_switch" -> Color(0xFF334155)
              else -> Color(0xFF20232A)
            }
          drawRoundRect(
            color = multiPinFill,
            topLeft = rectTopLeft,
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(4f * z, 4f * z),
          )
          drawRoundRect(
            color = if (isSelected) primaryColor else Color(0xFF4B5263),
            topLeft = rectTopLeft,
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(4f * z, 4f * z),
            style = Stroke(width = if (isSelected) 2.5f * z else 1.2f * z),
          )
        } else {
          val bodyW = 28f * z
          val bodyH = 14f * z
          drawRoundRect(
            color = data.bodyColor,
            topLeft = cScreen - Offset(bodyW * 0.5f, bodyH * 0.5f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(5f * z, 5f * z),
          )
          if (isSelected) {
            drawRoundRect(
              color = primaryColor,
              topLeft = cScreen - Offset(bodyW * 0.5f + 2f, bodyH * 0.5f + 2f),
              size = Size(bodyW + 4f, bodyH + 4f),
              cornerRadius = CornerRadius(6f * z, 6f * z),
              style = Stroke(width = 2.2f * z),
            )
          }
        }

        // Overstress badge using pre-measured TextLayoutResult (quantized + safe)
        if (stress != null && (stress.overallStatus == StressLevel.EXCEEDING || stress.overallStatus == StressLevel.APPROACHING)) {
          val badgeCenter = cScreen + Offset(14f * z, -12f * z)
          val isExc = stress.overallStatus == StressLevel.EXCEEDING
          drawCircle(if (isExc) ErrorRedColor else WarningAmberColor, radius = 7.5f * z, center = badgeCenter)
          val badgeLayout = if (isExc) exceedingBadgeLayout else approachingBadgeLayout
          drawText(
            badgeLayout,
            topLeft = Offset(badgeCenter.x - badgeLayout.size.width * 0.5f, badgeCenter.y - badgeLayout.size.height * 0.5f),
          )
        }

        // Label badge using pre-measured TextLayoutResult
        if (z >= 0.55f) {
          val lblLayout = compLabelLayouts[data.componentId]
          if (lblLayout != null) {
            drawText(
              lblLayout,
              topLeft = cScreen + Offset(-lblLayout.size.width * 0.5f, -22f * z - lblLayout.size.height * 0.25f),
            )
          }
        }
      }

      // Draw Jumper Wires (reused Path, clean curved Bezier arcs)
      for (j in layout.jumpers) {
        drawJumperWire(j, holeById, toScreen, spacing, z, reusedJumperPath)
      }

      // Highlight active Wiring Guide holes and jumper wire
      if (activeGuideStep != null) {
        activeGuideStep.highlightHoles.forEach { holeId ->
          val worldPt = holeById[holeId]?.centerWorld ?: return@forEach
          val sc = toScreen(worldPt)
          drawCircle(
            color = InfoCyanColor.copy(alpha = 0.24f),
            radius = 14f * z,
            center = sc,
          )
          drawCircle(
            color = InfoCyanColor,
            radius = 11f * z,
            center = sc,
            style = Stroke(width = 3.0f * z),
          )
        }
        activeGuideStep.highlightJumperId?.let { jId ->
          layout.jumpers.firstOrNull { it.id == jId }?.let { j ->
            val p1World = holeById[j.fromHole]?.centerWorld
            val p2World = holeById[j.toHole]?.centerWorld
            if (p1World != null && p2World != null) {
              val p1 = toScreen(p1World)
              val p2 = toScreen(p2World)
              val ctrl = toScreen(BreadboardViewportMath.jumperControlWorld(p1World, p2World, spacing, z))
              reusedHaloPath.reset()
              reusedHaloPath.moveTo(p1.x, p1.y)
              reusedHaloPath.quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
              drawPath(reusedHaloPath, InfoCyanColor.copy(alpha = 0.65f), style = Stroke(width = 8.5f * z, cap = StrokeCap.Round))
              drawJumperWire(j, holeById, toScreen, spacing, z, reusedJumperPath)
            }
          }
        }
      }
    }

    // Compact Single-Row Breadboard Controls Bar + Contextual Action Pill
    Column(
      modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surfaceCard.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, tokens.borderSubtle),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
          ) {
            JUMPER_COLORS.forEach { (tag, col) ->
              val sel = activeJumperColor == tag
              val cd = s.format("bb_jumper_color_cd", tag)
              Box(
                contentAlignment = Alignment.Center,
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .semantics {
                      contentDescription = cd
                      role = Role.RadioButton
                      selected = sel
                    }
                    .clickable { activeJumperColor = tag }
                    .testTag("bb_wire_color_$tag"),
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(if (sel) 25.dp else 21.dp)
                      .clip(CircleShape)
                      .background(col)
                      .border(
                        width = if (sel) 2.5.dp else 1.2.dp,
                        color = if (sel) tokens.textPrimary else tokens.borderStrong.copy(alpha = 0.85f),
                        shape = CircleShape,
                      ),
                )
              }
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
                maxLines = 1,
                softWrap = false,
              )
            }
          }
          IconButton(
            onClick = onResetBreadboardLayout,
            modifier = Modifier.testTag("bb_reset_layout_btn"),
          ) {
            Icon(
              Icons.Rounded.Refresh,
              contentDescription = s["bb_cd_reset"],
              tint = tokens.textPrimary,
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }

      val activeMovingPin = movingPin
      val activeSelectedHole = selectedHoleId
      AnimatedVisibility(
        visible = activeMovingPin != null || activeSelectedHole != null,
        enter = fadeIn(tween(if (tokens.animationsEnabled) 140 else 0)),
        exit = fadeOut(tween(if (tokens.animationsEnabled) 110 else 0)),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = tokens.surfaceCard.copy(alpha = 0.96f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (activeSelectedHole != null) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = SuccessGreenColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, SuccessGreenColor.copy(alpha = 0.5f)),
              ) {
                Text(
                  text = activeSelectedHole,
                  style = TabularMonoMedium,
                  color = SuccessGreenColor,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
            val promptText =
              when {
                activeMovingPin != null -> s.format("bb_hint_move_lead", activeMovingPin.second)
                activeSelectedHole != null -> s.format("bb_hint_jumper_dest", activeSelectedHole)
                else -> s["bb_hint_idle"]
              }
            Text(
              text = promptText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                movingPin = null
                selectedHoleId = null
              },
              modifier = Modifier.testTag("bb_cancel_action_btn"),
            ) {
              Icon(
                Icons.Rounded.Close,
                contentDescription = s["common_cancel"],
                tint = tokens.textSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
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

    val animatedBottomInset by animateDpAsState(
      targetValue = bottomOverlayInset,
      animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 80),
      label = "bb_bottom_overlay_inset",
    )

    // Dedicated Breadboard Zoom Pill (non-overlapping, floats above selection HUD when present)
    AnimatedVisibility(
      visible = !guideEnabled || activeGuideStep == null,
      enter = VoltLabMotion.popEnter(tokens.animationsEnabled, 160),
      exit = VoltLabMotion.popExit(tokens.animationsEnabled, 120),
      modifier = Modifier.align(Alignment.BottomEnd).padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp + animatedBottomInset),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surfaceCard.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, tokens.borderSubtle),
        modifier = Modifier.testTag("bb_zoom_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = { adjustBreadboardZoom(1f / 1.25f) },
            modifier = Modifier.testTag("bb_zoom_out_btn"),
          ) {
            Icon(
              Icons.Rounded.ZoomOut,
              contentDescription = s["editor_cd_zoom_out"],
              tint = tokens.textPrimary,
              modifier = Modifier.size(19.dp),
            )
          }
          Surface(
            onClick = {
              panPx = Offset.Zero
              zoom = 1.0f
            },
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("bb_reset_view_btn"),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "${(safeZoomValue * 100).roundToInt()}%",
                style = TabularMonoMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = { adjustBreadboardZoom(1.25f) },
            modifier = Modifier.testTag("bb_zoom_in_btn"),
          ) {
            Icon(
              Icons.Rounded.ZoomIn,
              contentDescription = s["editor_cd_zoom_in"],
              tint = tokens.textPrimary,
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }
    }

    // Redesigned Animated Step-by-Step Breadboard Wiring Guide Card
    AnimatedVisibility(
      visible = guideEnabled && activeGuideStep != null,
      enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 200),
      exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 140),
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp + animatedBottomInset),
    ) {
      val step = activeGuideStep ?: return@AnimatedVisibility
      val totalSteps = wiringPlan.steps.size
      val isStepDone = step.stepNumber in completedStepSet
      val progressTarget = (completedStepSet.size.toFloat() / totalSteps.coerceAtLeast(1)).coerceIn(0f, 1f)
      val animatedGuideProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 240),
        label = "bb_guide_progress",
      )
      val doneTint by animateColorAsState(
        targetValue = if (isStepDone) SuccessGreenColor else tokens.textSecondary,
        animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 180),
        label = "bb_guide_done_tint",
      )

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surfaceCard.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, InfoCyanColor.copy(alpha = 0.65f)),
        shadowElevation = 6.dp,
        modifier =
          Modifier
            .fillMaxWidth()
            .animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 190))
            .testTag("bb_wiring_guide_card"),
      ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          // Header Row
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(7.dp),
              color = InfoCyanColor.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, InfoCyanColor.copy(alpha = 0.4f)),
            ) {
              Text(
                text = s.format("bb_guide_step_fmt", step.stepNumber, totalSteps),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = InfoCyanColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
              onClick = {
                panPx = Offset.Zero
                zoom = 1.0f
              },
              modifier = Modifier.testTag("bb_guide_reset_view_btn"),
            ) {
              Icon(
                Icons.Rounded.CenterFocusStrong,
                contentDescription = s["bb_cd_reset_view"],
                tint = tokens.textSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
            IconButton(
              onClick = {
                val nextSet =
                  if (isStepDone) completedStepSet - step.stepNumber
                  else completedStepSet + step.stepNumber
                completedStepCsv = nextSet.sorted().joinToString(",")
              },
              modifier = Modifier.testTag("bb_guide_check_btn"),
            ) {
              Icon(
                imageVector = if (isStepDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = s["bb_guide_mark_done"],
                tint = doneTint,
              )
            }
            OutlinedButton(
              onClick = { guideShowAll = !guideShowAll },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.heightIn(min = 42.dp).testTag("bb_guide_all_steps_btn"),
            ) {
              Text(
                text = if (guideShowAll) s["bb_guide_current_view"] else s["bb_guide_all_steps"],
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(onClick = { guideEnabled = false }) {
              Icon(Icons.Rounded.Close, contentDescription = s["common_close"], tint = tokens.textSecondary)
            }
          }

          LinearProgressIndicator(
            progress = { animatedGuideProgress },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = SuccessGreenColor,
            trackColor = tokens.surfaceMuted,
          )

          AnimatedContent(
            targetState = guideShowAll,
            transitionSpec = { fadeIn(tween(VoltLabMotion.dur(tokens.animationsEnabled, 160))) togetherWith fadeOut(tween(VoltLabMotion.dur(tokens.animationsEnabled, 110))) },
            label = "bb_guide_mode",
          ) { showAll ->
            if (showAll) {
              // Compact grouped checklist (no giant vertical gaps!)
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = tokens.surfaceMuted,
                border = BorderStroke(1.dp, tokens.borderSubtle),
                modifier = Modifier.fillMaxWidth().heightIn(max = 176.dp),
              ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                  wiringPlan.steps.forEachIndexed { idx, sItem ->
                    val done = sItem.stepNumber in completedStepSet
                    val current = idx == guideStepIndex
                    Row(
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .heightIn(min = 48.dp)
                          .background(if (current) tokens.accentSoftFill else Color.Transparent)
                          .clickable {
                            guideStepIndex = idx
                            guideShowAll = false
                          }
                          .padding(horizontal = 10.dp, vertical = 6.dp)
                          .testTag("bb_guide_list_step_${sItem.stepNumber}"),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (done) SuccessGreenColor else if (current) InfoCyanColor else tokens.textSecondary,
                        modifier = Modifier.size(18.dp),
                      )
                      Box(
                        modifier =
                          Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (current) InfoCyanColor else tokens.surfaceCard)
                            .border(1.dp, if (current) InfoCyanColor else tokens.borderSubtle, CircleShape),
                        contentAlignment = Alignment.Center,
                      ) {
                        Text(
                          text = "${sItem.stepNumber}",
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          color = if (current) Color.White else tokens.textPrimary,
                        )
                      }
                      Text(
                        text = sItem.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                    }
                    if (idx < wiringPlan.steps.lastIndex) {
                      HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.65f))
                    }
                  }
                  if (wiringPlan.hardwareNotes.isNotEmpty()) {
                    HorizontalDivider(color = tokens.borderStrong.copy(alpha = 0.5f))
                    Column(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                      verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                      wiringPlan.hardwareNotes.forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                      }
                    }
                  }
                }
              }
            } else {
              AnimatedContent(
                targetState = step,
                transitionSpec = VoltLabMotion.stepTransform(tokens.animationsEnabled),
                label = "bb_guide_step_anim",
              ) { active ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = active.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                  )
                  Text(
                    text = active.instruction,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                  )

                  if (active.pinToHoleSummary.isNotEmpty()) {
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      active.pinToHoleSummary.forEach { entry ->
                        Surface(
                          shape = RoundedCornerShape(6.dp),
                          color = tokens.surfaceMuted,
                          border = BorderStroke(1.dp, InfoCyanColor.copy(alpha = 0.45f)),
                        ) {
                          Text(
                            text = entry,
                            style = TabularMonoMedium,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                          )
                        }
                      }
                    }
                  }

                  active.polarityWarning?.let { warn ->
                    Text(warn, style = MaterialTheme.typography.labelSmall, color = WarningAmberColor)
                  }
                  active.safetyNote?.let { note ->
                    Text(note, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  }

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { if (guideStepIndex > 0) guideStepIndex-- },
                      enabled = guideStepIndex > 0,
                      shape = RoundedCornerShape(9.dp),
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bb_guide_prev_btn"),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(4.dp))
                      Text(s["bb_guide_prev"])
                    }
                    Button(
                      onClick = {
                        completedStepCsv = (completedStepSet + active.stepNumber).sorted().joinToString(",")
                        if (guideStepIndex < wiringPlan.steps.lastIndex) {
                          guideStepIndex++
                        }
                      },
                      shape = RoundedCornerShape(9.dp),
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bb_guide_next_btn"),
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
    }
  }
}

private fun DrawScope.drawJumperWire(
  jumper: BreadboardJumperWire,
  holeById: Map<String, BbHitHole>,
  toScreen: (Offset) -> Offset,
  spacing: Float,
  zoom: Float,
  path: Path,
) {
  val p1World = holeById[jumper.fromHole]?.centerWorld ?: return
  val p2World = holeById[jumper.toHole]?.centerWorld ?: return
  val p1 = toScreen(p1World)
  val p2 = toScreen(p2World)
  val ctrl = toScreen(BreadboardViewportMath.jumperControlWorld(p1World, p2World, spacing, zoom))
  if (!p1.x.isFinite() || !p1.y.isFinite() || !p2.x.isFinite() || !p2.y.isFinite() || !ctrl.x.isFinite() || !ctrl.y.isFinite()) {
    return
  }
  val wireColor =
    JUMPER_COLORS.firstOrNull { it.first.equals(jumper.colorTag, ignoreCase = true) }?.second
      ?: Color(0xFF1E88E5)

  path.reset()
  path.moveTo(p1.x, p1.y)
  path.quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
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
