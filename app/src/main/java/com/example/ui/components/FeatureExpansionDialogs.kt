package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.editor.PendingSubcircuitSaveChoice
import com.example.i18n.LocalStrings
import com.example.layout.AutoLayoutPlan
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.SubcircuitPinMapping
import com.example.model.SubcircuitPortSide
import com.example.model.WarningSeverity
import com.example.sharing.CircuitShareCodec
import com.example.sharing.QrMatrix
import com.example.sharing.ShareEncodeResult
import com.example.simulation.CoachDiagnosticFinding
import com.example.simulation.TroubleshootingCoachReport
import com.example.spice.SpiceDiagnosticSeverity
import com.example.spice.SpiceImportResult
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

// --- FEATURE D: CREATE HIERARCHICAL SUBCIRCUIT DIALOG ---
@Composable
fun SubcircuitCreationDialog(
  project: CircuitProject,
  selectedIds: Set<String>,
  onDismiss: () -> Unit,
  onConfirm: (name: String, shortPrefix: String, ports: List<SubcircuitPinMapping>) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current

  var blockName by rememberSaveable { mutableStateOf("Block ${project.subcircuitDefinitions.size + 1}") }
  var prefix by rememberSaveable { mutableStateOf("BLK") }

  val candidateTerminals =
    remember(project, selectedIds) {
      val compById = project.components.associateBy { it.id }
      val adj = mutableMapOf<Pair<String, String>, MutableSet<Pair<String, String>>>()
      for (w in project.wires) {
        val a = w.fromComponentId to w.fromPinId
        val b = w.toComponentId to w.toPinId
        adj.getOrPut(a) { linkedSetOf() }.add(b)
        adj.getOrPut(b) { linkedSetOf() }.add(a)
      }
      // Also bridge multiple wires meeting on the same junction component (all pins on a junction share one node)
      project.components.filter { it.typeId == "junction" }.forEach { j ->
        val jPin = j.id to "node"
        val altPin = j.id to "p"
        if (jPin in adj && altPin in adj) {
          adj[jPin]?.add(altPin)
          adj[altPin]?.add(jPin)
        }
      }
      fun reachesExternalNonJunction(start: Pair<String, String>): Boolean {
        val visited = hashSetOf(start)
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(start)
        while (queue.isNotEmpty()) {
          val cur = queue.removeFirst()
          for (nxt in adj[cur].orEmpty()) {
            if (!visited.add(nxt)) continue
            val cType = compById[nxt.first]?.typeId
            if (nxt.first !in selectedIds && cType != "junction") {
              return true
            }
            if (cType == "junction" || nxt.first in selectedIds) {
              queue.add(nxt)
            }
          }
        }
        return false
      }

      val directBoundarySet =
        project.wires.flatMap { w ->
          listOfNotNull(
            if (w.fromComponentId in selectedIds && w.toComponentId !in selectedIds && reachesExternalNonJunction(w.fromComponentId to w.fromPinId)) {
              w.fromComponentId to w.fromPinId
            } else null,
            if (w.toComponentId in selectedIds && w.fromComponentId !in selectedIds && reachesExternalNonJunction(w.toComponentId to w.toPinId)) {
              w.toComponentId to w.toPinId
            } else null,
          )
        }.toSet()
      val selComps = project.components.filter { it.id in selectedIds }
      val allPinPositions =
        selComps.flatMap { comp ->
          val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions)
          def?.pins.orEmpty().map { pin -> (comp.id to pin.id) to GeometryHelper.pinWorldPosition(comp, pin) }
        }.toMap()
      val minX = allPinPositions.values.minOfOrNull { it.x } ?: selComps.minOfOrNull { it.x } ?: 0f
      val maxX = allPinPositions.values.maxOfOrNull { it.x } ?: selComps.maxOfOrNull { it.x } ?: 0f
      val minY = allPinPositions.values.minOfOrNull { it.y } ?: selComps.minOfOrNull { it.y } ?: 0f
      val maxY = allPinPositions.values.maxOfOrNull { it.y } ?: selComps.maxOfOrNull { it.y } ?: 0f
      val cx = (minX + maxX) * 0.5f
      val cy = (minY + maxY) * 0.5f
      val halfW = ((maxX - minX) * 0.5f).coerceAtLeast(0.5f)
      val halfH = ((maxY - minY) * 0.5f).coerceAtLeast(0.5f)

      selComps.flatMap { comp ->
        val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions)
        def?.pins.orEmpty().map { pin ->
          val term = comp.id to pin.id
          val isBoundary =
            if (directBoundarySet.isNotEmpty()) term in directBoundarySet
            else comp.typeId != "junction" && reachesExternalNonJunction(term)
          val pos = allPinPositions[term]
          val nx = if (pos != null) (pos.x - cx) / halfW else (comp.x - cx) / halfW
          val ny = if (pos != null) (pos.y - cy) / halfH else (comp.y - cy) / halfH
          val side =
            if (abs(nx) >= abs(ny)) {
              if (nx <= 0f) SubcircuitPortSide.LEFT else SubcircuitPortSide.RIGHT
            } else {
              if (ny <= 0f) SubcircuitPortSide.TOP else SubcircuitPortSide.BOTTOM
            }
          Triple(comp, pin.id, isBoundary to side)
        }
      }
    }

  val candidateKeys = remember(candidateTerminals) { candidateTerminals.map { it.first.id to it.second } }
  var enabledKeys by remember(candidateKeys) {
    val boundary = candidateTerminals.filter { it.third.first }.map { it.first.id to it.second }.toSet()
    mutableStateOf(boundary)
  }
  var sideMap by remember(candidateKeys) {
    mutableStateOf(candidateTerminals.associate { (it.first.id to it.second) to it.third.second })
  }

  val cleanName = blockName.trim()
  val cleanPrefix = prefix.trim().uppercase().filter { it.isLetterOrDigit() }.take(4)

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["sub_create_title"],
    subtitle = s.format("sub_create_sub", selectedIds.size),
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"]) }
      Button(
        onClick = {
          val usedPortNames = mutableSetOf<String>()
          val chosen =
            candidateTerminals
              .filter { (it.first.id to it.second) in enabledKeys }
              .mapIndexed { idx, (comp, pinId, _) ->
                val rawBase = "${comp.label}.$pinId".take(10)
                var uniqueName = rawBase
                var dupCounter = 2
                while (!usedPortNames.add(uniqueName)) {
                  val suffix = "_$dupCounter"
                  uniqueName = rawBase.take((10 - suffix.length).coerceAtLeast(1)) + suffix
                  dupCounter++
                }
                SubcircuitPinMapping(
                  pinId = "p${idx + 1}",
                  pinName = uniqueName,
                  internalComponentId = comp.id,
                  internalPinId = pinId,
                  side = sideMap[comp.id to pinId] ?: SubcircuitPortSide.LEFT,
                )
              }
          onConfirm(cleanName, cleanPrefix, chosen)
        },
        enabled = cleanName.isNotEmpty() && cleanPrefix.isNotEmpty() && enabledKeys.isNotEmpty(),
        modifier = Modifier.testTag("subcircuit_confirm_btn"),
      ) {
        Text(s["sub_create_confirm"])
      }
    },
  ) {
    OutlinedTextField(
      value = blockName,
      onValueChange = { blockName = it },
      label = { Text(s["sub_name_label"]) },
      isError = cleanName.isEmpty(),
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("subcircuit_name_input"),
    )
    OutlinedTextField(
      value = prefix,
      onValueChange = { prefix = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(4) },
      label = { Text(s["sub_prefix_label"]) },
      isError = cleanPrefix.isEmpty(),
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    VoltLabSectionHeader(s["sub_external_pins_hdr"])
    LazyColumn(
      modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      items(candidateTerminals, key = { "${it.first.id}:${it.second}" }) { (comp, pinId, meta) ->
        val key = comp.id to pinId
        val checked = key in enabledKeys
        val curSide = sideMap[key] ?: SubcircuitPortSide.LEFT
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Checkbox(
            checked = checked,
            onCheckedChange = { on ->
              enabledKeys = if (on) enabledKeys + key else enabledKeys - key
            },
          )
          Text(
            text = "${comp.label}.$pinId" + if (meta.first) " ★" else "",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (checked) {
            VoltLabFilterChip(
              selected = true,
              label = curSide.name,
              onClick = {
                val allSides = SubcircuitPortSide.entries
                val nextSide = allSides[(allSides.indexOf(curSide) + 1) % allSides.size]
                sideMap = sideMap + (key to nextSide)
              },
            )
          }
        }
      }
    }
  }
}

