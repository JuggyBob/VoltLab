package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CircuitExporter
import com.example.data.LabReportConfig
import com.example.data.LabReportDocxGenerator
import com.example.data.LabReportExportFormat
import com.example.data.LabReportPageSize
import com.example.data.LabReportPdfGenerator
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LabReportSheet(
  project: CircuitProject,
  snapshot: SimulationSnapshot,
  onStatusToast: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val defaultDate = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
  var title by rememberSaveable(project.id) { mutableStateOf(project.name.ifBlank { "VoltLab Experiment" }) }
  var author by rememberSaveable { mutableStateOf("") }
  var courseOrLab by rememberSaveable { mutableStateOf("") }
  var dateText by rememberSaveable { mutableStateOf(defaultDate) }
  var notes by rememberSaveable(project.id) { mutableStateOf("") }
  var exportFormat by rememberSaveable { mutableStateOf(LabReportExportFormat.PDF) }
  var pageSize by rememberSaveable { mutableStateOf(LabReportPageSize.A4) }

  var includeSchematic by rememberSaveable { mutableStateOf(true) }
  var includeBom by rememberSaveable { mutableStateOf(true) }
  var includeDcResults by rememberSaveable { mutableStateOf(true) }
  var includePlots by rememberSaveable { mutableStateOf(true) }
  var includeMathDerivations by rememberSaveable { mutableStateOf(true) }
  var includeSafetyWarnings by rememberSaveable { mutableStateOf(true) }

  var showPreview by rememberSaveable { mutableStateOf(false) }
  var previewLoading by remember { mutableStateOf(false) }
  var previewFile by remember { mutableStateOf<File?>(null) }
  var previewPageIdx by rememberSaveable { mutableIntStateOf(0) }
  var previewPageCount by remember { mutableIntStateOf(0) }
  var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var previewError by remember { mutableStateOf<String?>(null) }
  var previewTrigger by remember { mutableIntStateOf(0) }

  val config =
    remember(
      title,
      author,
      courseOrLab,
      dateText,
      notes,
      pageSize,
      exportFormat,
      includeSchematic,
      includeBom,
      includeDcResults,
      includePlots,
      includeMathDerivations,
      includeSafetyWarnings,
    ) {
      LabReportConfig(
        title = title.trim().ifBlank { project.name },
        author = author.trim(),
        courseOrLab = courseOrLab.trim(),
        dateText = dateText.trim().ifBlank { defaultDate },
        notes = notes.trim(),
        pageSize = pageSize,
        format = exportFormat,
        includeSchematic = includeSchematic,
        includeBom = includeBom,
        includeDcResults = includeDcResults,
        includePlots = includePlots,
        includeMathDerivations = includeMathDerivations,
        includeSafetyWarnings = includeSafetyWarnings,
      )
    }

  val safeBaseName =
    remember(title, project.name) {
      title.ifBlank { project.name }.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "voltlab_lab_report" }
    }

  val savePdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      if (uri != null) {
        scope.launch {
          LabReportPdfGenerator.writePdfToUri(context, uri, project, snapshot, config)
            .onSuccess { onStatusToast(s["lab_pdf_saved_toast"]) }
            .onFailure { onStatusToast(s["export_toast_failed"]) }
        }
      }
    }

  val saveDocxLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(LabReportDocxGenerator.MIME_TYPE)) { uri ->
      if (uri != null) {
        scope.launch {
          LabReportDocxGenerator.writeDocxToUri(context, uri, project, snapshot, config)
            .onSuccess { onStatusToast(s["lab_docx_saved_toast"]) }
            .onFailure { onStatusToast(s["export_toast_failed"]) }
        }
      }
    }

  DisposableEffect(Unit) {
    onDispose {
      previewFile?.delete()
      previewFile = null
    }
  }

  LaunchedEffect(showPreview, previewTrigger, config) {
    if (!showPreview) return@LaunchedEffect
    previewLoading = true
    previewError = null
    val generated =
      withContext(Dispatchers.IO) {
        val fileName = CircuitExporter.sanitizeExportFileName("${safeBaseName}_preview.pdf")
        LabReportPdfGenerator.writePdfToFile(context, fileName, project, snapshot, config)
      }
    generated.onSuccess { file ->
      previewFile = file
      val rendered =
        withContext(Dispatchers.IO) {
          renderPdfPageBitmap(file, pageIdx = previewPageIdx)
        }
      rendered.onSuccess { (bmp, count, clampedIdx) ->
        previewPageCount = count
        previewPageIdx = clampedIdx
        previewBitmap = bmp
      }.onFailure { err ->
        previewError = err.message ?: s["export_toast_failed"]
        previewBitmap = null
      }
    }.onFailure { err ->
      previewError = err.message ?: s["export_toast_failed"]
      previewBitmap = null
    }
    previewLoading = false
  }

  LaunchedEffect(showPreview, previewPageIdx) {
    val f = previewFile ?: return@LaunchedEffect
    if (!showPreview || !f.exists()) return@LaunchedEffect
    previewLoading = true
    val rendered = withContext(Dispatchers.IO) { renderPdfPageBitmap(f, pageIdx = previewPageIdx) }
    rendered.onSuccess { (bmp, count, clampedIdx) ->
      previewPageCount = count
      previewPageIdx = clampedIdx
      previewBitmap = bmp
    }.onFailure { err ->
      previewError = err.message ?: s["export_toast_failed"]
    }
    previewLoading = false
  }

  val sectionItems =
    listOf(
      Triple("schematic", s["lab_pdf_sec_schematic"], includeSchematic) to { v: Boolean -> includeSchematic = v },
      Triple("bom", s["lab_pdf_sec_bom"], includeBom) to { v: Boolean -> includeBom = v },
      Triple("dc", s["lab_pdf_sec_dc"], includeDcResults) to { v: Boolean -> includeDcResults = v },
      Triple("plots", s["lab_pdf_sec_plots"], includePlots) to { v: Boolean -> includePlots = v },
      Triple("math", s["lab_pdf_sec_math"], includeMathDerivations) to { v: Boolean -> includeMathDerivations = v },
      Triple("safety", s["lab_pdf_sec_safety"], includeSafetyWarnings) to { v: Boolean -> includeSafetyWarnings = v },
    )
  val enabledSectionCount = sectionItems.count { it.first.third }
  val fieldShape = RoundedCornerShape(10.dp)
  val animDur = if (tokens.animationsEnabled) 180 else 0

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 4.dp)
          .testTag("lab_report_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Polished Sheet Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(40.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(tokens.accentSoftFill)
              .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (exportFormat == LabReportExportFormat.PDF) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(21.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = s["lab_pdf_title"],
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = s["lab_pdf_subtitle"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }

      // 1. Document Metadata Card (aligned, consistent heights)
      VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          VoltLabSectionHeader(title = s["lab_report_doc_info_hdr"])
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(s["lab_pdf_field_title"], maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = VoltLabSentenceKeyboardOptions,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth().testTag("lab_pdf_title_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            OutlinedTextField(
              value = author,
              onValueChange = { author = it },
              label = { Text(s["lab_pdf_field_author"], maxLines = 1, overflow = TextOverflow.Ellipsis) },
              singleLine = true,
              shape = fieldShape,
              modifier = Modifier.weight(1.15f).testTag("lab_pdf_author_input"),
            )
            OutlinedTextField(
              value = dateText,
              onValueChange = { dateText = it },
              label = { Text(s["lab_pdf_field_date"], maxLines = 1, overflow = TextOverflow.Ellipsis) },
              singleLine = true,
              shape = fieldShape,
              modifier = Modifier.weight(0.85f).testTag("lab_pdf_date_input"),
            )
          }

          OutlinedTextField(
            value = courseOrLab,
            onValueChange = { courseOrLab = it },
            label = { Text(s["lab_pdf_field_course"], maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = VoltLabSentenceKeyboardOptions,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth().testTag("lab_pdf_course_input"),
          )

          OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(s["lab_pdf_field_notes"], maxLines = 1, overflow = TextOverflow.Ellipsis) },
            minLines = 2,
            maxLines = 4,
            keyboardOptions = VoltLabSentenceKeyboardOptions,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth().testTag("lab_pdf_notes_input"),
          )
        }
      }

      // 2. Format & Page Setup Card
      VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          VoltLabSectionHeader(title = s["lab_report_layout_hdr"])

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s["lab_report_format_lbl"], style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
            VoltLabSegmentedControl(
              items = LabReportExportFormat.entries,
              selected = exportFormat,
              labelProvider = { fmt ->
                when (fmt) {
                  LabReportExportFormat.PDF -> s["lab_report_fmt_pdf"]
                  LabReportExportFormat.DOCX -> s["lab_report_fmt_docx"]
                }
              },
              onSelect = { exportFormat = it },
              tagProvider = { fmt ->
                when (fmt) {
                  LabReportExportFormat.PDF -> "lab_format_pdf_btn"
                  LabReportExportFormat.DOCX -> "lab_format_docx_btn"
                }
              },
              modifier = Modifier.fillMaxWidth(),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = s["lab_pdf_page_size"],
              style = MaterialTheme.typography.labelMedium,
              color = tokens.textSecondary,
              modifier = Modifier.weight(1f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            VoltLabFilterChip(
              selected = pageSize == LabReportPageSize.A4,
              label = "A4",
              onClick = { pageSize = LabReportPageSize.A4 },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("lab_pdf_a4_chip"),
            )
            VoltLabFilterChip(
              selected = pageSize == LabReportPageSize.LETTER,
              label = "US Letter",
              onClick = { pageSize = LabReportPageSize.LETTER },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("lab_pdf_letter_chip"),
            )
          }

          AnimatedVisibility(
            visible = exportFormat == LabReportExportFormat.DOCX,
            enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
            exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
          ) {
            Text(
              text = s["lab_docx_preview_note"],
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }
      }

      // 3. Report Sections Checklist
      VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          VoltLabSectionHeader(
            title = s["lab_pdf_sections"],
            trailing = s.format("lab_report_sections_cnt", enabledSectionCount),
            modifier = Modifier.padding(bottom = 4.dp),
          )
          sectionItems.forEachIndexed { idx, (meta, onToggle) ->
            if (idx > 0) {
              HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.5f))
            }
            LabSectionCheckRow(
              label = meta.second,
              checked = meta.third,
              onCheckedChange = onToggle,
            )
          }
        }
      }

      // 4. Live Page Preview Button & Multi-Page PdfRenderer Viewport
      OutlinedButton(
        onClick = {
          if (!showPreview) {
            previewPageIdx = 0
            showPreview = true
          } else {
            previewTrigger++
          }
        },
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lab_pdf_preview_btn"),
      ) {
        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text = if (showPreview) s["lab_pdf_refresh_preview"] else s["lab_pdf_preview_btn"],
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      AnimatedVisibility(
        visible = showPreview,
        enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
        exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
      ) {
        VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                  text =
                    if (previewPageCount > 0) s.format("lab_pdf_page_of", previewPageIdx + 1, previewPageCount)
                    else s["lab_pdf_preview_btn"],
                  style = TabularMonoMedium,
                  color = tokens.textPrimary,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { if (previewPageIdx > 0) previewPageIdx-- },
                  enabled = previewPageIdx > 0 && !previewLoading,
                  modifier = Modifier.testTag("lab_pdf_prev_page_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = s["lab_pdf_prev_page"])
                }
                IconButton(
                  onClick = { if (previewPageIdx < previewPageCount - 1) previewPageIdx++ },
                  enabled = previewPageIdx < previewPageCount - 1 && !previewLoading,
                  modifier = Modifier.testTag("lab_pdf_next_page_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = s["lab_pdf_next_page"])
                }
              }
            }

            val aspect = pageSize.widthPt.toFloat() / pageSize.heightPt.toFloat().coerceAtLeast(1f)
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .aspectRatio(aspect)
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color.White)
                  .border(1.dp, tokens.borderStrong, RoundedCornerShape(8.dp)),
              contentAlignment = Alignment.Center,
            ) {
              val bmp = previewBitmap
              when {
                previewLoading -> CircularProgressIndicator()
                previewError != null -> Text(previewError ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                bmp != null -> {
                  Image(
                    bitmap = bmp,
                    contentDescription = s.format("lab_pdf_page_of", previewPageIdx + 1, previewPageCount.coerceAtLeast(1)),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
              }
            }
          }
        }
      }

      // 5. Primary Export Actions: Save & Share (PDF or DOCX)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = {
            if (exportFormat == LabReportExportFormat.DOCX) {
              saveDocxLauncher.launch("${safeBaseName}_LabReport.docx")
            } else {
              savePdfLauncher.launch("${safeBaseName}_LabReport.pdf")
            }
          },
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("lab_pdf_save_btn"),
        ) {
          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (exportFormat == LabReportExportFormat.DOCX) s["lab_docx_save_btn"] else s["lab_pdf_save_btn"],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Button(
          onClick = {
            scope.launch {
              if (exportFormat == LabReportExportFormat.DOCX) {
                LabReportDocxGenerator.shareDocxReportAsync(
                  context = context,
                  fileName = "${safeBaseName}_LabReport.docx",
                  project = project,
                  snapshot = snapshot,
                  config = config,
                  chooserTitle = s["lab_docx_share_chooser"],
                ).onFailure {
                  onStatusToast(s["export_toast_failed"])
                }
              } else {
                LabReportPdfGenerator.sharePdfReportAsync(
                  context = context,
                  fileName = "${safeBaseName}_LabReport.pdf",
                  project = project,
                  snapshot = snapshot,
                  config = config,
                  chooserTitle = s["lab_pdf_share_chooser"],
                ).onFailure {
                  onStatusToast(s["export_toast_failed"])
                }
              }
            }
          },
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("lab_pdf_share_btn"),
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (exportFormat == LabReportExportFormat.DOCX) s["lab_docx_share_btn"] else s["lab_pdf_share_btn"],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun LabSectionCheckRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 4.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = null,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = tokens.textPrimary,
      modifier = Modifier.weight(1f),
    )
  }
}

private data class RenderedPdfPage(
  val bitmap: ImageBitmap,
  val pageCount: Int,
  val clampedIndex: Int,
)

private fun renderPdfPageBitmap(file: File, pageIdx: Int): Result<RenderedPdfPage> =
  runCatching {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        val count = renderer.pageCount.coerceAtLeast(1)
        val clamped = pageIdx.coerceIn(0, count - 1)
        renderer.openPage(clamped).use { page ->
          val targetW = 1080
          val targetH = ((targetW.toFloat() * page.height) / page.width.coerceAtLeast(1)).roundToInt().coerceIn(200, 2200)
          val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
          bmp.eraseColor(AndroidColor.WHITE)
          page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          RenderedPdfPage(bmp.asImageBitmap(), count, clamped)
        }
      }
    }
  }
