package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiSettings
import com.example.ai.network.AiProviderRouter
import com.example.catalog.ComponentCatalog
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.UnitFormatter
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.vision.DraftConfidence
import com.example.vision.PhotoCircuitReconstructor
import com.example.vision.PhotoReconstructionDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File

@Composable
fun PhotoToCircuitSheet(
  aiSettings: AiSettings,
  aiRouter: AiProviderRouter,
  apiKey: String?,
  onDismiss: () -> Unit,
  onCreateProject: (CircuitProject) -> Unit,
  onOpenAiSettings: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val scope = rememberCoroutineScope()

  val visionCheck = remember(aiSettings) { PhotoCircuitReconstructor.checkVisionCapability(aiSettings) }
  var cachedImagePath by rememberSaveable { mutableStateOf<String?>(null) }
  var draftJson by rememberSaveable { mutableStateOf<String?>(null) }
  var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }

  var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var encodedBase64 by remember { mutableStateOf<String?>(null) }
  var isAnalyzing by remember { mutableStateOf(false) }
  var photoGeneration by remember { mutableIntStateOf(0) }
  var analyzeJob by remember { mutableStateOf<Job?>(null) }
  var draft by remember {
    mutableStateOf(
      draftJson?.let { raw -> runCatching { Json.decodeFromString(PhotoReconstructionDraft.serializer(), raw) }.getOrNull() }
    )
  }

  fun updateDraft(next: PhotoReconstructionDraft?) {
    draft = next
    draftJson = next?.let { runCatching { Json.encodeToString(PhotoReconstructionDraft.serializer(), it) }.getOrNull() }
  }

  LaunchedEffect(cachedImagePath) {
    val path = cachedImagePath ?: return@LaunchedEffect
    if (previewBitmap == null || encodedBase64 == null) {
      val gen = photoGeneration
      val restored = withContext(Dispatchers.IO) { readCachedJpeg(path) }
      if (gen == photoGeneration && restored != null) {
        previewBitmap = restored.first
        encodedBase64 = restored.second
      }
    }
  }

  val pickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
      if (uri == null) return@rememberLauncherForActivityResult
      val gen = ++photoGeneration
      analyzeJob?.cancel()
      analyzeJob = null
      isAnalyzing = false
      errorMsg = null
      updateDraft(null)
      scope.launch {
        val loaded =
          withContext(Dispatchers.IO) {
            loadNormalizedJpeg(context, uri)
          }
        if (gen != photoGeneration) return@launch
        if (loaded == null) {
          errorMsg = s["photo_load_err"]
        } else {
          previewBitmap = loaded.first
          encodedBase64 = loaded.second
          cachedImagePath = loaded.third
        }
      }
    }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VoltLabPageHeader(
        icon = Icons.Rounded.PhotoLibrary,
        title = s["photo_title"],
        subtitle = s["photo_subtitle"],
      )

      if (!visionCheck.supported) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = WarningAmberColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.Warning, contentDescription = null, tint = WarningAmberColor)
              Text(
                text = visionCheck.reason ?: s["photo_no_vision_fallback"],
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary,
              )
            }
            OutlinedButton(onClick = onOpenAiSettings) {
              Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.size(6.dp))
              Text(s["ai_configure_cta"])
            }
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = {
            pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          modifier = Modifier.weight(1f).testTag("photo_pick_btn"),
        ) {
          Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.size(6.dp))
          Text(s["photo_pick_btn"])
        }
        Button(
          onClick = {
            val b64 = encodedBase64 ?: return@Button
            val gen = photoGeneration
            analyzeJob?.cancel()
            analyzeJob =
              scope.launch {
                isAnalyzing = true
                errorMsg = null
                try {
                  val result =
                    withContext(Dispatchers.IO) {
                      PhotoCircuitReconstructor.reconstructFromImage(
                        router = aiRouter,
                        aiSettings = aiSettings,
                        apiKey = apiKey,
                        imageBase64 = b64,
                        mimeType = "image/jpeg",
                      )
                    }
                  if (gen != photoGeneration) return@launch
                  result
                    .onSuccess { updateDraft(it) }
                    .onFailure { err -> errorMsg = err.message ?: s["photo_analyze_err"] }
                } catch (e: CancellationException) {
                  throw e
                } catch (t: Throwable) {
                  if (gen == photoGeneration) {
                    errorMsg = t.message ?: s["photo_analyze_err"]
                  }
                } finally {
                  if (gen == photoGeneration) {
                    isAnalyzing = false
                  }
                }
              }
          },
          enabled = visionCheck.supported && encodedBase64 != null && !isAnalyzing,
          modifier = Modifier.weight(1f).testTag("photo_analyze_btn"),
        ) {
          if (isAnalyzing) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
          } else {
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
          }
          Spacer(Modifier.size(6.dp))
          Text(if (isAnalyzing) s["photo_analyzing"] else s["photo_reconstruct_btn"])
        }
      }

      if (visionCheck.supported) {
        Text(
          text = s.format("photo_upload_disclosure", AiProviderCatalog.find(aiSettings.activeProvider).displayName),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }

      previewBitmap?.let { bmp ->
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = 180.dp)
              .clip(RoundedCornerShape(12.dp))
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(12.dp)),
        ) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = s["photo_preview_cd"],
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(170.dp).background(tokens.surfaceMuted),
          )
        }
      }

      errorMsg?.let { msg ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = ErrorRedColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(msg, style = MaterialTheme.typography.bodySmall, color = ErrorRedColor, modifier = Modifier.padding(10.dp))
        }
      }

      draft?.let { currentDraft ->
        VoltLabPanelCard {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(s["photo_draft_review"], style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              val confCol =
                when (currentDraft.overallConfidence) {
                  DraftConfidence.HIGH -> SuccessGreenColor
                  DraftConfidence.MEDIUM -> MaterialTheme.colorScheme.primary
                  DraftConfidence.LOW -> WarningAmberColor
                  DraftConfidence.UNRESOLVED -> ErrorRedColor
                }
              VoltLabStatusPill(
                text = s.format("photo_confidence_fmt", currentDraft.overallConfidence.label),
                color = confCol,
              )
            }

            OutlinedTextField(
              value = currentDraft.proposedName,
              onValueChange = { updateDraft(currentDraft.copy(proposedName = it)) },
              label = { Text(s["photo_project_name_lbl"]) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )

            if (currentDraft.summary.isNotBlank()) {
              Text(currentDraft.summary, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }

            if (currentDraft.ambiguities.isNotEmpty()) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = WarningAmberColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(s["photo_ambiguities_hdr"], style = MaterialTheme.typography.labelMedium, color = WarningAmberColor)
                  currentDraft.ambiguities.forEach { a ->
                    Text("• $a", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                  }
                }
              }
            }

            val labelCounts =
              currentDraft.parts.groupingBy { it.label.trim().uppercase() }.eachCount()
            var allPartsValid = currentDraft.parts.isNotEmpty()

            VoltLabSectionHeader(s.format("photo_parts_count", currentDraft.parts.size))
            currentDraft.parts.forEachIndexed { idx, part ->
              val cleanLbl = part.label.trim()
              val isBlankLbl = cleanLbl.isEmpty()
              val isDupLbl = cleanLbl.isNotEmpty() && (labelCounts[cleanLbl.uppercase()] ?: 0) > 1
              val labelErr = isBlankLbl || isDupLbl

              val def = ComponentCatalog.find(part.typeId)
              val paramErrMsg: String? =
                if (def != null && part.primaryParamKey.isNotBlank()) {
                  val res =
                    UnitFormatter.validateParams(
                      definition = def,
                      params = mapOf(part.primaryParamKey to part.primaryParamValue),
                      labelResolver = { catalog.paramLabel(def.typeId, it) },
                      strings = s,
                    )[part.primaryParamKey]
                  if (res != null && !res.isValid) (res.errorMessage ?: s["photo_err_val_invalid"]) else null
                } else null
              if (labelErr || paramErrMsg != null) {
                allPartsValid = false
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                OutlinedTextField(
                  value = part.label,
                  onValueChange = { newLbl ->
                    val next = currentDraft.parts.toMutableList()
                    next[idx] = part.copy(label = newLbl)
                    updateDraft(currentDraft.copy(parts = next))
                  },
                  label = { Text(part.typeId) },
                  isError = labelErr,
                  supportingText =
                    if (isBlankLbl) ({ Text(s["photo_err_label_blank"]) })
                    else if (isDupLbl) ({ Text(s["photo_err_label_dup"]) })
                    else null,
                  singleLine = true,
                  modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                  value = part.primaryParamValue,
                  onValueChange = { newVal ->
                    val next = currentDraft.parts.toMutableList()
                    next[idx] = part.copy(primaryParamValue = newVal)
                    updateDraft(currentDraft.copy(parts = next))
                  },
                  label = { Text(part.primaryParamKey.ifBlank { "val" }) },
                  isError = paramErrMsg != null,
                  supportingText = paramErrMsg?.let { msg -> ({ Text(msg, maxLines = 1) }) },
                  singleLine = true,
                  modifier = Modifier.weight(1.1f),
                )
                IconButton(
                  onClick = {
                    val removedRef = part.refId
                    updateDraft(
                      currentDraft.copy(
                        parts = currentDraft.parts.filterIndexed { i, _ -> i != idx },
                        connections = currentDraft.connections.filterNot { it.fromRefId == removedRef || it.toRefId == removedRef },
                      )
                    )
                  },
                ) {
                  Icon(Icons.Rounded.Delete, contentDescription = s["common_delete"], tint = tokens.textSecondary)
                }
              }
            }

            VoltLabSectionHeader(s.format("photo_wires_count", currentDraft.connections.size))
            currentDraft.connections.forEachIndexed { idx, conn ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "${conn.fromRefId}.${conn.fromPinId}  →  ${conn.toRefId}.${conn.toPinId} (${conn.confidence.label})",
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textPrimary,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = {
                    updateDraft(currentDraft.copy(connections = currentDraft.connections.filterIndexed { i, _ -> i != idx }))
                  },
                ) {
                  Icon(Icons.Rounded.Delete, contentDescription = s["common_delete"], tint = tokens.textSecondary, modifier = Modifier.size(16.dp))
                }
              }
            }

            Button(
              onClick = {
                val created = PhotoCircuitReconstructor.buildNewProject(currentDraft)
                onCreateProject(created)
              },
              enabled = currentDraft.parts.isNotEmpty() && allPartsValid,
              modifier = Modifier.fillMaxWidth().testTag("photo_create_project_btn"),
            ) {
              Text(s["photo_create_project_btn"])
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

private fun loadNormalizedJpeg(context: android.content.Context, uri: Uri): Triple<Bitmap, String, String?>? {
  return runCatching {
    val orientation =
      context.contentResolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
      } ?: ExifInterface.ORIENTATION_NORMAL

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
    var sampleSize = 1
    while (maxDim / sampleSize > 1280) {
      sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val rawBmp =
      context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        ?: return null

    val matrix =
      Matrix().apply {
        when (orientation) {
          ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
          ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
          ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
          ExifInterface.ORIENTATION_TRANSPOSE -> {
            setRotate(90f)
            postScale(-1f, 1f)
          }
          ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
          ExifInterface.ORIENTATION_TRANSVERSE -> {
            setRotate(270f)
            postScale(-1f, 1f)
          }
          ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
        }
      }
    val orientedBmp =
      if (!matrix.isIdentity) {
        val created = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
        if (created !== rawBmp) rawBmp.recycle()
        created
      } else {
        rawBmp
      }
    val finalBmp =
      if (orientedBmp.hasAlpha()) {
        val opaque = Bitmap.createBitmap(orientedBmp.width.coerceAtLeast(1), orientedBmp.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(opaque).apply {
          drawColor(android.graphics.Color.WHITE)
          drawBitmap(orientedBmp, 0f, 0f, null)
        }
        orientedBmp.recycle()
        opaque
      } else {
        orientedBmp
      }

    val bos = ByteArrayOutputStream()
    finalBmp.compress(Bitmap.CompressFormat.JPEG, 85, bos)
    val bytes = bos.toByteArray()
    val cacheFile = File(context.cacheDir, "photo_circuit_preview.jpg")
    runCatching { cacheFile.writeBytes(bytes) }
    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
    Triple(finalBmp, b64, if (cacheFile.exists()) cacheFile.absolutePath else null)
  }.getOrNull()
}

private fun readCachedJpeg(path: String): Pair<Bitmap, String>? {
  return runCatching {
    val file = File(path)
    if (!file.exists()) return null
    val bytes = file.readBytes()
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    bmp to Base64.encodeToString(bytes, Base64.NO_WRAP)
  }.getOrNull()
}
