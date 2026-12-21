package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.catalog.ComponentCatalog
import com.example.catalog.GuidedLearningCatalog
import com.example.catalog.TroubleshootingCatalog
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.model.AccentPresets
import com.example.model.AnalysisMode
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.EditorPreferences
import com.example.model.FontScalePreset
import com.example.model.LearningLevel
import com.example.model.LearningProgress
import com.example.model.ThemeMode
import com.example.model.UiDensity
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.WireRoutingStyle
import com.example.ui.components.VoltLabColorWheelDialog
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabMetricTile
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.FontCatalog
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.adaptiveAccentFor
import com.example.ui.theme.contrastingContentColor
import com.example.ui.theme.toHexArgb
import com.example.update.UpdateCheckResult
import com.example.update.VoltLabLinks
import com.example.update.openExternalUrlSafely
import kotlin.math.roundToInt

@Composable
internal fun SettingsSubpageScaffold(
  title: String,
  subtitle: String,
  onBack: () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      VoltLabToolbarIconButton(
        icon = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = LocalStrings.current["settings_back_to_hub"],
        onClick = onBack,
        modifier = Modifier.testTag("settings_subpage_back_btn"),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.headlineMedium,
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    content()
    Spacer(Modifier.height(12.dp))
  }
}

@Composable
internal fun AppearanceSettingsSubscreen(
  preferences: EditorPreferences,
  onThemeMode: (ThemeMode) -> Unit,
  onSelectPreset: (String) -> Unit,
  onSetCustomAccent: (Long) -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  onUpdatePrefs: ((EditorPreferences) -> EditorPreferences) -> Unit,
  onOpenFontPicker: () -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeLanguage = LocalAppLanguage.current
  var showColorWheel by remember { mutableStateOf(false) }
  val activeFont = remember(preferences.fontFamilyId) { FontCatalog.find(preferences.fontFamilyId) }
  val activePreset = remember(preferences.accentPresetId) { AccentPresets.findById(preferences.accentPresetId) }
  val rawAccentColor =
    remember(preferences.customAccentHex, activePreset) {
      preferences.customAccentHex?.let { Color(it) } ?: Color(activePreset.primaryHex)
    }

  SettingsSubpageScaffold(
    title = strings["settings_app_title"],
    subtitle = strings["settings_app_subtitle"],
    onBack = onBack,
  ) {
    VoltLabSectionHeader(title = strings["settings_language_section"])
    LanguageDropdownSettingCard(
      activeLanguage = activeLanguage,
      onSelectLanguage = onSelectLanguage,
      cardTag = "appearance_language_btn",
    )

    VoltLabSectionHeader(title = strings["settings_theme_color_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(strings["settings_app_theme"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = ThemeMode.entries,
          selected = preferences.themeMode,
          labelProvider = { strings.themeMode(it) },
          tagProvider = { "appearance_theme_chip_${it.name}" },
          onSelect = onThemeMode,
        )

        HorizontalDivider(color = tokens.borderSubtle)

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.ColorLens, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(strings["settings_accent_presets"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
          }
          Text(
            text =
              if (preferences.customAccentHex != null) rawAccentColor.toHexArgb()
              else strings.accentPresetName(activePreset.id, activePreset.name),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        // Single horizontally scrollable row of presets + visual Color Wheel trigger
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
          modifier = Modifier.fillMaxWidth().testTag("accent_presets_row"),
        ) {
          item(key = "custom_wheel") {
            val isCustom = preferences.customAccentHex != null
            val rainbowBrush = remember {
              Brush.sweepGradient(
                listOf(
                  Color(0xFFFF3B30),
                  Color(0xFFFFCC00),
                  Color(0xFF34C759),
                  Color(0xFF00C7BE),
                  Color(0xFF007AFF),
                  Color(0xFFAF52DE),
                  Color(0xFFFF3B30),
                )
              )
            }
            Box(
              modifier =
                Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { showColorWheel = true }
                  .testTag("accent_custom_wheel_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Box(modifier = Modifier.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                  drawCircle(brush = rainbowBrush)
                  drawCircle(
                    color = tokens.surfaceCard,
                    radius = size.minDimension * 0.30f,
                  )
                  if (isCustom) {
                    drawCircle(
                      color = rawAccentColor,
                      radius = size.minDimension * 0.24f,
                    )
                  }
                  drawCircle(
                    color = if (isCustom) tokens.textPrimary else tokens.borderStrong,
                    radius = size.minDimension / 2f - 1.dp.toPx(),
                    style = Stroke(width = if (isCustom) 2.5.dp.toPx() else 1.dp.toPx()),
                  )
                }
                if (!isCustom) {
                  Icon(
                    Icons.Rounded.Palette,
                    contentDescription = strings["color_wheel_open_btn"],
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }

          items(AccentPresets.all, key = { it.id }) { preset ->
            val selected = preferences.customAccentHex == null && preferences.accentPresetId == preset.id
            val rawSwatch = Color(preset.primaryHex)
            val displaySwatch =
              if (preset.id == AccentPresets.Monochrome.id) {
                rawSwatch.adaptiveAccentFor(tokens.isLight)
              } else {
                rawSwatch
              }
            Box(
              modifier =
                Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { onSelectPreset(preset.id) }
                  .testTag("accent_preset_${preset.id}"),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(displaySwatch)
                    .border(
                      width = if (selected) 2.5.dp else 1.2.dp,
                      color = if (selected) tokens.textPrimary else tokens.borderStrong,
                      shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(
                    Icons.Rounded.Check,
                    contentDescription = strings.accentPresetName(preset.id, preset.name),
                    tint = displaySwatch.contrastingContentColor(),
                    modifier = Modifier.size(19.dp),
                  )
                }
              }
            }
          }
        }

        // Visual Custom Color Picker Launch Bar
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(tokens.surfaceMuted)
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
              .clickable { showColorWheel = true }
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("accent_open_wheel_btn"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(1.dp, tokens.borderStrong, CircleShape),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(strings["color_wheel_open_btn"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(
              strings.format(
                "color_wheel_active_hex",
                if (preferences.customAccentHex != null) rawAccentColor.toHexArgb() else MaterialTheme.colorScheme.primary.toHexArgb(),
              ),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
          Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = tokens.textSecondary)
        }

        HorizontalDivider(color = tokens.borderSubtle)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(strings["settings_default_vis_toggle_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
          VoltLabSegmentedControl(
            items = VisualizationMode.entries,
            selected = preferences.defaultVisualization,
            labelProvider = { strings.visModeLabel(it) },
            onSelect = { vm -> onUpdatePrefs { it.copy(defaultVisualization = vm) } },
          )
          Text(strings["settings_default_vis_toggle_sub"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
      }
    }

    VoltLabSectionHeader(title = strings["settings_typography_layout_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(tokens.surfaceMuted)
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenFontPicker)
              .padding(12.dp)
              .testTag("open_font_picker_btn"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.accentSoftFill)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(strings["settings_font_family"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text("${activeFont.name} (${strings.fontCategory(activeFont.category)})", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
          Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = tokens.textSecondary)
        }

        HorizontalDivider(color = tokens.borderSubtle)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(strings["settings_font_scale"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(preferences.fontScalePreset.summary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
          VoltLabSegmentedControl(
            items = FontScalePreset.entries,
            selected = preferences.fontScalePreset,
            labelProvider = { strings.fontScaleLabel(it) },
            tagProvider = { "font_scale_${it.name}" },
            onSelect = { preset -> onUpdatePrefs { it.copy(fontScalePreset = preset) } },
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(strings["settings_ui_density"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
          VoltLabSegmentedControl(
            items = UiDensity.entries,
            selected = preferences.uiDensity,
            labelProvider = { strings.uiDensityLabel(it) },
            onSelect = { d -> onUpdatePrefs { it.copy(uiDensity = d) } },
          )
          Text(strings.uiDensitySummary(preferences.uiDensity), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }

        HorizontalDivider(color = tokens.borderSubtle)

        SettingToggleRow(strings["settings_animations_title"], strings["settings_animations_sub"], preferences.animationsEnabled) { v ->
          onUpdatePrefs { it.copy(animationsEnabled = v) }
        }
      }
    }
  }

  if (showColorWheel) {
    VoltLabColorWheelDialog(
      initialColor = rawAccentColor,
      onDismissRequest = { showColorWheel = false },
      onConfirmColor = { argb ->
        onSetCustomAccent(argb)
        showColorWheel = false
      },
    )
  }
}

@Composable
internal fun EditorSettingsSubscreen(
  preferences: EditorPreferences,
  onUpdatePrefs: ((EditorPreferences) -> EditorPreferences) -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  SettingsSubpageScaffold(
    title = strings["settings_ed_title"],
    subtitle = strings["settings_ed_subtitle"],
    onBack = onBack,
  ) {
    VoltLabSectionHeader(title = strings["settings_ed_vis_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings["settings_ed_vis_default"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = VisualizationMode.entries,
          selected = preferences.defaultVisualization,
          labelProvider = { strings.visModeLabel(it) },
          onSelect = { vm -> onUpdatePrefs { it.copy(defaultVisualization = vm) } },
        )
        HorizontalDivider(color = tokens.borderSubtle)
        Text(strings["settings_ed_wire_default"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = WireRoutingStyle.entries,
          selected = preferences.wireRoutingStyle,
          labelProvider = { strings.wireRoutingLabel(it) },
          onSelect = { style -> onUpdatePrefs { it.copy(wireRoutingStyle = style) } },
        )
      }
    }

    VoltLabSectionHeader(title = strings["settings_ed_grid_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingToggleRow(strings["settings_ed_show_grid"], strings["settings_ed_show_grid_sub"], preferences.showGrid) { v ->
          onUpdatePrefs { it.copy(showGrid = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(strings["settings_ed_snap_grid"], strings["settings_ed_snap_grid_sub"], preferences.snapToGrid) { v ->
          onUpdatePrefs { it.copy(snapToGrid = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        Column {
          var gridSpacingDraft by remember(preferences.gridSpacingDp) { mutableFloatStateOf(preferences.gridSpacingDp) }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(strings["settings_ed_grid_spacing"], style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
            Text("${gridSpacingDraft.roundToInt()} dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
          Slider(
            value = gridSpacingDraft,
            onValueChange = { gridSpacingDraft = it },
            onValueChangeFinished = { onUpdatePrefs { it.copy(gridSpacingDp = gridSpacingDraft) } },
            valueRange = 16f..36f,
          )
        }
        Column {
          var defaultZoomDraft by remember(preferences.defaultZoom) { mutableFloatStateOf(preferences.defaultZoom) }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(strings["settings_ed_default_zoom"], style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
            Text("${(defaultZoomDraft * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
          Slider(
            value = defaultZoomDraft,
            onValueChange = { defaultZoomDraft = it },
            onValueChangeFinished = { onUpdatePrefs { it.copy(defaultZoom = defaultZoomDraft) } },
            valueRange = 0.6f..1.5f,
          )
        }
      }
    }

    VoltLabSectionHeader(title = strings["settings_ed_labels_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingToggleRow(strings["settings_ed_pin_labels"], strings["settings_ed_pin_labels_sub"], preferences.showPinLabels) { v ->
          onUpdatePrefs { it.copy(showPinLabels = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(strings["settings_ed_live_values"], strings["settings_ed_live_values_sub"], preferences.showLiveValues) { v ->
          onUpdatePrefs { it.copy(showLiveValues = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(strings["settings_ed_animate_current"], strings["settings_ed_animate_current_sub"], preferences.animateCurrentFlow) { v ->
          onUpdatePrefs { it.copy(animateCurrentFlow = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(strings["settings_ed_select_placed"], strings["settings_ed_select_placed_sub"], preferences.autoCenterOnInsert) { v ->
          onUpdatePrefs { it.copy(autoCenterOnInsert = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(strings["settings_ed_haptics"], strings["settings_ed_haptics_sub"], preferences.hapticFeedbackEnabled) { v ->
          onUpdatePrefs { it.copy(hapticFeedbackEnabled = v) }
        }
      }
    }
  }
}

@Composable
internal fun SimulationSettingsSubscreen(
  preferences: EditorPreferences,
  onUpdatePrefs: ((EditorPreferences) -> EditorPreferences) -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  SettingsSubpageScaffold(
    title = strings["settings_sim_title"],
    subtitle = strings["settings_sim_subtitle"],
    onBack = onBack,
  ) {
    VoltLabSectionHeader(title = strings["settings_sim_config_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(strings["settings_sim_mode"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = AnalysisMode.entries,
          selected = preferences.defaultAnalysisMode,
          labelProvider = { strings.analysisModeShortLabel(it) },
          onSelect = { m -> onUpdatePrefs { it.copy(defaultAnalysisMode = m) } },
        )

        Column {
          var simSpeedDraft by remember(preferences.defaultSimSpeed) { mutableFloatStateOf(preferences.defaultSimSpeed) }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(strings["settings_sim_speed"], style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
            Text("${UnitFormatter.formatNumber(simSpeedDraft.toDouble(), 2)}x", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
          Slider(
            value = simSpeedDraft,
            onValueChange = { simSpeedDraft = it },
            onValueChangeFinished = { onUpdatePrefs { it.copy(defaultSimSpeed = simSpeedDraft) } },
            valueRange = 0.25f..4.0f,
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(strings["settings_sim_dt"], style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("sim_dt_selector_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            listOf(
              1e-4 to strings["settings_sim_dt_fine"],
              5e-4 to strings["settings_sim_dt_default"],
              1e-3 to strings["settings_sim_dt_fast"],
              5e-3 to strings["settings_sim_dt_coarse"],
            ).forEach { (dt, label) ->
              VoltLabFilterChip(
                selected = kotlin.math.abs(preferences.defaultTimeStepSec - dt) < 1e-6,
                label = label,
                onClick = { onUpdatePrefs { it.copy(defaultTimeStepSec = dt) } },
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(strings["settings_sim_dur"], style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("sim_dur_selector_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            listOf(
              0.05 to UnitFormatter.formatSI(0.05, "s", 0),
              0.2 to UnitFormatter.formatSI(0.2, "s", 0),
              1.0 to UnitFormatter.formatSI(1.0, "s", 1),
              5.0 to UnitFormatter.formatSI(5.0, "s", 1),
            ).forEach { (dur, label) ->
              VoltLabFilterChip(
                selected = kotlin.math.abs(preferences.defaultDurationSec - dur) < 1e-4,
                label = label,
                onClick = { onUpdatePrefs { it.copy(defaultDurationSec = dur) } },
              )
            }
          }
          val estimatedSteps = kotlin.math.round(
            preferences.defaultDurationSec / preferences.defaultTimeStepSec.coerceAtLeast(1e-6)
          ).toLong().coerceAtLeast(1L)
          val highStepCount = estimatedSteps > 20_000L
          Text(
            text = strings.format("settings_sim_steps_preview", estimatedSteps.toString()),
            style = MaterialTheme.typography.labelSmall,
            color = if (highStepCount) WarningAmberColor else tokens.textSecondary,
          )
          if (highStepCount) {
            Text(
              text = strings["settings_sim_steps_high"],
              style = MaterialTheme.typography.bodySmall,
              color = WarningAmberColor,
            )
          }
        }
      }
    }

    VoltLabSectionHeader(title = strings["settings_sim_precision_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings["settings_sim_precision"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("sim_precision_selector_row"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          listOf(1, 2, 3).forEach { dec ->
            VoltLabFilterChip(
              selected = preferences.measurementDecimals == dec,
              label = if (dec == 1) strings["settings_decimal_one"] else strings.format("settings_decimal_many", dec),
              onClick = { onUpdatePrefs { it.copy(measurementDecimals = dec) } },
            )
          }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(
          strings["settings_sim_auto_dc"],
          strings["settings_sim_auto_dc_sub"],
          preferences.autoSimulateOnEdit,
        ) { v -> onUpdatePrefs { it.copy(autoSimulateOnEdit = v) } }
      }
    }
  }
}

@Composable
internal fun ProjectManagementSettingsSubscreen(
  preferences: EditorPreferences,
  projectsCount: Int,
  starredCount: Int,
  onUpdatePrefs: ((EditorPreferences) -> EditorPreferences) -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  SettingsSubpageScaffold(
    title = strings["settings_proj_title"],
    subtitle = strings["settings_proj_subtitle"],
    onBack = onBack,
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      VoltLabMetricTile(strings["settings_proj_metric_saved"], "$projectsCount", modifier = Modifier.weight(1f))
      VoltLabMetricTile(strings["settings_proj_metric_starred"], "$starredCount", modifier = Modifier.weight(1f))
      VoltLabMetricTile(strings["settings_proj_metric_format"], ".voltlab.json", modifier = Modifier.weight(1f))
    }

    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingToggleRow(strings["settings_proj_autosave"], strings["settings_proj_autosave_sub"], preferences.autoSaveEnabled) { v ->
          onUpdatePrefs { it.copy(autoSaveEnabled = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        Text(strings["settings_proj_layout"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = listOf(true, false),
          selected = preferences.defaultProjectGrid,
          labelProvider = { if (it) strings["settings_proj_grid_cards"] else strings["settings_proj_compact_list"] },
          onSelect = { isGrid -> onUpdatePrefs { it.copy(defaultProjectGrid = isGrid) } },
        )
        HorizontalDivider(color = tokens.borderSubtle)
        Text(strings["settings_proj_sort"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(tokens.surfaceMuted)
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp)),
        ) {
          ProjectSortOption.entries.forEachIndexed { idx, sortOpt ->
            val selected = preferences.defaultProjectSort == sortOpt.name
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .background(if (selected) tokens.accentSoftFill else Color.Transparent)
                  .clickable {
                    onUpdatePrefs { it.copy(defaultProjectSort = sortOpt.name) }
                  }
                  .padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.projectSortLabel(sortOpt.name),
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              }
            }
            if (idx < ProjectSortOption.entries.lastIndex) {
              HorizontalDivider(color = tokens.borderSubtle)
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun LearningSettingsSubscreen(
  preferences: EditorPreferences,
  progress: LearningProgress,
  onUpdatePrefs: ((EditorPreferences) -> EditorPreferences) -> Unit,
  onReplayOnboarding: () -> Unit,
  onResetProgress: () -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val totalLessons = GuidedLearningCatalog.allLessons.size
  val completedCount = progress.completedLessonIds.size
  var confirmReset by remember { mutableStateOf(false) }

  SettingsSubpageScaffold(
    title = strings["settings_learn_title"],
    subtitle = strings["settings_learn_subtitle"],
    onBack = onBack,
  ) {
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Text(strings["settings_learn_progress"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VoltLabMetricTile(strings["settings_learn_completed"], "$completedCount / $totalLessons", valueColor = SuccessGreenColor, modifier = Modifier.weight(1f))
          VoltLabMetricTile(strings["settings_learn_quizzes"], strings.format("settings_learn_quizzes_val", progress.quizScores.size), modifier = Modifier.weight(1f))
        }
        LearningLevel.entries.forEach { lvl ->
          val lessonsInLvl = GuidedLearningCatalog.lessonsForLevel(lvl)
          val doneInLvl = lessonsInLvl.count { progress.isLessonCompleted(it.id) }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(strings.learningLevelShort(lvl), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            Text("$doneInLvl / ${lessonsInLvl.size}", style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
          }
        }
      }
    }

    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingToggleRow(strings["settings_learn_hints"], strings["settings_learn_hints_sub"], preferences.showTutorialHints) { v ->
          onUpdatePrefs { it.copy(showTutorialHints = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        SettingToggleRow(strings["settings_learn_equations"], strings["settings_learn_equations_sub"], preferences.showEquationsInLessons) { v ->
          onUpdatePrefs { it.copy(showEquationsInLessons = v) }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        Text(strings["settings_learn_focus"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          LearningLevel.entries.forEach { lvl ->
            VoltLabFilterChip(
              selected = preferences.preferredLearningLevel == lvl.number,
              label = "L${lvl.number}",
              onClick = { onUpdatePrefs { it.copy(preferredLearningLevel = lvl.number) } },
            )
          }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        OutlinedButton(
          onClick = onReplayOnboarding,
          shape = RoundedCornerShape(9.dp),
          border = BorderStroke(1.dp, tokens.borderSubtle),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_replay_onboarding_btn"),
        ) {
          Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["settings_replay_onboarding"], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
          onClick = { confirmReset = true },
          shape = RoundedCornerShape(9.dp),
          border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["settings_learn_reset"], color = ErrorRedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  if (confirmReset) {
    VoltLabDialog(
      onDismissRequest = { confirmReset = false },
      title = strings["settings_learn_reset_confirm_title"],
      subtitle = strings["settings_learn_reset_confirm_sub"],
      buttons = {
        TextButton(onClick = { confirmReset = false }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            onResetProgress()
            confirmReset = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = ErrorRedColor.contrastingContentColor()),
          shape = RoundedCornerShape(9.dp),
        ) { Text(strings["common_reset"]) }
      },
    ) {}
  }
}

@Composable
internal fun StorageSettingsSubscreen(
  projects: List<CircuitProject>,
  onRestoreStarters: () -> Unit,
  onExportBackup: () -> Unit,
  onClearAllProjects: () -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var showClearConfirm by remember { mutableStateOf(false) }
  val totalParts = remember(projects) { projects.sumOf { it.components.size } }
  val totalWires = remember(projects) { projects.sumOf { it.wires.size } }
  val estKb = remember(projects) { ((projects.size * 2.4f) + totalParts * 0.25f).roundToInt() }

  SettingsSubpageScaffold(
    title = strings["settings_stor_title"],
    subtitle = strings["settings_stor_subtitle"],
    onBack = onBack,
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      VoltLabMetricTile(strings["settings_stor_metric_circuits"], "${projects.size}", modifier = Modifier.weight(1f))
      VoltLabMetricTile(strings["settings_stor_metric_parts"], "$totalParts / $totalWires", modifier = Modifier.weight(1f))
      VoltLabMetricTile(strings["settings_stor_metric_size"], "~$estKb KB", modifier = Modifier.weight(1f))
    }

    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onExportBackup,
          enabled = projects.isNotEmpty(),
          shape = RoundedCornerShape(9.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["settings_stor_export"], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
          onClick = onRestoreStarters,
          shape = RoundedCornerShape(9.dp),
          border = BorderStroke(1.dp, tokens.borderSubtle),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["settings_stor_restore"], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
          onClick = { showClearConfirm = true },
          shape = RoundedCornerShape(9.dp),
          border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["settings_stor_clear"], color = ErrorRedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  if (showClearConfirm) {
    VoltLabDialog(
      onDismissRequest = { showClearConfirm = false },
      title = strings["settings_stor_clear_confirm_title"],
      subtitle = strings["settings_stor_clear_confirm_sub"],
      buttons = {
        TextButton(onClick = { showClearConfirm = false }) { Text(strings["common_cancel"]) }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            onClearAllProjects()
            showClearConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = ErrorRedColor.contrastingContentColor()),
          shape = RoundedCornerShape(9.dp),
        ) { Text(strings["settings_stor_clear_confirm_btn"]) }
      },
    ) {}
  }
}

@Composable
internal fun SupportSettingsSubscreen(
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val context = LocalContext.current
  var launchError by remember { mutableStateOf<String?>(null) }

  fun launchUrl(url: String) {
    val ok = openExternalUrlSafely(context, url)
    launchError = if (ok) null else strings["support_browser_unavailable"]
  }

  SettingsSubpageScaffold(
    title = strings["support_title"],
    subtitle = strings["support_subtitle"],
    onBack = onBack,
  ) {
    launchError?.let { errMsg ->
      Surface(
        color = ErrorRedColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = errMsg,
          style = MaterialTheme.typography.bodySmall,
          color = ErrorRedColor,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    VoltLabSectionHeader(title = strings["support_section_repo"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.fillMaxWidth()) {
        SupportLinkRow(
          icon = Icons.Rounded.StarOutline,
          title = strings["support_repo_title"],
          subtitle = strings["support_repo_sub"],
          badge = "GitHub",
          tag = "support_link_repo",
          onClick = { launchUrl(VoltLabLinks.REPO_URL) },
        )
        HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
        SupportLinkRow(
          icon = Icons.Rounded.PersonOutline,
          title = strings["support_dev_github_title"],
          subtitle = strings["support_dev_github_sub"],
          badge = "@JuggyBob",
          tag = "support_link_dev_github",
          onClick = { launchUrl(VoltLabLinks.DEVELOPER_GITHUB_URL) },
        )
      }
    }

    VoltLabSectionHeader(title = strings["support_section_youtube"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.fillMaxWidth()) {
        SupportLinkRow(
          icon = Icons.Rounded.PlayCircleOutline,
          title = strings["support_yt_bob_title"],
          subtitle = strings["support_yt_bob_sub"],
          badge = "YouTube",
          tag = "support_link_yt_juggybob",
          onClick = { launchUrl(VoltLabLinks.YOUTUBE_JUGGYBOB_URL) },
        )
        HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(start = 64.dp))
        SupportLinkRow(
          icon = Icons.Rounded.Code,
          title = strings["support_yt_code_title"],
          subtitle = strings["support_yt_code_sub"],
          badge = "YouTube",
          tag = "support_link_yt_juggycode",
          onClick = { launchUrl(VoltLabLinks.YOUTUBE_JUGGYCODE_URL) },
        )
      }
    }
  }
}

@Composable
private fun SupportLinkRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badge: String,
  tag: String,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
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
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = tokens.surfaceMuted,
          border = BorderStroke(1.dp, tokens.borderSubtle),
        ) {
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
    }
    Icon(
      Icons.AutoMirrored.Rounded.OpenInNew,
      contentDescription = title,
      tint = tokens.textSecondary,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
internal fun AboutSettingsSubscreen(
  autoCheckUpdatesEnabled: Boolean = true,
  onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
  isCheckingForUpdate: Boolean = false,
  lastUpdateCheckResult: UpdateCheckResult? = null,
  onCheckForUpdates: () -> Unit = {},
  onReplayOnboarding: () -> Unit,
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  SettingsSubpageScaffold(
    title = strings["settings_about_title"],
    subtitle = strings["settings_about_subtitle"],
    onBack = onBack,
  ) {
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(
            modifier =
              Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.accentSoftFill)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
          }
          Column {
            Text(strings["settings_about_studio"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
            Text(
              text = strings.format("settings_about_version_fmt", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        HorizontalDivider(color = tokens.borderSubtle)
        InfoRow(strings["settings_about_engine_label"], strings["settings_about_engine_detail"])
        InfoRow(strings["settings_about_library_label"], strings.format("settings_about_library_detail", ComponentCatalog.all.size))
        InfoRow(strings["settings_about_curriculum_label"], strings.format("settings_about_curriculum_detail", GuidedLearningCatalog.allLessons.size))
        InfoRow(strings["settings_about_trouble_label"], strings.format("settings_about_trouble_detail", TroubleshootingCatalog.all.size))
        InfoRow(strings["settings_about_typography_label"], strings.format("settings_about_typography_detail", FontCatalog.all.size))
        InfoRow(strings["settings_about_stack_label"], strings["settings_about_stack_detail"])
        HorizontalDivider(color = tokens.borderSubtle)
        OutlinedButton(
          onClick = onReplayOnboarding,
          shape = RoundedCornerShape(9.dp),
          border = BorderStroke(1.dp, tokens.borderSubtle),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("about_replay_onboarding_btn"),
        ) {
          Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["settings_revisit_tour"], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }

    VoltLabSectionHeader(title = strings["update_settings_section"])
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingToggleRow(
          label = strings["update_auto_check_title"],
          subtitle = strings["update_auto_check_sub"],
          checked = autoCheckUpdatesEnabled,
          onCheckedChange = onToggleAutoCheckUpdates,
        )
        HorizontalDivider(color = tokens.borderSubtle)
        Button(
          onClick = onCheckForUpdates,
          enabled = !isCheckingForUpdate,
          shape = RoundedCornerShape(9.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("about_check_updates_btn"),
        ) {
          if (isCheckingForUpdate) {
            CircularProgressIndicator(
              modifier = Modifier.size(17.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
            Text(strings["update_checking_btn"], maxLines = 1, overflow = TextOverflow.Ellipsis)
          } else {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings["update_check_btn"], maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        if (lastUpdateCheckResult != null) {
          val (statusText, statusColor) =
            when (lastUpdateCheckResult) {
              is UpdateCheckResult.UpToDate ->
                strings.format("update_status_uptodate", lastUpdateCheckResult.currentVersion) to SuccessGreenColor
              is UpdateCheckResult.UpdateAvailable ->
                strings.format("update_status_available", lastUpdateCheckResult.update.normalizedVersion) to MaterialTheme.colorScheme.primary
              UpdateCheckResult.NoPublishedReleases ->
                strings["update_status_no_releases"] to tokens.textSecondary
              UpdateCheckResult.RateLimited ->
                strings["update_status_rate_limited"] to WarningAmberColor
              is UpdateCheckResult.NetworkError ->
                strings["update_status_network_error"] to WarningAmberColor
              is UpdateCheckResult.InvalidResponse ->
                strings["update_status_invalid_response"] to WarningAmberColor
            }
          Surface(
            color = statusColor.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("about_update_status_banner"),
          ) {
            Text(
              text = statusText,
              style = MaterialTheme.typography.bodySmall,
              color = if (statusColor == tokens.textSecondary) tokens.textSecondary else statusColor,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun InfoRow(label: String, detail: String) {
  val tokens = VoltLabThemeTokens.current
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
    Text(detail, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
  }
}

@Composable
private fun SettingToggleRow(
  label: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(label, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
