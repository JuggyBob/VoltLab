package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlignHorizontalCenter
import androidx.compose.material.icons.rounded.AlignVerticalCenter
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.HighlightAlt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StickyNote2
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.model.AiSettings
import com.example.ai.ui.VoltLabAiOverlay
import com.example.ai.ui.VoltLabAiViewModel
import com.example.catalog.ComponentCatalog
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.AnalysisMode
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.EngineeringValueHelper
import com.example.model.SimulationSettings
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.WarningSeverity
import com.example.ui.components.AcBodePlotSheet
import com.example.ui.components.AnalysisStudioSheet
import com.example.ui.components.AnnotationEditDialog
import com.example.ui.components.ComponentContextMenuDialog
import com.example.ui.components.ComponentInfoSheet
import com.example.ui.components.ComponentPaletteSheet
import com.example.ui.components.CustomComponentBuilderDialog
import com.example.ui.components.ExportAndSnapshotsSheet
import com.example.ui.components.FunctionGeneratorSheet
import com.example.ui.components.MultimeterDiagnosticsSheet
import com.example.ui.components.OscilloscopeSheet
import com.example.ui.components.PropertyInspectorSheet
import com.example.ui.components.QuickValueEditDialog
import com.example.ui.components.TemplatesPickerSheet
import com.example.ui.components.VoltLabBottomSheet
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabStatusPill
import com.example.ui.components.VoltLabToolbarIconButton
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
import kotlin.math.abs
import kotlin.math.roundToInt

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
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val view = LocalView.current
  val snackbarHostState = remember { SnackbarHostState() }

  fun haptic() {
    if (preferences.hapticFeedbackEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
  }

  var showOverlayMenu by remember { mutableStateOf(false) }
  var showWorkbenchMenu by remember { mutableStateOf(false) }
  var zoomControlsExpanded by remember { mutableStateOf(false) }
  var showTemplatesSheet by remember { mutableStateOf(false) }
  var showCustomBlockDialog by remember { mutableStateOf(false) }
  var showAiSheet by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.statusToast) {
    val msg = uiState.statusToast
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.showToast(null)
    }
  }

  val combinedHighlights = remember(highlightedComponentIds, uiState.highlightedAnalysisIds) {
    highlightedComponentIds + uiState.highlightedAnalysisIds
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(tokens.canvasBg)
        .focusable()
        .onPreviewKeyEvent { evt ->
          if (evt.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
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
    // Interactive Circuit Canvas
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
        viewModel.toggleInteractiveComponent(comp)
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
      autoFitKey = if (uiState.isLoaded) "${uiState.project.id}_${uiState.loadSequence}" else null,
      onAutoFitViewport = { w, h, cell -> viewModel.fitToScreen(w, h, cell) },
      modifier = Modifier.fillMaxSize().testTag("circuit_canvas"),
    )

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
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            VoltLabToolbarIconButton(
              icon = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = strings["editor_cd_back"],
              onClick = onNavigateBack,
              buttonSize = 42.dp,
              iconSize = 21.dp,
              modifier = Modifier.testTag("editor_back_btn"),
            )

            Column(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { viewModel.setMultimeterVisible(true) }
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
            Surface(
              onClick = {
                haptic()
                viewModel.togglePlayPauseSimulation()
              },
              shape = RoundedCornerShape(10.dp),
              color = if (isRunning) WarningAmberColor else MaterialTheme.colorScheme.primary,
              modifier = Modifier.widthIn(min = 42.dp).height(42.dp).testTag("sim_run_pause_btn"),
            ) {
              val fg = if (isRunning) WarningAmberColor.contrastingContentColor() else MaterialTheme.colorScheme.onPrimary
              Row(
                modifier = Modifier.padding(horizontal = if (compactTop) 9.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(
                  imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (isRunning) strings["editor_cd_pause"] else strings["editor_cd_run"],
                  tint = fg,
                  modifier = Modifier.size(20.dp),
                )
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
                iconSize = 21.dp,
                modifier = Modifier.testTag("sim_stop_btn"),
              )
            }

            // Visualization Mode Toggle (Schematic / Realistic)
            Surface(
              onClick = {
                haptic()
                val next =
                  if (uiState.visualizationMode == VisualizationMode.SCHEMATIC) VisualizationMode.REALISTIC
                  else VisualizationMode.SCHEMATIC
                viewModel.setVisualizationMode(next)
              },
              shape = RoundedCornerShape(10.dp),
              color = tokens.surfaceMuted,
              border = BorderStroke(1.dp, tokens.borderSubtle),
              modifier = Modifier.widthIn(min = 42.dp).height(42.dp).testTag("toggle_vis_mode_btn"),
            ) {
              Box(modifier = Modifier.padding(horizontal = if (compactTop) 8.dp else 10.dp), contentAlignment = Alignment.Center) {
                Text(
                  text =
                    if (compactTop) {
                      if (uiState.visualizationMode == VisualizationMode.SCHEMATIC) "SCH" else "3D"
                    } else {
                      strings.visModeLabel(uiState.visualizationMode)
                    },
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                )
              }
            }

            // Overlay Cycle Menu
            Box {
              Surface(
                onClick = { showOverlayMenu = true },
                shape = RoundedCornerShape(10.dp),
                color = if (uiState.overlayMode != ElectricalOverlayMode.NONE) tokens.accentSoftFill else tokens.surfaceMuted,
                border = BorderStroke(1.dp, if (uiState.overlayMode != ElectricalOverlayMode.NONE) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else tokens.borderSubtle),
                modifier = Modifier.widthIn(min = 42.dp).height(42.dp).testTag("vis_overlay_btn"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = if (compactTop) 9.dp else 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Rounded.Layers, contentDescription = strings["editor_cd_overlay"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                  if (!compactTop || uiState.overlayMode != ElectricalOverlayMode.NONE) {
                    Text(
                      text = strings.overlayShortLabel(uiState.overlayMode),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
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
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.AutoAwesome,
                contentDescription = strings["ai_cd_open"],
                onClick = { haptic(); showAiSheet = true },
                tint = MaterialTheme.colorScheme.primary,
                buttonSize = 42.dp,
                iconSize = 21.dp,
                modifier = Modifier.testTag("editor_ai_btn"),
              )
            }

          // Workbench Overflow Menu (Studio, WaveGen, Sim Settings, Save, Notes, Templates, Export)
          Box {
            VoltLabToolbarIconButton(
              icon = Icons.Rounded.MoreVert,
              contentDescription = strings["editor_tools_menu"],
              onClick = { showWorkbenchMenu = true },
              buttonSize = 42.dp,
              iconSize = 21.dp,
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
                onClick = { showWorkbenchMenu = false; viewModel.setSimSettingsVisible(true) },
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
                leadingIcon = { Icon(Icons.Rounded.Waves, contentDescription = null) },
                text = { Text(strings["editor_pill_gen"]) },
                onClick = { showWorkbenchMenu = false; viewModel.setFunctionGenVisible(true) },
                modifier = Modifier.testTag("open_func_gen_btn"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.StickyNote2, contentDescription = null) },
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

        // Unobtrusive Top-Right Collapsible Zoom + Marquee Pill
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
                  modifier = Modifier.size(32.dp),
                )
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.CenterFocusStrong,
                  contentDescription = strings["editor_cd_fit"],
                  onClick = { viewModel.fitToScreen() },
                  modifier = Modifier.size(32.dp),
                )
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.ZoomIn,
                  contentDescription = strings["editor_cd_zoom_in"],
                  onClick = { viewModel.updatePanZoom(uiState.panOffsetPx, (uiState.zoom * 1.25f).coerceIn(0.35f, 3.2f)) },
                  modifier = Modifier.size(32.dp),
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
              modifier = Modifier.size(32.dp),
            )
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
          .padding(horizontal = 10.dp, vertical = 8.dp),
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
      AnimatedVisibility(
        visible = uiState.selectedComponentIds.isNotEmpty() || uiState.selectedWireId != null,
        enter = slideInVertically(tween(hudDur)) { it / 2 } + fadeIn(tween(hudDur)),
        exit = slideOutVertically(tween(hudDur)) { it / 2 } + fadeOut(tween(hudDur)),
      ) {
        Surface(
          color = tokens.surfaceElevated.copy(alpha = 0.96f),
          border = BorderStroke(1.dp, tokens.borderStrong),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (uiState.selectedComponentIds.size == 1) {
              val compId = uiState.selectedComponentIds.first()
              val comp = uiState.project.components.firstOrNull { it.id == compId }
              val def = comp?.let { ComponentCatalog.find(it.typeId) }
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
                  if (comp.typeId in setOf("spst_switch", "push_button", "toggle_switch", "spdt_switch", "dpst_switch", "dpdt_switch", "logic_switch")) {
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
                    onClick = { viewModel.setInspectorVisible(true) },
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
            } else if (uiState.selectedComponentIds.size > 1) {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = strings.format("editor_multi_selected", uiState.selectedComponentIds.size),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 6.dp),
                )
                VoltLabToolbarIconButton(icon = Icons.AutoMirrored.Rounded.RotateRight, contentDescription = strings["editor_cd_rotate_90"], onClick = { haptic(); viewModel.rotateSelected() }, buttonSize = 40.dp, iconSize = 20.dp, modifier = Modifier.testTag("ctx_rotate_btn"))
                VoltLabToolbarIconButton(icon = Icons.Rounded.Flip, contentDescription = strings["editor_cd_mirror"], onClick = { haptic(); viewModel.mirrorSelected() }, buttonSize = 40.dp, iconSize = 20.dp)
                VoltLabToolbarIconButton(icon = Icons.Rounded.ContentCopy, contentDescription = strings["common_copy"], onClick = { viewModel.copySelected() }, buttonSize = 40.dp, iconSize = 20.dp)
                VoltLabToolbarIconButton(icon = Icons.Rounded.AlignVerticalCenter, contentDescription = strings["editor_cd_align_h"], onClick = { viewModel.alignSelectedHorizontalCenter() }, buttonSize = 40.dp, iconSize = 20.dp)
                VoltLabToolbarIconButton(icon = Icons.Rounded.AlignHorizontalCenter, contentDescription = strings["editor_cd_align_v"], onClick = { viewModel.alignSelectedVerticalCenter() }, buttonSize = 40.dp, iconSize = 20.dp)
                if (uiState.selectedComponentIds.size >= 3) {
                  VoltLabToolbarIconButton(icon = Icons.Rounded.ViewColumn, contentDescription = strings["editor_cd_distribute"], onClick = { viewModel.distributeSelectedHorizontally() }, buttonSize = 40.dp, iconSize = 20.dp)
                }
                VoltLabToolbarIconButton(icon = Icons.Rounded.Delete, contentDescription = strings["editor_cd_delete"], tint = ErrorRedColor, onClick = { haptic(); viewModel.deleteSelected() }, buttonSize = 40.dp, iconSize = 20.dp, modifier = Modifier.testTag("ctx_delete_btn"))
              }
            } else if (uiState.selectedWireId != null) {
              val selectedWire = uiState.project.wires.firstOrNull { it.id == uiState.selectedWireId }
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
                )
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
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(if (isWireCol) 2.5.dp else 1.2.dp, if (isWireCol) tokens.textPrimary else tokens.borderStrong, CircleShape)
                        .clickable { viewModel.setSelectedWireColor(tag) },
                  )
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                onClick = { viewModel.setMultimeterVisible(true) },
                pillHeight = 42.dp,
                iconSize = if (compactDock) 21.dp else 18.dp,
                modifier = Modifier.testTag("open_dmm_btn"),
              )
              ContextActionPill(
                icon = Icons.Rounded.Analytics,
                label = if (compactDock) "" else strings["editor_pill_studio"],
                onClick = { viewModel.setAnalysisStudioVisible(true) },
                pillHeight = 42.dp,
                iconSize = if (compactDock) 21.dp else 18.dp,
                modifier = Modifier.testTag("open_analysis_studio_btn"),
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
              contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 15.dp, vertical = 0.dp),
              modifier = Modifier.height(42.dp).testTag("add_component_fab"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = strings["editor_cd_add_part"], modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(5.dp))
              Text(strings["editor_add_part"], style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
          }
        }
      }
    }
  }

  // Editor Sheets
  if (uiState.showPaletteSheet) {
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
    )
  }

  if (uiState.showInspectorSheet && uiState.selectedComponentIds.size == 1) {
    val compId = uiState.selectedComponentIds.first()
    val comp = uiState.project.components.firstOrNull { it.id == compId }
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      PropertyInspectorSheet(
        component = comp,
        definition = def,
        runtimeState = uiState.simulation.componentStates[comp.id],
        onSave = { lbl, ann, params -> viewModel.updateComponentProperties(comp.id, lbl, ann, params) },
        onOpenEducationalInfo = { viewModel.showInfoFor(def) },
        onDismiss = { viewModel.setInspectorVisible(false) },
      )
    }
  }

  uiState.infoComponentDef?.let { def ->
    ComponentInfoSheet(
      definition = def,
      onDismiss = { viewModel.showInfoFor(null) },
    )
  }

  if (uiState.showOscilloscopeSheet) {
    OscilloscopeSheet(
      samples = uiState.simulation.oscilloscopeHistory,
      onDismiss = { viewModel.setOscilloscopeVisible(false) },
    )
  }

  if (uiState.showAcPlotSheet) {
    AcBodePlotSheet(
      points = uiState.simulation.acSweepPoints,
      onDismiss = { viewModel.setAcPlotVisible(false) },
    )
  }

  if (uiState.showMultimeterSheet) {
    MultimeterDiagnosticsSheet(
      components = uiState.project.components,
      snapshot = uiState.simulation,
      onDismiss = { viewModel.setMultimeterVisible(false) },
      project = uiState.project,
      onRunDcSolve = { viewModel.runSingleDcOpNow() },
    )
  }

  if (uiState.showAnalysisStudioSheet) {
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

  if (uiState.showSimSettingsSheet) {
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
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      QuickValueEditDialog(
        component = comp,
        definition = def,
        onApplyValue = { key, rawVal -> viewModel.updateSingleParam(comp.id, key, rawVal) },
        onOpenFullInspector = { viewModel.setInspectorVisible(true) },
        onDismiss = { viewModel.setQuickValueVisible(false) },
      )
    }
  }

  uiState.longPressMenuComponentId?.let { menuCompId ->
    val comp = uiState.project.components.firstOrNull { it.id == menuCompId }
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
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
          viewModel.setInspectorVisible(true)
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

  if (showAiSheet && aiViewModel != null) {
    VoltLabAiOverlay(
      aiViewModel = aiViewModel,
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
  val sizeMod = if (label.isEmpty()) modifier.size(pillHeight) else modifier.height(pillHeight)
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color = tokens.surfaceMuted,
    border = BorderStroke(1.dp, tokens.borderSubtle),
    modifier = sizeMod,
  ) {
    if (label.isEmpty()) {
      Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = "action", tint = fg, modifier = Modifier.size(iconSize))
      }
    } else {
      Row(
        modifier = Modifier.padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(iconSize))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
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
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var mode by remember { mutableStateOf(settings.analysisMode) }
  var dtText by remember { mutableStateOf(settings.timeStepSec.toString()) }
  var durText by remember { mutableStateOf(settings.durationSec.toString()) }
  var speed by remember { mutableFloatStateOf(settings.speedMultiplier) }
  var fStartText by remember { mutableStateOf(settings.acStartHz.toString()) }
  var fStopText by remember { mutableStateOf(settings.acStopHz.toString()) }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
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
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = durText,
          onValueChange = { durText = it },
          label = { Text(strings["sim_settings_dur"]) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      } else if (mode == AnalysisMode.AC_SWEEP) {
        OutlinedTextField(
          value = fStartText,
          onValueChange = { fStartText = it },
          label = { Text(strings["sim_settings_ac_start"]) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = fStopText,
          onValueChange = { fStopText = it },
          label = { Text(strings["sim_settings_ac_stop"]) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Button(
        onClick = {
          onApply(
            mode,
            dtText.replace(',', '.').toDoubleOrNull() ?: settings.timeStepSec,
            durText.replace(',', '.').toDoubleOrNull() ?: settings.durationSec,
            speed,
            fStartText.replace(',', '.').toDoubleOrNull() ?: settings.acStartHz,
            fStopText.replace(',', '.').toDoubleOrNull() ?: settings.acStopHz,
          )
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
      ) {
        Text(strings["sim_settings_apply"])
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}
