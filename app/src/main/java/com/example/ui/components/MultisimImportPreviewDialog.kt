package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.UnitFormatter
import com.example.multisim.CoordinatePreservationStatus
import com.example.multisim.MultisimDiagnosticSeverity
import com.example.multisim.MultisimImportResult
import com.example.ui.screens.CircuitThumbnail
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

private enum class PreviewSection {
  ISSUES,
  COMPONENTS,
}

@Composable
fun MultisimImportPreviewDialog(
  importResult: MultisimImportResult,
  onDismiss: () -> Unit,
  onCreateProject: (CircuitProject) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current

  var editedProject by remember(importResult) { mutableStateOf(importResult.project) }
  var projectName by rememberSaveable(importResult.project.id) { mutableStateOf(importResult.project.name) }
  var activeSection by rememberSaveable(importResult.project.id) { mutableStateOf(PreviewSection.ISSUES) }
  var filterSeverity by rememberSaveable(importResult.project.id) { mutableStateOf<MultisimDiagnosticSeverity?>(null) }
  var editingComponentId by remember { mutableStateOf<String?>(null) }

  val filteredDiagnostics =
    remember(importResult.diagnostics, filterSeverity) {
      if (filterSeverity == null) importResult.diagnostics
      else importResult.diagnostics.filter { it.severity == filterSeverity }
    }

  val coordBadge =
    when (importResult.coordinateStatus) {
      CoordinatePreservationStatus.PRESERVED -> s["ms_coords_preserved"] to SuccessGreenColor
      CoordinatePreservationStatus.PARTIALLY_PRESERVED -> s["ms_coords_partial"] to WarningAmberColor
      CoordinatePreservationStatus.AUTO_ARRANGED -> s["ms_coords_auto"] to InfoCyanColor
    }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = s["ms_preview_title"],
    subtitle =
      if (importResult.success) {
        s.format(
          "ms_preview_summary",
          importResult.detectedComponentCount,
          editedProject.wires.size,
          importResult.detectedNetCount,
        )
      } else {
        importResult.sourceFileName
      },
    buttons = {
      TextButton(onClick = onDismiss) { Text(s["common_cancel"]) }
      Button(
        onClick = {
          val finalName = projectName.trim().ifBlank { editedProject.name }
          onCreateProject(editedProject.copy(name = finalName))
        },
        enabled = importResult.success && editedProject.components.isNotEmpty(),
        modifier = Modifier.testTag("ms_import_confirm_btn"),
      ) {
        Text(s["ms_import_open_btn"])
      }
    },
  ) {
    if (!importResult.success) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = ErrorRedColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(20.dp))
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = importResult.errorMessage ?: s["ms_import_failed_generic"],
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textPrimary,
            )
            Text(
              text = s["ms_fallback_spice_hint"],
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }
      }
      return@VoltLabDialog
    }

    OutlinedTextField(
      value = projectName,
      onValueChange = { projectName = it },
      label = { Text(s["photo_project_name_lbl"]) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("ms_project_name_input"),
    )

    // Visual Schematic Preview Thumbnail
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(132.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(tokens.canvasBg)
          .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp)),
    ) {
      CircuitThumbnail(
        project = editedProject,
        showGrid = true,
        modifier = Modifier.fillMaxSize().padding(8.dp),
      )
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = coordBadge.second.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, coordBadge.second.copy(alpha = 0.45f)),
        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
      ) {
        Text(
          text = coordBadge.first,
          style = MaterialTheme.typography.labelSmall,
          color = coordBadge.second,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }

    // Classification Counts
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      VoltLabFilterChip(
        selected = filterSeverity == null && activeSection == PreviewSection.ISSUES,
        label = s.format("ms_count_all", importResult.diagnostics.size),
        onClick = {
          activeSection = PreviewSection.ISSUES
          filterSeverity = null
        },
      )
      VoltLabFilterChip(
        selected = filterSeverity == MultisimDiagnosticSeverity.FULLY_IMPORTED,
        label = s.format("ms_count_full", importResult.fullyImportedCount),
        leadingColor = SuccessGreenColor,
        onClick = {
          activeSection = PreviewSection.ISSUES
          filterSeverity = MultisimDiagnosticSeverity.FULLY_IMPORTED
        },
      )
      if (importResult.approximatedCount > 0) {
        VoltLabFilterChip(
          selected = filterSeverity == MultisimDiagnosticSeverity.APPROXIMATED,
          label = s.format("ms_count_approx", importResult.approximatedCount),
          leadingColor = WarningAmberColor,
          onClick = {
            activeSection = PreviewSection.ISSUES
            filterSeverity = MultisimDiagnosticSeverity.APPROXIMATED
          },
        )
      }
      val unsupTotal =
        importResult.unsupportedComponentCount +
          importResult.unsupportedInstrumentCount +
          importResult.missingModelCount +
          importResult.unresolvedConnectionCount
      if (unsupTotal > 0) {
        VoltLabFilterChip(
          selected = filterSeverity == MultisimDiagnosticSeverity.UNSUPPORTED_COMPONENT,
          label = s.format("ms_count_unsup", unsupTotal),
          leadingColor = ErrorRedColor,
          onClick = {
            activeSection = PreviewSection.ISSUES
            filterSeverity = MultisimDiagnosticSeverity.UNSUPPORTED_COMPONENT
          },
        )
      }
      VoltLabFilterChip(
        selected = activeSection == PreviewSection.COMPONENTS,
        label = s.format("ms_inspect_parts_tab", editedProject.components.size),
        onClick = { activeSection = PreviewSection.COMPONENTS },
      )
    }

    if (activeSection == PreviewSection.ISSUES) {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        items(filteredDiagnostics) { d ->
          val (col, icon) =
            when (d.severity) {
              MultisimDiagnosticSeverity.FULLY_IMPORTED -> SuccessGreenColor to Icons.Rounded.CheckCircle
              MultisimDiagnosticSeverity.APPROXIMATED -> WarningAmberColor to Icons.Rounded.Warning
              MultisimDiagnosticSeverity.UNSUPPORTED_VIRTUAL_INSTRUMENT,
              MultisimDiagnosticSeverity.UNSUPPORTED_COMPONENT,
              MultisimDiagnosticSeverity.MISSING_MODEL,
              -> ErrorRedColor to Icons.Rounded.ErrorOutline
              MultisimDiagnosticSeverity.UNRESOLVED_CONNECTION -> InfoCyanColor to Icons.Rounded.Info
            }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(icon, contentDescription = null, tint = col, modifier = Modifier.size(16.dp).padding(top = 1.dp))
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(d.componentRef, style = TabularMonoMedium, color = col)
                  if (d.componentName.isNotBlank()) {
                    Text(
                      text = d.componentName,
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Text(d.message, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
              }
            }
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        items(editedProject.components, key = { it.id }) { comp ->
          val def = ComponentCatalog.find(comp.typeId)
          val firstParam = def?.params?.firstOrNull()
          val rawVal = firstParam?.let { comp.params[it.key] ?: it.defaultValue }.orEmpty()
          val formattedVal =
            if (firstParam != null) {
              val parsed = UnitFormatter.parseSI(rawVal)
              if (parsed != null && firstParam.unit.isNotBlank()) UnitFormatter.formatSI(parsed, firstParam.unit, 2)
              else "$rawVal ${firstParam.unit}".trim()
            } else {
              ""
            }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${comp.label} • ${def?.let { catalog.componentName(it) } ?: comp.typeId}",
                  style = MaterialTheme.typography.labelLarge,
                  color = tokens.textPrimary,
                )
                if (formattedVal.isNotBlank()) {
                  Text(formattedVal, style = TabularMonoMedium, color = MaterialTheme.colorScheme.primary)
                }
              }
              if (firstParam != null) {
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.Edit,
                  contentDescription = s["common_edit"],
                  onClick = { editingComponentId = comp.id },
                )
              }
            }
          }
        }
      }
    }
  }

  val targetEditComp = editingComponentId?.let { id -> editedProject.components.firstOrNull { it.id == id } }
  val targetEditDef = targetEditComp?.let { ComponentCatalog.find(it.typeId) }
  if (targetEditComp != null && targetEditDef != null) {
    QuickValueEditDialog(
      component = targetEditComp,
      definition = targetEditDef,
      onApplyValue = { key, rawVal ->
        editedProject =
          editedProject.copy(
            components =
              editedProject.components.map { c ->
                if (c.id == targetEditComp.id) c.copy(params = c.params + (key to rawVal)) else c
              },
          )
      },
      onOpenFullInspector = {},
      onDismiss = { editingComponentId = null },
      onApplyParams = { updates ->
        editedProject =
          editedProject.copy(
            components =
              editedProject.components.map { c ->
                if (c.id == targetEditComp.id) c.copy(params = c.params + updates) else c
              },
          )
      },
    )
  }
}
