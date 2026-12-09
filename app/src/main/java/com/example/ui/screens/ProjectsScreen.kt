package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.data.CircuitJsonSerializer
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.EditorPreferences
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabFilterChip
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
import java.io.File

enum class ProjectSortOption(val label: String) {
  MODIFIED("Last Modified"),
  RECENTLY_OPENED("Recently Opened"),
  NAME("Name A–Z"),
  SIZE("Component Count"),
}

@Composable
fun ProjectsScreen(
  projectRepository: ProjectRepository,
  preferencesRepository: PreferencesRepository,
  preferences: EditorPreferences = EditorPreferences(),
  onOpenProject: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val projects by projectRepository.allProjects.collectAsStateWithLifecycle(initialValue = emptyList())
  val recoveryJson by preferencesRepository.recoveryJson.collectAsStateWithLifecycle(initialValue = null)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  var searchQuery by remember { mutableStateOf("") }
  var onlyFavorites by remember { mutableStateOf(false) }
  var isGridMode by remember(preferences.defaultProjectGrid) { mutableStateOf(preferences.defaultProjectGrid) }
  var sortOption by remember(preferences.defaultProjectSort) {
    mutableStateOf(runCatching { ProjectSortOption.valueOf(preferences.defaultProjectSort) }.getOrDefault(ProjectSortOption.MODIFIED))
  }
  var showSortMenu by remember { mutableStateOf(false) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<CircuitProject?>(null) }
  var deleteTarget by remember { mutableStateOf<CircuitProject?>(null) }
  var pendingExportProject by remember { mutableStateOf<CircuitProject?>(null) }
  var statusMessage by remember { mutableStateOf<String?>(null) }

  // Multi-selection mode state
  var selectionMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  var showBatchDeleteDialog by remember { mutableStateOf(false) }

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
          val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          if (raw != null) {
            projectRepository.importFromJson(raw, importedFallback = strings["repo_imported"]).onSuccess { imported ->
              withContext(Dispatchers.Main) {
                statusMessage = strings.format("projects_toast_imported", catalog.projectDisplayName(imported))
                onOpenProject(imported.id)
              }
            }.onFailure {
              statusMessage = strings["projects_toast_invalid_json"]
            }
          }
        }
      }
    }

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      val target = pendingExportProject
      pendingExportProject = null
      if (uri != null && target != null) {
        scope.launch {
          context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
            it.write(CircuitJsonSerializer.encode(target))
          }
          statusMessage = strings.format("projects_toast_exported", catalog.projectDisplayName(target))
        }
      }
    }

  fun shareProject(project: CircuitProject) {
    val displayName = catalog.projectDisplayName(project)
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safeName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "circuit" }
    val file = File(exportDir, "$safeName.voltlab.json")
    file.writeText(CircuitJsonSerializer.encode(project))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, strings.format("projects_share_subject", displayName))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(Intent.createChooser(intent, strings["projects_share_chooser"]))
  }

  val recents = remember(projects) { projects.sortedByDescending { it.lastOpenedAtMillis }.take(5) }
  val favoriteCount = remember(projects) { projects.count { it.isFavorite } }

  val filtered =
    remember(projects, searchQuery, onlyFavorites, sortOption, catalog) {
      val q = searchQuery.trim().lowercase()
      val list =
        projects.filter { p ->
          val favOk = !onlyFavorites || p.isFavorite
          val dispName = catalog.projectDisplayName(p).lowercase()
          val dispDesc = catalog.projectDisplayDesc(p).lowercase()
          val qOk =
            q.isEmpty() ||
              p.name.lowercase().contains(q) ||
              p.description.lowercase().contains(q) ||
              dispName.contains(q) ||
              dispDesc.contains(q)
          favOk && qOk
        }
      when (sortOption) {
        ProjectSortOption.MODIFIED -> list.sortedByDescending { it.updatedAtMillis }
        ProjectSortOption.RECENTLY_OPENED -> list.sortedByDescending { it.lastOpenedAtMillis }
        ProjectSortOption.NAME -> list.sortedBy { catalog.projectDisplayName(it).lowercase(strings.language.locale) }
        ProjectSortOption.SIZE -> list.sortedByDescending { it.components.size }
      }
    }

  Box(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Spacer(Modifier.height(4.dp))

      // Clean Workbench Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(21.dp),
            )
          }
          Column {
            Text(
              text = strings["projects_title"],
              style = MaterialTheme.typography.headlineMedium,
              color = tokens.textPrimary,
            )
            Text(
              text = strings.format("projects_subtitle", projects.size, favoriteCount),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }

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
      }

      // Multi-Selection Action Bar vs Primary Create Workspace CTA
      if (selectionMode) {
        val selectedProjects = remember(projects, selectedIds) { projects.filter { it.id in selectedIds } }
        val allVisibleSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }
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
                text = strings.format("projects_selected_count", selectedIds.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                  onClick = {
                    selectedIds =
                      if (allVisibleSelected) selectedIds - filtered.map { it.id }.toSet()
                      else selectedIds + filtered.map { it.id }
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
                    projectRepository.setFavorites(selectedIds, shouldStarAll)
                    statusMessage = strings.format(
                      if (shouldStarAll) "projects_toast_starred" else "projects_toast_unstarred",
                      selectedIds.size,
                    )
                  }
                },
                enabled = selectedIds.isNotEmpty(),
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
                    val localizedCopies = selectedProjects.map { it.copy(name = catalog.projectDisplayName(it)) }
                    projectRepository.duplicateProjects(localizedCopies, copyFormat = strings["repo_copy_suffix"])
                    statusMessage = strings.format("projects_toast_duplicated", selectedProjects.size)
                    exitSelectionMode()
                  }
                },
                enabled = selectedIds.isNotEmpty(),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("batch_duplicate_btn"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["common_copy"], maxLines = 1)
              }
              Button(
                onClick = { showBatchDeleteDialog = true },
                enabled = selectedIds.isNotEmpty(),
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
      }

      // Recovery Banner
      val bannerDur = if (tokens.animationsEnabled) 180 else 0
      AnimatedVisibility(
        visible = recoveryJson != null && !selectionMode,
        enter = fadeIn(tween(bannerDur)) + expandVertically(tween(bannerDur)),
        exit = fadeOut(tween(bannerDur)) + shrinkVertically(tween(bannerDur)),
      ) {
        val recovered = remember(recoveryJson) { recoveryJson?.let { CircuitJsonSerializer.decode(it).getOrNull() } }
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

      // Recent Strip (prominent access to recent workspaces when browsing all circuits)
      if (recents.isNotEmpty() && searchQuery.isEmpty() && !onlyFavorites && !selectionMode) {
        VoltLabSectionHeader(title = strings["projects_recent_header"], trailing = strings.format("projects_recent_trailing", recents.size))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          items(recents, key = { "recent_${it.id}" }) { proj ->
            VoltLabPanelCard(
              onClick = { onOpenProject(proj.id) },
              cornerRadius = 11.dp,
              modifier = Modifier.width(204.dp),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircuitThumbnail(
                  project = proj,
                  showGrid = true,
                  modifier =
                    Modifier
                      .size(46.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(tokens.canvasBg)
                      .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
                      .padding(3.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = catalog.projectDisplayName(proj),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = strings.format("projects_recent_parts_wires", proj.components.size, proj.wires.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                  )
                  Text(
                    text = strings.format("projects_recent_opened", strings.formatShortDate(proj.lastOpenedAtMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }

      VoltLabSectionHeader(
        title = if (onlyFavorites) strings["projects_header_starred"] else strings["projects_header_all"],
        trailing = if (selectionMode) strings["projects_tap_to_select"] else strings.format("projects_shown_count", filtered.size),
      )

      // Projects Grid / List / Empty State
      if (filtered.isEmpty()) {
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
              onRename = { renameTarget = project },
              onDuplicate = {
                scope.launch {
                  projectRepository.duplicateProject(
                    source = project,
                    copyFormat = strings["repo_copy_suffix"],
                    displayName = catalog.projectDisplayName(project),
                  )
                }
              },
              onExport = {
                pendingExportProject = project
                exportLauncher.launch("${project.name.replace(" ", "_")}.voltlab.json")
              },
              onShare = { shareProject(project) },
              onDelete = { deleteTarget = project },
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
              onRename = { renameTarget = project },
              onDuplicate = {
                scope.launch {
                  projectRepository.duplicateProject(
                    source = project,
                    copyFormat = strings["repo_copy_suffix"],
                    displayName = catalog.projectDisplayName(project),
                  )
                }
              },
              onExport = {
                pendingExportProject = project
                exportLauncher.launch("${project.name.replace(" ", "_")}.voltlab.json")
              },
              onShare = { shareProject(project) },
              onDelete = { deleteTarget = project },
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
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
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

  renameTarget?.let { target ->
    var newName by remember(target.id) { mutableStateOf(catalog.projectDisplayName(target)) }
    var newDesc by remember(target.id) { mutableStateOf(catalog.projectDisplayDesc(target)) }
    VoltLabDialog(
      onDismissRequest = { renameTarget = null },
      title = strings["projects_dialog_rename_title"],
      buttons = {
        TextButton(onClick = { renameTarget = null }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            scope.launch {
              projectRepository.renameProject(target.id, newName, newDesc)
              renameTarget = null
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

  deleteTarget?.let { target ->
    VoltLabDialog(
      onDismissRequest = { deleteTarget = null },
      title = strings["projects_dialog_delete_title"],
      subtitle = strings.format("projects_dialog_delete_sub", catalog.projectDisplayName(target)),
      buttons = {
        TextButton(onClick = { deleteTarget = null }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            scope.launch {
              projectRepository.deleteProject(target.id)
              deleteTarget = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
          shape = RoundedCornerShape(9.dp),
        ) { Text(strings["common_delete"]) }
      },
    ) {}
  }

  if (showBatchDeleteDialog && selectedIds.isNotEmpty()) {
    VoltLabDialog(
      onDismissRequest = { showBatchDeleteDialog = false },
      title = strings.format("projects_dialog_batch_del_title", selectedIds.size),
      subtitle = strings["projects_dialog_batch_del_sub"],
      buttons = {
        TextButton(onClick = { showBatchDeleteDialog = false }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            val count = selectedIds.size
            val idsToDelete = selectedIds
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
  val compMap = remember(project.components) { project.components.associateBy { it.id } }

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
    val minX = project.components.minOf { it.x } - 2.5f
    val maxX = project.components.maxOf { it.x } + 2.5f
    val minY = project.components.minOf { it.y } - 2.5f
    val maxY = project.components.maxOf { it.y } + 2.5f
    val spanX = (maxX - minX).coerceAtLeast(4f)
    val spanY = (maxY - minY).coerceAtLeast(4f)
    val cellPx = minOf(size.width / spanX, size.height / spanY).coerceIn(3f, 18f)
    val midX = (minX + maxX) * 0.5f
    val midY = (minY + maxY) * 0.5f

    translate(size.width * 0.5f - midX * cellPx, size.height * 0.5f - midY * cellPx) {
      for (wire in project.wires) {
        val pts = GeometryHelper.wirePointsFor(wire, compMap, ComponentCatalog::find) ?: continue
        val path = Path().apply {
          moveTo(pts.first().x * cellPx, pts.first().y * cellPx)
          for (p in pts.drop(1)) lineTo(p.x * cellPx, p.y * cellPx)
        }
        drawPath(path, wireColor.copy(alpha = 0.65f), style = Stroke(width = 1.4f, cap = StrokeCap.Round))
      }
      for (comp in project.components) {
        val def = ComponentCatalog.find(comp.typeId) ?: continue
        translate(comp.x * cellPx, comp.y * cellPx) {
          with(SchematicSymbolRenderer) {
            drawSchematicComponent(comp, def, cellPx, strokeColor, accentColor, null, 0f)
          }
        }
      }
    }
  }
}
