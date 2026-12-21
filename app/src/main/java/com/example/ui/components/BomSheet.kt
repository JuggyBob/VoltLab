package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bom.BomChecklistState
import com.example.bom.BomEngine
import com.example.bom.BomEntry
import com.example.bom.BomExportFormat
import com.example.bom.KiCadDiagnostic
import com.example.bom.KiCadNetlistExporter
import com.example.bom.KiCadNetlistResult
import com.example.data.CircuitExporter
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.launch
import java.util.Locale

private enum class BomFilter(val uiKey: String) {
  ALL("common_all"),
  NEEDED("bom_filter_needed"),
  OBTAINED("bom_filter_obtained"),
  NON_STANDARD("bom_filter_nonstd"),
}

@Composable
fun BomSheet(
  project: CircuitProject,
  checklist: Map<String, BomChecklistState>,
  onUpdateChecklist: (entryKey: String, state: BomChecklistState) -> Unit,
  onResetChecklist: () -> Unit,
  onApplyStandardValue: (componentIds: List<String>, paramKey: String, rawValueOhms: String) -> Unit,
  onLocateComponents: (componentIds: List<String>) -> Unit,
  onStatusToast: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val entries = remember(project) { BomEngine.generate(project) }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableStateOf(BomFilter.ALL) }
  var editingEntryKey by rememberSaveable { mutableStateOf<String?>(null) }
  var showResetConfirm by rememberSaveable { mutableStateOf(false) }
  var kicadPreview by remember { mutableStateOf<KiCadNetlistResult?>(null) }

  val safeName = remember(project.name) {
    project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "voltlab_circuit" }
  }

  val footprintOverrides =
    remember(entries, checklist) {
      buildMap {
        entries.forEach { entry ->
          val override = checklist[entry.entryKey]?.packageOverride?.takeIf { it.isNotBlank() } ?: return@forEach
          entry.componentIds.forEach { id -> put(id, override) }
        }
      }
    }

  val csvLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) {
            BomEngine.export(project, entries, checklist, BomExportFormat.CSV)
          }
            .onSuccess { onStatusToast(strings["bom_export_csv_done"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val mdLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) {
            BomEngine.export(project, entries, checklist, BomExportFormat.MARKDOWN)
          }
            .onSuccess { onStatusToast(strings["bom_export_md_done"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val kicadLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
      val result = kicadPreview ?: KiCadNetlistExporter.export(project, footprintOverrides)
      if (uri != null) {
        scope.launch {
          CircuitExporter.writeTextToUri(context, uri) { result.netlistText }
            .onSuccess { onStatusToast(strings["kicad_export_done"]) }
            .onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      }
    }

  val filtered =
    remember(entries, checklist, searchQuery, filter, strings) {
      val loc = strings.language.locale
      val q = searchQuery.trim().lowercase(loc)
      entries.filter { e ->
        val st = checklist[e.entryKey] ?: BomChecklistState()
        val matchesFilter =
          when (filter) {
            BomFilter.ALL -> true
            BomFilter.NEEDED -> !st.obtained
            BomFilter.OBTAINED -> st.obtained
            BomFilter.NON_STANDARD -> e.isStandardE24 == false
          }
        val matchesQuery =
          q.isEmpty() ||
            e.componentName.lowercase(loc).contains(q) ||
            e.valueDisplay.lowercase(loc).contains(q) ||
            e.references.any { it.lowercase(loc).contains(q) } ||
            st.notes.lowercase(loc).contains(q) ||
            st.packageOverride.lowercase(loc).contains(q)
        matchesFilter && matchesQuery
      }
    }

  val totalParts = remember(entries) { entries.sumOf { it.quantity } }
  val obtainedLines = remember(entries, checklist) { entries.count { checklist[it.entryKey]?.obtained == true } }
  val targetProgress = if (entries.isEmpty()) 0f else (obtainedLines.toFloat() / entries.size).coerceIn(0f, 1f)
  val animatedProgress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 260),
    label = "bom_progress",
  )
  val progressColor by animateColorAsState(
    targetValue = if (obtainedLines == entries.size && entries.isNotEmpty()) SuccessGreenColor else MaterialTheme.colorScheme.primary,
    animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 220),
    label = "bom_progress_color",
  )
  val haptic = rememberVoltLabHaptic()

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(strings["bom_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
          Text(
            strings.format("bom_summary", entries.size, totalParts, obtainedLines),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
          )
        }
        IconButton(
          onClick = { showResetConfirm = true },
          enabled = checklist.isNotEmpty(),
          modifier = Modifier.testTag("bom_reset_checklist_btn"),
        ) {
          Icon(
            Icons.Rounded.RestartAlt,
            contentDescription = strings["bom_reset_checklist"],
            tint = if (checklist.isNotEmpty()) tokens.textSecondary else tokens.textSecondary.copy(alpha = 0.35f),
          )
        }
      }

      LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        color = progressColor,
        trackColor = tokens.surfaceMuted,
      )

      // Exports Row
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { csvLauncher.launch("${safeName}_bom.csv") },
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("bom_export_csv_btn"),
        ) {
          Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings["bom_export_csv"])
        }
        OutlinedButton(
          onClick = { mdLauncher.launch("${safeName}_bom.md") },
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("bom_export_md_btn"),
        ) {
          Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings["bom_export_md"])
        }
        Button(
          onClick = { kicadPreview = KiCadNetlistExporter.export(project, footprintOverrides) },
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("bom_export_kicad_btn"),
        ) {
          Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings["kicad_export_btn"])
        }
      }

      VoltLabSearchField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = strings["bom_search_placeholder"],
        testTag = "bom_search_input",
      )

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        BomFilter.entries.forEach { f ->
          VoltLabFilterChip(
            selected = filter == f,
            label = strings[f.uiKey],
            onClick = {
              haptic.tick()
              filter = f
            },
            modifier = Modifier.testTag("bom_filter_${f.name.lowercase(Locale.US)}"),
          )
        }
      }

      if (filtered.isEmpty()) {
        VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
          Text(
            text = if (entries.isEmpty()) strings["bom_empty_circuit"] else strings["bom_empty_filter"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.padding(16.dp),
          )
        }
      } else {
        filtered.forEach { entry ->
          val state = checklist[entry.entryKey] ?: BomChecklistState()
          BomItemCard(
            entry = entry,
            state = state,
            onToggleObtained = {
              val nextObtained = !state.obtained
              if (nextObtained) haptic.confirm() else haptic.tick()
              onUpdateChecklist(
                entry.entryKey,
                state.copy(
                  obtained = nextObtained,
                  obtainedQty = if (nextObtained) entry.quantity.coerceAtLeast(state.obtainedQty) else state.obtainedQty,
                ),
              )
            },
            onStepQty = { delta ->
              haptic.tick()
              val nextQty = (state.obtainedQty + delta).coerceIn(0, maxOf(99, entry.quantity * 5))
              onUpdateChecklist(
                entry.entryKey,
                state.copy(obtainedQty = nextQty, obtained = nextQty >= entry.quantity),
              )
            },
            onEditMeta = { editingEntryKey = entry.entryKey },
            onLocate = {
              onLocateComponents(entry.componentIds)
              onDismiss()
            },
            onApplySuggestion = { rawOhms ->
              val pKey = entry.primaryParamKey ?: return@BomItemCard
              onApplyStandardValue(entry.componentIds, pKey, rawOhms)
              onStatusToast(strings["bom_applied_std_toast"])
            },
          )
        }
      }

      Text(
        text = strings["bom_package_honesty_note"],
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
        modifier = Modifier.padding(top = 4.dp),
      )

      Spacer(Modifier.height(16.dp))
    }
  }

  editingEntryKey?.let { key ->
    val entry = entries.firstOrNull { it.entryKey == key }
    if (entry != null) {
      val state = checklist[key] ?: BomChecklistState()
      BomNoteEditDialog(
        entry = entry,
        initialState = state,
        onSave = { pkg, notes ->
          onUpdateChecklist(key, state.copy(packageOverride = pkg, notes = notes))
          editingEntryKey = null
        },
        onDismiss = { editingEntryKey = null },
      )
    } else {
      editingEntryKey = null
    }
  }

  if (showResetConfirm) {
    VoltLabDialog(
      onDismissRequest = { showResetConfirm = false },
      title = strings["bom_reset_checklist"],
      subtitle = strings["bom_reset_confirm_msg"],
      buttons = {
        TextButton(onClick = { showResetConfirm = false }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(6.dp))
        Button(
          onClick = {
            onResetChecklist()
            showResetConfirm = false
          },
          shape = RoundedCornerShape(9.dp),
        ) { Text(strings["common_reset"]) }
      },
    ) {}
  }

  kicadPreview?.let { preview ->
    KiCadPreviewDialog(
      result = preview,
      onSaveFile = { kicadLauncher.launch("${safeName}.net") },
      onShare = {
        scope.launch {
          CircuitExporter.shareTextFileAsync(
            context = context,
            fileName = "${safeName}.net",
            mimeType = "text/plain",
            contentProvider = { preview.netlistText },
            chooserTitle = strings.format("export_share_title", "${safeName}.net"),
          ).onFailure { onStatusToast(strings["export_toast_failed"]) }
        }
      },
      onDismiss = { kicadPreview = null },
    )
  }
}

