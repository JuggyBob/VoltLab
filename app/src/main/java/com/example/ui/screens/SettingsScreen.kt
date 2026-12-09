package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiSettings
import com.example.ai.security.AiKeyVault
import com.example.catalog.ComponentCatalog
import com.example.catalog.GuidedLearningCatalog
import com.example.data.CircuitJsonSerializer
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.model.AppLanguage
import com.example.model.EditorPreferences
import com.example.model.LearningProgress
import com.example.model.ThemeMode
import com.example.model.UnitFormatter
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.theme.FontCatalog
import com.example.ui.theme.VoltLabThemeTokens
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.launch

enum class SettingsSubRoute {
  HUB,
  APPEARANCE,
  FONT_PICKER,
  EDITOR,
  SIMULATION,
  AI_TOOLS,
  PROJECTS,
  LEARNING,
  STORAGE,
  SUPPORT,
  ABOUT,
}

@Composable
fun SettingsScreen(
  preferences: EditorPreferences,
  preferencesRepository: PreferencesRepository,
  projectRepository: ProjectRepository,
  onReplayOnboarding: () -> Unit = {},
  isCheckingForUpdate: Boolean = false,
  lastUpdateCheckResult: UpdateCheckResult? = null,
  onCheckForUpdates: () -> Unit = {},
  aiSettings: AiSettings = AiSettings(),
  aiKeyVault: AiKeyVault? = null,
  aiPreferencesRepository: AiPreferencesRepository? = null,
  initialSubRoute: SettingsSubRoute? = null,
  onConsumeInitialSubRoute: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeLanguage = LocalAppLanguage.current
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val projects by projectRepository.allProjects.collectAsStateWithLifecycle(initialValue = emptyList())
  val learningProgress by preferencesRepository.learningProgress.collectAsStateWithLifecycle(initialValue = LearningProgress())

  val resolvedAiVault = remember(aiKeyVault) { aiKeyVault ?: AiKeyVault.getInstance(context) }
  val resolvedAiPrefsRepo = remember(aiPreferencesRepository) { aiPreferencesRepository ?: AiPreferencesRepository(context) }

  var currentRoute by remember { mutableStateOf(initialSubRoute ?: SettingsSubRoute.HUB) }

  androidx.compose.runtime.LaunchedEffect(initialSubRoute) {
    if (initialSubRoute != null) {
      currentRoute = initialSubRoute
      onConsumeInitialSubRoute()
    }
  }

  BackHandler(enabled = currentRoute != SettingsSubRoute.HUB) {
    currentRoute =
      when (currentRoute) {
        SettingsSubRoute.FONT_PICKER -> SettingsSubRoute.APPEARANCE
        else -> SettingsSubRoute.HUB
      }
  }

  val exportBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      val latest = projects.firstOrNull()
      if (uri != null && latest != null) {
        scope.launch {
          context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
            it.write(CircuitJsonSerializer.encode(latest))
          }
        }
      }
    }

  val navDur = if (tokens.animationsEnabled) 180 else 0
  AnimatedContent(
    targetState = currentRoute,
    transitionSpec = { fadeIn(tween(navDur)) togetherWith fadeOut(tween((navDur * 0.8f).toInt())) },
    label = "settings_navigation",
    modifier = modifier.fillMaxSize(),
  ) { route ->
    when (route) {
      SettingsSubRoute.HUB -> {
        val activeFont = remember(preferences.fontFamilyId) { FontCatalog.find(preferences.fontFamilyId) }
        val completedLessons = learningProgress.completedLessonIds.size
        val totalLessons = GuidedLearningCatalog.allLessons.size
        val onLabel = strings["common_on"]
        val offLabel = strings["common_off"]

        Column(
          modifier =
            Modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
              modifier =
                Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(9.dp))
                  .background(tokens.accentSoftFill)
                  .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(9.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            Column {
              Text(strings["settings_title"], style = MaterialTheme.typography.headlineMedium, color = tokens.textPrimary)
              Text(strings["settings_subtitle"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            }
          }

          // Group 1: Quick Theme + Language inside a unified Workspace Card
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                  Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(strings["settings_quick_theme"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                  Text(
                    "${activeFont.name} • ${strings.fontScaleLabel(preferences.fontScalePreset)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                VoltLabSegmentedControl(
                  items = ThemeMode.entries,
                  selected = preferences.themeMode,
                  labelProvider = { strings.themeMode(it) },
                  tagProvider = { "theme_chip_${it.name}" },
                  onSelect = { mode -> scope.launch { preferencesRepository.updateThemeMode(mode) } },
                )
              }
              HorizontalDivider(color = tokens.borderSubtle)
              LanguageDropdownSettingRow(
                activeLanguage = activeLanguage,
                onSelectLanguage = { lang -> scope.launch { preferencesRepository.updateLanguage(lang.code) } },
                cardTag = "settings_language_btn",
              )
            }
          }

          // Group 2: Preferences (Unified Section Card)
          VoltLabSectionHeader(title = strings["settings_categories_header"])
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
              SettingsCategoryRow(
                icon = Icons.Rounded.ColorLens,
                title = strings["settings_cat_appearance"],
                subtitle =
                  strings.format(
                    "settings_cat_appearance_sub",
                    strings.themeMode(preferences.themeMode),
                    activeFont.name,
                    strings.uiDensityLabel(preferences.uiDensity),
                  ),
                tag = "settings_cat_appearance",
                onClick = { currentRoute = SettingsSubRoute.APPEARANCE },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              SettingsCategoryRow(
                icon = Icons.Rounded.GridOn,
                title = strings["settings_cat_editor"],
                subtitle =
                  strings.format(
                    "settings_cat_editor_sub",
                    strings.visModeLabel(preferences.defaultVisualization),
                    if (preferences.showGrid) onLabel else offLabel,
                    strings.wireRoutingLabel(preferences.wireRoutingStyle),
                  ),
                tag = "settings_cat_editor",
                onClick = { currentRoute = SettingsSubRoute.EDITOR },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              SettingsCategoryRow(
                icon = Icons.Rounded.Speed,
                title = strings["settings_cat_simulation"],
                subtitle =
                  strings.format(
                    "settings_cat_simulation_sub",
                    strings.analysisModeLabel(preferences.defaultAnalysisMode),
                    "${UnitFormatter.formatNumber(preferences.defaultSimSpeed.toDouble(), 1)}x",
                    preferences.measurementDecimals,
                  ),
                tag = "settings_cat_simulation",
                onClick = { currentRoute = SettingsSubRoute.SIMULATION },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              val aiProviderDesc = remember(aiSettings.activeProvider) { AiProviderCatalog.find(aiSettings.activeProvider) }
              val aiModelLabel = aiSettings.resolvedModelId().ifBlank { "—" }
              SettingsCategoryRow(
                icon = Icons.Rounded.AutoAwesome,
                title = strings["settings_cat_ai_tools"],
                subtitle = strings.format("settings_cat_ai_tools_sub", aiProviderDesc.displayName, aiModelLabel),
                tag = "settings_cat_ai_tools",
                onClick = { currentRoute = SettingsSubRoute.AI_TOOLS },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              SettingsCategoryRow(
                icon = Icons.Rounded.FolderCopy,
                title = strings["settings_cat_projects"],
                subtitle =
                  strings.format(
                    "settings_cat_projects_sub",
                    if (preferences.autoSaveEnabled) onLabel else offLabel,
                    if (preferences.defaultProjectGrid) strings["settings_view_grid"] else strings["settings_view_list"],
                  ),
                tag = "settings_cat_projects",
                onClick = { currentRoute = SettingsSubRoute.PROJECTS },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              SettingsCategoryRow(
                icon = Icons.Rounded.School,
                title = strings["settings_cat_learning"],
                subtitle =
                  strings.format(
                    "settings_cat_learning_sub",
                    completedLessons,
                    totalLessons,
                    if (preferences.showTutorialHints) onLabel else offLabel,
                  ),
                tag = "settings_cat_learning",
                onClick = { currentRoute = SettingsSubRoute.LEARNING },
              )
            }
          }

          // Group 3: Data, Support & Info (Unified Section Card)
          VoltLabSectionHeader(title = strings["settings_group_data_support"])
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
              SettingsCategoryRow(
                icon = Icons.Rounded.Storage,
                title = strings["settings_cat_storage"],
                subtitle = strings.format("settings_cat_storage_sub", projects.size),
                tag = "settings_cat_storage",
                onClick = { currentRoute = SettingsSubRoute.STORAGE },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              SettingsCategoryRow(
                icon = Icons.Rounded.FavoriteBorder,
                title = strings["settings_cat_support"],
                subtitle = strings["settings_cat_support_sub"],
                tag = "settings_cat_support",
                onClick = { currentRoute = SettingsSubRoute.SUPPORT },
              )
              HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
              SettingsCategoryRow(
                icon = Icons.Rounded.Info,
                title = strings["settings_cat_about"],
                subtitle = strings.format("settings_cat_about_sub", ComponentCatalog.all.size, totalLessons),
                tag = "settings_cat_about",
                onClick = { currentRoute = SettingsSubRoute.ABOUT },
              )
            }
          }

          Spacer(Modifier.height(16.dp))
        }
      }

      SettingsSubRoute.APPEARANCE -> {
        AppearanceSettingsSubscreen(
          preferences = preferences,
          onThemeMode = { mode -> scope.launch { preferencesRepository.updateThemeMode(mode) } },
          onSelectPreset = { id -> scope.launch { preferencesRepository.selectAccentPreset(id) } },
          onSetCustomAccent = { hex -> scope.launch { preferencesRepository.setCustomAccentHex(hex) } },
          onSelectLanguage = { lang -> scope.launch { preferencesRepository.updateLanguage(lang.code) } },
          onUpdatePrefs = { tr -> scope.launch { preferencesRepository.updatePreferences(tr) } },
          onOpenFontPicker = { currentRoute = SettingsSubRoute.FONT_PICKER },
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.FONT_PICKER -> {
        FontSelectorScreen(
          selectedFontId = preferences.fontFamilyId,
          fontScalePreset = preferences.fontScalePreset,
          onSelectFont = { fontId ->
            scope.launch { preferencesRepository.updatePreferences { it.copy(fontFamilyId = fontId) } }
          },
          onNavigateBack = { currentRoute = SettingsSubRoute.APPEARANCE },
        )
      }

      SettingsSubRoute.EDITOR -> {
        EditorSettingsSubscreen(
          preferences = preferences,
          onUpdatePrefs = { tr -> scope.launch { preferencesRepository.updatePreferences(tr) } },
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.SIMULATION -> {
        SimulationSettingsSubscreen(
          preferences = preferences,
          onUpdatePrefs = { tr -> scope.launch { preferencesRepository.updatePreferences(tr) } },
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.AI_TOOLS -> {
        AiToolsSettingsSubscreen(
          aiSettings = aiSettings,
          aiKeyVault = resolvedAiVault,
          aiPreferencesRepository = resolvedAiPrefsRepo,
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.PROJECTS -> {
        ProjectManagementSettingsSubscreen(
          preferences = preferences,
          projectsCount = projects.size,
          starredCount = projects.count { it.isFavorite },
          onUpdatePrefs = { tr -> scope.launch { preferencesRepository.updatePreferences(tr) } },
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.LEARNING -> {
        LearningSettingsSubscreen(
          preferences = preferences,
          progress = learningProgress,
          onUpdatePrefs = { tr -> scope.launch { preferencesRepository.updatePreferences(tr) } },
          onReplayOnboarding = onReplayOnboarding,
          onResetProgress = { scope.launch { preferencesRepository.updateLearningProgress { LearningProgress() } } },
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.STORAGE -> {
        StorageSettingsSubscreen(
          projects = projects,
          onRestoreStarters = { scope.launch { projectRepository.seedInitialProjectsIfEmpty() } },
          onExportBackup = {
            val latest = projects.firstOrNull()
            if (latest != null) {
              exportBackupLauncher.launch("${latest.name.replace(" ", "_")}_backup.voltlab.json")
            }
          },
          onClearAllProjects = { scope.launch { projectRepository.clearAllUserProjects() } },
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.SUPPORT -> {
        SupportSettingsSubscreen(
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }

      SettingsSubRoute.ABOUT -> {
        AboutSettingsSubscreen(
          autoCheckUpdatesEnabled = preferences.autoCheckUpdatesEnabled,
          onToggleAutoCheckUpdates = { enabled ->
            scope.launch { preferencesRepository.setAutoCheckUpdates(enabled) }
          },
          isCheckingForUpdate = isCheckingForUpdate,
          lastUpdateCheckResult = lastUpdateCheckResult,
          onCheckForUpdates = onCheckForUpdates,
          onReplayOnboarding = onReplayOnboarding,
          onBack = { currentRoute = SettingsSubRoute.HUB },
        )
      }
    }
  }
}

@Composable
internal fun LanguageDropdownSettingCard(
  activeLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  modifier: Modifier = Modifier,
  cardTag: String = "settings_language_btn",
) {
  VoltLabPanelCard(
    cornerRadius = 12.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    LanguageDropdownSettingRow(
      activeLanguage = activeLanguage,
      onSelectLanguage = onSelectLanguage,
      cardTag = cardTag,
    )
  }
}

@Composable
internal fun LanguageDropdownSettingRow(
  activeLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  modifier: Modifier = Modifier,
  cardTag: String = "settings_language_btn",
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var expanded by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 56.dp)
          .clickable { expanded = true }
          .padding(horizontal = 14.dp, vertical = 12.dp)
          .testTag(cardTag),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(tokens.accentSoftFill)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Rounded.Language,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(19.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(strings["settings_language"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Text(
          "${activeLanguage.flag}  ${activeLanguage.nativeName}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
        )
      }
      Icon(
        Icons.Rounded.KeyboardArrowDown,
        contentDescription = strings["settings_language_choose"],
        tint = tokens.textSecondary,
      )
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      containerColor = tokens.surfaceElevated,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, tokens.borderStrong),
      modifier = Modifier.widthIn(min = 240.dp).testTag("settings_language_menu"),
    ) {
      AppLanguage.entries.forEach { lang ->
        val isSelected = lang == activeLanguage
        DropdownMenuItem(
          text = {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(lang.flag, fontSize = 18.sp)
              Text(
                text = lang.nativeName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.textPrimary,
                modifier = Modifier.weight(1f),
              )
              if (isSelected) {
                Icon(
                  Icons.Rounded.Check,
                  contentDescription = strings["common_selected"],
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          },
          onClick = {
            expanded = false
            onSelectLanguage(lang)
          },
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .background(if (isSelected) tokens.accentSoftFill else Color.Transparent)
              .testTag("lang_option_${lang.assetSuffix}"),
        )
      }
    }
  }
}

@Composable
private fun SettingsCategoryRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 58.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(38.dp)
          .clip(RoundedCornerShape(9.dp))
          .background(tokens.accentSoftFill)
          .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), RoundedCornerShape(9.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Icon(
      Icons.AutoMirrored.Rounded.KeyboardArrowRight,
      contentDescription = LocalStrings.current.format("cd_open_item", title),
      tint = tokens.textSecondary,
    )
  }
}