@Composable
fun SubcircuitSaveChoiceDialog(
  choice: PendingSubcircuitSaveChoice,
  onDismiss: () -> Unit,
  onUpdateAll: () -> Unit,
  onUnlinkCopy: () -> Unit,
) {
  val s = LocalStrings.current
  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["sub_save_choice_title"],
    subtitle = s.format("sub_save_choice_sub", choice.editedDef.name, choice.sharedInstanceCount),
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"], maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
      Spacer(Modifier.size(4.dp))
      OutlinedButton(onClick = onUnlinkCopy, modifier = Modifier.testTag("sub_unlink_copy_btn")) {
        Text(s["sub_save_unlink_btn"], maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      }
      Spacer(Modifier.size(4.dp))
      Button(onClick = onUpdateAll, modifier = Modifier.testTag("sub_update_all_btn")) {
        Text(s["sub_save_update_all_btn"], maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      }
    },
  ) {
    Text(
      text = s["sub_save_choice_body"],
      style = MaterialTheme.typography.bodySmall,
      color = VoltLabThemeTokens.current.textSecondary,
    )
  }
}

// --- FEATURE G: AUTO-LAYOUT PREVIEW DIALOG ---
@Composable
fun AutoLayoutPreviewDialog(
  plan: AutoLayoutPlan,
  onDismiss: () -> Unit,
  onApply: () -> Unit,
) {
  val s = LocalStrings.current
  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["auto_layout_title"],
    subtitle = s["auto_layout_subtitle"],
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"]) }
      Button(onClick = onApply, modifier = Modifier.testTag("auto_layout_apply_btn")) {
        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Text(s["auto_layout_apply_btn"])
      }
    },
  ) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      VoltLabMetricTile(
        label = s["auto_layout_moved"],
        value = "${plan.movedComponents}",
        modifier = Modifier.weight(1f),
      )
      VoltLabMetricTile(
        label = s["auto_layout_layers"],
        value = "${plan.layerCount}",
        modifier = Modifier.weight(1f),
      )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      VoltLabMetricTile(
        label = s["auto_layout_crossings"],
        value = "${plan.crossCountBefore} → ${plan.crossCountAfter}",
        valueColor = if (plan.crossCountAfter <= plan.crossCountBefore) SuccessGreenColor else WarningAmberColor,
        modifier = Modifier.weight(1f),
      )
      VoltLabMetricTile(
        label = s["auto_layout_overlaps"],
        value = "${plan.overlapsBefore} → ${plan.overlapsAfter}",
        valueColor = if (plan.overlapsAfter == 0) SuccessGreenColor else WarningAmberColor,
        modifier = Modifier.weight(1f),
      )
    }
    Text(
      text = s["auto_layout_preserve_note"],
      style = MaterialTheme.typography.bodySmall,
      color = VoltLabThemeTokens.current.textSecondary,
    )
  }
}

