package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.catalog.CircuitTemplate
import com.example.catalog.CircuitTemplatesCatalog
import com.example.data.CircuitExporter
import com.example.data.CircuitJsonSerializer
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CanvasAnnotation
import com.example.model.CircuitProject
import com.example.model.CustomComponentBehavior
import com.example.model.CustomComponentDefinition
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ExportAndSnapshotsSheet(
  project: CircuitProject,
  snapshot: SimulationSnapshot,
  onSaveSnapshot: (String) -> Unit,
  onRestoreSnapshot: (String) -> Unit,
  onDeleteSnapshot: (String) -> Unit,
  onStatusToast: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var snapshotName by remember { mutableStateOf("") }
  var compareAId by remember(project.snapshots) { mutableStateOf(project.snapshots.getOrNull(0)?.id) }
  var compareBId by remember(project.snapshots) { mutableStateOf(project.snapshots.getOrNull(1)?.id) }

  val safeName = remember(project.name) {
    project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "voltlab_circuit" }
  }

  val svgLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/svg+xml")) { uri ->
      if (uri != null) {
        scope.launch {
          context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
            it.write(CircuitExporter.exportSvg(project))
          }
          onStatusToast(strings["export_toast_svg"])
        }
      }
    }

  val pdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      if (uri != null) {
        scope.launch {
          context.contentResolver.openOutputStream(uri)?.use { stream ->
            CircuitExporter.writePdfSchematic(project, snapshot, stream, strings = strings, catalog = catalog)
          }
          onStatusToast(strings["export_toast_pdf"])
        }
      }
    }

  val jsonLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        scope.launch {
          context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
            it.write(CircuitJsonSerializer.encode(project))
          }
          onStatusToast(strings["export_toast_json"])
        }
      }
    }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column {
        Text(strings["export_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
        Text(strings["export_subtitle"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
      }

      // Export Section
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(strings["export_section"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { svgLauncher.launch("$safeName.svg") },
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.testTag("export_svg_btn"),
            ) {
              Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["export_save_svg"])
            }
            OutlinedButton(
              onClick = { pdfLauncher.launch("$safeName.pdf") },
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.testTag("export_pdf_btn"),
            ) {
              Icon(Icons.Rounded.PictureAsPdf, null, Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["export_save_pdf"])
            }
            OutlinedButton(
              onClick = { jsonLauncher.launch("$safeName.voltlab.json") },
              shape = RoundedCornerShape(9.dp),
            ) {
              Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["export_save_json"])
            }
            OutlinedButton(
              onClick = {
                CircuitExporter.shareTextFile(
                  context,
                  "$safeName.svg",
                  "image/svg+xml",
                  CircuitExporter.exportSvg(project),
                  chooserTitle = strings.format("export_share_title", "$safeName.svg"),
                )
              },
              shape = RoundedCornerShape(9.dp),
            ) {
              Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["export_share_svg"])
            }
          }
        }
      }

      // Capture Snapshot
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(strings["export_capture_section"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = snapshotName,
              onValueChange = { snapshotName = it },
              label = { Text(strings["export_snapshot_label"]) },
              placeholder = { Text(strings["export_snapshot_placeholder"]) },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("snapshot_name_input"),
            )
            Button(
              onClick = {
                onSaveSnapshot(snapshotName)
                snapshotName = ""
              },
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.testTag("save_snapshot_btn"),
            ) {
              Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["common_save"])
            }
          }
        }
      }

      // Saved Snapshots & Comparison
      if (project.snapshots.isNotEmpty()) {
        Text(strings.format("export_saved_section", project.snapshots.size), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
        project.snapshots.forEach { rec ->
          val isA = rec.id == compareAId
          val isB = rec.id == compareBId
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceCard) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column(Modifier.weight(1f)) {
                Text(rec.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                Text(
                  "${strings.analysisModeLabel(rec.analysisMode)} • ${UnitFormatter.formatSI(rec.totalPowerWatts, "W", 2)} • ${strings.formatTime(rec.createdAtMillis)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                )
              }
              VoltLabFilterChip(selected = isA, label = "A", onClick = { compareAId = rec.id })
              VoltLabFilterChip(selected = isB, label = "B", onClick = { compareBId = rec.id })
              IconButton(onClick = { onRestoreSnapshot(rec.id) }) {
                Icon(Icons.Rounded.Restore, contentDescription = strings["export_cd_restore"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onDeleteSnapshot(rec.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = strings["export_cd_delete"], tint = ErrorRedColor, modifier = Modifier.size(18.dp))
              }
            }
          }
        }

        val snapA = project.snapshots.firstOrNull { it.id == compareAId }
        val snapB = project.snapshots.firstOrNull { it.id == compareBId }
        if (snapA != null && snapB != null && snapA.id != snapB.id) {
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(strings.format("export_compare_header", snapA.name, snapB.name), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              val pDiff = snapB.totalPowerWatts - snapA.totalPowerWatts
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings["export_compare_power"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                Text(
                  "${if (pDiff >= 0) "+" else ""}${UnitFormatter.formatSI(pDiff, "W", 3)} (${UnitFormatter.formatSI(snapA.totalPowerWatts, "W", 2)} → ${UnitFormatter.formatSI(snapB.totalPowerWatts, "W", 2)})",
                  style = TabularMonoMedium,
                  color = if (pDiff > 0) WarningAmberColor else SuccessGreenColor,
                )
              }
              HorizontalDivider(color = tokens.borderSubtle)
              val allNets = (snapA.nodeVoltages.keys + snapB.nodeVoltages.keys).sorted().take(6)
              allNets.forEach { n ->
                val va = snapA.nodeVoltages[n] ?: 0.0
                val vb = snapB.nodeVoltages[n] ?: 0.0
                val dv = vb - va
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(strings.format("export_compare_node", n), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  Text(
                    "${UnitFormatter.formatSI(va, "V", 2)} → ${UnitFormatter.formatSI(vb, "V", 2)} (Δ ${if (dv >= 0) "+" else ""}${UnitFormatter.formatSI(dv, "V", 2)})",
                    style = TabularMonoMedium,
                    color = tokens.textPrimary,
                  )
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun AnnotationEditDialog(
  initial: CanvasAnnotation?,
  onSave: (text: String, colorTag: String) -> Unit,
  onDelete: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  var text by remember(initial) { mutableStateOf(initial?.text ?: "") }
  var colorTag by remember(initial) { mutableStateOf(initial?.colorTag ?: "amber") }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = if (initial == null) strings["ann_add_title"] else strings["ann_edit_title"],
    subtitle = strings["ann_subtitle"],
    buttons = {
      if (onDelete != null) {
        TextButton(onClick = { onDelete(); onDismiss() }) { Text(strings["common_delete"], color = ErrorRedColor) }
      }
      TextButton(onClick = onDismiss) { Text(strings["common_cancel"]) }
      Spacer(Modifier.width(6.dp))
      Button(
        onClick = {
          onSave(text, colorTag)
          onDismiss()
        },
        shape = RoundedCornerShape(9.dp),
      ) { Text(strings["common_save"]) }
    },
  ) {
    OutlinedTextField(
      value = text,
      onValueChange = { text = it },
      label = { Text(strings["ann_label"]) },
      placeholder = { Text(strings["ann_placeholder"]) },
      modifier = Modifier.fillMaxWidth().testTag("annotation_text_input"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
      listOf(
        "amber" to strings["ann_color_amber"],
        "blue" to strings["ann_color_blue"],
        "green" to strings["ann_color_green"],
        "red" to strings["ann_color_red"],
        "slate" to strings["ann_color_slate"],
      ).forEach { (id, lbl) ->
        VoltLabFilterChip(selected = colorTag == id, label = lbl, onClick = { colorTag = id })
      }
    }
  }
}

@Composable
fun TemplatesPickerSheet(
  onSelectTemplate: (CircuitProject) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val categories = remember(catalog) {
    CircuitTemplatesCatalog.all
      .map { it.category to catalog.templateCategory(it.id, it.category) }
      .distinctBy { it.first }
  }
  var selectedCategory by remember { mutableStateOf<String?>(null) }
  val shown = remember(selectedCategory) {
    if (selectedCategory == null) CircuitTemplatesCatalog.all
    else CircuitTemplatesCatalog.all.filter { it.category == selectedCategory }
  }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column {
        Text(strings["templates_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
        Text(strings["templates_subtitle"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
      }
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VoltLabFilterChip(selected = selectedCategory == null, label = strings["common_all"], onClick = { selectedCategory = null })
        categories.forEach { (canonicalCat, displayCat) ->
          VoltLabFilterChip(selected = selectedCategory == canonicalCat, label = displayCat, onClick = { selectedCategory = canonicalCat })
        }
      }
      shown.forEach { tpl: CircuitTemplate ->
        VoltLabPanelCard(
          onClick = {
            onSelectTemplate(tpl.project)
            onDismiss()
          },
          cornerRadius = 10.dp,
          containerColor = tokens.surfaceMuted,
        ) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text(catalog.templateTitle(tpl.id, tpl.title), style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
              Surface(color = tokens.accentSoftFill, border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)), shape = RoundedCornerShape(6.dp)) {
                Text(catalog.templateCategory(tpl.id, tpl.category), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
            }
            Text(catalog.templateSummary(tpl.id, tpl.summary), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun CustomComponentBuilderDialog(
  onSaveCustomComponent: (CustomComponentDefinition) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  var name by remember { mutableStateOf("") }
  var prefix by remember { mutableStateOf("SUB") }
  var behavior by remember { mutableStateOf(CustomComponentBehavior.RESISTIVE_LOAD) }
  var resistanceText by remember { mutableStateOf("1000") }
  var voltageText by remember { mutableStateOf("5.0") }
  var forwardDropText by remember { mutableStateOf("0.7") }
  var ratioText by remember { mutableStateOf("0.5") }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = strings["custom_dialog_title"],
    subtitle = strings["custom_dialog_sub"],
    buttons = {
      TextButton(onClick = onDismiss) { Text(strings["common_cancel"]) }
      Spacer(Modifier.width(8.dp))
      Button(
        onClick = {
          val behaviorLabel = strings.customBehaviorLabel(behavior)
          val def =
            CustomComponentDefinition(
              id = UUID.randomUUID().toString(),
              name = name.trim().ifBlank { strings.format("custom_dialog_default_name", behaviorLabel) },
              shortPrefix = prefix.trim().uppercase().take(4).ifBlank { "SUB" },
              description = strings.customBehaviorDesc(behavior),
              behavior = behavior,
              resistanceOhms = (resistanceText.trim().replace(',', '.').toDoubleOrNull() ?: 1000.0).coerceIn(0.1, 1e8),
              voltageVolts = (voltageText.trim().replace(',', '.').toDoubleOrNull() ?: 5.0).coerceIn(-100.0, 100.0),
              forwardDropVolts = (forwardDropText.trim().replace(',', '.').toDoubleOrNull() ?: 0.7).coerceIn(0.1, 10.0),
              dividerRatio = (ratioText.trim().replace(',', '.').toDoubleOrNull() ?: 0.5).coerceIn(0.05, 0.95),
            )
          onSaveCustomComponent(def)
          onDismiss()
        },
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.testTag("save_custom_block_btn"),
      ) { Text(strings["custom_dialog_save_btn"]) }
    },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(strings["custom_dialog_name_label"]) },
        placeholder = { Text(strings["custom_dialog_name_placeholder"]) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("custom_block_name_input"),
      )
      OutlinedTextField(
        value = prefix,
        onValueChange = { prefix = it },
        label = { Text(strings["custom_dialog_prefix_label"]) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Text(strings["custom_dialog_behavior_label"], style = MaterialTheme.typography.labelLarge)
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CustomComponentBehavior.entries.forEach { b ->
          VoltLabFilterChip(selected = behavior == b, label = strings.customBehaviorLabel(b), onClick = { behavior = b })
        }
      }
      when (behavior) {
        CustomComponentBehavior.RESISTIVE_LOAD -> {
          OutlinedTextField(value = resistanceText, onValueChange = { resistanceText = it }, label = { Text(strings["custom_dialog_res_label"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        CustomComponentBehavior.VOLTAGE_SOURCE -> {
          OutlinedTextField(value = voltageText, onValueChange = { voltageText = it }, label = { Text(strings["custom_dialog_v_label"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        CustomComponentBehavior.DIODE_DROP -> {
          OutlinedTextField(value = forwardDropText, onValueChange = { forwardDropText = it }, label = { Text(strings["custom_dialog_vf_label"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        CustomComponentBehavior.POTENTIOMETER_DIVIDER -> {
          OutlinedTextField(value = resistanceText, onValueChange = { resistanceText = it }, label = { Text(strings["custom_dialog_tot_res_label"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = ratioText, onValueChange = { ratioText = it }, label = { Text(strings["custom_dialog_ratio_label"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
      }
    }
  }
}