@Composable
private fun BomItemCard(
  entry: BomEntry,
  state: BomChecklistState,
  onToggleObtained: () -> Unit,
  onStepQty: (Int) -> Unit,
  onEditMeta: () -> Unit,
  onLocate: () -> Unit,
  onApplySuggestion: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val displayPkg = state.packageOverride.ifBlank { entry.defaultPackageHint ?: strings["bom_pkg_unconfirmed"] }
  val borderColor by animateColorAsState(
    targetValue = if (state.obtained) SuccessGreenColor.copy(alpha = 0.45f) else tokens.borderSubtle,
    animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 180),
    label = "bom_card_border",
  )
  val cardBg by animateColorAsState(
    targetValue = if (state.obtained) SuccessGreenColor.copy(alpha = 0.08f) else tokens.surfaceCard,
    animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 180),
    label = "bom_card_bg",
  )
  val checkScale by animateFloatAsState(
    targetValue = if (state.obtained) 1.12f else 1f,
    animationSpec = VoltLabMotion.snappySpring(tokens.animationsEnabled),
    label = "bom_check_scale",
  )

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = cardBg,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier.fillMaxWidth().testTag("bom_item_${entry.references.firstOrNull() ?: entry.typeId}"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(
          onClick = onToggleObtained,
          modifier = Modifier.testTag("bom_check_${entry.references.firstOrNull() ?: entry.typeId}"),
        ) {
          Icon(
            imageVector = if (state.obtained) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = strings["bom_cd_toggle_obtained"],
            tint = if (state.obtained) SuccessGreenColor else tokens.textSecondary,
            modifier = Modifier.scale(checkScale),
          )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
              shape = RoundedCornerShape(5.dp),
              color = tokens.accentSoftFill,
            ) {
              Text(
                text = "${entry.quantity}×",
                style = TabularMonoMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
            Text(
              text = entry.valueDisplay,
              style = MaterialTheme.typography.titleSmall,
              color = tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (entry.toleranceSummary.isNotBlank()) {
              Text(entry.toleranceSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
          }
          Text(
            text = "${entry.componentName} · ${entry.references.joinToString(", ")}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(onClick = onLocate) {
          Icon(Icons.Rounded.MyLocation, contentDescription = strings["bom_cd_locate"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onEditMeta) {
          Icon(Icons.Rounded.EditNote, contentDescription = strings["bom_cd_edit_notes"], tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          val metaParts = listOf(entry.ratingSummary, displayPkg).filter { it.isNotBlank() }.joinToString(" · ")
          if (metaParts.isNotBlank()) {
            Text(metaParts, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          if (entry.specialNotes.isNotBlank()) {
            Text(entry.specialNotes, style = MaterialTheme.typography.labelSmall, color = WarningAmberColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          if (state.notes.isNotBlank()) {
            Text(state.notes, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = tokens.surfaceMuted,
          border = BorderStroke(1.dp, tokens.borderSubtle),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onStepQty(-1) }, enabled = state.obtainedQty > 0) {
              Icon(Icons.Rounded.Remove, contentDescription = strings["bom_cd_qty_dec"], modifier = Modifier.size(17.dp))
            }
            Text(
              text = "${state.obtainedQty}/${entry.quantity}",
              style = TabularMonoMedium,
              color = if (state.obtainedQty >= entry.quantity) SuccessGreenColor else tokens.textPrimary,
            )
            IconButton(onClick = { onStepQty(1) }) {
              Icon(Icons.Rounded.Add, contentDescription = strings["bom_cd_qty_inc"], modifier = Modifier.size(17.dp))
            }
          }
        }
      }

      // E12 / E24 non-mutating suggestion chips
      if (entry.eSeriesSuggestions.isNotEmpty() && entry.isStandardE12 != true) {
        HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.65f))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings["bom_eseries_suggest"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          entry.eSeriesSuggestions.forEach { sug ->
            val sign = if (sug.deltaPercent >= 0) "+" else ""
            val deltaStr = String.format(Locale.US, "%s%.1f%%", sign, sug.deltaPercent)
            OutlinedButton(
              onClick = { onApplySuggestion(String.format(Locale.US, "%.4f", sug.valueOhms)) },
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(
                text = strings.format("bom_apply_std_btn", sug.series.name, sug.formatted, deltaStr),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BomNoteEditDialog(
  entry: BomEntry,
  initialState: BomChecklistState,
  onSave: (packageOverride: String, notes: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  var pkg by rememberSaveable(entry.entryKey) { mutableStateOf(initialState.packageOverride) }
  var notes by rememberSaveable(entry.entryKey) { mutableStateOf(initialState.notes) }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = "${entry.componentName} (${entry.valueDisplay})",
    subtitle = entry.references.joinToString(", "),
    buttons = {
      TextButton(onClick = onDismiss) { Text(strings["common_cancel"]) }
      Spacer(Modifier.width(6.dp))
      Button(onClick = { onSave(pkg, notes) }, shape = RoundedCornerShape(9.dp)) {
        Text(strings["common_save"])
      }
    },
  ) {
    OutlinedTextField(
      value = pkg,
      onValueChange = { pkg = it },
      label = { Text(strings["bom_pkg_field_label"]) },
      placeholder = { Text(entry.defaultPackageHint ?: strings["bom_pkg_unconfirmed"]) },
      singleLine = true,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("bom_pkg_input"),
    )
    OutlinedTextField(
      value = notes,
      onValueChange = { notes = it },
      label = { Text(strings["bom_notes_field_label"]) },
      placeholder = { Text(strings["bom_notes_placeholder"]) },
      minLines = 2,
      keyboardOptions = VoltLabSentenceKeyboardOptions,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("bom_notes_input"),
    )
  }
}

@Composable
private fun KiCadPreviewDialog(
  result: KiCadNetlistResult,
  onSaveFile: () -> Unit,
  onShare: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = strings["kicad_preview_title"],
    subtitle = strings.format("kicad_preview_sub", result.formatVersion),
    onCloseClick = onDismiss,
    closeButtonTestTag = "kicad_close_btn",
    buttons = {
      OutlinedButton(
        onClick = onShare,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("kicad_share_btn"),
      ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(strings["common_share"], maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Spacer(Modifier.width(10.dp))
      Button(
        onClick = {
          onSaveFile()
          onDismiss()
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("kicad_confirm_save_btn"),
      ) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(strings["kicad_save_net"], maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      VoltLabMetricTile(
        label = strings["kicad_stat_parts"],
        value = result.exportedComponentCount.toString(),
        valueColor = SuccessGreenColor,
        modifier = Modifier.weight(1f),
      )
      VoltLabMetricTile(
        label = strings["kicad_stat_nets"],
        value = result.netCount.toString(),
        valueColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.weight(1f),
      )
      VoltLabMetricTile(
        label = strings["kicad_stat_missing_fp"],
        value = result.missingFootprintCount.toString(),
        valueColor = if (result.missingFootprintCount > 0) WarningAmberColor else SuccessGreenColor,
        modifier = Modifier.weight(1f),
      )
    }

    Text(
      text = strings["kicad_scope_disclaimer"],
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
    )

    if (result.skippedComponentCount > 0) {
      Text(
        text = strings.format("kicad_skipped_count", result.skippedComponentCount),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
      )
    }

    if (result.diagnostics.isNotEmpty()) {
      HorizontalDivider(color = tokens.borderSubtle)
      Text(strings["kicad_diagnostics_header"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
      result.diagnostics.take(20).forEach { diag ->
        val (tint, icon) =
          when (diag.severity) {
            KiCadDiagnostic.Severity.UNSUPPORTED -> ErrorRedColor to Icons.Rounded.Warning
            KiCadDiagnostic.Severity.WARNING -> WarningAmberColor to Icons.Rounded.Warning
            KiCadDiagnostic.Severity.INFO -> tokens.textSecondary to Icons.Rounded.Info
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp).padding(top = 2.dp))
          Text(
            text = "${diag.refDes}: ${diag.message}",
            style = MaterialTheme.typography.bodySmall,
            color = if (diag.severity == KiCadDiagnostic.Severity.INFO) tokens.textSecondary else tint,
          )
        }
      }
      if (result.diagnostics.size > 20) {
        Text(
          text = strings.format("kicad_more_diags", result.diagnostics.size - 20),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }
    }
  }
}
