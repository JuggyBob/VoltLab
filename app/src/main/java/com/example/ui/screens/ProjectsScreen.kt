package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.model.AiSettings
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiKeyVault
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.data.CircuitExporter
import com.example.data.CircuitJsonSerializer
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.EditorPreferences
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.spice.SpiceCodec
import com.example.spice.SpiceImportResult
import com.example.ui.components.PasteShareLinkDialog
import com.example.ui.components.PhotoToCircuitSheet
import com.example.ui.components.SpiceImportPreviewDialog
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSearchField
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.render.SchematicSymbolRenderer
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Collections
import java.util.UUID

enum class ProjectSortOption(val label: String) {
  MODIFIED("Last Modified"),
  RECENTLY_OPENED("Recently Opened"),
  NAME("Name A–Z"),
  SIZE("Component Count"),
}

internal enum class ImportedCircuitFormat {
  JSON,
  SPICE,
  INVALID,
}

private val SPICE_DIRECTIVE_REGEX =
  Regex("^\\s*\\.(?:subckt|ends|tran|ac|dc|op|model|param|include|lib|ic|nodeset|end)\\b", RegexOption.IGNORE_CASE)
private val SPICE_PASSIVE_LINE_REGEX =
  Regex("^\\s*[RCL][A-Z0-9_]*\\s+\\S+\\s+\\S+\\s+(?:[-+]?(?:\\d|\\.)|\\{|\\S+=\\S+)", RegexOption.IGNORE_CASE)
private val SPICE_SOURCE_LINE_REGEX =
  Regex("^\\s*[VI][A-Z0-9_]*\\s+\\S+\\s+\\S+\\s+(?:[-+]?(?:\\d|\\.)|\\{|(?:DC|AC|SIN|PULSE|PWL|EXP|SFFM)\\b)", RegexOption.IGNORE_CASE)
private val SPICE_ACTIVE_LINE_REGEX =
  Regex("^\\s*[DQMXKEFGHSW][0-9_][A-Z0-9_]*\\s+\\S+\\s+\\S+\\s+\\S+", RegexOption.IGNORE_CASE)

internal fun sniffImportedCircuitFormat(raw: String, fileName: String?): ImportedCircuitFormat {
  if (raw.any { it == '\u0000' || (it.code < 0x20 && it != '\n' && it != '\r' && it != '\t') }) {
    return ImportedCircuitFormat.INVALID
  }
  val clean = raw.removePrefix("\uFEFF").trimStart()
  if (clean.isEmpty()) return ImportedCircuitFormat.INVALID

  val lowerName = fileName?.lowercase().orEmpty()
  if (clean.startsWith("{") || clean.startsWith("[")) {
    return ImportedCircuitFormat.JSON
  }
  if (lowerName.endsWith(".json")) {
    return ImportedCircuitFormat.INVALID
  }
  val hasSpiceExt =
    lowerName.endsWith(".cir") ||
      lowerName.endsWith(".sp") ||
      lowerName.endsWith(".spice") ||
      lowerName.endsWith(".net") ||
      lowerName.endsWith(".ckt")
  if (hasSpiceExt) {
    return ImportedCircuitFormat.SPICE
  }

  val nonCommentLines =
    clean.lineSequence()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !it.startsWith("*") && !it.startsWith(";") }
      .take(40)
      .toList()
  val hasDirective = nonCommentLines.any { SPICE_DIRECTIVE_REGEX.containsMatchIn(it) }
  val elementLines =
    nonCommentLines.filter { line ->
      SPICE_PASSIVE_LINE_REGEX.containsMatchIn(line) ||
        SPICE_SOURCE_LINE_REGEX.containsMatchIn(line) ||
        SPICE_ACTIVE_LINE_REGEX.containsMatchIn(line)
    }
  val hasDigitPrefixedElement =
    elementLines.any { line ->
      val firstTok = line.trimStart().substringBefore(' ').substringBefore('\t')
      firstTok.any { it.isDigit() }
    }
  val looksLikeSpiceContent = hasDirective || elementLines.size >= 2 || hasDigitPrefixedElement
  return if (looksLikeSpiceContent) ImportedCircuitFormat.SPICE else ImportedCircuitFormat.INVALID
}

private fun resolveUriDisplayName(context: Context, uri: Uri): String? {
  val queried =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
      }
    }.getOrNull()
  return queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')
}

private data class ThumbnailCacheKey(
  val wires: List<Wire>,
  val components: List<PlacedComponent>,
  val subcircuits: List<HierarchicalSubcircuitDef>,
)

private val thumbnailRouteCache: MutableMap<ThumbnailCacheKey, Map<String, List<WirePoint>>> =
  Collections.synchronizedMap(
    object : LinkedHashMap<ThumbnailCacheKey, Map<String, List<WirePoint>>>(64, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ThumbnailCacheKey, Map<String, List<WirePoint>>>): Boolean =
        size > 64
    },
  )

