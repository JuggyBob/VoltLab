package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlignHorizontalCenter
import androidx.compose.material.icons.rounded.AlignVerticalCenter
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.HighlightAlt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.model.AiSettings
import com.example.ai.ui.VoltLabAiContent
import com.example.ai.ui.VoltLabAiOverlay
import com.example.ai.ui.VoltLabAiViewModel
import com.example.catalog.ComponentCatalog
import com.example.data.CircuitExporter
import com.example.data.CircuitJsonSerializer
import com.example.editor.EditorViewModel
import com.example.editor.TabletDockPanel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.AnalysisMode
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.EngineeringValueHelper
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.SimulationSettings
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.WarningSeverity
import com.example.ui.components.AcBodePlotSheet
import com.example.ui.components.AcPhasorSheet
import com.example.ui.components.AnalysisStudioContent
import com.example.ui.components.AnalysisStudioSheet
import com.example.ui.components.AnnotationEditDialog
import com.example.ui.components.AutoLayoutPreviewDialog
import com.example.ui.components.ComponentContextMenuDialog
import com.example.ui.components.ComponentInfoSheet
import com.example.ui.components.ComponentPaletteSheet
import com.example.ui.components.CustomComponentBuilderDialog
import com.example.ui.components.ExportAndSnapshotsSheet
import com.example.ui.components.FunctionGeneratorSheet
import com.example.ui.components.LabReportSheet
import com.example.ui.components.MathSolverSheet
import com.example.ui.components.MultimeterDiagnosticsContent
import com.example.ui.components.MultimeterDiagnosticsSheet
import com.example.ui.components.OscilloscopeContent
import com.example.ui.components.OscilloscopeSheet
import com.example.ui.components.PropertyInspectorContent
import com.example.ui.components.PropertyInspectorSheet
import com.example.ui.components.QrCodeAndShareDialog
import com.example.ui.components.QuickValueEditDialog
import com.example.ui.components.SubcircuitCreationDialog
import com.example.ui.components.SubcircuitSaveChoiceDialog
import com.example.ui.components.TemplatesPickerSheet
import com.example.ui.components.ToolkitSheet
import com.example.ui.components.TroubleshootingCoachContent
import com.example.ui.components.TroubleshootingCoachSheet
import com.example.ui.components.VoltLabBottomSheet
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.render.BreadboardCanvas
import com.example.ui.render.CircuitCanvas
import com.example.ui.render.EditorTool
import com.example.ui.theme.ActiveCurrentColor
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.GroundColor
import com.example.ui.theme.NegativeRailColor
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.contrastingContentColor
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

import com.example.data.BomChecklistRepository
import com.example.data.SubcircuitLibraryRepository
import com.example.subcircuit.SubcircuitClipboard
import com.example.ui.components.BomSheet