// --- FEATURE H: TROUBLESHOOTING COACH CONTENT & SHEET ---
@Composable
fun TroubleshootingCoachContent(
  report: TroubleshootingCoachReport?,
  snapshot: SimulationSnapshot,
  onHighlightTargets: (Set<String>) -> Unit,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var revealedLevels by remember(report) { mutableIntStateOf(1) }
  val hintAnimDur = if (tokens.animationsEnabled) 220 else 0

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.accentSoftFill)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Lightbulb,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = s["coach_title"],
          style = MaterialTheme.typography.titleLarge,
          color = tokens.textPrimary,
        )
        Text(
          text = s["coach_subtitle"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }
      OutlinedButton(
        onClick = onRefresh,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(s["coach_recheck_btn"])
      }
    }

    if (report == null) {
      VoltLabEmptyState(
        icon = Icons.Rounded.Lightbulb,
        title = s["coach_loading"],
        subtitle = s["coach_subtitle"],
      )
      return@Column
    }

    val snapshotHasError =
      snapshot.status == SimulationStatus.ERROR ||
        !snapshot.errorMessage.isNullOrBlank() ||
        (!snapshot.converged && snapshot.status == SimulationStatus.RUNNING) ||
        snapshot.warnings.any { it.severity == WarningSeverity.ERROR }
    val healthy = report.confirmedFaults.isEmpty() && report.possibleCauses.isEmpty() && !snapshotHasError
    val statusText =
      if (snapshotHasError && report.confirmedFaults.isEmpty() && report.possibleCauses.isEmpty()) {
        snapshot.errorMessage?.takeIf { it.isNotBlank() }
          ?: snapshot.warnings.firstOrNull { it.severity == WarningSeverity.ERROR }?.message
          ?: report.healthSummary
      } else {
        report.healthSummary
      }
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = if (healthy) SuccessGreenColor.copy(alpha = 0.14f) else WarningAmberColor.copy(alpha = 0.14f),
      border = BorderStroke(1.dp, (if (healthy) SuccessGreenColor else WarningAmberColor).copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (healthy) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
          contentDescription = null,
          tint = if (healthy) SuccessGreenColor else WarningAmberColor,
        )
        Text(
          text = statusText,
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (report.confirmedFaults.isNotEmpty()) {
      VoltLabSectionHeader(s.format("coach_confirmed_hdr", report.confirmedFaults.size))
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        report.confirmedFaults.forEach { finding ->
          CoachFindingCard(finding = finding, isConfirmed = true, onHighlight = {
            onHighlightTargets(finding.componentIds)
          })
        }
      }
    }

    if (report.possibleCauses.isNotEmpty()) {
      VoltLabSectionHeader(s.format("coach_possible_hdr", report.possibleCauses.size))
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        report.possibleCauses.forEach { finding ->
          CoachFindingCard(finding = finding, isConfirmed = false, onHighlight = {
            onHighlightTargets(finding.componentIds)
          })
        }
      }
    }

    if (report.hints.isNotEmpty()) {
      VoltLabSectionHeader(s.format("coach_hints_hdr", revealedLevels.coerceAtMost(report.hints.size), report.hints.size))
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        report.hints.forEachIndexed { idx, hint ->
          val isVisible = idx < revealedLevels.coerceAtMost(report.hints.size)
          key(hint.level) {
            AnimatedVisibility(
              visible = isVisible,
              enter = fadeIn(tween(hintAnimDur)) + expandVertically(tween(hintAnimDur), expandFrom = Alignment.Top),
              exit = fadeOut(tween(hintAnimDur)) + shrinkVertically(tween(hintAnimDur)),
            ) {
              VoltLabPanelCard {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = hint.heading,
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.weight(1f),
                    )
                    if (hint.highlightComponentIds.isNotEmpty()) {
                      TextButton(onClick = { onHighlightTargets(hint.highlightComponentIds) }) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(s["coach_highlight_btn"])
                      }
                    }
                  }
                  Text(hint.message, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                }
              }
            }
          }
        }
      }
      if (revealedLevels < report.hints.size) {
        OutlinedButton(
          onClick = { revealedLevels = (revealedLevels + 1).coerceAtMost(report.hints.size) },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("coach_next_hint_btn"),
        ) {
          Text(s.format("coach_reveal_next_hint", revealedLevels + 1))
        }
      }
    }

    Text(
      text = s["coach_readonly_note"],
      style = MaterialTheme.typography.labelSmall,
      color = tokens.textSecondary,
    )
    Spacer(Modifier.height(12.dp))
  }
}