private val spiceImportResultSaver: Saver<SpiceImportResult?, String> =
  Saver(
    save = { res -> res?.let { Json.encodeToString(it) } ?: "" },
    restore = { raw ->
      if (raw.isBlank()) null else runCatching { Json.decodeFromString<SpiceImportResult>(raw) }.getOrNull()
    },
  )

@Composable
fun ProjectsScreen(
  projectRepository: ProjectRepository,
  preferencesRepository: PreferencesRepository,
  preferences: EditorPreferences = EditorPreferences(),
  onOpenProject: (String) -> Unit,
  aiSettings: AiSettings = AiSettings(),
  aiKeyVault: AiKeyVault? = null,
  onOpenAiSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val loadedProjects by projectRepository.allProjects.collectAsStateWithLifecycle(initialValue = null)
  val projects = loadedProjects ?: emptyList()
  val recoveryJson by preferencesRepository.recoveryJson.collectAsStateWithLifecycle(initialValue = null)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val aiRouter = remember { AiProviderRouter() }

  fun sanitizeProjectFileName(raw: String): String =
    raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "circuit" }

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var onlyFavorites by rememberSaveable { mutableStateOf(false) }
  var isGridMode by rememberSaveable(preferences.defaultProjectGrid) { mutableStateOf(preferences.defaultProjectGrid) }
  var sortOption by rememberSaveable(preferences.defaultProjectSort) {
    mutableStateOf(runCatching { ProjectSortOption.valueOf(preferences.defaultProjectSort) }.getOrDefault(ProjectSortOption.MODIFIED))
  }
  var showSortMenu by rememberSaveable { mutableStateOf(false) }
  var showCreateDialog by rememberSaveable { mutableStateOf(false) }
  var showPhotoSheet by rememberSaveable { mutableStateOf(false) }
  var showPasteLinkDialog by rememberSaveable { mutableStateOf(false) }
  var pendingSpiceImport by rememberSaveable(stateSaver = spiceImportResultSaver) { mutableStateOf<SpiceImportResult?>(null) }
  var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
  var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingExportProjectId by rememberSaveable { mutableStateOf<String?>(null) }
  var statusMessage by rememberSaveable { mutableStateOf<String?>(null) }
  var loadedPhotoApiKey by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(showPhotoSheet, aiSettings.activeProvider, aiKeyVault) {
    if (showPhotoSheet) {
      loadedPhotoApiKey =
        withContext(Dispatchers.IO) {
          aiKeyVault?.getApiKey(aiSettings.activeProvider)
        }
    }
  }

  // Multi-selection mode state
  var selectionMode by rememberSaveable { mutableStateOf(false) }
  var selectedIds by
    rememberSaveable(
      stateSaver =
        listSaver<Set<String>, String>(
          save = { it.toList() },
          restore = { it.toSet() },
        ),
    ) { mutableStateOf<Set<String>>(emptySet()) }
  var showBatchDeleteDialog by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(loadedProjects) {
    val validIds = loadedProjects?.map { it.id }?.toSet() ?: return@LaunchedEffect
    val pruned = selectedIds.intersect(validIds)
    if (pruned != selectedIds) selectedIds = pruned
  }

  fun exitSelectionMode() {
    selectionMode = false
    selectedIds = emptySet()
  }

  fun toggleProjectSelection(projectId: String) {
    val next = if (projectId in selectedIds) selectedIds - projectId else selectedIds + projectId
    selectedIds = next
  }

  BackHandler(enabled = selectionMode) {
    exitSelectionMode()
  }

  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          val raw =
            CircuitExporter.readTextFromUri(context, uri).getOrElse {
              statusMessage = strings["import_toast_failed"]
              return@launch
            }
          val fileName = withContext(Dispatchers.IO) { resolveUriDisplayName(context, uri) }
          when (sniffImportedCircuitFormat(raw, fileName)) {
            ImportedCircuitFormat.SPICE -> {
              val baseName = fileName?.substringBeforeLast('.')?.ifBlank { null } ?: "SPICE Import"
              val res = withContext(Dispatchers.Default) { SpiceCodec.importNetlist(raw.removePrefix("\uFEFF"), baseName) }
              pendingSpiceImport = res
            }
            ImportedCircuitFormat.JSON -> {
              projectRepository.importWorkspaceFromJson(raw.removePrefix("\uFEFF"), importedFallback = strings["repo_imported"])
                .onSuccess { importedList ->
                  if (importedList.size == 1) {
                    val imported = importedList.first()
                    statusMessage = strings.format("projects_toast_imported", catalog.projectDisplayName(imported))
                    onOpenProject(imported.id)
                  } else {
                    statusMessage = strings.format("projects_toast_imported_multi", importedList.size)
                  }
                }
                .onFailure {
                  statusMessage = strings["projects_toast_invalid_json"]
                }
            }
            ImportedCircuitFormat.INVALID -> {
              statusMessage = strings["import_toast_failed"]
            }
          }
        }
      }
    }

  val spiceLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          val raw =
            CircuitExporter.readTextFromUri(context, uri).getOrElse {
              statusMessage = strings["import_toast_failed"]
              return@launch
            }
          val fileName = withContext(Dispatchers.IO) { resolveUriDisplayName(context, uri) }
          val baseName = fileName?.substringBeforeLast('.')?.ifBlank { null } ?: "SPICE Import"
          pendingSpiceImport = withContext(Dispatchers.Default) { SpiceCodec.importNetlist(raw.removePrefix("\uFEFF"), baseName) }
        }
      }
    }

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      val targetId = pendingExportProjectId
      pendingExportProjectId = null
      if (uri != null) {
        scope.launch {
          val target =
            targetId?.let { id ->
              projects.firstOrNull { it.id == id } ?: projectRepository.getProject(id)
            }
          if (target == null) {
            statusMessage = strings["export_toast_failed"]
            return@launch
          }
          CircuitExporter.writeTextToUri(context, uri) { CircuitJsonSerializer.encode(target) }
            .onSuccess { statusMessage = strings.format("projects_toast_exported", catalog.projectDisplayName(target)) }
            .onFailure { statusMessage = strings["export_toast_failed"] }
        }
      }
    }

  fun shareProject(project: CircuitProject) {
    val displayName = catalog.projectDisplayName(project)
    val safeName = sanitizeProjectFileName(project.name)
    scope.launch {
      CircuitExporter.shareTextFileAsync(
        context = context,
        fileName = "$safeName.voltlab.json",
        mimeType = "application/json",
        contentProvider = { CircuitJsonSerializer.encode(project) },
        chooserTitle = strings["projects_share_chooser"],
        subject = strings.format("projects_share_subject", displayName),
      ).onFailure {
        statusMessage = strings["export_toast_failed"]
      }
    }
  }

  val favoriteCount = remember(projects) { projects.count { it.isFavorite } }

  val filtered =
    remember(projects, searchQuery, onlyFavorites, sortOption, catalog, strings) {
      val loc = strings.language.locale
      val q = searchQuery.trim().lowercase(loc)
      val list =
        projects.filter { p ->
          val favOk = !onlyFavorites || p.isFavorite
          val dispName = catalog.projectDisplayName(p).lowercase(loc)
          val dispDesc = catalog.projectDisplayDesc(p).lowercase(loc)
          val qOk =
            q.isEmpty() ||
              p.name.lowercase(loc).contains(q) ||
              p.description.lowercase(loc).contains(q) ||
              dispName.contains(q) ||
              dispDesc.contains(q)
          favOk && qOk
        }
      when (sortOption) {
        ProjectSortOption.MODIFIED -> list.sortedByDescending { it.updatedAtMillis }
        ProjectSortOption.RECENTLY_OPENED -> list.sortedByDescending { it.lastOpenedAtMillis }
        ProjectSortOption.NAME -> list.sortedBy { catalog.projectDisplayName(it).lowercase(loc) }
        ProjectSortOption.SIZE -> list.sortedByDescending { it.components.size }
      }
    }

  Box(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Clean Workbench Header
      VoltLabPageHeader(
        icon = Icons.Rounded.Bolt,
        title = strings["projects_title"],
        subtitle = strings.format("projects_subtitle", projects.size, favoriteCount),
        trailing = {
          Row(
            modifier =
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.surfaceCard)
                .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            VoltLabToolbarIconButton(
              icon = Icons.Rounded.Checklist,
              contentDescription = if (selectionMode) strings["projects_cd_exit_select"] else strings["projects_cd_select_multi"],
              active = selectionMode,
              onClick = { if (selectionMode) exitSelectionMode() else selectionMode = true },
              modifier = Modifier.testTag("projects_select_mode_btn"),
            )
            VoltLabToolbarIconButton(
              icon = if (isGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
              contentDescription = strings["projects_cd_toggle_view"],
              onClick = { isGridMode = !isGridMode },
              modifier = Modifier.testTag("toggle_grid_list_btn"),
            )
            Box {
              VoltLabToolbarIconButton(
                icon = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = strings["projects_cd_sort"],
                onClick = { showSortMenu = true },
              )
              DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { showSortMenu = false },
                containerColor = tokens.surfaceElevated,
              ) {
                ProjectSortOption.entries.forEach { opt ->
                  DropdownMenuItem(
                    text = { Text(strings.projectSortLabel(opt.name), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                      if (sortOption == opt) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                      }
                    },
                    onClick = {
                      sortOption = opt
                      showSortMenu = false
                    },
                  )
                }
              }
            }
          }
        },
      )

      // Multi-Selection Action Bar vs Primary Create Workspace CTA
      if (selectionMode) {
        val selectedProjects = remember(projects, selectedIds) { projects.filter { it.id in selectedIds } }
        val validSelectedIds = remember(selectedProjects) { selectedProjects.map { it.id }.toSet() }
        val allVisibleSelected = filtered.isNotEmpty() && filtered.all { it.id in validSelectedIds }
        val shouldStarAll = selectedProjects.any { !it.isFavorite }

        VoltLabPanelCard(
          selected = true,
          cornerRadius = 12.dp,
          containerColor = tokens.accentSoftFill,
          modifier = Modifier.fillMaxWidth().testTag("projects_selection_bar"),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = strings.format("projects_selected_count", selectedProjects.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                  onClick = {
                    selectedIds =
                      if (allVisibleSelected) validSelectedIds - filtered.map { it.id }.toSet()
                      else validSelectedIds + filtered.map { it.id }
                  },
                  modifier = Modifier.testTag("projects_select_all_btn"),
                ) {
                  Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(if (allVisibleSelected) strings["common_clear"] else strings["common_select_all"])
                }
                TextButton(
                  onClick = { exitSelectionMode() },
                  modifier = Modifier.testTag("projects_exit_select_btn"),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = strings["projects_cd_exit_select"], modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings["common_done"])
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  scope.launch {
                    projectRepository.setFavorites(validSelectedIds, shouldStarAll)
                    statusMessage = strings.format(
                      if (shouldStarAll) "projects_toast_starred" else "projects_toast_unstarred",
                      selectedProjects.size,
                    )
                  }
                },
                enabled = selectedProjects.isNotEmpty(),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("batch_star_btn"),
              ) {
                Icon(if (shouldStarAll) Icons.Rounded.Star else Icons.Rounded.StarOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (shouldStarAll) strings["projects_star"] else strings["projects_unstar"], maxLines = 1)
              }
              OutlinedButton(
                onClick = {
                  scope.launch {
                    projectRepository.duplicateProjects(selectedProjects, copyFormat = strings["repo_copy_suffix"])
                    statusMessage = strings.format("projects_toast_duplicated", selectedProjects.size)
                    exitSelectionMode()
                  }
                },
                enabled = selectedProjects.isNotEmpty(),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("batch_duplicate_btn"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["common_copy"], maxLines = 1)
              }
              Button(
                onClick = { showBatchDeleteDialog = true },
                enabled = selectedProjects.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("batch_delete_btn"),
              ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["common_delete"], maxLines = 1)
              }
            }
          }
        }
      } else {
        // Primary Workbench CTA Strip (New Circuit + Import)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = { showCreateDialog = true },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              modifier = Modifier.weight(1.45f).heightIn(min = 48.dp).testTag("home_quick_new"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings["projects_new_circuit"], style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
              onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, tokens.borderSubtle),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home_import_cta_btn"),
            ) {
              Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(17.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings["common_import"], style = MaterialTheme.typography.labelLarge)
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { showPhotoSheet = true },
              shape = RoundedCornerShape(9.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("home_photo_import_btn"),
            ) {
              Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["projects_btn_photo"], style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            OutlinedButton(
              onClick = { spiceLauncher.launch(arrayOf("*/*")) },
              shape = RoundedCornerShape(9.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("home_spice_import_btn"),
            ) {
              Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["projects_btn_spice"], style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            OutlinedButton(
              onClick = { showPasteLinkDialog = true },
              shape = RoundedCornerShape(9.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("home_link_import_btn"),
            ) {
              Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["projects_btn_link"], style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
          }
        }
      }

      // Recovery Banner
      var recoveredProject by remember { mutableStateOf<CircuitProject?>(null) }
      LaunchedEffect(recoveryJson) {
        val rawRecovery = recoveryJson
        if (rawRecovery.isNullOrBlank()) {
          recoveredProject = null
        } else {
          val decoded = withContext(Dispatchers.Default) { CircuitJsonSerializer.decode(rawRecovery).getOrNull() }
          if (decoded == null) {
            recoveredProject = null
            preferencesRepository.saveRecoverySnapshot(null)
          } else {
            recoveredProject = decoded
          }
        }
      }

      val bannerDur = if (tokens.animationsEnabled) 180 else 0
      AnimatedVisibility(
        visible = recoveredProject != null && !selectionMode,
        enter = fadeIn(tween(bannerDur)) + expandVertically(tween(bannerDur)),
        exit = fadeOut(tween(bannerDur)) + shrinkVertically(tween(bannerDur)),
      ) {
        val recovered = recoveredProject
        if (recovered != null) {
          VoltLabPanelCard(
            selected = true,
            containerColor = tokens.accentSoftFill,
            cornerRadius = 10.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Rounded.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
              Column(Modifier.weight(1f)) {
                Text(strings["projects_recovery_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                Text(strings.format("projects_recovery_sub", catalog.projectDisplayName(recovered)), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              TextButton(
                onClick = { scope.launch { preferencesRepository.saveRecoverySnapshot(null) } },
              ) { Text(strings["common_dismiss"]) }
              Button(
                onClick = {
                  scope.launch {
                    projectRepository.saveProject(recovered)
                    preferencesRepository.saveRecoverySnapshot(null)
                    withContext(Dispatchers.Main) {
                      onOpenProject(recovered.id)
                    }
                  }
                },
                shape = RoundedCornerShape(8.dp),
              ) { Text(strings["projects_recover_btn"]) }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = statusMessage != null,
        enter = fadeIn(tween(bannerDur)) + expandVertically(tween(bannerDur)),
        exit = fadeOut(tween(bannerDur)) + shrinkVertically(tween(bannerDur)),
      ) {
        if (statusMessage != null) {
          Surface(
            color = tokens.accentSoftFill,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = statusMessage!!,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { statusMessage = null }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = strings["common_dismiss"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
              }
            }
          }
        }
      }

      // Search + Filters
      VoltLabSearchField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = strings["projects_search_placeholder"],
        testTag = "projects_search_input",
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        VoltLabFilterChip(
          selected = !onlyFavorites,
          label = strings.format("common_all_count", projects.size),
          onClick = { onlyFavorites = false },
        )
        VoltLabFilterChip(
          selected = onlyFavorites,
          label = strings.format("projects_starred_count", favoriteCount),
          leadingColor = WarningAmberColor,
          onClick = { onlyFavorites = true },
        )
        Spacer(Modifier.weight(1f))
        Text(
          text = strings.projectSortLabel(sortOption.name),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }

      VoltLabSectionHeader(
        title = if (onlyFavorites) strings["projects_header_starred"] else strings["projects_header_all"],
        trailing = if (selectionMode) strings["projects_tap_to_select"] else strings.format("projects_shown_count", filtered.size),
      )

      // Projects Grid / List / Empty State
      if (loadedProjects == null) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          VoltLabEmptyState(
            icon = Icons.Rounded.FolderOpen,
            title = if (searchQuery.isNotBlank() || onlyFavorites) strings["projects_empty_filtered_title"] else strings["projects_empty_title"],
            subtitle = strings["projects_empty_sub"],
            action = {
              OutlinedButton(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings["projects_new_schematic"])
              }
            },
          )
        }
      } else if (isGridMode) {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 166.dp),
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(bottom = 88.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(filtered, key = { it.id }) { project ->
            ProjectCard(
              project = project,
              selectionMode = selectionMode,
              isSelected = project.id in selectedIds,
              onClick = {
                if (selectionMode) toggleProjectSelection(project.id) else onOpenProject(project.id)
              },
              onLongClick = {
                selectionMode = true
                if (project.id !in selectedIds) selectedIds = selectedIds + project.id
              },
              onToggleFavorite = { scope.launch { projectRepository.toggleFavorite(project.id) } },
              onOpen = { onOpenProject(project.id) },
              onRename = { renameTargetId = project.id },
              onDuplicate = {
                scope.launch {
                  projectRepository.duplicateProject(
                    source = project,
                    copyFormat = strings["repo_copy_suffix"],
                    displayName = project.name,
                  )
                }
              },
              onExport = {
                pendingExportProjectId = project.id
                exportLauncher.launch("${sanitizeProjectFileName(project.name)}.voltlab.json")
              },
              onShare = { shareProject(project) },
              onDelete = { deleteTargetId = project.id },
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(bottom = 88.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filtered, key = { it.id }) { project ->
            ProjectListRow(
              project = project,
              selectionMode = selectionMode,
              isSelected = project.id in selectedIds,
              onClick = {
                if (selectionMode) toggleProjectSelection(project.id) else onOpenProject(project.id)
              },
              onLongClick = {
                selectionMode = true
                if (project.id !in selectedIds) selectedIds = selectedIds + project.id
              },
              onToggleFavorite = { scope.launch { projectRepository.toggleFavorite(project.id) } },
              onOpen = { onOpenProject(project.id) },
              onRename = { renameTargetId = project.id },
              onDuplicate = {
                scope.launch {
                  projectRepository.duplicateProject(
                    source = project,
                    copyFormat = strings["repo_copy_suffix"],
                    displayName = project.name,
                  )
                }
              },
              onExport = {
                pendingExportProjectId = project.id
                exportLauncher.launch("${sanitizeProjectFileName(project.name)}.voltlab.json")
              },
              onShare = { shareProject(project) },
              onDelete = { deleteTargetId = project.id },
            )
          }
        }
      }
    }

    if (!selectionMode) {
      FloatingActionButton(
        onClick = { showCreateDialog = true },
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp, pressedElevation = 4.dp),
        modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).testTag("new_circuit_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = strings["projects_new_circuit"])
      }
    }
  }

  if (showCreateDialog) {
    var name by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    VoltLabDialog(
      onDismissRequest = { showCreateDialog = false },
      title = strings["projects_dialog_new_title"],
      subtitle = strings["projects_dialog_new_sub"],
      buttons = {
        TextButton(onClick = { showCreateDialog = false }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            scope.launch {
              val created = projectRepository.createBlankProject(name, desc, untitledFallback = strings["repo_untitled"])
              withContext(Dispatchers.Main) {
                showCreateDialog = false
                onOpenProject(created.id)
              }
            }
          },
          shape = RoundedCornerShape(9.dp),
          modifier = Modifier.testTag("create_circuit_confirm_btn"),
        ) { Text(strings["projects_dialog_create_open"]) }
      },
    ) {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(strings["projects_dialog_name_label"]) },
        placeholder = { Text(strings["projects_dialog_name_placeholder"]) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("new_circuit_name_input"),
      )
      OutlinedTextField(
        value = desc,
        onValueChange = { desc = it },
        label = { Text(strings["projects_dialog_desc_opt"]) },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }

  renameTargetId?.let { targetId ->
    val target = projects.firstOrNull { it.id == targetId }
    if (target != null) {
      var newName by rememberSaveable(target.id) { mutableStateOf(target.name) }
      var newDesc by rememberSaveable(target.id) { mutableStateOf(target.description) }
      VoltLabDialog(
        onDismissRequest = { renameTargetId = null },
        title = strings["projects_dialog_rename_title"],
        buttons = {
          TextButton(onClick = { renameTargetId = null }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = {
              scope.launch {
                projectRepository.renameProject(target.id, newName, newDesc)
                renameTargetId = null
              }
            },
            shape = RoundedCornerShape(9.dp),
          ) { Text(strings["common_save"]) }
        },
      ) {
        OutlinedTextField(
          value = newName,
          onValueChange = { newName = it },
          label = { Text(strings["projects_dialog_rename_name"]) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = newDesc,
          onValueChange = { newDesc = it },
          label = { Text(strings["projects_dialog_rename_desc"]) },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }

  deleteTargetId?.let { targetId ->
    val target = projects.firstOrNull { it.id == targetId }
    if (target != null) {
      VoltLabDialog(
        onDismissRequest = { deleteTargetId = null },
        title = strings["projects_dialog_delete_title"],
        subtitle = strings.format("projects_dialog_delete_sub", catalog.projectDisplayName(target)),
        buttons = {
          TextButton(onClick = { deleteTargetId = null }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = {
              scope.launch {
                projectRepository.deleteProject(target.id)
                deleteTargetId = null
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
            shape = RoundedCornerShape(9.dp),
          ) { Text(strings["common_delete"]) }
        },
      ) {}
    }
  }

  val batchDeleteTargets = remember(projects, selectedIds) { projects.filter { it.id in selectedIds } }
  if (showBatchDeleteDialog && batchDeleteTargets.isNotEmpty()) {
    VoltLabDialog(
      onDismissRequest = { showBatchDeleteDialog = false },
      title = strings.format("projects_dialog_batch_del_title", batchDeleteTargets.size),
      subtitle = strings["projects_dialog_batch_del_sub"],
      buttons = {
        TextButton(onClick = { showBatchDeleteDialog = false }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            val count = batchDeleteTargets.size
            val idsToDelete = batchDeleteTargets.map { it.id }.toSet()
            showBatchDeleteDialog = false
            scope.launch {
              projectRepository.deleteProjects(idsToDelete)
              statusMessage = strings.format("projects_toast_deleted_batch", count)
              exitSelectionMode()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
          shape = RoundedCornerShape(9.dp),
          modifier = Modifier.testTag("confirm_batch_delete_btn"),
        ) { Text(strings["projects_dialog_batch_del_btn"]) }
      },
    ) {}
  }

  if (showPhotoSheet) {
    PhotoToCircuitSheet(
      aiSettings = aiSettings,
      aiRouter = aiRouter,
      apiKey = loadedPhotoApiKey,
      onDismiss = { showPhotoSheet = false },
      onCreateProject = { draftProj ->
        scope.launch {
          val saved = draftProj.copy(id = UUID.randomUUID().toString(), updatedAtMillis = System.currentTimeMillis(), lastOpenedAtMillis = System.currentTimeMillis())
          projectRepository.saveProject(saved)
          withContext(Dispatchers.Main) {
            showPhotoSheet = false
            onOpenProject(saved.id)
          }
        }
      },
      onOpenAiSettings = {
        showPhotoSheet = false
        onOpenAiSettings()
      },
    )
  }

  pendingSpiceImport?.let { spiceRes ->
    SpiceImportPreviewDialog(
      importResult = spiceRes,
      onDismiss = { pendingSpiceImport = null },
      onCreateProject = { parsedProj ->
        scope.launch {
          val saved = parsedProj.copy(id = UUID.randomUUID().toString(), updatedAtMillis = System.currentTimeMillis(), lastOpenedAtMillis = System.currentTimeMillis())
          projectRepository.saveProject(saved)
          withContext(Dispatchers.Main) {
            pendingSpiceImport = null
            onOpenProject(saved.id)
          }
        }
      },
    )
  }

  if (showPasteLinkDialog) {
    PasteShareLinkDialog(
      onDismiss = { showPasteLinkDialog = false },
      onDecodedProject = { decoded ->
        scope.launch {
          val saved = decoded.copy(id = UUID.randomUUID().toString(), updatedAtMillis = System.currentTimeMillis(), lastOpenedAtMillis = System.currentTimeMillis())
          projectRepository.saveProject(saved)
          withContext(Dispatchers.Main) {
            showPasteLinkDialog = false
            onOpenProject(saved.id)
          }
        }
      },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectCard(
  project: CircuitProject,
  selectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpen: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onExport: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val displayName = catalog.projectDisplayName(project)
  val displayDesc = catalog.projectDisplayDesc(project)
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (isSelected) tokens.accentSoftFill else tokens.surfaceCard,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("project_card_${project.id}"),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(94.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.canvasBg)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp)),
      ) {
        CircuitThumbnail(project = project, showGrid = true, modifier = Modifier.fillMaxSize().padding(6.dp))
        if (selectionMode) {
          SelectionCheckBadge(
            checked = isSelected,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
          )
        } else {
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.align(Alignment.TopEnd).size(40.dp),
          ) {
            Icon(
              imageVector = if (project.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
              contentDescription = strings["cd_favorite"],
              tint = if (project.isFavorite) WarningAmberColor else tokens.textSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = displayName,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (displayDesc.isNotBlank()) {
            Text(
              text = displayDesc,
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = strings.format("projects_card_meta", project.components.size, project.wires.size, strings.formatShortDate(project.updatedAtMillis)),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
          )
        }
        if (!selectionMode) {
          Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
              Icon(Icons.Rounded.MoreVert, contentDescription = strings["cd_project_options"], tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
            }
            ProjectActionsMenu(
              expanded = menuOpen,
              onDismiss = { menuOpen = false },
              onOpen = onOpen,
              onRename = onRename,
              onDuplicate = onDuplicate,
              onExport = onExport,
              onShare = onShare,
              onDelete = onDelete,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectListRow(
  project: CircuitProject,
  selectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpen: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onExport: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val displayName = catalog.projectDisplayName(project)
  val displayDesc = catalog.projectDisplayDesc(project)
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(11.dp),
    color = if (isSelected) tokens.accentSoftFill else tokens.surfaceCard,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(11.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("project_card_${project.id}"),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircuitThumbnail(
        project = project,
        showGrid = true,
        modifier =
          Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.canvasBg)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
            .padding(4.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = displayName,
          style = MaterialTheme.typography.titleSmall,
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (displayDesc.isNotBlank()) {
          Text(
            text = displayDesc,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = strings.format("projects_row_meta", project.components.size, project.wires.size, strings.formatShortDate(project.updatedAtMillis)),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }
      if (selectionMode) {
        SelectionCheckBadge(checked = isSelected)
      } else {
        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
          Icon(
            imageVector = if (project.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = strings["cd_favorite"],
            tint = if (project.isFavorite) WarningAmberColor else tokens.textSecondary,
            modifier = Modifier.size(18.dp),
          )
        }
        Box {
          IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = strings["cd_more_options"], tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
          }
          ProjectActionsMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            onOpen = onOpen,
            onRename = onRename,
            onDuplicate = onDuplicate,
            onExport = onExport,
            onShare = onShare,
            onDelete = onDelete,
          )
        }
      }
    }
  }
}

@Composable
private fun SelectionCheckBadge(
  checked: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  Box(
    modifier =
      modifier
        .size(24.dp)
        .clip(CircleShape)
        .background(if (checked) MaterialTheme.colorScheme.primary else tokens.surfaceCard.copy(alpha = 0.9f))
        .border(1.5.dp, if (checked) MaterialTheme.colorScheme.primary else tokens.borderStrong, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (checked) {
      Icon(Icons.Rounded.Check, contentDescription = strings["common_selected"], tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
    }
  }
}

@Composable
private fun ProjectActionsMenu(
  expanded: Boolean,
  onDismiss: () -> Unit,
  onOpen: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onExport: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
    containerColor = tokens.surfaceElevated,
  ) {
    DropdownMenuItem(text = { Text(strings["projects_action_open"]) }, leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp)) }, onClick = { onDismiss(); onOpen() })
    DropdownMenuItem(text = { Text(strings["common_rename"]) }, leadingIcon = { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp)) }, onClick = { onDismiss(); onRename() })
    DropdownMenuItem(text = { Text(strings["common_duplicate"]) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp)) }, onClick = { onDismiss(); onDuplicate() })
    DropdownMenuItem(text = { Text(strings["projects_action_export_json"]) }, leadingIcon = { Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp)) }, onClick = { onDismiss(); onExport() })
    DropdownMenuItem(text = { Text(strings["common_share"]) }, leadingIcon = { Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp)) }, onClick = { onDismiss(); onShare() })
    HorizontalDivider(color = tokens.borderSubtle)
    DropdownMenuItem(text = { Text(strings["common_delete"], color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }, onClick = { onDismiss(); onDelete() })
  }
}

@Composable
fun CircuitThumbnail(
  project: CircuitProject,
  modifier: Modifier = Modifier,
  showGrid: Boolean = false,
) {
  val tokens = VoltLabThemeTokens.current
  val strokeColor = tokens.textPrimary
  val accentColor = MaterialTheme.colorScheme.primary
  val gridColor = tokens.canvasGridMinor
  val wireColor = tokens.wireIdleColor
  val cacheKey = remember(project.wires, project.components, project.subcircuitDefinitions) {
    ThumbnailCacheKey(project.wires, project.components, project.subcircuitDefinitions)
  }
  val routedWires by
    produceState(
      initialValue = thumbnailRouteCache[cacheKey] ?: emptyMap<String, List<WirePoint>>(),
      key1 = cacheKey,
    ) {
      val cached = thumbnailRouteCache[cacheKey]
      if (cached != null) {
        value = cached
      } else {
        val computed =
          withContext(Dispatchers.Default) {
            GeometryHelper.routeAllWires(
              wires = project.wires,
              components = project.components,
              catalog = ComponentCatalog::find,
              resolveComponent = { comp -> ComponentCatalog.resolve(comp, project.subcircuitDefinitions) },
            )
          }
        thumbnailRouteCache[cacheKey] = computed
        value = computed
      }
    }

  Canvas(modifier = modifier) {
    if (showGrid) {
      val step = 12f
      var x = step
      while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.7f)
        x += step
      }
      var y = step
      while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.7f)
        y += step
      }
    }
    if (project.components.isEmpty()) return@Canvas
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (comp in project.components) {
      val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions)
      val rotated = ((comp.rotationDeg % 180) + 180) % 180 != 0
      val halfW = ((if (rotated) def?.heightUnits else def?.widthUnits) ?: 4f) * 0.5f + 0.8f
      val halfH = ((if (rotated) def?.widthUnits else def?.heightUnits) ?: 4f) * 0.5f + 0.8f
      minX = minOf(minX, comp.x - halfW)
      maxX = maxOf(maxX, comp.x + halfW)
      minY = minOf(minY, comp.y - halfH)
      maxY = maxOf(maxY, comp.y + halfH)
    }
    for (pts in routedWires.values) {
      for (pt in pts) {
        minX = minOf(minX, pt.x - 0.5f)
        maxX = maxOf(maxX, pt.x + 0.5f)
        minY = minOf(minY, pt.y - 0.5f)
        maxY = maxOf(maxY, pt.y + 0.5f)
      }
    }
    if (!minX.isFinite() || !minY.isFinite()) return@Canvas
    val spanX = (maxX - minX).coerceAtLeast(4f)
    val spanY = (maxY - minY).coerceAtLeast(4f)
    val cellPx = minOf(size.width / spanX, size.height / spanY).coerceIn(0.25f, 18f)
    val midX = (minX + maxX) * 0.5f
    val midY = (minY + maxY) * 0.5f
    val wirePath = Path()

    translate(size.width * 0.5f - midX * cellPx, size.height * 0.5f - midY * cellPx) {
      for (pts in routedWires.values) {
        if (pts.size < 2) continue
        wirePath.reset()
        wirePath.moveTo(pts.first().x * cellPx, pts.first().y * cellPx)
        for (i in 1 until pts.size) {
          val p = pts[i]
          wirePath.lineTo(p.x * cellPx, p.y * cellPx)
        }
        drawPath(wirePath, wireColor.copy(alpha = 0.65f), style = Stroke(width = 1.4f, cap = StrokeCap.Round))
      }
      for (comp in project.components) {
        val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions) ?: continue
        translate(comp.x * cellPx, comp.y * cellPx) {
          with(SchematicSymbolRenderer) {
            drawSchematicComponent(comp, def, cellPx, strokeColor, accentColor, null, 0f)
          }
        }
      }
    }
  }
}