@Composable
fun EditorScreen(
  viewModel: EditorViewModel,
  preferences: EditorPreferences,
  onNavigateBack: () -> Unit,
  highlightedComponentIds: Set<String> = emptySet(),
  highlightedPinPairs: Set<Pair<String, String>> = emptySet(),
  aiViewModel: VoltLabAiViewModel? = null,
  aiSettings: AiSettings = AiSettings(),
  onOpenAiSettings: () -> Unit = {},
  bomChecklistRepository: BomChecklistRepository? = null,
  subcircuitLibraryRepository: SubcircuitLibraryRepository? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val view = LocalView.current
  val context = LocalContext.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  fun haptic() {
    if (preferences.hapticFeedbackEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
  }

  var showOverlayMenu by rememberSaveable { mutableStateOf(false) }
  var showWorkbenchMenu by rememberSaveable { mutableStateOf(false) }
  var zoomControlsExpanded by rememberSaveable { mutableStateOf(false) }
  var showTemplatesSheet by rememberSaveable { mutableStateOf(false) }
  var showCustomBlockDialog by rememberSaveable { mutableStateOf(false) }
  var showAiSheet by rememberSaveable { mutableStateOf(false) }
  var showBomSheet by rememberSaveable { mutableStateOf(false) }
  val copiedSubcircuit by SubcircuitClipboard.copied.collectAsStateWithLifecycle()
  var dockHasFocus by remember { mutableStateOf(false) }
  var topChromeHeightDp by remember { mutableStateOf(62.dp) }
  var overlayLegendHeightDp by remember { mutableStateOf(36.dp) }
  var bottomChromeHeightDp by remember { mutableStateOf(58.dp) }

  BackHandler(enabled = uiState.isInsideSubcircuit) {
    viewModel.attemptExitSubcircuit()
  }

  LaunchedEffect(uiState.toastEventId, uiState.statusToast) {
    val msg = uiState.statusToast
    val eventId = uiState.toastEventId
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearToastIfId(eventId)
    }
  }

  LaunchedEffect(uiState.tabletDockPanel) {
    if (uiState.tabletDockPanel == TabletDockPanel.NONE) dockHasFocus = false
  }

  LaunchedEffect(uiState.selectedComponentIds) {
    if (uiState.selectedComponentIds.size != 1) {
      if (uiState.showInspectorSheet) viewModel.setInspectorVisible(false)
      if (uiState.showQuickValueDialog) viewModel.setQuickValueVisible(false)
    }
    if (uiState.selectedComponentIds.size < 2 && uiState.showSubcircuitDialog) {
      viewModel.setSubcircuitDialogVisible(false)
    }
  }

  val combinedHighlights = remember(highlightedComponentIds, uiState.highlightedAnalysisIds) {
    highlightedComponentIds + uiState.highlightedAnalysisIds
  }

  val jsonShareLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { CircuitJsonSerializer.encode(uiState.project) }
            .onSuccess { viewModel.showToast(strings["export_toast_json"]) }
            .onFailure { viewModel.showToast(strings["export_toast_failed"]) }
        }
      }
    }

  val spiceShareLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { viewModel.exportSpiceNetlist() }
            .onSuccess { viewModel.showToast(strings["export_toast_spice"]) }
            .onFailure { viewModel.showToast(strings["export_toast_failed"]) }
        }
      }
    }

  val hasModalOverlay =
    uiState.showPaletteSheet ||
      uiState.showInspectorSheet ||
      uiState.infoComponentDef != null ||
      uiState.showOscilloscopeSheet ||
      uiState.showAcPlotSheet ||
      uiState.showMultimeterSheet ||
      uiState.showAnalysisStudioSheet ||
      uiState.showFunctionGenSheet ||
      uiState.showSimSettingsSheet ||
      uiState.showExportSnapshotsSheet ||
      uiState.showQrShareDialog ||
      uiState.showSubcircuitDialog ||
      uiState.pendingSubcircuitSaveChoice != null ||
      uiState.autoLayoutPreviewPlan != null ||
      uiState.showAnnotationDialog ||
      uiState.showQuickValueDialog ||
      uiState.longPressMenuComponentId != null ||
      uiState.showCoachSheet ||
      uiState.showToolkitSheet ||
      uiState.showLabReportSheet ||
      uiState.showPhasorSheet ||
      uiState.showMathSolverSheet ||
      showAiSheet ||
      showTemplatesSheet ||
      showCustomBlockDialog

  BoxWithConstraints(
    modifier =
      Modifier
        .fillMaxSize()
        .background(tokens.canvasBg),
  ) {
    val useTabletDock = maxWidth >= 840.dp
    val maxDockW = (maxWidth.value - 240f).coerceIn(280f, 560f)

    LaunchedEffect(useTabletDock) {
      if (useTabletDock) {
        dockHasFocus = false
        if (uiState.showInspectorSheet) viewModel.setInspectorVisible(false)
        if (uiState.showOscilloscopeSheet) viewModel.setOscilloscopeVisible(false)
        if (uiState.showMultimeterSheet) viewModel.setMultimeterVisible(false)
        if (uiState.showAnalysisStudioSheet) viewModel.setAnalysisStudioVisible(false)
        if (uiState.showCoachSheet) viewModel.setCoachVisible(false)
        if (uiState.showSimSettingsSheet) viewModel.setSimSettingsVisible(false)
      }
    }

    Row(
      modifier =
        Modifier
          .fillMaxSize()
          .focusable()
          .onKeyEvent { evt ->
            if (evt.type != KeyEventType.KeyDown || hasModalOverlay || (useTabletDock && dockHasFocus)) {
              return@onKeyEvent false
            }
            val ctrl = evt.isCtrlPressed || evt.isMetaPressed
            when {
              ctrl && evt.key == Key.Z && evt.isShiftPressed -> { viewModel.redo(); true }
              ctrl && evt.key == Key.Z -> { viewModel.undo(); true }
              ctrl && evt.key == Key.Y -> { viewModel.redo(); true }
              ctrl && evt.key == Key.C -> { viewModel.copySelected(); true }
              ctrl && evt.key == Key.V -> { viewModel.pasteClipboard(); true }
              ctrl && evt.key == Key.D -> { viewModel.duplicateSelected(); true }
              ctrl && evt.key == Key.A -> { viewModel.selectAll(); true }
              ctrl && evt.key == Key.S -> { viewModel.saveNow(); true }
              evt.key == Key.Delete || evt.key == Key.Backspace -> {
                if (uiState.selectedComponentIds.isNotEmpty() || uiState.selectedWireId != null) {
                  viewModel.deleteSelected()
                  true
                } else false
              }
              evt.key == Key.R -> { viewModel.rotateSelected(); true }
              evt.key == Key.Equals || evt.key == Key.Plus -> { viewModel.adjustZoom(1.2f); true }
              evt.key == Key.Minus -> { viewModel.adjustZoom(1f / 1.2f); true }
              evt.key == Key.Spacebar -> {
                val isRun = uiState.simulation.status == SimulationStatus.RUNNING
                if (isRun) viewModel.pauseSimulation() else viewModel.startSimulation()
                true
              }
              evt.key == Key.Escape -> { viewModel.clearSelectionAndConnect(); true }
              else -> false
            }
          },
    ) {
      Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        // Interactive Canvas (Schematic / 3D / Breadboard)
        if (uiState.visualizationMode == VisualizationMode.BREADBOARD) {
          BreadboardCanvas(
            project = uiState.project,
            simulation = uiState.simulation,
            overlayMode = uiState.overlayMode,
            selectedComponentIds = uiState.selectedComponentIds,
            highlightedIds = combinedHighlights,
            onSelectComponent = { id -> viewModel.selectComponents(setOf(id), null) },
            onClearSelection = { viewModel.clearSelectionAndConnect() },
            onMoveBreadboardPin = { cid, pid, hole ->
              haptic()
              viewModel.moveBreadboardPin(cid, pid, hole)
            },
            onAddBreadboardJumper = { fromH, toH, col ->
              haptic()
              viewModel.addBreadboardJumper(fromH, toH, col)
            },
            onRemoveBreadboardJumper = { jid ->
              haptic()
              viewModel.removeBreadboardJumper(jid)
            },
            onResetBreadboardLayout = {
              haptic()
              viewModel.resetBreadboardLayout()
            },
            bottomOverlayInset = bottomChromeHeightDp + 8.dp,
            overstressSummary = uiState.overstressSummary,
            modifier =
              Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                  top = topChromeHeightDp + if (uiState.overlayMode != ElectricalOverlayMode.NONE) overlayLegendHeightDp else 0.dp,
                  bottom = 0.dp,
                ),
          )
        } else {
          CircuitCanvas(
            components = uiState.project.components,
            wires = uiState.project.wires,
            visualizationMode = uiState.visualizationMode,
            preferences = preferences,
            simulation = uiState.simulation,
            selectedComponentIds = uiState.selectedComponentIds,
            selectedWireId = uiState.selectedWireId,
            activeTool = uiState.activeTool,
            panOffsetPx = uiState.panOffsetPx,
            zoom = uiState.zoom,
            onPanZoomChange = { p, z -> viewModel.updatePanZoom(p, z) },
            onSelectComponents = { ids, wireId -> viewModel.selectComponents(ids, wireId) },
            onDoubleTapComponent = { comp ->
              haptic()
              if (comp.typeId == HierarchicalSubcircuitDef.TYPE_ID) {
                viewModel.enterSubcircuit(comp.id)
              } else {
                viewModel.toggleInteractiveComponent(comp)
              }
            },
            onMoveComponentsLive = { map, push -> viewModel.moveComponentsLive(map, push) },
            onCommitComponentMove = { viewModel.commitComponentMove() },
            onCreateWire = { c1, p1, c2, p2 ->
              haptic()
              viewModel.createWire(c1, p1, c2, p2)
            },
            onTapWireToBranch = { c1, p1, wire, pt ->
              haptic()
              viewModel.branchWireAtPoint(c1, p1, wire, pt)
            },
            onBoxSelectComplete = { ids ->
              viewModel.selectComponents(ids, null)
              viewModel.setActiveTool(EditorTool.INTERACT)
            },
            wireConnectSource = uiState.wireConnectSource,
            highlightedComponentIds = combinedHighlights,
            highlightedPinPairs = highlightedPinPairs,
            onLongPressComponent = { comp ->
              haptic()
              viewModel.showLongPressMenu(comp.id)
            },
            onTapPinForConnect = { worldPin ->
              haptic()
              viewModel.completeWireConnect(worldPin.componentId, worldPin.pin.id)
            },
            overlayMode = uiState.overlayMode,
            annotations = uiState.project.annotations,
            netLabels = uiState.project.netLabels,
            onTapAnnotation = { ann -> viewModel.setAnnotationDialogVisible(true, ann) },
            selectedAnnotationId = uiState.selectedAnnotationId,
            onSelectAnnotation = { annId -> viewModel.selectAnnotation(annId) },
            onMoveAnnotationLive = { annId, x, y -> viewModel.moveAnnotationLive(annId, x, y) },
            onCommitAnnotationMove = { viewModel.commitAnnotationMove() },
            autoFitKey = if (uiState.isLoaded) "${uiState.project.id}_${uiState.loadSequence}" else null,
            onAutoFitViewport = { w, h, cell -> viewModel.fitToScreen(w, h, cell) },
            onStartWireBendEdit = { viewModel.startWireBendEdit() },
            onUpdateWireWaypointsLive = { wid, wps -> viewModel.updateWireWaypointsLive(wid, wps) },
            onCommitWireBendEdit = { viewModel.commitWireBendEdit() },
            onRemoveWireCorner = { wid, idx ->
              haptic()
              viewModel.removeWireBendCorner(wid, idx)
            },
            subcircuits = uiState.project.subcircuitDefinitions,
            overstressSummary = uiState.overstressSummary,
            modifier = Modifier.fillMaxSize().testTag("circuit_canvas"),
          )
        }

    // Empty Canvas Onboarding Prompt
    if (uiState.isLoaded && uiState.project.components.isEmpty()) {
      Surface(
        color = tokens.surfaceCard.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, tokens.borderSubtle),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
          Text(
            text = strings["editor_empty_prompt"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }
    }

    // Compact Single Floating Top Workbench Header + Optional Legend Pill
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(horizontal = 10.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .onSizeChanged { sz ->
              val h = with(density) { sz.height.toDp() } + 10.dp
              if (h > 0.dp) topChromeHeightDp = h
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
      val simStatus = uiState.simulation.status
      val isRunning = simStatus == SimulationStatus.RUNNING
      val isPaused = simStatus == SimulationStatus.PAUSED
      val warnCount = uiState.simulation.warnings.count { it.severity != WarningSeverity.INFO }
      val statusColor =
        when (simStatus) {
          SimulationStatus.RUNNING -> SuccessGreenColor
          SimulationStatus.PAUSED -> WarningAmberColor
          SimulationStatus.ERROR -> ErrorRedColor
          SimulationStatus.STOPPED -> if (warnCount > 0) WarningAmberColor else tokens.textSecondary
        }
      val statusSummary =
        when (simStatus) {
          SimulationStatus.ERROR -> uiState.simulation.errorMessage ?: strings["editor_status_error"]
          SimulationStatus.STOPPED ->
            if (warnCount > 0) strings.format("editor_status_warnings", warnCount)
            else "${uiState.project.components.size}p · ${uiState.project.wires.size}w"
          else ->
            strings.format(
              "editor_status_running",
              UnitFormatter.formatSI(uiState.simulation.simTimeSec, "s", 1),
              UnitFormatter.formatSI(uiState.simulation.totalPowerWatts, "W", 2),
            )
        }

      Surface(
        color = tokens.surfaceCard.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, tokens.borderStrong),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val compactTop = maxWidth < 410.dp
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 42.dp) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            VoltLabToolbarIconButton(
              icon = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = strings["editor_cd_back"],
              onClick = {
                if (uiState.isInsideSubcircuit) viewModel.attemptExitSubcircuit()
                else onNavigateBack()
              },
              buttonSize = 42.dp,
              iconSize = 20.dp,
              modifier = Modifier.testTag("editor_back_btn"),
            )

            Column(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable {
                    if (useTabletDock) viewModel.setTabletDockPanel(TabletDockPanel.MULTIMETER)
                    else viewModel.setMultimeterVisible(true)
                  }
                  .padding(horizontal = 4.dp, vertical = 3.dp),
            ) {
              Text(
                text = catalog.projectDisplayName(uiState.project),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                Text(
                  text = statusSummary,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (simStatus == SimulationStatus.ERROR) ErrorRedColor else tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            // Play / Pause Primary Transport
            val playInteraction = remember { MutableInteractionSource() }
            val playPressed by playInteraction.collectIsPressedAsState()
            val playScale by animateFloatAsState(
              targetValue = if (playPressed && tokens.animationsEnabled) 0.94f else 1f,
              animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
              label = "play_press_scale",
            )
            Surface(
              onClick = {
                haptic()
                viewModel.togglePlayPauseSimulation()
              },
              interactionSource = playInteraction,
              shape = RoundedCornerShape(10.dp),
              color = if (isRunning) WarningAmberColor else MaterialTheme.colorScheme.primary,
              modifier = Modifier.widthIn(min = 42.dp).height(42.dp).scale(playScale).testTag("sim_run_pause_btn"),
            ) {
              val fg = if (isRunning) WarningAmberColor.contrastingContentColor() else MaterialTheme.colorScheme.onPrimary
              Row(
                modifier = Modifier.defaultMinSize(minWidth = 42.dp).fillMaxHeight().padding(horizontal = if (compactTop) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
              ) {
                AnimatedContent(
                  targetState = isRunning,
                  transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
                  label = "sim_play_pause_icon",
                ) { running ->
                  Icon(
                    imageVector = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (running) strings["editor_cd_pause"] else strings["editor_cd_run"],
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                  )
                }
                if (!compactTop) {
                  Text(
                    text =
                      when {
                        isRunning -> strings["editor_btn_pause"]
                        isPaused -> strings["editor_btn_resume"]
                        else -> strings["editor_btn_simulate"]
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            if (simStatus != SimulationStatus.STOPPED) {
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.Stop,
                contentDescription = strings["editor_cd_stop"],
                onClick = { haptic(); viewModel.stopSimulation() },
                tint = ErrorRedColor,
                buttonSize = 42.dp,
                iconSize = 20.dp,
                modifier = Modifier.testTag("sim_stop_btn"),
              )
            }

            // Visualization Mode Toggle (Schematic / Realistic / Breadboard)
            val visInteraction = remember { MutableInteractionSource() }
            val visPressed by visInteraction.collectIsPressedAsState()
            val visScale by animateFloatAsState(
              targetValue = if (visPressed && tokens.animationsEnabled) 0.94f else 1f,
              animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
              label = "vis_press_scale",
            )
            Surface(
              onClick = {
                haptic()
                val next =
                  when (uiState.visualizationMode) {
                    VisualizationMode.SCHEMATIC -> VisualizationMode.REALISTIC
                    VisualizationMode.REALISTIC -> VisualizationMode.BREADBOARD
                    VisualizationMode.BREADBOARD -> VisualizationMode.SCHEMATIC
                  }
                viewModel.setVisualizationMode(next)
              },
              interactionSource = visInteraction,
              shape = RoundedCornerShape(10.dp),
              color = tokens.surfaceMuted,
              border = BorderStroke(1.dp, tokens.borderSubtle),
              modifier = Modifier.widthIn(min = 42.dp).height(42.dp).scale(visScale).testTag("toggle_vis_mode_btn"),
            ) {
              Box(
                modifier = Modifier.defaultMinSize(minWidth = 42.dp).fillMaxHeight().padding(horizontal = if (compactTop) 7.dp else 9.dp),
                contentAlignment = Alignment.Center,
              ) {
                AnimatedContent(
                  targetState = uiState.visualizationMode,
                  transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
                  label = "vis_mode_label",
                ) { mode ->
                  Text(
                    text =
                      if (compactTop) {
                        when (mode) {
                          VisualizationMode.SCHEMATIC -> "SCH"
                          VisualizationMode.REALISTIC -> "3D"
                          VisualizationMode.BREADBOARD -> strings["vis_mode_bb_short"]
                        }
                      } else {
                        strings.visModeLabel(mode)
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            // Overlay Cycle Menu
            Box {
              val overlayInteraction = remember { MutableInteractionSource() }
              val overlayPressed by overlayInteraction.collectIsPressedAsState()
              val overlayScale by animateFloatAsState(
                targetValue = if (overlayPressed && tokens.animationsEnabled) 0.94f else 1f,
                animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
                label = "overlay_press_scale",
              )
              Surface(
                onClick = { showOverlayMenu = true },
                interactionSource = overlayInteraction,
                shape = RoundedCornerShape(10.dp),
                color = if (uiState.overlayMode != ElectricalOverlayMode.NONE) tokens.accentSoftFill else tokens.surfaceMuted,
                border = BorderStroke(1.dp, if (uiState.overlayMode != ElectricalOverlayMode.NONE) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else tokens.borderSubtle),
                modifier = Modifier.widthIn(min = 42.dp).height(42.dp).scale(overlayScale).testTag("vis_overlay_btn"),
              ) {
                Row(
                  modifier = Modifier.defaultMinSize(minWidth = 42.dp).fillMaxHeight().padding(horizontal = if (compactTop) 8.dp else 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                ) {
                  Icon(Icons.Rounded.Layers, contentDescription = strings["editor_cd_overlay"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                  if (!compactTop || uiState.overlayMode != ElectricalOverlayMode.NONE) {
                    Text(
                      text = strings.overlayShortLabel(uiState.overlayMode),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
              DropdownMenu(
                expanded = showOverlayMenu,
                onDismissRequest = { showOverlayMenu = false },
                containerColor = tokens.surfaceElevated,
              ) {
                ElectricalOverlayMode.entries.forEach { ov ->
                  DropdownMenuItem(
                    text = { Text(strings.overlayLabel(ov), style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                      viewModel.setOverlayMode(ov)
                      showOverlayMenu = false
                    },
                  )
                }
              }
            }

            if (aiViewModel != null) {
              val aiActive = useTabletDock && uiState.tabletDockPanel == TabletDockPanel.AI
              val aiInteraction = remember { MutableInteractionSource() }
              val aiPressed by aiInteraction.collectIsPressedAsState()
              val aiScale by animateFloatAsState(
                targetValue = if (aiPressed && tokens.animationsEnabled) 0.94f else 1f,
                animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
                label = "ai_press_scale",
              )
              Surface(
                onClick = {
                  haptic()
                  if (useTabletDock) {
                    val next = if (uiState.tabletDockPanel == TabletDockPanel.AI) TabletDockPanel.NONE else TabletDockPanel.AI
                    viewModel.setTabletDockPanel(next)
                  } else {
                    showAiSheet = true
                  }
                },
                interactionSource = aiInteraction,
                shape = RoundedCornerShape(10.dp),
                color = if (aiActive) tokens.accentSoftFill else tokens.surfaceMuted,
                border =
                  BorderStroke(
                    width = 1.dp,
                    color = if (aiActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else tokens.borderSubtle,
                  ),
                modifier = Modifier.size(42.dp).scale(aiScale).testTag("editor_ai_btn"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = strings["ai_cd_open"],
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

          // Workbench Overflow Menu
          Box {
            VoltLabToolbarIconButton(
              icon = Icons.Rounded.MoreVert,
              contentDescription = strings["editor_tools_menu"],
              onClick = { showWorkbenchMenu = true },
              buttonSize = 42.dp,
              iconSize = 20.dp,
              modifier = Modifier.testTag("editor_tools_menu_btn"),
            )
            DropdownMenu(
              expanded = showWorkbenchMenu,
              onDismissRequest = { showWorkbenchMenu = false },
              containerColor = tokens.surfaceElevated,
            ) {
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                text = { Text(strings["editor_cd_save"]) },
                onClick = { showWorkbenchMenu = false; haptic(); viewModel.saveNow() },
                modifier = Modifier.testTag("save_circuit_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                text = { Text("${strings["editor_cd_sim_settings"]} (${strings.analysisModeShortLabel(uiState.project.simulationSettings.analysisMode)})") },
                onClick = {
                  showWorkbenchMenu = false
                  if (useTabletDock) viewModel.setTabletDockPanel(TabletDockPanel.SIM_SETTINGS)
                  else viewModel.setSimSettingsVisible(true)
                },
                modifier = Modifier.testTag("sim_settings_btn"),
              )
              if (simStatus != SimulationStatus.STOPPED) {
                DropdownMenuItem(
                  leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                  text = { Text(strings["editor_cd_reset"]) },
                  onClick = { showWorkbenchMenu = false; haptic(); viewModel.resetSimulation() },
                )
              }
              HorizontalDivider(color = tokens.borderSubtle)
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                text = { Text(strings["editor_btn_arrange"]) },
                onClick = { showWorkbenchMenu = false; haptic(); viewModel.previewAutoArrange() },
                modifier = Modifier.testTag("auto_arrange_menu_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Lightbulb, contentDescription = null) },
                text = { Text(strings["editor_btn_coach"]) },
                onClick = {
                  showWorkbenchMenu = false
                  if (useTabletDock) viewModel.setTabletDockPanel(TabletDockPanel.COACH)
                  else viewModel.setCoachVisible(true)
                },
                modifier = Modifier.testTag("coach_menu_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Waves, contentDescription = null) },
                text = { Text(strings["editor_pill_gen"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setFunctionGenVisible(true) },
                modifier = Modifier.testTag("open_func_gen_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.StickyNote2, contentDescription = null) },
                text = { Text(strings["editor_pill_note"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setAnnotationDialogVisible(true, null) },
                modifier = Modifier.testTag("add_note_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.DashboardCustomize, contentDescription = null) },
                text = { Text(strings["editor_pill_templates"]) },
                onClick = { showWorkbenchMenu = false; showTemplatesSheet = true },
                modifier = Modifier.testTag("templates_picker_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Calculate, contentDescription = null) },
                text = { Text(strings["tk_title"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setToolkitVisible(true) },
                modifier = Modifier.testTag("open_toolkit_menu_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Functions, contentDescription = null) },
                text = { Text(strings["math_solver_title"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setMathSolverVisible(true) },
                modifier = Modifier.testTag("open_math_solver_menu_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Bolt, contentDescription = null) },
                text = { Text(strings["phasor_title"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setPhasorVisible(true) },
                modifier = Modifier.testTag("open_phasor_menu_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.ListAlt, contentDescription = null) },
                text = { Text(strings["bom_title_short"]) },
                onClick = { showWorkbenchMenu = false; showBomSheet = true },
                modifier = Modifier.testTag("open_bom_menu_btn"),
              )
              copiedSubcircuit?.let { copied ->
                DropdownMenuItem(
                  leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                  text = { Text(strings.format("sublib_paste_menu", copied.name)) },
                  onClick = {
                    showWorkbenchMenu = false
                    viewModel.pasteSubcircuitDef(copied)
                  },
                  modifier = Modifier.testTag("paste_subcircuit_menu_btn"),
                )
              }
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                text = { Text(strings["lab_pdf_title"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setLabReportVisible(true) },
                modifier = Modifier.testTag("open_lab_report_menu_btn"),
              )
              HorizontalDivider(color = tokens.borderSubtle)
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.QrCode2, contentDescription = null) },
                text = { Text(strings["share_qr_title"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setQrShareVisible(true) },
                modifier = Modifier.testTag("share_qr_menu_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
                text = { Text(strings["editor_pill_export"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setExportSnapshotsVisible(true) },
                modifier = Modifier.testTag("export_snapshots_btn"),
              )
            }
          }
          }
          }
        }
      }

      if (uiState.isInsideSubcircuit) {
        val crumbs = uiState.activeSubcircuitStack.joinToString(" › ") { it.subcircuitName }
        Surface(
          onClick = { viewModel.attemptExitSubcircuit() },
          color = tokens.accentSoftFill,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().testTag("subcircuit_breadcrumb_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(
              text = "${strings["sub_hierarchy_chip"]}: $crumbs",
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textPrimary,
              modifier = Modifier.weight(1f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings["subcircuit_breadcrumb_exit"],
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      }

      // Slim Floating Overlay Legend + Compact Expandable Viewport Row
      val animDur = if (tokens.animationsEnabled) 180 else 0
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        AnimatedVisibility(
          visible = uiState.overlayMode != ElectricalOverlayMode.NONE,
          enter = fadeIn(tween(animDur)) + expandHorizontally(tween(animDur)),
          exit = fadeOut(tween(animDur)) + shrinkHorizontally(tween(animDur)),
          modifier =
            Modifier.onSizeChanged { sz ->
              val h = with(density) { sz.height.toDp() } + 6.dp
              if (h > 6.dp) overlayLegendHeightDp = h
            },
        ) {
          Surface(
            color = tokens.surfaceCard.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.padding(end = 8.dp),
          ) {
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              when (uiState.overlayMode) {
                ElectricalOverlayMode.VOLTAGE -> {
                  LegendSwatch(strings["editor_legend_v_neg"], NegativeRailColor)
                  LegendSwatch(strings["editor_legend_v_zero"], GroundColor)
                  LegendSwatch(strings["editor_legend_v_mid"], WarningAmberColor)
                  LegendSwatch(strings["editor_legend_v_max"], PositiveRailColor)
                }
                ElectricalOverlayMode.CURRENT -> {
                  LegendSwatch(strings["editor_legend_i_norm"], ActiveCurrentColor)
                  LegendSwatch(strings["editor_legend_i_high"], WarningAmberColor)
                }
                ElectricalOverlayMode.POWER -> {
                  LegendSwatch(strings["editor_legend_p_sup"], SuccessGreenColor)
                  LegendSwatch(strings["editor_legend_p_load"], WarningAmberColor)
                  LegendSwatch(strings["editor_legend_p_hot"], ErrorRedColor)
                }
                ElectricalOverlayMode.NONE -> {}
              }
            }
          }
        }

        Spacer(Modifier.weight(1f))

        // Unobtrusive Top-Right Collapsible Zoom + Marquee Pill (Schematic/3D only; Breadboard has its own zoom pill)
        if (uiState.visualizationMode != VisualizationMode.BREADBOARD) {
          Surface(
            color = tokens.surfaceCard.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(10.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              AnimatedVisibility(visible = zoomControlsExpanded) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.ZoomOut,
                    contentDescription = strings["editor_cd_zoom_out"],
                    onClick = { viewModel.updatePanZoom(uiState.panOffsetPx, (uiState.zoom / 1.25f).coerceIn(0.35f, 3.2f)) },
                    buttonSize = 32.dp,
                    iconSize = 18.dp,
                  )
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.CenterFocusStrong,
                    contentDescription = strings["editor_cd_fit"],
                    onClick = { viewModel.fitToScreen() },
                    buttonSize = 32.dp,
                    iconSize = 18.dp,
                  )
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.ZoomIn,
                    contentDescription = strings["editor_cd_zoom_in"],
                    onClick = { viewModel.updatePanZoom(uiState.panOffsetPx, (uiState.zoom * 1.25f).coerceIn(0.35f, 3.2f)) },
                    buttonSize = 32.dp,
                    iconSize = 18.dp,
                  )
                }
              }
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .clickable { zoomControlsExpanded = !zoomControlsExpanded }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${(uiState.zoom * 100).roundToInt()}%",
                  style = TabularMonoMedium,
                  color = if (zoomControlsExpanded) MaterialTheme.colorScheme.primary else tokens.textSecondary,
                )
              }
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.HighlightAlt,
                contentDescription = strings["editor_cd_box_select"],
                active = uiState.activeTool == EditorTool.BOX_SELECT,
                onClick = {
                  val next = if (uiState.activeTool == EditorTool.INTERACT) EditorTool.BOX_SELECT else EditorTool.INTERACT
                  viewModel.setActiveTool(next)
                },
                buttonSize = 32.dp,
                iconSize = 18.dp,
              )
            }
          }
        }
      }
    }

    // Contextual Selection HUD + Floating Bottom Workbench Dock
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(horizontal = 10.dp, vertical = 8.dp)
          .onSizeChanged { size ->
            val measured = with(density) { size.height.toDp() }
            if (measured > 0.dp) bottomChromeHeightDp = measured
          },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      SnackbarHost(hostState = snackbarHostState)

      // Active Tap-to-Connect Wiring Banner
      val connectSrc = uiState.wireConnectSource
      if (connectSrc != null) {
        val srcComp = uiState.project.components.firstOrNull { it.id == connectSrc.componentId }
        val srcDef = srcComp?.let { ComponentCatalog.find(it.typeId) }
        Surface(
          color = tokens.surfaceCard.copy(alpha = 0.96f),
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.Cable, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(
                text = strings.format("editor_wire_banner", srcComp?.label ?: strings["editor_part_fallback"], connectSrc.pin.name),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 2,
              )
              TextButton(
                onClick = { viewModel.cancelWireConnect() },
                modifier = Modifier.testTag("cancel_wire_connect_btn"),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = strings["common_cancel"], modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text(strings["common_cancel"])
              }
            }
            if (srcComp != null && srcDef != null && srcDef.pins.size > 1) {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(strings["editor_wire_source_pin"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                srcDef.pins.forEach { p ->
                  val isSelPin = p.id == connectSrc.pin.id
                  Surface(
                    onClick = { viewModel.beginWireConnect(srcComp.id, p.id) },
                    shape = RoundedCornerShape(7.dp),
                    color = if (isSelPin) MaterialTheme.colorScheme.primary else tokens.surfaceMuted,
                    border = BorderStroke(1.dp, if (isSelPin) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
                  ) {
                    Text(
                      text = p.name,
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isSelPin) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Contextual Selection HUD (only appears when component/wire selected)
      val hudDur = if (tokens.animationsEnabled) 170 else 0
      // Preserve the last non-empty selection during exit animation so deselecting a component
      // never briefly renders an empty box or flashes the wire action toolbar.
      val liveSelIds = uiState.selectedComponentIds
      val liveWireId = uiState.selectedWireId
      val hasSelection = liveSelIds.isNotEmpty() || liveWireId != null
      var cachedSelIds by remember { mutableStateOf(liveSelIds) }
      var cachedWireId by remember { mutableStateOf(liveWireId) }
      if (hasSelection) {
        cachedSelIds = liveSelIds
        cachedWireId = liveWireId
      }
      val displaySelIds = if (hasSelection) liveSelIds else cachedSelIds
      val displayWireId = if (hasSelection) liveWireId else cachedWireId

      AnimatedVisibility(
        visible = hasSelection,
        enter = slideInVertically(tween(hudDur)) { it / 2 } + fadeIn(tween(hudDur)),
        exit = slideOutVertically(tween(hudDur)) { it / 2 } + fadeOut(tween(hudDur)),
      ) {
        Surface(
          color = tokens.surfaceElevated.copy(alpha = 0.96f),
          border = BorderStroke(1.dp, tokens.borderStrong),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("editor_selection_hud"),
        ) {
          Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (displaySelIds.size == 1) {
              val compId = displaySelIds.first()
              val comp = uiState.project.components.firstOrNull { it.id == compId }
              val def = comp?.let { ComponentCatalog.resolve(it, uiState.project.subcircuitDefinitions) }
              val runtime = uiState.simulation.componentStates[compId]
              if (comp != null && def != null) {
                val hasQuickValue = remember(def.typeId) { EngineeringValueHelper.primaryParamFor(def) != null }
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "${comp.label} · ${catalog.componentName(def)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  if (runtime != null && runtime.meterReading.isNotBlank()) {
                    Text(
                      text = runtime.meterReading,
                      style = TabularMonoMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
                if (runtime != null && (abs(runtime.branchCurrentAmps) > 1e-7 || abs(runtime.powerWatts) > 1e-7 || abs(runtime.voltageDropVolts) > 1e-6 || runtime.operatingRegion.isNotBlank())) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text("V=${UnitFormatter.formatSI(runtime.voltageDropVolts, "V", 2)}", style = TabularMonoMedium, color = tokens.textSecondary)
                    Text("I=${UnitFormatter.formatSI(runtime.branchCurrentAmps, "A", 2)}", style = TabularMonoMedium, color = ActiveCurrentColor)
                    Text(
                      text = if (runtime.powerWatts < -1e-5) strings.format("editor_hud_sup", UnitFormatter.formatSI(abs(runtime.powerWatts), "W", 2)) else strings.format("editor_hud_power", UnitFormatter.formatSI(runtime.powerWatts, "W", 2)),
                      style = TabularMonoMedium,
                      color = if (runtime.powerWatts < -1e-5) SuccessGreenColor else WarningAmberColor,
                    )
                    if (runtime.operatingRegion.isNotBlank()) {
                      Text(strings.operatingRegionLabel(runtime.operatingRegion), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                  }
                }
                Row(
                  modifier = Modifier.horizontalScroll(rememberScrollState()),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (comp.typeId == HierarchicalSubcircuitDef.TYPE_ID) {
                    ContextActionPill(
                      icon = Icons.Rounded.FolderOpen,
                      label = strings["sub_enter_btn"],
                      tint = MaterialTheme.colorScheme.primary,
                      onClick = { haptic(); viewModel.enterSubcircuit(comp.id) },
                      pillHeight = 40.dp,
                      iconSize = 18.dp,
                      modifier = Modifier.testTag("ctx_enter_subcircuit_btn"),
                    )
                  }
                  if (comp.typeId in setOf("spst_switch", "push_button", "toggle_switch", "spdt_switch", "dpst_switch", "dpdt_switch", "rotary_switch", "dip_switch_4", "logic_switch")) {
                    ContextActionPill(
                      icon = Icons.Rounded.ToggleOn,
                      label = strings["editor_ctx_toggle"],
                      tint = MaterialTheme.colorScheme.primary,
                      onClick = { haptic(); viewModel.toggleInteractiveComponent(comp) },
                      pillHeight = 40.dp,
                      iconSize = 18.dp,
                      modifier = Modifier.testTag("ctx_toggle_btn"),
                    )
                  }
                  if (hasQuickValue) {
                    ContextActionPill(
                      icon = Icons.Rounded.Edit,
                      label = strings["editor_ctx_value"],
                      tint = MaterialTheme.colorScheme.primary,
                      onClick = { viewModel.setQuickValueVisible(true) },
                      pillHeight = 40.dp,
                      iconSize = 18.dp,
                      modifier = Modifier.testTag("ctx_quick_value_btn"),
                    )
                  }
                  if (def.pins.isNotEmpty()) {
                    ContextActionPill(
                      icon = Icons.Rounded.Cable,
                      label = strings["editor_ctx_connect"],
                      onClick = { haptic(); viewModel.beginWireConnect(comp.id) },
                      pillHeight = 40.dp,
                      iconSize = 18.dp,
                      modifier = Modifier.testTag("ctx_connect_btn"),
                    )
                  }
                  ContextActionPill(
                    icon = Icons.Rounded.Tune,
                    label = strings["editor_ctx_props"],
                    onClick = {
                      if (useTabletDock) viewModel.setTabletDockPanel(TabletDockPanel.INSPECTOR)
                      else viewModel.setInspectorVisible(true)
                    },
                    pillHeight = 40.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("ctx_properties_btn"),
                  )
                  ContextActionPill(
                    icon = Icons.AutoMirrored.Rounded.RotateRight,
                    label = strings["editor_ctx_rotate"],
                    onClick = { haptic(); viewModel.rotateSelected() },
                    pillHeight = 40.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("ctx_rotate_btn"),
                  )
                  ContextActionPill(
                    icon = Icons.Rounded.Info,
                    label = strings["editor_ctx_info"],
                    onClick = { viewModel.showInfoFor(def) },
                    pillHeight = 40.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("ctx_info_btn"),
                  )
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.Flip,
                    contentDescription = strings["editor_cd_mirror"],
                    onClick = { haptic(); viewModel.mirrorSelected() },
                    buttonSize = 40.dp,
                    iconSize = 20.dp,
                  )
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.ContentCopy,
                    contentDescription = strings["common_copy"],
                    onClick = { viewModel.copySelected() },
                    buttonSize = 40.dp,
                    iconSize = 20.dp,
                  )
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.Delete,
                    contentDescription = strings["editor_cd_delete"],
                    tint = ErrorRedColor,
                    onClick = { haptic(); viewModel.deleteSelected() },
                    buttonSize = 40.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.testTag("ctx_delete_btn"),
                  )
                }
              }
            } else if (displaySelIds.size > 1) {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = strings.format("editor_multi_selected", displaySelIds.size),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 6.dp),
                )
                ContextActionPill(
                  icon = Icons.Rounded.AccountTree,
                  label = strings["editor_btn_make_subcircuit"],
                  tint = MaterialTheme.colorScheme.primary,
                  onClick = { viewModel.setSubcircuitDialogVisible(true) },
                  pillHeight = 40.dp,
                  iconSize = 18.dp,
                  modifier = Modifier.testTag("ctx_make_subcircuit_btn"),
                )
                VoltLabToolbarIconButton(icon = Icons.AutoMirrored.Rounded.RotateRight, contentDescription = strings["editor_cd_rotate_90"], onClick = { haptic(); viewModel.rotateSelected() }, buttonSize = 40.dp, iconSize = 20.dp, modifier = Modifier.testTag("ctx_rotate_btn"))
                VoltLabToolbarIconButton(icon = Icons.Rounded.Flip, contentDescription = strings["editor_cd_mirror"], onClick = { haptic(); viewModel.mirrorSelected() }, buttonSize = 40.dp, iconSize = 20.dp)
                VoltLabToolbarIconButton(icon = Icons.Rounded.ContentCopy, contentDescription = strings["common_copy"], onClick = { viewModel.copySelected() }, buttonSize = 40.dp, iconSize = 20.dp)
                VoltLabToolbarIconButton(icon = Icons.Rounded.AlignVerticalCenter, contentDescription = strings["editor_cd_align_h"], onClick = { viewModel.alignSelectedHorizontalCenter() }, buttonSize = 40.dp, iconSize = 20.dp)
                VoltLabToolbarIconButton(icon = Icons.Rounded.AlignHorizontalCenter, contentDescription = strings["editor_cd_align_v"], onClick = { viewModel.alignSelectedVerticalCenter() }, buttonSize = 40.dp, iconSize = 20.dp)
                if (displaySelIds.size >= 3) {
                  VoltLabToolbarIconButton(icon = Icons.Rounded.ViewColumn, contentDescription = strings["editor_cd_distribute"], onClick = { viewModel.distributeSelectedHorizontally() }, buttonSize = 40.dp, iconSize = 20.dp)
                }
                VoltLabToolbarIconButton(icon = Icons.Rounded.Delete, contentDescription = strings["editor_cd_delete"], tint = ErrorRedColor, onClick = { haptic(); viewModel.deleteSelected() }, buttonSize = 40.dp, iconSize = 20.dp, modifier = Modifier.testTag("ctx_delete_btn"))
              }
            } else if (displayWireId != null) {
              val selectedWire = uiState.project.wires.firstOrNull { it.id == displayWireId }
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                ContextActionPill(
                  icon = Icons.Rounded.Timeline,
                  label = strings["editor_wire_bend"],
                  pillHeight = 40.dp,
                  iconSize = 18.dp,
                  onClick = { viewModel.addBendToSelectedWire() },
                  modifier = Modifier.testTag("ctx_add_wire_bend_btn"),
                )
                if (selectedWire?.waypoints?.isNotEmpty() == true) {
                  ContextActionPill(
                    icon = Icons.Rounded.RestartAlt,
                    label = strings["common_reset"],
                    pillHeight = 40.dp,
                    iconSize = 18.dp,
                    onClick = { viewModel.clearSelectedWireWaypoints() },
                    modifier = Modifier.testTag("ctx_reset_wire_route_btn"),
                  )
                }
                listOf(
                  "auto" to tokens.wireIdleColor,
                  "red" to Color(0xFFF85149),
                  "black" to Color(0xFF6E7681),
                  "blue" to Color(0xFF58A6FF),
                  "green" to Color(0xFF3FB950),
                ).forEach { (tag, swatchColor) ->
                  val isWireCol = (selectedWire?.colorTag ?: "auto") == tag
                  Box(
                    modifier =
                      Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { viewModel.setSelectedWireColor(tag) },
                    contentAlignment = Alignment.Center,
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .size(30.dp)
                          .clip(CircleShape)
                          .background(swatchColor)
                          .border(if (isWireCol) 2.5.dp else 1.2.dp, if (isWireCol) tokens.textPrimary else tokens.borderStrong, CircleShape),
                    )
                  }
                }
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.Delete,
                  contentDescription = strings["editor_cd_delete_wire"],
                  tint = ErrorRedColor,
                  onClick = { haptic(); viewModel.deleteSelected() },
                  buttonSize = 40.dp,
                  iconSize = 20.dp,
                  modifier = Modifier.testTag("ctx_delete_wire_btn"),
                )
              }
            }
          }
        }
      }

      // Sleek Floating Bottom Workbench Dock
      Surface(
        color = tokens.surfaceCard.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, tokens.borderStrong),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val compactDock = maxWidth < 430.dp
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              VoltLabToolbarIconButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = strings["editor_cd_undo"],
                enabled = uiState.canUndo,
                onClick = { viewModel.undo() },
                buttonSize = 42.dp,
                iconSize = 21.dp,
                modifier = Modifier.testTag("undo_btn"),
              )
              VoltLabToolbarIconButton(
                icon = Icons.AutoMirrored.Rounded.Redo,
                contentDescription = strings["editor_cd_redo"],
                enabled = uiState.canRedo,
                onClick = { viewModel.redo() },
                buttonSize = 42.dp,
                iconSize = 21.dp,
                modifier = Modifier.testTag("redo_btn"),
              )
              if (uiState.hasClipboard) {
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.ContentPaste,
                  contentDescription = strings["editor_cd_paste"],
                  onClick = { viewModel.pasteClipboard() },
                  buttonSize = 42.dp,
                  iconSize = 21.dp,
                )
              }
              ContextActionPill(
                icon = Icons.AutoMirrored.Rounded.ShowChart,
                label = if (compactDock) "" else if (uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP) strings["editor_dock_bode"] else strings["editor_dock_scope"],
                onClick = {
                  if (uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP) {
                    viewModel.setAcPlotVisible(true)
                  } else if (useTabletDock) {
                    viewModel.setTabletDockPanel(
                      if (uiState.tabletDockPanel == TabletDockPanel.OSCILLOSCOPE) TabletDockPanel.NONE
                      else TabletDockPanel.OSCILLOSCOPE
                    )
                  } else {
                    viewModel.setOscilloscopeVisible(true)
                  }
                },
                pillHeight = 42.dp,
                iconSize = if (compactDock) 21.dp else 18.dp,
                modifier = Modifier.testTag("open_scope_btn"),
              )
              ContextActionPill(
                icon = Icons.Rounded.ElectricMeter,
                label = if (compactDock) "" else strings["editor_dock_nodes"],
                onClick = {
                  if (useTabletDock) {
                    viewModel.setTabletDockPanel(
                      if (uiState.tabletDockPanel == TabletDockPanel.MULTIMETER) TabletDockPanel.NONE
                      else TabletDockPanel.MULTIMETER
                    )
                  } else {
                    viewModel.setMultimeterVisible(true)
                  }
                },
                pillHeight = 42.dp,
                iconSize = if (compactDock) 21.dp else 18.dp,
                modifier = Modifier.testTag("open_dmm_btn"),
              )
              ContextActionPill(
                icon = Icons.Rounded.Analytics,
                label = if (compactDock) "" else strings["editor_pill_studio"],
                onClick = {
                  if (useTabletDock) {
                    viewModel.setTabletDockPanel(
                      if (uiState.tabletDockPanel == TabletDockPanel.ANALYSIS_STUDIO) TabletDockPanel.NONE
                      else TabletDockPanel.ANALYSIS_STUDIO
                    )
                  } else {
                    viewModel.setAnalysisStudioVisible(true)
                  }
                },
                pillHeight = 42.dp,
                iconSize = if (compactDock) 21.dp else 18.dp,
                modifier = Modifier.testTag("open_analysis_studio_btn"),
              )
              ContextActionPill(
                icon = Icons.Rounded.Lightbulb,
                label = if (compactDock) "" else strings["editor_btn_coach"],
                tint = if ((uiState.overstressSummary?.exceedingCount ?: 0) > 0) ErrorRedColor else null,
                onClick = {
                  if (useTabletDock) {
                    viewModel.setTabletDockPanel(
                      if (uiState.tabletDockPanel == TabletDockPanel.COACH) TabletDockPanel.NONE
                      else TabletDockPanel.COACH
                    )
                  } else {
                    viewModel.setCoachVisible(true)
                  }
                },
                pillHeight = 42.dp,
                iconSize = if (compactDock) 21.dp else 18.dp,
                modifier = Modifier.testTag("open_coach_btn"),
              )
            }

            Button(
              onClick = { viewModel.setPaletteVisible(true) },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              shape = RoundedCornerShape(10.dp),
              contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (compactDock) 10.dp else 14.dp, vertical = 0.dp),
              modifier = Modifier.height(42.dp).testTag("add_component_fab"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = strings["editor_cd_add_part"], modifier = Modifier.size(if (compactDock) 18.dp else 20.dp))
              Spacer(Modifier.width(if (compactDock) 3.dp else 5.dp))
              Text(strings["editor_add_part"], style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
      }

      // Feature J: Resizable Adaptive Tablet Side Dock (maxWidth >= 840.dp)
      if (useTabletDock && uiState.tabletDockPanel != TabletDockPanel.NONE) {
        val clampedDockWidthDp = uiState.tabletDockWidthDp.coerceIn(280f, maxDockW)
        val latestDockWidth by rememberUpdatedState(clampedDockWidthDp)
        Box(
          modifier =
            Modifier
              .width(10.dp)
              .fillMaxHeight()
              .background(tokens.surfaceElevated)
              .pointerInput(maxDockW) {
                detectHorizontalDragGestures { _, dragAmount ->
                  val deltaDp = with(density) { dragAmount.toDp().value }
                  viewModel.setTabletDockWidthDp((latestDockWidth - deltaDp).coerceIn(280f, maxDockW))
                }
              }
              .testTag("tablet_dock_resize_handle"),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier
                .width(3.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.borderStrong),
          )
        }
        VerticalDivider(thickness = 1.dp, color = tokens.borderSubtle)
        Surface(
          color = tokens.surfaceCard,
          modifier =
            Modifier
              .width(clampedDockWidthDp.dp)
              .fillMaxHeight()
              .statusBarsPadding()
              .navigationBarsPadding()
              .onFocusChanged { dockHasFocus = it.hasFocus }
              .testTag("tablet_side_dock"),
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                val dockEntries =
                  listOfNotNull(
                    TabletDockPanel.INSPECTOR to strings["editor_ctx_props"],
                    TabletDockPanel.OSCILLOSCOPE to strings["editor_dock_scope"],
                    TabletDockPanel.ANALYSIS_STUDIO to strings["editor_pill_studio"],
                    TabletDockPanel.MULTIMETER to strings["editor_dock_nodes"],
                    TabletDockPanel.COACH to strings["editor_btn_coach"],
                    if (aiViewModel != null) TabletDockPanel.AI to strings["ai_title"] else null,
                    TabletDockPanel.SIM_SETTINGS to strings["editor_cd_sim_settings"],
                  )
                dockEntries.forEach { (panel, lbl) ->
                  VoltLabFilterChip(
                    selected = uiState.tabletDockPanel == panel,
                    label = lbl,
                    onClick = { viewModel.setTabletDockPanel(panel) },
                    modifier = Modifier.testTag("tablet_dock_tab_${panel.name}"),
                  )
                }
              }
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = strings["common_close"],
                onClick = { viewModel.setTabletDockPanel(TabletDockPanel.NONE) },
                buttonSize = 48.dp,
                iconSize = 20.dp,
                modifier = Modifier.testTag("tablet_dock_close_btn"),
              )
            }
            HorizontalDivider(color = tokens.borderSubtle)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
              when (uiState.tabletDockPanel) {
                TabletDockPanel.INSPECTOR -> {
                  val compId = uiState.selectedComponentIds.firstOrNull()
                  val comp = compId?.let { id -> uiState.project.components.firstOrNull { it.id == id } }
                  val def = comp?.let { ComponentCatalog.resolve(it, uiState.project.subcircuitDefinitions) }
                  if (uiState.selectedComponentIds.size == 1 && comp != null && def != null) {
                    PropertyInspectorContent(
                      component = comp,
                      definition = def,
                      runtimeState = uiState.simulation.componentStates[comp.id],
                      onSave = { lbl, ann, params -> viewModel.updateComponentProperties(comp.id, lbl, ann, params) },
                      onOpenEducationalInfo = { viewModel.showInfoFor(def) },
                      overstressReport = uiState.overstressSummary?.reportsByComponentId?.get(comp.id),
                      toleranceSpec = uiState.project.tolerances[comp.id],
                      onUpdateTolerance = { spec -> viewModel.updateComponentTolerance(comp.id, spec) },
                      onEnterSubcircuit =
                        if (comp.typeId == HierarchicalSubcircuitDef.TYPE_ID) ({ viewModel.enterSubcircuit(comp.id) }) else null,
                      existingLabels = uiState.project.components.filterNot { it.id == comp.id }.map { it.label }.toSet(),
                    )
                  } else {
                    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                      Text(strings["editor_dock_select_part"], style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                    }
                  }
                }
                TabletDockPanel.OSCILLOSCOPE -> {
                  OscilloscopeContent(samples = uiState.simulation.oscilloscopeHistory)
                }
                TabletDockPanel.ANALYSIS_STUDIO -> {
                  AnalysisStudioContent(
                    project = uiState.project,
                    snapshot = uiState.simulation,
                    parameterSweepPoints = uiState.parameterSweepPoints,
                    parameterSweepLabel = uiState.parameterSweepLabel,
                    theveninResult = uiState.theveninResult,
                    onRunDcOp = { viewModel.runSingleDcOpNow() },
                    onRunTransient = { dur, dt -> viewModel.runTransientSnapshot(dur, dt) },
                    onRunAcSweep = { f1, f2, ppd -> viewModel.runAcSweepCustom(f1, f2, ppd) },
                    onRunParamSweep = { cid, pk, sv, ev, st, logS, pn -> viewModel.runParameterSweep(cid, pk, sv, ev, st, logS, pn) },
                    onComputeThevenin = { a, b -> viewModel.computeTheveninForNets(a, b) },
                    onHighlightComponent = { cid -> viewModel.highlightComponentFromAnalysis(cid) },
                    overstressSummary = uiState.overstressSummary,
                    monteCarloConfig = uiState.monteCarloConfig,
                    monteCarloResult = uiState.monteCarloResult,
                    monteCarloRunning = uiState.monteCarloRunning,
                    monteCarloProgress = uiState.monteCarloProgress,
                    onUpdateMonteCarloConfig = { fn -> viewModel.updateMonteCarloConfig(fn) },
                    onRunMonteCarlo = { viewModel.runMonteCarlo() },
                    onCancelMonteCarlo = { viewModel.cancelMonteCarlo() },
                    onHighlightComponents = { ids -> viewModel.highlightCoachTargets(ids) },
                  )
                }
                TabletDockPanel.MULTIMETER -> {
                  MultimeterDiagnosticsContent(
                    components = uiState.project.components,
                    snapshot = uiState.simulation,
                    project = uiState.project,
                    onRunDcSolve = { viewModel.runSingleDcOpNow() },
                  )
                }
                TabletDockPanel.COACH -> {
                  TroubleshootingCoachContent(
                    report = uiState.troubleshootingCoachReport,
                    snapshot = uiState.simulation,
                    onHighlightTargets = { ids -> viewModel.highlightCoachTargets(ids) },
                    onRefresh = { viewModel.refreshTroubleshootingCoach() },
                  )
                }
                TabletDockPanel.AI -> {
                  aiViewModel?.let { vm ->
                    VoltLabAiContent(
                      aiViewModel = vm,
                      aiSettings = aiSettings,
                      project = uiState.project,
                      simulation = uiState.simulation,
                      selectedComponentIds = uiState.selectedComponentIds,
                      onClose = { viewModel.setTabletDockPanel(TabletDockPanel.NONE) },
                      onOpenAiSettings = {
                        viewModel.setTabletDockPanel(TabletDockPanel.NONE)
                        onOpenAiSettings()
                      },
                      onSelectComponentFromAi = { ref -> viewModel.focusComponentFromAi(ref.componentId) },
                      isDocked = true,
                    )
                  }
                }
                TabletDockPanel.SIM_SETTINGS -> {
                  SimulationSettingsContent(
                    settings = uiState.project.simulationSettings,
                    onApply = { mode, dt, dur, spd, f1, f2 ->
                      viewModel.updateSimulationSettings(mode, dt, dur, spd, f1, f2)
                    },
                  )
                }
                TabletDockPanel.NONE -> Unit
              }
            }
          }
        }
      }
    }

  // Editor Sheets
  if (uiState.showPaletteSheet) {
    val combinedSubcircuits = remember(uiState.project.subcircuitDefinitions, preferences.hierarchicalSubcircuits) {
      (uiState.project.subcircuitDefinitions + preferences.hierarchicalSubcircuits).distinctBy { it.id }
    }
    ComponentPaletteSheet(
      visualizationMode = uiState.visualizationMode,
      onSelectComponent = { def ->
        haptic()
        viewModel.addComponentAtCenter(def, preferences)
      },
      onInspectInfo = { def -> viewModel.showInfoFor(def) },
      onDismiss = { viewModel.setPaletteVisible(false) },
      favoriteIds = preferences.favoriteComponentIds,
      recentIds = preferences.recentComponentIds,
      customComponents = preferences.customComponents,
      onToggleFavorite = { viewModel.toggleFavoritePart(it) },
      onSelectCustomComponent = { custom ->
        haptic()
        viewModel.addCustomComponentAtCenter(custom, preferences)
      },
      onCreateCustomComponent = { showCustomBlockDialog = true },
      hierarchicalSubcircuits = combinedSubcircuits,
      onSelectHierarchicalSubcircuit = { sub ->
        haptic()
        viewModel.addHierarchicalSubcircuitAtCenter(sub, preferences)
      },
    )
  }

  if (uiState.showInspectorSheet && !useTabletDock && uiState.selectedComponentIds.size == 1) {
    val compId = uiState.selectedComponentIds.first()
    val comp = uiState.project.components.firstOrNull { it.id == compId }
    val def = comp?.let { ComponentCatalog.resolve(it, uiState.project.subcircuitDefinitions) }
    if (comp != null && def != null) {
      PropertyInspectorSheet(
        component = comp,
        definition = def,
        runtimeState = uiState.simulation.componentStates[comp.id],
        onSave = { lbl, ann, params -> viewModel.updateComponentProperties(comp.id, lbl, ann, params) },
        onOpenEducationalInfo = { viewModel.showInfoFor(def) },
        onDismiss = { viewModel.setInspectorVisible(false) },
        overstressReport = uiState.overstressSummary?.reportsByComponentId?.get(comp.id),
        toleranceSpec = uiState.project.tolerances[comp.id],
        onUpdateTolerance = { spec -> viewModel.updateComponentTolerance(comp.id, spec) },
        onEnterSubcircuit =
          if (comp.typeId == HierarchicalSubcircuitDef.TYPE_ID) {
            {
              viewModel.setInspectorVisible(false)
              viewModel.enterSubcircuit(comp.id)
            }
          } else null,
        onSaveSubcircuitToLibrary =
          if (comp.typeId == HierarchicalSubcircuitDef.TYPE_ID && subcircuitLibraryRepository != null) {
            val subId = comp.params["subcircuitId"]
            val subDef = uiState.project.subcircuitDefinitions.firstOrNull { it.id == subId }
            if (subDef != null) {
              {
                scope.launch {
                  subcircuitLibraryRepository.saveSubcircuit(subDef)
                  viewModel.showToast(strings.format("sublib_saved_toast", subDef.name))
                }
              }
            } else null
          } else null,
        onCopySubcircuit =
          if (comp.typeId == HierarchicalSubcircuitDef.TYPE_ID) {
            val subId = comp.params["subcircuitId"]
            val subDef = uiState.project.subcircuitDefinitions.firstOrNull { it.id == subId }
            if (subDef != null) {
              {
                SubcircuitClipboard.copy(subDef)
                viewModel.showToast(strings.format("sublib_copied_toast", subDef.name))
              }
            } else null
          } else null,
        existingLabels = uiState.project.components.filterNot { it.id == comp.id }.map { it.label }.toSet(),
      )
    }
  }

  uiState.infoComponentDef?.let { def ->
    ComponentInfoSheet(
      definition = def,
      onDismiss = { viewModel.showInfoFor(null) },
    )
  }

  if (uiState.showOscilloscopeSheet && !useTabletDock) {
    OscilloscopeSheet(
      samples = uiState.simulation.oscilloscopeHistory,
      onDismiss = { viewModel.setOscilloscopeVisible(false) },
    )
  }

  if (uiState.showAcPlotSheet) {
    AcBodePlotSheet(
      points = uiState.simulation.acSweepPoints,
      onDismiss = { viewModel.setAcPlotVisible(false) },
      onOpenPhasor = { freq -> viewModel.setPhasorVisible(true, freq) },
    )
  }

  if (uiState.showMultimeterSheet && !useTabletDock) {
    MultimeterDiagnosticsSheet(
      components = uiState.project.components,
      snapshot = uiState.simulation,
      onDismiss = { viewModel.setMultimeterVisible(false) },
      project = uiState.project,
      onRunDcSolve = { viewModel.runSingleDcOpNow() },
    )
  }

  if (uiState.showAnalysisStudioSheet && !useTabletDock) {
    AnalysisStudioSheet(
      project = uiState.project,
      snapshot = uiState.simulation,
      parameterSweepPoints = uiState.parameterSweepPoints,
      parameterSweepLabel = uiState.parameterSweepLabel,
      theveninResult = uiState.theveninResult,
      onRunDcOp = { viewModel.runSingleDcOpNow() },
      onRunTransient = { dur, dt -> viewModel.runTransientSnapshot(dur, dt) },
      onRunAcSweep = { f1, f2, ppd -> viewModel.runAcSweepCustom(f1, f2, ppd) },
      onRunParamSweep = { cid, pk, sv, ev, st, logS, pn -> viewModel.runParameterSweep(cid, pk, sv, ev, st, logS, pn) },
      onComputeThevenin = { a, b -> viewModel.computeTheveninForNets(a, b) },
      onHighlightComponent = { cid -> viewModel.highlightComponentFromAnalysis(cid) },
      onDismiss = { viewModel.setAnalysisStudioVisible(false) },
      overstressSummary = uiState.overstressSummary,
      monteCarloConfig = uiState.monteCarloConfig,
      monteCarloResult = uiState.monteCarloResult,
      monteCarloRunning = uiState.monteCarloRunning,
      monteCarloProgress = uiState.monteCarloProgress,
      onUpdateMonteCarloConfig = { fn -> viewModel.updateMonteCarloConfig(fn) },
      onRunMonteCarlo = { viewModel.runMonteCarlo() },
      onCancelMonteCarlo = { viewModel.cancelMonteCarlo() },
      onHighlightComponents = { ids -> viewModel.highlightCoachTargets(ids) },
    )
  }

  if (uiState.showCoachSheet && !useTabletDock) {
    TroubleshootingCoachSheet(
      report = uiState.troubleshootingCoachReport,
      snapshot = uiState.simulation,
      onHighlightTargets = { ids -> viewModel.highlightCoachTargets(ids) },
      onRefresh = { viewModel.refreshTroubleshootingCoach() },
      onDismiss = { viewModel.setCoachVisible(false) },
    )
  }

  if (uiState.showFunctionGenSheet) {
    FunctionGeneratorSheet(
      components = uiState.project.components,
      onUpdateParams = { cid, newParams ->
        val target = uiState.project.components.firstOrNull { it.id == cid }
        if (target != null) {
          viewModel.updateComponentProperties(cid, target.label, target.annotation, newParams)
        }
      },
      onAddFunctionGenerator = {
        ComponentCatalog.find("function_generator")?.let { viewModel.addComponentAtCenter(it, preferences) }
      },
      onDismiss = { viewModel.setFunctionGenVisible(false) },
    )
  }

  if (uiState.showExportSnapshotsSheet) {
    ExportAndSnapshotsSheet(
      project = uiState.project,
      snapshot = uiState.simulation,
      onSaveSnapshot = { name -> viewModel.saveSimulationSnapshot(name) },
      onRestoreSnapshot = { id -> viewModel.restoreSnapshot(id) },
      onDeleteSnapshot = { id -> viewModel.deleteSnapshot(id) },
      onStatusToast = { msg -> viewModel.showToast(msg) },
      onDismiss = { viewModel.setExportSnapshotsVisible(false) },
      onExportSpiceNetlist = { viewModel.exportSpiceNetlist() },
      onOpenQrShare = { viewModel.setQrShareVisible(true) },
      onOpenLabReport = {
        viewModel.setExportSnapshotsVisible(false)
        viewModel.setLabReportVisible(true)
      },
      onOpenBom = {
        viewModel.setExportSnapshotsVisible(false)
        showBomSheet = true
      },
      onRenameSnapshot = { id, newName -> viewModel.renameSnapshot(id, newName) },
    )
  }

  if (showBomSheet) {
    val checklistMap =
      if (bomChecklistRepository != null) {
        val collected by bomChecklistRepository.observeForProject(uiState.project.id).collectAsStateWithLifecycle(initialValue = emptyMap())
        collected
      } else emptyMap()
    BomSheet(
      project = uiState.project,
      checklist = checklistMap,
      onUpdateChecklist = { key, st ->
        if (bomChecklistRepository != null) {
          scope.launch { bomChecklistRepository.saveState(uiState.project.id, key, st) }
        }
      },
      onResetChecklist = {
        if (bomChecklistRepository != null) {
          scope.launch { bomChecklistRepository.resetForProject(uiState.project.id) }
        }
      },
      onApplyStandardValue = { ids, pKey, raw ->
        viewModel.applyParamToComponents(ids, pKey, raw)
      },
      onLocateComponents = { ids ->
        viewModel.focusComponents(ids)
      },
      onStatusToast = { msg -> viewModel.showToast(msg) },
      onDismiss = { showBomSheet = false },
    )
  }

  if (uiState.showLabReportSheet) {
    LabReportSheet(
      project = uiState.project,
      snapshot = uiState.simulation,
      onStatusToast = { msg -> viewModel.showToast(msg) },
      onDismiss = { viewModel.setLabReportVisible(false) },
    )
  }

  if (uiState.showToolkitSheet) {
    ToolkitSheet(
      onInsertSubcircuit = { bp ->
        haptic()
        viewModel.insertGeneratedSubcircuit(bp)
      },
      onDismiss = { viewModel.setToolkitVisible(false) },
    )
  }

  if (uiState.showPhasorSheet) {
    AcPhasorSheet(
      project = uiState.project,
      acSweepPoints = uiState.simulation.acSweepPoints,
      initialFrequencyHz = uiState.phasorInitialFreqHz,
      onHighlightComponent = { cid -> viewModel.highlightComponentFromAnalysis(cid) },
      onDismiss = { viewModel.setPhasorVisible(false) },
    )
  }

  if (uiState.showMathSolverSheet) {
    MathSolverSheet(
      project = uiState.project,
      snapshot = uiState.simulation,
      onHighlightComponents = { ids -> viewModel.highlightCoachTargets(ids) },
      onDismiss = { viewModel.setMathSolverVisible(false) },
    )
  }

  if (uiState.showQrShareDialog) {
    val safeName = uiState.project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "voltlab_circuit" }
    QrCodeAndShareDialog(
      project = uiState.project,
      onDismiss = { viewModel.setQrShareVisible(false) },
      onExportJson = { jsonShareLauncher.launch("$safeName.voltlab.json") },
      onExportSpice = { spiceShareLauncher.launch("$safeName.cir") },
    )
  }

  if (uiState.showSubcircuitDialog && uiState.selectedComponentIds.size >= 2) {
    SubcircuitCreationDialog(
      project = uiState.project,
      selectedIds = uiState.selectedComponentIds,
      onDismiss = { viewModel.setSubcircuitDialogVisible(false) },
      onConfirm = { name, prefix, ports ->
        haptic()
        viewModel.createHierarchicalSubcircuit(name, uiState.selectedComponentIds, ports, prefix)
      },
    )
  }

  uiState.pendingSubcircuitSaveChoice?.let { saveChoice ->
    SubcircuitSaveChoiceDialog(
      choice = saveChoice,
      onDismiss = { viewModel.cancelExitSubcircuit() },
      onUpdateAll = { viewModel.resolveExitSubcircuit(updateAllInstances = true) },
      onUnlinkCopy = { viewModel.resolveExitSubcircuit(updateAllInstances = false) },
    )
  }

  uiState.autoLayoutPreviewPlan?.let { layoutPlan ->
    AutoLayoutPreviewDialog(
      plan = layoutPlan,
      onDismiss = { viewModel.dismissAutoArrangePreview() },
      onApply = {
        haptic()
        viewModel.confirmAutoArrange()
      },
    )
  }

  if (uiState.showAnnotationDialog) {
    val editing = uiState.editingAnnotation
    AnnotationEditDialog(
      initial = editing,
      onSave = { txt, col ->
        if (editing == null) viewModel.addAnnotation(txt, col)
        else viewModel.updateAnnotation(editing.id, txt, col)
      },
      onDelete = editing?.let { ann -> { viewModel.deleteAnnotation(ann.id) } },
      onDismiss = { viewModel.setAnnotationDialogVisible(false, null) },
    )
  }

  if (showTemplatesSheet) {
    TemplatesPickerSheet(
      onSelectTemplate = { tpl -> viewModel.replaceProjectFromTemplate(tpl) },
      onDismiss = { showTemplatesSheet = false },
    )
  }

  if (showCustomBlockDialog) {
    CustomComponentBuilderDialog(
      onSaveCustomComponent = { def ->
        viewModel.saveCustomComponent(def)
        viewModel.addCustomComponentAtCenter(def, preferences)
      },
      onDismiss = { showCustomBlockDialog = false },
    )
  }

  if (uiState.showSimSettingsSheet && !useTabletDock) {
    SimulationSettingsSheet(
      settings = uiState.project.simulationSettings,
      onApply = { mode, dt, dur, spd, f1, f2 ->
        viewModel.updateSimulationSettings(mode, dt, dur, spd, f1, f2)
        viewModel.setSimSettingsVisible(false)
      },
      onDismiss = { viewModel.setSimSettingsVisible(false) },
    )
  }

  if (uiState.showQuickValueDialog && uiState.selectedComponentIds.size == 1) {
    val compId = uiState.selectedComponentIds.first()
    val comp = uiState.project.components.firstOrNull { it.id == compId }
    val def = comp?.let { ComponentCatalog.resolve(it, uiState.project.subcircuitDefinitions) }
    if (comp != null && def != null) {
      QuickValueEditDialog(
        component = comp,
        definition = def,
        onApplyValue = { key, rawVal -> viewModel.updateSingleParam(comp.id, key, rawVal) },
        onApplyParams = { updates -> viewModel.updateComponentParams(comp.id, updates) },
        onOpenFullInspector = {
          if (useTabletDock) viewModel.setTabletDockPanel(TabletDockPanel.INSPECTOR)
          else viewModel.setInspectorVisible(true)
        },
        onDismiss = { viewModel.setQuickValueVisible(false) },
      )
    }
  }

  uiState.longPressMenuComponentId?.let { menuCompId ->
    val comp = uiState.project.components.firstOrNull { it.id == menuCompId }
    val def = comp?.let { ComponentCatalog.resolve(it, uiState.project.subcircuitDefinitions) }
    if (comp != null && def != null) {
      val hasQuick = remember(def.typeId) { EngineeringValueHelper.primaryParamFor(def) != null }
      ComponentContextMenuDialog(
        component = comp,
        definition = def,
        hasQuickValue = hasQuick,
        onQuickValue = {
          viewModel.selectComponents(setOf(comp.id), null)
          viewModel.setQuickValueVisible(true)
        },
        onProperties = {
          viewModel.selectComponents(setOf(comp.id), null)
          if (useTabletDock) viewModel.setTabletDockPanel(TabletDockPanel.INSPECTOR)
          else viewModel.setInspectorVisible(true)
        },
        onConnectPin = { pinId -> viewModel.beginWireConnect(comp.id, pinId) },
        onRotate = {
          haptic()
          viewModel.selectComponents(setOf(comp.id), null)
          viewModel.rotateSelected()
        },
        onMirror = {
          haptic()
          viewModel.selectComponents(setOf(comp.id), null)
          viewModel.mirrorSelected()
        },
        onDuplicate = {
          haptic()
          viewModel.selectComponents(setOf(comp.id), null)
          viewModel.duplicateSelected()
        },
        onInfo = { viewModel.showInfoFor(def) },
        onDelete = {
          haptic()
          viewModel.selectComponents(setOf(comp.id), null)
          viewModel.deleteSelected()
        },
        onDismiss = { viewModel.showLongPressMenu(null) },
      )
    }
  }

  val aiTransitionDur = if (tokens.animationsEnabled) 210 else 0
  AnimatedVisibility(
    visible = showAiSheet && !useTabletDock && aiViewModel != null,
    enter =
      fadeIn(tween(aiTransitionDur)) +
        slideInVertically(tween(aiTransitionDur)) { (it * 0.06f).toInt() } +
        scaleIn(tween(aiTransitionDur), initialScale = 0.97f),
    exit =
      fadeOut(tween((aiTransitionDur * 0.8f).toInt())) +
        slideOutVertically(tween((aiTransitionDur * 0.8f).toInt())) { (it * 0.05f).toInt() } +
        scaleOut(tween((aiTransitionDur * 0.8f).toInt()), targetScale = 0.98f),
  ) {
    aiViewModel?.let { vm ->
      VoltLabAiOverlay(
        aiViewModel = vm,
        aiSettings = aiSettings,
        project = uiState.project,
        simulation = uiState.simulation,
        selectedComponentIds = uiState.selectedComponentIds,
        onClose = { showAiSheet = false },
        onOpenAiSettings = {
          showAiSheet = false
          onOpenAiSettings()
        },
        onSelectComponentFromAi = { ref ->
          showAiSheet = false
          viewModel.focusComponentFromAi(ref.componentId)
        },
      )
    }
  }
  }
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
  val tokens = VoltLabThemeTokens.current
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
  }
}

@Composable
private fun ContextActionPill(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color? = null,
  pillHeight: Dp = 40.dp,
  iconSize: Dp = 18.dp,
) {
  val tokens = VoltLabThemeTokens.current
  val fg = tint ?: tokens.textPrimary
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && tokens.animationsEnabled) 0.94f else 1f,
    animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
    label = "ctx_pill_press_scale",
  )
  val sizeMod = if (label.isEmpty()) modifier.size(pillHeight) else modifier.height(pillHeight)
  Surface(
    onClick = onClick,
    interactionSource = interaction,
    shape = RoundedCornerShape(10.dp),
    color = tokens.surfaceMuted,
    border = BorderStroke(1.dp, tokens.borderSubtle),
    modifier = sizeMod.scale(scale),
  ) {
    if (label.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = "action", tint = fg, modifier = Modifier.size(iconSize))
      }
    } else {
      Row(
        modifier = Modifier.fillMaxHeight().padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
      ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(iconSize))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}

@Composable
private fun SimulationSettingsSheet(
  settings: SimulationSettings,
  onApply: (AnalysisMode, Double, Double, Float, Double, Double) -> Unit,
  onDismiss: () -> Unit,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    SimulationSettingsContent(
      settings = settings,
      onApply = onApply,
    )
  }
}

@Composable
private fun SimulationSettingsContent(
  settings: SimulationSettings,
  onApply: (AnalysisMode, Double, Double, Float, Double, Double) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var mode by remember(settings) { mutableStateOf(settings.analysisMode) }
  var dtText by remember(settings) { mutableStateOf(settings.timeStepSec.toString()) }
  var durText by remember(settings) { mutableStateOf(settings.durationSec.toString()) }
  var speed by remember(settings) { mutableFloatStateOf(settings.speedMultiplier) }
  var fStartText by remember(settings) { mutableStateOf(settings.acStartHz.toString()) }
  var fStopText by remember(settings) { mutableStateOf(settings.acStopHz.toString()) }

  fun parseFinite(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

  val dtParsed = parseFinite(dtText)
  val durParsed = parseFinite(durText)
  val fStartParsed = parseFinite(fStartText)
  val fStopParsed = parseFinite(fStopText)

  val dtInvalid = mode == AnalysisMode.TRANSIENT && (dtParsed == null || dtParsed < 1e-6 || dtParsed > 0.05)
  val durInvalid =
    mode == AnalysisMode.TRANSIENT &&
      (durParsed == null ||
        durParsed <= 0.0 ||
        durParsed > 60.0 ||
        (dtParsed != null && dtParsed >= 1e-6 && (durParsed < dtParsed || durParsed / dtParsed > 200_000.0)))
  val fStartInvalid = mode == AnalysisMode.AC_SWEEP && (fStartParsed == null || fStartParsed < 0.1 || fStartParsed > 1e9)
  val fStopInvalid =
    mode == AnalysisMode.AC_SWEEP &&
      (fStopParsed == null || fStopParsed > 1e9 || (fStartParsed != null && fStopParsed <= fStartParsed))
  val isFormValid = !dtInvalid && !durInvalid && !fStartInvalid && !fStopInvalid

  Column(
    modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(strings["sim_settings_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
      Text(strings["sim_settings_sub"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
    }

    Text(strings["sim_settings_mode"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
    VoltLabSegmentedControl(
      items = AnalysisMode.entries,
      selected = mode,
      labelProvider = { m ->
        when (m) {
          AnalysisMode.DC_OP -> strings["sim_settings_mode_dc"]
          AnalysisMode.TRANSIENT -> strings["sim_settings_mode_transient"]
          AnalysisMode.AC_SWEEP -> strings["sim_settings_mode_ac"]
        }
      },
      onSelect = { mode = it },
    )

    if (mode == AnalysisMode.TRANSIENT) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(strings["sim_settings_live_speed"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
        Text(String.format(strings.language.locale, "%.2fx", speed), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
      }
      Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.25f..5.0f)
      OutlinedTextField(
        value = dtText,
        onValueChange = { dtText = it },
        label = { Text(strings["sim_settings_dt"]) },
        isError = dtInvalid,
        supportingText = if (dtInvalid) ({ Text(strings["sim_settings_err_dt"]) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("sim_settings_dt_input"),
      )
      OutlinedTextField(
        value = durText,
        onValueChange = { durText = it },
        label = { Text(strings["sim_settings_dur"]) },
        isError = durInvalid,
        supportingText = if (durInvalid) ({ Text(strings["sim_settings_err_dur"]) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("sim_settings_dur_input"),
      )
    } else if (mode == AnalysisMode.AC_SWEEP) {
      OutlinedTextField(
        value = fStartText,
        onValueChange = { fStartText = it },
        label = { Text(strings["sim_settings_ac_start"]) },
        isError = fStartInvalid,
        supportingText = if (fStartInvalid) ({ Text(strings["sim_settings_err_freq"]) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("sim_settings_fstart_input"),
      )
      OutlinedTextField(
        value = fStopText,
        onValueChange = { fStopText = it },
        label = { Text(strings["sim_settings_ac_stop"]) },
        isError = fStopInvalid,
        supportingText = if (fStopInvalid) ({ Text(strings["sim_settings_err_freq"]) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("sim_settings_fstop_input"),
      )
    }

    Button(
      onClick = {
        if (!isFormValid) return@Button
        val fallbackDt = settings.timeStepSec.coerceIn(1e-6, 0.05)
        val finalDt =
          if (mode == AnalysisMode.TRANSIENT) (dtParsed ?: fallbackDt)
          else dtParsed?.takeIf { it in 1e-6..0.05 } ?: fallbackDt
        val fallbackDur = settings.durationSec.coerceIn(finalDt, 60.0)
        val finalDur =
          if (mode == AnalysisMode.TRANSIENT) (durParsed ?: fallbackDur)
          else durParsed?.takeIf { it >= finalDt && it <= 60.0 && it / finalDt <= 200_000.0 } ?: fallbackDur
        val fallbackFStart = settings.acStartHz.coerceIn(0.1, 1e9)
        val finalFStart =
          if (mode == AnalysisMode.AC_SWEEP) (fStartParsed ?: fallbackFStart)
          else fStartParsed?.takeIf { it in 0.1..1e9 } ?: fallbackFStart
        val fallbackFStop = settings.acStopHz.coerceAtLeast(finalFStart * 10.0)
        val finalFStop =
          if (mode == AnalysisMode.AC_SWEEP) (fStopParsed ?: fallbackFStop)
          else fStopParsed?.takeIf { it > finalFStart && it <= 1e9 } ?: fallbackFStop
        onApply(mode, finalDt, finalDur, speed.coerceIn(0.25f, 5.0f), finalFStart, finalFStop)
      },
      enabled = isFormValid,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sim_settings_apply_btn"),
    ) {
      Text(strings["sim_settings_apply"])
    }
    Spacer(Modifier.height(16.dp))
  }
}