@Composable
private fun CoachFindingCard(
  finding: CoachDiagnosticFinding,
  isConfirmed: Boolean,
  onHighlight: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  val accent = if (isConfirmed) ErrorRedColor else WarningAmberColor
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = accent.copy(alpha = 0.08f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = finding.title,
          style = MaterialTheme.typography.titleSmall,
          color = accent,
          modifier = Modifier.weight(1f),
        )
        if (finding.componentIds.isNotEmpty()) {
          TextButton(onClick = onHighlight) {
            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(s["coach_highlight_btn"])
          }
        }
      }
      Text(finding.detail, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
    }
  }
}

@Composable
fun TroubleshootingCoachSheet(
  report: TroubleshootingCoachReport?,
  snapshot: SimulationSnapshot,
  onHighlightTargets: (Set<String>) -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    TroubleshootingCoachContent(
      report = report,
      snapshot = snapshot,
      onHighlightTargets = onHighlightTargets,
      onRefresh = onRefresh,
    )
  }
}

// --- FEATURE C: SPICE NETLIST IMPORT PREVIEW DIALOG ---
@Composable
fun SpiceImportPreviewDialog(
  importResult: SpiceImportResult,
  onDismiss: () -> Unit,
  onCreateProject: (CircuitProject) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var projectName by rememberSaveable(importResult.project.id) { mutableStateOf(importResult.project.name) }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["spice_import_title"],
    subtitle = s.format("spice_import_summary", importResult.project.components.size, importResult.project.wires.size),
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"]) }
      Button(
        onClick = { onCreateProject(importResult.project.copy(name = projectName.trim().ifBlank { importResult.project.name })) },
        enabled = importResult.project.components.isNotEmpty(),
        modifier = Modifier.testTag("spice_import_open_btn"),
      ) {
        Text(s["spice_open_project_btn"])
      }
    },
  ) {
    OutlinedTextField(
      value = projectName,
      onValueChange = { projectName = it },
      label = { Text(s["photo_project_name_lbl"]) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      VoltLabStatusPill(s.format("spice_supported_cnt", importResult.supportedCount), SuccessGreenColor, modifier = Modifier.weight(1f))
      VoltLabStatusPill(s.format("spice_lossy_cnt", importResult.lossyCount), WarningAmberColor, modifier = Modifier.weight(1f))
      VoltLabStatusPill(s.format("spice_unsupported_cnt", importResult.unsupportedCount), ErrorRedColor, modifier = Modifier.weight(1f))
    }
    LazyColumn(
      modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      items(
        items = importResult.diagnostics,
        key = { d -> "${d.lineNumber}:${d.severity}:${d.rawLine.hashCode()}" },
      ) { d ->
        val col =
          when (d.severity) {
            SpiceDiagnosticSeverity.SUPPORTED -> SuccessGreenColor
            SpiceDiagnosticSeverity.LOSSY -> WarningAmberColor
            SpiceDiagnosticSeverity.UNSUPPORTED -> ErrorRedColor
          }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = tokens.surfaceMuted,
          border = BorderStroke(1.dp, tokens.borderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              Text("L${d.lineNumber}", style = TabularMonoMedium, color = col)
              Text(d.message, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
            }
            Text(d.rawLine, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          }
        }
      }
    }
  }
}

