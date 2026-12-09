package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catalog.ComponentCatalog
import com.example.catalog.TroubleshootingCatalog
import com.example.editor.EditorViewModel
import com.example.model.AnalysisMode
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.EngineeringValueHelper
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.TroubleshootingChallenge
import com.example.model.UnitFormatter
import com.example.ui.components.AcBodePlotSheet
import com.example.ui.components.AnalysisStudioSheet
import com.example.ui.components.ComponentContextMenuDialog
import com.example.ui.components.ComponentInfoSheet
import com.example.ui.components.ComponentPaletteSheet
import com.example.ui.components.MultimeterDiagnosticsSheet
import com.example.ui.components.OscilloscopeSheet
import com.example.ui.components.PropertyInspectorSheet
import com.example.ui.components.QuickValueEditDialog
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.ui.render.CircuitCanvas
import com.example.ui.theme.ActiveCurrentColor
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

private enum class TroubleTab {
  BRIEF,
  BENCH,
}

@Composable
fun TroubleshootingChallengeScreen(
  challenge: TroubleshootingChallenge,
  viewModel: EditorViewModel,
  preferences: EditorPreferences,
  onNavigateBack: () -> Unit,
  onOpenNextChallenge: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val locChallenge = remember(challenge, catalog) { catalog.challenge(challenge) }
  val view = LocalView.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  var activeTab by remember(challenge.id) { mutableStateOf(TroubleTab.BRIEF) }
  var hintsRevealed by remember(challenge.id) { mutableIntStateOf(0) }
  var selectedOptionId by remember(challenge.id) { mutableStateOf<String?>(null) }
  var diagnosisChecked by remember(challenge.id) { mutableStateOf(false) }
  var verifyResult by remember(challenge.id) { mutableStateOf<Pair<Boolean, String>?>(null) }
  var baselineSnapshot by remember(challenge.id) { mutableStateOf<SimulationSnapshot?>(null) }

  LaunchedEffect(challenge.id) {
    viewModel.loadSandboxAndSimulate(challenge.faultedProject)
  }

  LaunchedEffect(uiState.isLoaded, uiState.simulation.converged) {
    if (baselineSnapshot == null && uiState.isLoaded && uiState.simulation.nodeVoltages.isNotEmpty()) {
      baselineSnapshot = uiState.simulation
    }
  }

  BackHandler {
    if (activeTab == TroubleTab.BENCH) {
      activeTab = TroubleTab.BRIEF
    } else {
      viewModel.stopSimulation()
      onNavigateBack()
    }
  }

  fun haptic() {
    if (preferences.hapticFeedbackEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
  }

  val nextChallenge = remember(challenge.id) {
    val all = TroubleshootingCatalog.all
    val idx = all.indexOfFirst { it.id == challenge.id }
    if (idx in 0 until all.lastIndex) all[idx + 1] else null
  }
  val locNextChallenge = remember(nextChallenge, catalog) { nextChallenge?.let { catalog.challenge(it) } }
  val isSolvedInPrefs = challenge.id in preferences.troubleSolvedIds || verifyResult?.first == true

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding(),
  ) {
    // Top Header Bar
    Surface(color = tokens.surfaceCard, modifier = Modifier.fillMaxWidth()) {
      Column {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          VoltLabToolbarIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = strings["trouble_cd_back"],
            onClick = { viewModel.stopSimulation(); onNavigateBack() },
            modifier = Modifier.testTag("trouble_challenge_back_btn"),
          )
          Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "${strings.troubleDifficultyBadge(challenge.difficulty)} • ${locChallenge.category}",
                style = MaterialTheme.typography.labelSmall,
                color = WarningAmberColor,
              )
              if (isSolvedInPrefs) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = strings["trouble_cd_repaired"], tint = SuccessGreenColor, modifier = Modifier.size(14.dp))
              }
            }
            Text(
              text = locChallenge.title,
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          VoltLabToolbarIconButton(
            icon = Icons.Rounded.RestartAlt,
            contentDescription = strings["trouble_cd_reset"],
            onClick = {
              haptic()
              verifyResult = null
              viewModel.loadSandboxAndSimulate(challenge.faultedProject)
            },
            modifier = Modifier.testTag("trouble_reset_btn"),
          )
          Button(
            onClick = {
              haptic()
              viewModel.verifyTroubleshootingChallenge(challenge, hintsRevealed) { ok, msg, _ ->
                verifyResult = ok to msg
                if (!ok) activeTab = TroubleTab.BRIEF
              }
            },
            shape = RoundedCornerShape(9.dp),
            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = if (verifyResult?.first == true) SuccessGreenColor else MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag("verify_repair_btn"),
          ) {
            Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings["trouble_verify_btn"], style = MaterialTheme.typography.labelLarge)
          }
        }

        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
          VoltLabSegmentedControl(
            items = TroubleTab.entries,
            selected = activeTab,
            labelProvider = { tab ->
              when (tab) {
                TroubleTab.BRIEF -> strings["trouble_tab_brief"]
                TroubleTab.BENCH -> strings["trouble_tab_lab"]
              }
            },
            tagProvider = { "trouble_tab_${it.name.lowercase()}" },
            onSelect = { activeTab = it },
          )
        }
        HorizontalDivider(color = tokens.borderSubtle)
      }
    }

    when (activeTab) {
      TroubleTab.BRIEF -> {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Verification Feedback Card
          verifyResult?.let { (passed, msg) ->
            VoltLabPanelCard(
              cornerRadius = 12.dp,
              containerColor = if (passed) SuccessGreenColor.copy(alpha = 0.12f) else ErrorRedColor.copy(alpha = 0.10f),
              modifier = Modifier.fillMaxWidth().testTag("verify_result_banner"),
            ) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(
                    imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (passed) SuccessGreenColor else ErrorRedColor,
                    modifier = Modifier.size(22.dp),
                  )
                  Text(
                    text = if (passed) strings["trouble_repair_verified_title"] else strings["trouble_fault_present_title"],
                    style = MaterialTheme.typography.titleMedium,
                    color = if (passed) SuccessGreenColor else ErrorRedColor,
                  )
                }
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
                baselineSnapshot?.let { base ->
                  Text(
                    text = strings.format(
                      "trouble_before_now",
                      UnitFormatter.formatSI(base.totalPowerWatts, "W", 2),
                      UnitFormatter.formatSI(uiState.simulation.totalPowerWatts, "W", 2),
                    ),
                    style = TabularMonoMedium,
                    color = tokens.textSecondary,
                  )
                }
                if (passed) {
                  Text(locChallenge.explanation, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                  if (locNextChallenge != null) {
                    Button(
                      onClick = { onOpenNextChallenge(locNextChallenge.id) },
                      shape = RoundedCornerShape(9.dp),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Text(strings.format("trouble_next_challenge_named", locNextChallenge.title))
                      Spacer(Modifier.width(6.dp))
                      Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }
            }
          }

          // Fault Brief
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Build, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
                Text(strings["trouble_symptom_header"], style = MaterialTheme.typography.labelLarge, color = WarningAmberColor)
              }
              Text(locChallenge.symptomSummary, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
              HorizontalDivider(color = tokens.borderSubtle)
              Text(strings["trouble_expected_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              Text(locChallenge.expectedBehavior, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
              Spacer(Modifier.height(2.dp))
              Button(
                onClick = { activeTab = TroubleTab.BENCH },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.fillMaxWidth().testTag("open_repair_bench_btn"),
              ) {
                Text(strings["trouble_open_lab_btn"])
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
              }
            }
          }

          // Root-Cause Diagnosis Quiz
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(strings["trouble_diag_header"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
              Text(strings["trouble_diag_prompt"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
              locChallenge.diagnosisOptions.forEach { opt ->
                val selected = selectedOptionId == opt.id
                val borderCol = when {
                  diagnosisChecked && selected && opt.isCorrect -> SuccessGreenColor
                  diagnosisChecked && selected && !opt.isCorrect -> ErrorRedColor
                  selected -> MaterialTheme.colorScheme.primary
                  else -> tokens.borderSubtle
                }
                Surface(
                  onClick = {
                    selectedOptionId = opt.id
                    diagnosisChecked = false
                  },
                  shape = RoundedCornerShape(9.dp),
                  color = if (selected) tokens.accentSoftFill else tokens.surfaceMuted,
                  border = BorderStroke(1.dp, borderCol),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    RadioButton(selected = selected, onClick = { selectedOptionId = opt.id; diagnosisChecked = false })
                    Text(opt.label, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                  }
                }
              }
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { diagnosisChecked = true },
                  enabled = selectedOptionId != null,
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.weight(1f).testTag("check_diagnosis_btn"),
                ) {
                  Text(strings["trouble_check_diag"])
                }
              }
              if (diagnosisChecked) {
                val chosen = locChallenge.diagnosisOptions.firstOrNull { it.id == selectedOptionId }
                val ok = chosen?.isCorrect == true
                Text(
                  text = if (ok) strings["trouble_diag_correct"] else strings["trouble_diag_wrong"],
                  style = MaterialTheme.typography.labelMedium,
                  color = if (ok) SuccessGreenColor else ErrorRedColor,
                )
              }
            }
          }

          // Progressive Hints & Reference Solution
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
                  Text(strings["trouble_hints_header"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                }
                Text("${hintsRevealed}/${locChallenge.hints.size}", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
              }

              locChallenge.hints.take(hintsRevealed).forEachIndexed { idx, hint ->
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = WarningAmberColor.copy(alpha = 0.08f),
                  border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.3f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = "${strings.format("trouble_hint_item", idx + 1)}: $hint",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(10.dp),
                  )
                }
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { if (hintsRevealed < locChallenge.hints.size) hintsRevealed++ },
                  enabled = hintsRevealed < locChallenge.hints.size,
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.weight(1f).testTag("reveal_hint_btn"),
                ) {
                  Text(if (hintsRevealed < locChallenge.hints.size) strings.format("trouble_reveal_hint", hintsRevealed + 1) else strings["trouble_all_hints_shown"])
                }
                OutlinedButton(
                  onClick = {
                    haptic()
                    verifyResult = null
                    viewModel.loadSandboxAndSimulate(challenge.repairedProject)
                    activeTab = TroubleTab.BENCH
                  },
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.weight(1f).testTag("load_solution_btn"),
                ) {
                  Text(strings["trouble_study_solution"])
                }
              }
            }
          }
        }
      }

      TroubleTab.BENCH -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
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
            onSelectComponents = { ids, wid -> viewModel.selectComponents(ids, wid) },
            onDoubleTapComponent = { comp -> viewModel.toggleInteractiveComponent(comp) },
            onMoveComponentsLive = { pos, push -> viewModel.moveComponentsLive(pos, push) },
            onCommitComponentMove = { viewModel.commitComponentMove() },
            onCreateWire = { fc, fp, tc, tp -> viewModel.createWire(fc, fp, tc, tp) },
            onTapWireToBranch = { fc, fp, w, pt -> viewModel.branchWireAtPoint(fc, fp, w, pt) },
            onBoxSelectComplete = { ids -> viewModel.selectComponents(ids, null) },
            wireConnectSource = uiState.wireConnectSource,
            highlightedComponentIds = uiState.highlightedAnalysisIds,
            onLongPressComponent = { comp -> viewModel.showLongPressMenu(comp.id) },
            onTapPinForConnect = { worldPin -> viewModel.completeWireConnect(worldPin.componentId, worldPin.pin.id) },
            overlayMode = uiState.overlayMode,
            annotations = uiState.project.annotations,
            netLabels = uiState.project.netLabels,
            autoFitKey = if (uiState.isLoaded) "${uiState.project.id}_${uiState.loadSequence}" else null,
            onAutoFitViewport = { w, h, cell -> viewModel.fitToScreen(w, h, cell) },
            modifier = Modifier.fillMaxSize(),
          )

          // Overlay selector strip
          Row(
            modifier =
              Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ElectricalOverlayMode.entries.forEach { mode ->
              val sel = uiState.overlayMode == mode
              Surface(
                onClick = { viewModel.setOverlayMode(mode) },
                shape = RoundedCornerShape(8.dp),
                color = if (sel) MaterialTheme.colorScheme.primary else tokens.surfaceElevated,
                border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
              ) {
                Text(
                  text = strings.overlayLabel(mode),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (sel) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                )
              }
            }
          }

          // Bottom bench bar + selection actions
          Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            uiState.wireConnectSource?.let { src ->
              val srcComp = uiState.project.components.firstOrNull { it.id == src.componentId }
              Surface(
                color = tokens.accentSoftFill,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Rounded.Cable, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(
                    strings.format("trouble_hint_wire_from", srcComp?.label ?: strings["editor_part_fallback"], src.pin.name),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = { viewModel.cancelWireConnect() }) {
                    Icon(Icons.Rounded.Close, contentDescription = strings["common_cancel"], modifier = Modifier.size(15.dp))
                    Text(strings["common_cancel"])
                  }
                }
              }
            }

            AnimatedVisibility(visible = uiState.selectedComponentIds.size == 1 || uiState.selectedWireId != null) {
              Surface(
                color = tokens.surfaceElevated,
                border = BorderStroke(1.dp, tokens.borderStrong),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              ) {
                if (uiState.selectedComponentIds.size == 1) {
                  val comp = uiState.project.components.firstOrNull { it.id == uiState.selectedComponentIds.first() }
                  val def = comp?.let { ComponentCatalog.find(it.typeId) }
                  val runtime = comp?.let { uiState.simulation.componentStates[it.id] }
                  if (comp != null && def != null) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${comp.label} • ${catalog.componentName(def)}", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                        runtime?.let { rt ->
                          Text(
                            "V=${UnitFormatter.formatSI(rt.voltageDropVolts, "V", 2)} I=${UnitFormatter.formatSI(rt.branchCurrentAmps, "A", 2)}",
                            style = TabularMonoMedium,
                            color = ActiveCurrentColor,
                          )
                        }
                      }
                      Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (EngineeringValueHelper.primaryParamFor(def) != null) {
                          BenchPill(Icons.Rounded.Edit, strings["editor_ctx_value"]) { viewModel.setQuickValueVisible(true) }
                        }
                        BenchPill(Icons.Rounded.Tune, strings["trouble_pill_props"]) { viewModel.setInspectorVisible(true) }
                        BenchPill(Icons.Rounded.Cable, strings["editor_ctx_connect"]) { viewModel.beginWireConnect(comp.id) }
                        BenchPill(Icons.Rounded.RotateRight, strings["editor_ctx_rotate"]) { haptic(); viewModel.rotateSelected() }
                        BenchPill(Icons.Rounded.Delete, strings["common_delete"], ErrorRedColor) { haptic(); viewModel.deleteSelected() }
                      }
                    }
                  }
                } else {
                  Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(strings["trouble_wire_selected"], style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                    Spacer(Modifier.width(8.dp))
                    BenchPill(Icons.Rounded.Delete, strings["editor_cd_delete_wire"], ErrorRedColor) { haptic(); viewModel.deleteSelected() }
                  }
                }
              }
            }

            Surface(
              color = tokens.surfaceCard,
              border = BorderStroke(1.dp, tokens.borderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                VoltLabToolbarIconButton(
                  icon = Icons.AutoMirrored.Rounded.Undo,
                  contentDescription = strings["editor_cd_undo"],
                  enabled = uiState.canUndo,
                  onClick = { viewModel.undo() },
                  buttonSize = 42.dp,
                  iconSize = 21.dp,
                )
                VoltLabToolbarIconButton(
                  icon = Icons.AutoMirrored.Rounded.Redo,
                  contentDescription = strings["editor_cd_redo"],
                  enabled = uiState.canRedo,
                  onClick = { viewModel.redo() },
                  buttonSize = 42.dp,
                  iconSize = 21.dp,
                )
                val simStatus = uiState.simulation.status
                val isRunning = simStatus == SimulationStatus.RUNNING
                val isPaused = simStatus == SimulationStatus.PAUSED
                BenchPill(
                  icon = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  label =
                    when {
                      isRunning -> strings["editor_btn_pause"]
                      isPaused -> strings["editor_btn_resume"]
                      else -> strings["trouble_run_sim"]
                    },
                  tint = if (isRunning) WarningAmberColor else SuccessGreenColor,
                  pillHeight = 42.dp,
                  iconSize = 19.dp,
                  onClick = { haptic(); viewModel.togglePlayPauseSimulation() },
                )
                if (simStatus != SimulationStatus.STOPPED) {
                  VoltLabToolbarIconButton(
                    icon = Icons.Rounded.Stop,
                    contentDescription = strings["editor_cd_stop"],
                    onClick = { haptic(); viewModel.stopSimulation() },
                    tint = ErrorRedColor,
                    buttonSize = 42.dp,
                    iconSize = 21.dp,
                  )
                }
                BenchPill(
                  icon = Icons.AutoMirrored.Rounded.ShowChart,
                  label = if (uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP) strings["trouble_pill_bode"] else strings["trouble_pill_scope"],
                  pillHeight = 42.dp,
                  iconSize = 18.dp,
                ) {
                  if (uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP) viewModel.setAcPlotVisible(true)
                  else viewModel.setOscilloscopeVisible(true)
                }
                BenchPill(
                  icon = Icons.Rounded.ElectricMeter,
                  label = strings["trouble_pill_meters"],
                  pillHeight = 42.dp,
                  iconSize = 18.dp,
                ) { viewModel.setMultimeterVisible(true) }
                BenchPill(
                  icon = Icons.Rounded.Analytics,
                  label = strings["editor_pill_studio"],
                  pillHeight = 42.dp,
                  iconSize = 18.dp,
                ) { viewModel.setAnalysisStudioVisible(true) }
                Button(
                  onClick = { viewModel.setPaletteVisible(true) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 15.dp, vertical = 0.dp),
                  modifier = Modifier.height(42.dp),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(5.dp))
                  Text(strings["editor_add_part"], style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
              }
            }
          }
        }
      }
    }
  }

  // Sheets & Dialogs for Repair Bench
  if (uiState.showPaletteSheet) {
    ComponentPaletteSheet(
      visualizationMode = uiState.visualizationMode,
      onSelectComponent = { def -> haptic(); viewModel.addComponentAtCenter(def, preferences) },
      onInspectInfo = { def -> viewModel.showInfoFor(def) },
      onDismiss = { viewModel.setPaletteVisible(false) },
      favoriteIds = preferences.favoriteComponentIds,
      recentIds = preferences.recentComponentIds,
      customComponents = preferences.customComponents,
      onToggleFavorite = { viewModel.toggleFavoritePart(it) },
      onSelectCustomComponent = { custom -> haptic(); viewModel.addCustomComponentAtCenter(custom, preferences) },
    )
  }

  if (uiState.showInspectorSheet && uiState.selectedComponentIds.size == 1) {
    val comp = uiState.project.components.firstOrNull { it.id == uiState.selectedComponentIds.first() }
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

  if (uiState.showQuickValueDialog && uiState.selectedComponentIds.size == 1) {
    val comp = uiState.project.components.firstOrNull { it.id == uiState.selectedComponentIds.first() }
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

  if (uiState.showOscilloscopeSheet) {
    OscilloscopeSheet(samples = uiState.simulation.oscilloscopeHistory, onDismiss = { viewModel.setOscilloscopeVisible(false) })
  }
  if (uiState.showAcPlotSheet) {
    AcBodePlotSheet(points = uiState.simulation.acSweepPoints, onDismiss = { viewModel.setAcPlotVisible(false) })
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

  uiState.infoComponentDef?.let { def ->
    ComponentInfoSheet(definition = def, onDismiss = { viewModel.showInfoFor(null) })
  }

  uiState.longPressMenuComponentId?.let { menuCompId ->
    val comp = uiState.project.components.firstOrNull { it.id == menuCompId }
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      ComponentContextMenuDialog(
        component = comp,
        definition = def,
        hasQuickValue = EngineeringValueHelper.primaryParamFor(def) != null,
        onQuickValue = { viewModel.selectComponents(setOf(comp.id), null); viewModel.setQuickValueVisible(true) },
        onProperties = { viewModel.selectComponents(setOf(comp.id), null); viewModel.setInspectorVisible(true) },
        onConnectPin = { pinId -> viewModel.beginWireConnect(comp.id, pinId) },
        onRotate = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.rotateSelected() },
        onMirror = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.mirrorSelected() },
        onDuplicate = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.duplicateSelected() },
        onInfo = { viewModel.showInfoFor(def) },
        onDelete = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.deleteSelected() },
        onDismiss = { viewModel.showLongPressMenu(null) },
      )
    }
  }
}

@Composable
private fun BenchPill(
  icon: ImageVector,
  label: String,
  tint: Color? = null,
  pillHeight: Dp = 38.dp,
  iconSize: Dp = 17.dp,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val fg = tint ?: tokens.textPrimary
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color = tokens.surfaceCard,
    border = BorderStroke(1.dp, tokens.borderSubtle),
    modifier = Modifier.height(pillHeight),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(iconSize))
      Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
  }
}
