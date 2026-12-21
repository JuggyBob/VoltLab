package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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

import com.example.multisim.PartsNetTableExporter
import com.example.multisim.PartsNetTableFormat
import com.example.spice.SpiceCodec
import com.example.spice.SpiceDialect

@Composable
fun ExportAndSnapshotsSheet(
  project: CircuitProject,
  snapshot: SimulationSnapshot,
  onSaveSnapshot: (String) -> Unit,
  onRestoreSnapshot: (String) -> Unit,
  onDeleteSnapshot: (String) -> Unit,
  onStatusToast: (String) -> Unit,
  onDismiss: () -> Unit,
  onExportSpiceNetlist: (() -> String)? = null,
  onOpenQrShare: (() -> Unit)? = null,
  onOpenLabReport: (() -> Unit)? = null,
  onOpenBom: (() -> Unit)? = null,
  onRenameSnapshot: ((id: String, newName: String) -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var snapshotName by rememberSaveable { mutableStateOf("") }
  var compareAId by rememberSaveable(project.id) { mutableStateOf(project.snapshots.getOrNull(0)?.id) }
  var compareBId by rememberSaveable(project.id) { mutableStateOf(project.snapshots.getOrNull(1)?.id) }
  var pendingRestoreId by rememberSaveable { mutableStateOf<String?>(null) }
  var renamingSnapId by rememberSaveable { mutableStateOf<String?>(null) }
  var showFullCompare by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(project.snapshots) {
    val ids = project.snapshots.map { it.id }.toSet()
    if (compareAId !in ids) compareAId = project.snapshots.getOrNull(0)?.id
    if (compareBId !in ids || compareBId == compareAId) {
      compareBId = project.snapshots.firstOrNull { it.id != compareAId }?.id
    }
  }

  val safeName = remember(project.name) {
    project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "voltlab_circuit" }
  }

  val svgLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/svg+xml")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { CircuitExporter.exportSvg(project) }
            .onSuccess { onStatusToast(strings["export_toast_svg"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val pdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writePdfToUri(context, uri, project, snapshot, strings = strings, catalog = catalog)
            .onSuccess { onStatusToast(strings["export_toast_pdf"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val jsonLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { CircuitJsonSerializer.encode(project) }
            .onSuccess { onStatusToast(strings["export_toast_json"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val spiceLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
      if (uri != null && onExportSpiceNetlist != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { onExportSpiceNetlist() }
            .onSuccess { onStatusToast(strings["export_toast_spice"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val multisimSpiceLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { SpiceCodec.exportNetlist(project, SpiceDialect.MULTISIM) }
            .onSuccess { onStatusToast(strings["export_toast_spice"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val partsTableLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { PartsNetTableExporter.export(project, PartsNetTableFormat.MARKDOWN) }
            .onSuccess { onStatusToast(strings["ms_parts_table_saved"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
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
                scope.launch {
                  CircuitExporter.shareTextFileAsync(
                    context = context,
                    fileName = "$safeName.svg",
                    mimeType = "image/svg+xml",
                    contentProvider = { CircuitExporter.exportSvg(project) },
                    chooserTitle = strings.format("export_share_title", "$safeName.svg"),
                  ).onFailure { onStatusToast(strings["export_toast_failed"]) }
                }
              },
              shape = RoundedCornerShape(9.dp),
            ) {
              Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["export_share_svg"])
            }
            if (onOpenBom != null) {
              OutlinedButton(
                onClick = {
                  onDismiss()
                  onOpenBom()
                },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("export_open_bom_btn"),
              ) {
                Icon(Icons.Rounded.ListAlt, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["bom_title_short"])
              }
            }
            if (onOpenLabReport != null) {
              OutlinedButton(
                onClick = {
                  onDismiss()
                  onOpenLabReport()
                },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("export_lab_report_btn"),
              ) {
                Icon(Icons.Rounded.Description, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["lab_report_btn"])
              }
            }
            if (onExportSpiceNetlist != null) {
              OutlinedButton(
                onClick = { spiceLauncher.launch("$safeName.cir") },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("export_spice_btn"),
              ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["export_save_spice"])
              }
              OutlinedButton(
                onClick = { multisimSpiceLauncher.launch("${safeName}_multisim.cir") },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("export_multisim_spice_btn"),
              ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["export_save_ms_spice"])
              }
              OutlinedButton(
                onClick = { partsTableLauncher.launch("${safeName}_multisim_parts.md") },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("export_ms_parts_table_btn"),
              ) {
                Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["export_ms_parts_table"])
              }
              OutlinedButton(
                onClick = {
                  scope.launch {
                    CircuitExporter.shareTextFileAsync(
                      context = context,
                      fileName = "$safeName.cir",
                      mimeType = "text/plain",
                      contentProvider = { onExportSpiceNetlist() },
                      chooserTitle = strings.format("export_share_title", "$safeName.cir"),
                    ).onFailure { onStatusToast(strings["export_toast_failed"]) }
                  }
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["export_share_spice"])
              }
            }
            if (onOpenQrShare != null) {
              OutlinedButton(
                onClick = {
                  onDismiss()
                  onOpenQrShare()
                },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("export_qr_share_btn"),
              ) {
                Icon(Icons.Rounded.QrCode2, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["export_qr_share_btn"])
              }
            }
          }
        }
      }

      // Capture Snapshot
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(strings["export_capture_section"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = snapshotName,
              onValueChange = { snapshotName = it },
              placeholder = { Text(strings["export_snapshot_label"]) },
              singleLine = true,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp).testTag("snapshot_name_input"),
            )
            Button(
              onClick = {
                onSaveSnapshot(snapshotName)
                snapshotName = ""
              },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 16.dp),
              modifier = Modifier.fillMaxHeight().heightIn(min = 56.dp).testTag("save_snapshot_btn"),
            ) {
              Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings["common_save"], maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
          }
        }
      }

      // Saved Snapshots & Simplified A/B Comparison Flow
      if (project.snapshots.isNotEmpty()) {
        val snapA = project.snapshots.firstOrNull { it.id == compareAId }
        val snapB = project.snapshots.firstOrNull { it.id == compareBId }
        val canCompare = snapA != null && snapB != null && snapA.id != snapB.id

        Text(strings.format("export_saved_section", project.snapshots.size), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)

        if (canCompare && snapA != null && snapB != null) {
          VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.accentSoftFill) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "A: ${snapA.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "B: ${snapB.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                  )
                }
                Button(
                  onClick = { showFullCompare = true },
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("export_open_full_compare_btn"),
                ) {
                  Icon(Icons.Rounded.CompareArrows, null, Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(strings["cmp_open_full_btn"], maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
              }
              val pDiff = snapB.totalPowerWatts - snapA.totalPowerWatts
              Text(
                text = "${strings["export_compare_power"]}: ${UnitFormatter.formatSI(snapA.totalPowerWatts, "W", 2)} → ${UnitFormatter.formatSI(snapB.totalPowerWatts, "W", 2)} (${if (pDiff >= 0) "+" else ""}${UnitFormatter.formatSI(pDiff, "W", 2)})",
                style = TabularMonoMedium,
                color = tokens.textSecondary,
              )
            }
          }
        }

        project.snapshots.forEach { rec ->
          val isA = rec.id == compareAId
          val isB = rec.id == compareBId
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceCard) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Column(Modifier.weight(1f)) {
                  Text(
                    text = rec.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${strings.analysisModeLabel(rec.analysisMode)} • ${UnitFormatter.formatSI(rec.totalPowerWatts, "W", 2)} • ${strings.formatTime(rec.createdAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                  )
                }
                if (onRenameSnapshot != null) {
                  IconButton(onClick = { renamingSnapId = rec.id }) {
                    Icon(Icons.Rounded.Edit, contentDescription = strings["snap_rename_title"], tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                  }
                }
                IconButton(onClick = { pendingRestoreId = rec.id }) {
                  Icon(Icons.Rounded.Restore, contentDescription = strings["export_cd_restore"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onDeleteSnapshot(rec.id) }) {
                  Icon(Icons.Rounded.Delete, contentDescription = strings["export_cd_delete"], tint = ErrorRedColor, modifier = Modifier.size(18.dp))
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                VoltLabFilterChip(
                  selected = isA,
                  label = strings["cmp_slot_a"],
                  onClick = { compareAId = if (isA) null else rec.id },
                )
                VoltLabFilterChip(
                  selected = isB,
                  label = strings["cmp_slot_b"],
                  onClick = { compareBId = if (isB) null else rec.id },
                )
              }
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }

  pendingRestoreId?.let { rid ->
    val target = project.snapshots.firstOrNull { it.id == rid }
    if (target != null) {
      VoltLabDialog(
        onDismissRequest = { pendingRestoreId = null },
        title = strings["snap_restore_confirm_title"],
        subtitle = strings.format("snap_restore_confirm_sub", target.name),
        buttons = {
          TextButton(onClick = { pendingRestoreId = null }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(6.dp))
          Button(
            onClick = {
              onRestoreSnapshot(target.id)
              pendingRestoreId = null
            },
            shape = RoundedCornerShape(9.dp),
          ) { Text(strings["common_apply"]) }
        },
      ) {}
    } else {
      pendingRestoreId = null
    }
  }

  renamingSnapId?.let { rid ->
    val target = project.snapshots.firstOrNull { it.id == rid }
    if (target != null && onRenameSnapshot != null) {
      var draftName by rememberSaveable(rid) { mutableStateOf(target.name) }
      VoltLabDialog(
        onDismissRequest = { renamingSnapId = null },
        title = strings["snap_rename_title"],
        subtitle = null,
        buttons = {
          TextButton(onClick = { renamingSnapId = null }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(6.dp))
          Button(
            enabled = draftName.isNotBlank(),
            onClick = {
              onRenameSnapshot(target.id, draftName.trim())
              renamingSnapId = null
            },
            shape = RoundedCornerShape(9.dp),
          ) { Text(strings["common_save"]) }
        },
      ) {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it },
          label = { Text(strings["export_snapshot_label"]) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().testTag("snap_rename_input"),
        )
      }
    } else {
      renamingSnapId = null
    }
  }

  if (showFullCompare) {
    val snapA = project.snapshots.firstOrNull { it.id == compareAId }
    val snapB = project.snapshots.firstOrNull { it.id == compareBId }
    if (snapA != null && snapB != null && snapA.id != snapB.id) {
      CheckpointCompareSheet(
        snapA = snapA,
        snapB = snapB,
        currentProject = project,
        onDismiss = { showFullCompare = false },
      )
    } else {
      showFullCompare = false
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
  val annKey = initial?.id ?: ""
  var text by rememberSaveable(annKey) { mutableStateOf(initial?.text ?: "") }
  var colorTag by rememberSaveable(annKey) { mutableStateOf(initial?.colorTag ?: "amber") }
  val canSave = text.isNotBlank()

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
          onSave(text.trim(), colorTag)
          onDismiss()
        },
        enabled = canSave,
        shape = RoundedCornerShape(9.dp),
      ) { Text(strings["common_save"]) }
    },
  ) {
    OutlinedTextField(
      value = text,
      onValueChange = { text = it },
      label = { Text(strings["ann_label"]) },
      placeholder = { Text(strings["ann_placeholder"]) },
      isError = text.isBlank(),
      keyboardOptions = VoltLabSentenceKeyboardOptions,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("annotation_text_input"),
    )
    val swatches =
      listOf(
        Triple("amber", strings["ann_color_amber"], WarningAmberColor),
        Triple("blue", strings["ann_color_blue"], Color(0xFF58A6FF)),
        Triple("green", strings["ann_color_green"], Color(0xFF3FB950)),
        Triple("red", strings["ann_color_red"], Color(0xFFF85149)),
        Triple("slate", strings["ann_color_slate"], Color(0xFF6E7681)),
      )
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
      swatches.forEach { (id, lbl, swatchColor) ->
        val isSelected = colorTag == id
        val ringColor = MaterialTheme.colorScheme.primary
        Box(
          modifier =
            Modifier
              .size(48.dp)
              .clip(CircleShape)
              .semantics {
                selected = isSelected
                contentDescription = lbl
              }
              .clickable(role = Role.RadioButton) { colorTag = id }
              .testTag("ann_swatch_$id"),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier
                .size(if (isSelected) 36.dp else 32.dp)
                .clip(CircleShape)
                .then(
                  if (isSelected) {
                    Modifier.border(2.dp, ringColor, CircleShape).padding(3.dp)
                  } else {
                    Modifier
                  }
                ),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(30.dp)
                  .clip(CircleShape)
                  .background(swatchColor)
                  .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              if (isSelected) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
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
  var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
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
  var name by rememberSaveable { mutableStateOf("") }
  var prefix by rememberSaveable { mutableStateOf("SUB") }
  var behavior by rememberSaveable { mutableStateOf(CustomComponentBehavior.RESISTIVE_LOAD) }
  var resistanceText by rememberSaveable { mutableStateOf("1000") }
  var voltageText by rememberSaveable { mutableStateOf("5.0") }
  var forwardDropText by rememberSaveable { mutableStateOf("0.7") }
  var ratioText by rememberSaveable { mutableStateOf("0.5") }

  val parsedR = remember(resistanceText) { UnitFormatter.parseSI(resistanceText)?.takeIf { it.isFinite() && it in 0.1..1e8 } }
  val parsedV = remember(voltageText) { UnitFormatter.parseSI(voltageText)?.takeIf { it.isFinite() && it in -100.0..100.0 } }
  val parsedVf = remember(forwardDropText) { UnitFormatter.parseSI(forwardDropText)?.takeIf { it.isFinite() && it in 0.1..10.0 } }
  val parsedRatio = remember(ratioText) { UnitFormatter.parseSI(ratioText)?.takeIf { it.isFinite() && it in 0.05..0.95 } }

  val isFormValid =
    when (behavior) {
      CustomComponentBehavior.RESISTIVE_LOAD -> parsedR != null
      CustomComponentBehavior.VOLTAGE_SOURCE -> parsedV != null
      CustomComponentBehavior.DIODE_DROP -> parsedVf != null
      CustomComponentBehavior.POTENTIOMETER_DIVIDER -> parsedR != null && parsedRatio != null
    }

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
              resistanceOhms = parsedR ?: 1000.0,
              voltageVolts = parsedV ?: 5.0,
              forwardDropVolts = parsedVf ?: 0.7,
              dividerRatio = parsedRatio ?: 0.5,
            )
          onSaveCustomComponent(def)
          onDismiss()
        },
        enabled = isFormValid,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.testTag("save_custom_block_btn"),
      ) { Text(strings["custom_dialog_save_btn"]) }
    },
  ) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(strings["custom_dialog_name_label"]) },
        placeholder = { Text(strings["custom_dialog_name_placeholder"]) },
        singleLine = true,
        keyboardOptions = VoltLabSentenceKeyboardOptions,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(1.6f).testTag("custom_block_name_input"),
      )
      OutlinedTextField(
        value = prefix,
        onValueChange = { prefix = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(4) },
        label = { Text(strings["custom_dialog_prefix_label"]) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(0.9f),
      )
    }
    Text(strings["custom_dialog_behavior_label"], style = MaterialTheme.typography.labelLarge, color = VoltLabThemeTokens.current.textSecondary)
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      CustomComponentBehavior.entries.forEach { b ->
        VoltLabFilterChip(selected = behavior == b, label = strings.customBehaviorLabel(b), onClick = { behavior = b })
      }
    }
    when (behavior) {
      CustomComponentBehavior.RESISTIVE_LOAD -> {
        OutlinedTextField(
          value = resistanceText,
          onValueChange = { resistanceText = it },
          label = { Text(strings["custom_dialog_res_label"]) },
          suffix = { Text("Ω", color = MaterialTheme.colorScheme.primary) },
          isError = parsedR == null,
          supportingText = if (parsedR == null) { { Text("${strings["validation_invalid_number"]} (0.1–100M)") } } else null,
          singleLine = true,
          keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      CustomComponentBehavior.VOLTAGE_SOURCE -> {
        OutlinedTextField(
          value = voltageText,
          onValueChange = { voltageText = it },
          label = { Text(strings["custom_dialog_v_label"]) },
          suffix = { Text("V", color = MaterialTheme.colorScheme.primary) },
          isError = parsedV == null,
          supportingText = if (parsedV == null) { { Text("${strings["validation_invalid_number"]} (-100–100)") } } else null,
          singleLine = true,
          keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      CustomComponentBehavior.DIODE_DROP -> {
        OutlinedTextField(
          value = forwardDropText,
          onValueChange = { forwardDropText = it },
          label = { Text(strings["custom_dialog_vf_label"]) },
          suffix = { Text("V", color = MaterialTheme.colorScheme.primary) },
          isError = parsedVf == null,
          supportingText = if (parsedVf == null) { { Text("${strings["validation_invalid_number"]} (0.1–10)") } } else null,
          singleLine = true,
          keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      CustomComponentBehavior.POTENTIOMETER_DIVIDER -> {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = resistanceText,
            onValueChange = { resistanceText = it },
            label = { Text(strings["custom_dialog_tot_res_label"]) },
            suffix = { Text("Ω", color = MaterialTheme.colorScheme.primary) },
            isError = parsedR == null,
            supportingText = if (parsedR == null) { { Text("0.1–100M") } } else null,
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = ratioText,
            onValueChange = { ratioText = it },
            label = { Text(strings["custom_dialog_ratio_label"]) },
            isError = parsedRatio == null,
            supportingText = if (parsedRatio == null) { { Text("0.05–0.95") } } else null,
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}