// --- FEATURE I: QR CODE & SHAREABLE LINK DIALOGS ---
@Composable
fun QrCodeAndShareDialog(
  project: CircuitProject,
  onDismiss: () -> Unit,
  onExportJson: () -> Unit,
  onExportSpice: () -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  val encodeRes = remember(project) { CircuitShareCodec.encodeShareLink(project) }
  var copiedToast by remember(encodeRes) { mutableStateOf(false) }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["share_qr_title"],
    subtitle = project.name,
    onCloseClick = onDismiss,
    closeButtonTestTag = "share_qr_close_btn",
  ) {
    when (encodeRes) {
      is ShareEncodeResult.Ready -> {
        if (encodeRes.qrMatrix != null) {
          val widthFrac = if (encodeRes.qrMatrix.version >= 21) 0.86f else 0.76f
          QrMatrixView(
            matrix = encodeRes.qrMatrix,
            modifier = Modifier.fillMaxWidth(widthFrac).align(Alignment.CenterHorizontally).testTag("qr_code_view"),
          )
        } else {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = WarningAmberColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = s.format("share_qr_too_dense", encodeRes.encodedBytesLength, CircuitShareCodec.MAX_QR_URI_CHARS),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textPrimary,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
        Text(
          text = s.format("share_link_size_fmt", encodeRes.encodedBytesLength),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
        Text(
          text = s["share_privacy_notice"],
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              clipboard.setText(AnnotatedString(encodeRes.uriString))
              copiedToast = true
            },
            modifier = Modifier.weight(1f).testTag("share_copy_link_btn"),
          ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text(if (copiedToast) s["share_copied_lbl"] else s["share_copy_btn"])
          }
          Button(
            onClick = {
              val intent =
                Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, project.name)
                  putExtra(Intent.EXTRA_TEXT, encodeRes.uriString)
                }
              context.startActivity(Intent.createChooser(intent, s["share_qr_title"]))
            },
            modifier = Modifier.weight(1f).testTag("share_send_link_btn"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text(s["share_send_btn"])
          }
        }
      }
      is ShareEncodeResult.ExceedsLinkCapacity -> {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = WarningAmberColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = encodeRes.reason,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
            modifier = Modifier.padding(12.dp),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
            Text(s["export_save_json"])
          }
          Button(onClick = onExportSpice, modifier = Modifier.weight(1f)) {
            Text(s["spice_export_btn"])
          }
        }
      }
    }
  }
}

@Composable
fun QrMatrixView(
  matrix: QrMatrix,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .aspectRatio(1f)
        .clip(RoundedCornerShape(14.dp))
        .background(Color.White)
        .border(1.dp, Color(0xFFD0D5DD), RoundedCornerShape(14.dp))
        .padding(4.dp),
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
      val n = matrix.size
      if (n <= 0) return@Canvas
      val quietModules = 4
      val totalModules = n + quietModules * 2
      val cell = size.width / totalModules.toFloat()
      drawRect(color = Color.White, size = size)
      for (r in 0 until n) {
        val y0 = ((r + quietModules) * cell).roundToInt().toFloat()
        val y1 = ((r + 1 + quietModules) * cell).roundToInt().toFloat()
        for (c in 0 until n) {
          if (matrix.get(r, c)) {
            val x0 = ((c + quietModules) * cell).roundToInt().toFloat()
            val x1 = ((c + 1 + quietModules) * cell).roundToInt().toFloat()
            drawRect(
              color = Color(0xFF111317),
              topLeft = Offset(x0, y0),
              size = Size(x1 - x0, y1 - y0),
            )
          }
        }
      }
    }
  }
}

@Composable
fun IncomingShareImportDialog(
  project: CircuitProject?,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onImport: (CircuitProject) -> Unit,
) {
  val s = LocalStrings.current
  val tokens = VoltLabThemeTokens.current
  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["share_import_title"],
    subtitle = project?.name ?: s["share_import_err_sub"],
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"]) }
      if (project != null) {
        Button(onClick = { onImport(project) }, modifier = Modifier.testTag("share_confirm_import_btn")) {
          Text(s["share_import_open_btn"])
        }
      }
    },
  ) {
    if (project != null) {
      val unknownTypeCount =
        remember(project) {
          project.components.count { comp ->
            ComponentCatalog.find(comp.typeId) == null &&
              project.subcircuitDefinitions.none { it.id == comp.typeId } &&
              comp.customComponentId == null
          }
        }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(s["share_parts_lbl"], "${project.components.size}", modifier = Modifier.weight(1f))
        VoltLabMetricTile(s["share_wires_lbl"], "${project.wires.size}", modifier = Modifier.weight(1f))
      }
      if (unknownTypeCount > 0) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = WarningAmberColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = s.format("share_unknown_parts_warn", unknownTypeCount),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
            modifier = Modifier.padding(8.dp),
          )
        }
      }
      if (project.description.isNotBlank()) {
        Text(
          text = project.description.take(400),
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }
    } else {
      Text(
        text = errorMessage ?: s["share_import_invalid"],
        style = MaterialTheme.typography.bodySmall,
        color = ErrorRedColor,
      )
    }
  }
}

@Composable
fun PasteShareLinkDialog(
  onDismiss: () -> Unit,
  onDecodedProject: (CircuitProject) -> Unit,
) {
  val s = LocalStrings.current
  val scope = rememberCoroutineScope()
  var rawText by rememberSaveable { mutableStateOf("") }
  var decodeErr by rememberSaveable { mutableStateOf<String?>(null) }
  var isDecoding by remember { mutableStateOf(false) }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["share_paste_title"],
    subtitle = s["share_paste_subtitle"],
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"]) }
      Button(
        onClick = {
          if (isDecoding) return@Button
          val input = rawText.trim()
          if (input.length > 256_000) {
            decodeErr = s["share_import_invalid"]
            return@Button
          }
          scope.launch {
            isDecoding = true
            val res = withContext(Dispatchers.Default) { CircuitShareCodec.decodeShareLink(input) }
            isDecoding = false
            res
              .onSuccess { onDecodedProject(it) }
              .onFailure { decodeErr = it.message ?: s["share_import_invalid"] }
          }
        },
        enabled = rawText.isNotBlank() && !isDecoding,
        modifier = Modifier.testTag("share_paste_import_btn"),
      ) {
        Text(s["share_import_open_btn"])
      }
    },
  ) {
    OutlinedTextField(
      value = rawText,
      onValueChange = { rawText = it.take(256_000); decodeErr = null },
      label = { Text(s["share_paste_label"]) },
      placeholder = { Text("voltlab://circuit?v=2&d=...") },
      maxLines = 4,
      modifier = Modifier.fillMaxWidth().testTag("share_paste_input"),
    )
    decodeErr?.let { err ->
      Text(err, style = MaterialTheme.typography.bodySmall, color = ErrorRedColor)
    }
  }
}
