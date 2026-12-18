package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccentPresets
import com.example.model.AnalysisMode
import com.example.model.CustomComponentDefinition
import com.example.model.EditorPreferences
import com.example.model.FontScalePreset
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.LearningProgress
import com.example.model.ThemeMode
import com.example.model.UiDensity
import com.example.model.VisualizationMode
import com.example.model.WireRoutingStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.voltLabDataStore by preferencesDataStore(name = "voltlab_prefs")

class PreferencesRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_PRESET = stringPreferencesKey("accent_preset_id")
    val CUSTOM_ACCENT_HEX = longPreferencesKey("custom_accent_hex")
    val HAS_CUSTOM_ACCENT = booleanPreferencesKey("has_custom_accent")
    val FONT_FAMILY_ID = stringPreferencesKey("font_family_id")
    val FONT_SCALE = stringPreferencesKey("font_scale_preset")
    val UI_DENSITY = stringPreferencesKey("ui_density")
    val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")

    val DEFAULT_VIS = stringPreferencesKey("default_visualization")
    val SHOW_GRID = booleanPreferencesKey("show_grid")
    val SNAP_TO_GRID = booleanPreferencesKey("snap_to_grid")
    val GRID_SPACING = floatPreferencesKey("grid_spacing_dp")
    val SHOW_PIN_LABELS = booleanPreferencesKey("show_pin_labels")
    val SHOW_LIVE_VALUES = booleanPreferencesKey("show_live_values")
    val ANIMATE_CURRENT = booleanPreferencesKey("animate_current_flow")
    val HAPTICS = booleanPreferencesKey("haptic_feedback")
    val AUTO_SAVE = booleanPreferencesKey("auto_save")
    val WIRE_ROUTING = stringPreferencesKey("wire_routing_style")
    val DEFAULT_ZOOM = floatPreferencesKey("default_zoom")
    val AUTO_CENTER_INSERT = booleanPreferencesKey("auto_center_on_insert")

    val DEFAULT_ANALYSIS_MODE = stringPreferencesKey("default_analysis_mode")
    val DEFAULT_DT = doublePreferencesKey("default_dt_sec")
    val DEFAULT_DURATION = doublePreferencesKey("default_duration_sec")
    val DEFAULT_SIM_SPEED = floatPreferencesKey("default_sim_speed")
    val MEASUREMENT_DECIMALS = intPreferencesKey("measurement_decimals")
    val AUTO_SIM_ON_EDIT = booleanPreferencesKey("auto_simulate_on_edit")

    val DEFAULT_PROJECT_GRID = booleanPreferencesKey("default_project_grid")
    val DEFAULT_PROJECT_SORT = stringPreferencesKey("default_project_sort")

    val SHOW_TUTORIAL_HINTS = booleanPreferencesKey("show_tutorial_hints")
    val SHOW_EQUATIONS = booleanPreferencesKey("show_equations_in_lessons")
    val PREFERRED_LEVEL = intPreferencesKey("preferred_learning_level")

    val RECOVERY_JSON = stringPreferencesKey("recovery_project_json")
    val LEARNING_PROGRESS_JSON = stringPreferencesKey("learning_progress_json")

    val FAVORITE_COMPONENTS_JSON = stringPreferencesKey("favorite_components_json")
    val RECENT_COMPONENTS_JSON = stringPreferencesKey("recent_components_json")
    val CUSTOM_COMPONENTS_JSON = stringPreferencesKey("custom_components_json")
    val HIERARCHICAL_SUBCIRCUITS_JSON = stringPreferencesKey("hierarchical_subcircuits_json")
    val TROUBLE_SOLVED_JSON = stringPreferencesKey("trouble_solved_json")
    val TROUBLE_ATTEMPTS_JSON = stringPreferencesKey("trouble_attempts_json")
    val TROUBLE_HINTS_JSON = stringPreferencesKey("trouble_hints_json")
    val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
    val APP_LANGUAGE_CODE = stringPreferencesKey("app_language_code")
    val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    val SUPPRESSED_UPDATE_VERSIONS = stringPreferencesKey("suppressed_update_versions_json")
    val CUSTOM_LAB_DIFFICULTY = stringPreferencesKey("custom_lab_difficulty")
    val CUSTOM_LAB_KNOWLEDGE = stringPreferencesKey("custom_lab_knowledge_level")
  }

  private fun decodePrefs(prefs: Preferences): EditorPreferences {
    val theme =
      prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
        ?: ThemeMode.DARK
    val vis =
      prefs[Keys.DEFAULT_VIS]?.let { runCatching { VisualizationMode.valueOf(it) }.getOrNull() }
        ?: VisualizationMode.SCHEMATIC
    val fontScale =
      prefs[Keys.FONT_SCALE]?.let { runCatching { FontScalePreset.valueOf(it) }.getOrNull() }
        ?: FontScalePreset.STANDARD
    val uiDensity =
      prefs[Keys.UI_DENSITY]?.let { runCatching { UiDensity.valueOf(it) }.getOrNull() }
        ?: UiDensity.COMFORTABLE
    val wireRouting =
      prefs[Keys.WIRE_ROUTING]?.let { runCatching { WireRoutingStyle.valueOf(it) }.getOrNull() }
        ?: WireRoutingStyle.ORTHOGONAL
    val analysisMode =
      prefs[Keys.DEFAULT_ANALYSIS_MODE]?.let { runCatching { AnalysisMode.valueOf(it) }.getOrNull() }
        ?: AnalysisMode.TRANSIENT
    val hasCustom = prefs[Keys.HAS_CUSTOM_ACCENT] ?: false

    return EditorPreferences(
      themeMode = theme,
      accentPresetId = prefs[Keys.ACCENT_PRESET] ?: AccentPresets.Monochrome.id,
      customAccentHex = if (hasCustom) prefs[Keys.CUSTOM_ACCENT_HEX] else null,
      fontFamilyId = prefs[Keys.FONT_FAMILY_ID] ?: "plus_jakarta_sans",
      fontScalePreset = fontScale,
      uiDensity = uiDensity,
      animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
      defaultVisualization = vis,
      showGrid = prefs[Keys.SHOW_GRID] ?: true,
      snapToGrid = prefs[Keys.SNAP_TO_GRID] ?: true,
      gridSpacingDp = (prefs[Keys.GRID_SPACING]?.takeIf { it.isFinite() } ?: 24f).coerceIn(12f, 64f),
      showPinLabels = prefs[Keys.SHOW_PIN_LABELS] ?: true,
      showLiveValues = prefs[Keys.SHOW_LIVE_VALUES] ?: true,
      animateCurrentFlow = prefs[Keys.ANIMATE_CURRENT] ?: true,
      hapticFeedbackEnabled = prefs[Keys.HAPTICS] ?: true,
      autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
      wireRoutingStyle = wireRouting,
      defaultZoom = (prefs[Keys.DEFAULT_ZOOM]?.takeIf { it.isFinite() } ?: 1.0f).coerceIn(0.4f, 2.0f),
      autoCenterOnInsert = prefs[Keys.AUTO_CENTER_INSERT] ?: true,
      defaultAnalysisMode = analysisMode,
      defaultTimeStepSec = (prefs[Keys.DEFAULT_DT]?.takeIf { it.isFinite() } ?: 0.0005).coerceIn(1e-6, 0.05),
      defaultDurationSec = (prefs[Keys.DEFAULT_DURATION]?.takeIf { it.isFinite() } ?: 0.2).coerceIn(0.001, 60.0),
      defaultSimSpeed = (prefs[Keys.DEFAULT_SIM_SPEED]?.takeIf { it.isFinite() } ?: 1.0f).coerceIn(0.25f, 5.0f),
      measurementDecimals = (prefs[Keys.MEASUREMENT_DECIMALS] ?: 2).coerceIn(1, 5),
      autoSimulateOnEdit = prefs[Keys.AUTO_SIM_ON_EDIT] ?: false,
      defaultProjectGrid = prefs[Keys.DEFAULT_PROJECT_GRID] ?: true,
      defaultProjectSort = prefs[Keys.DEFAULT_PROJECT_SORT] ?: "MODIFIED",
      showTutorialHints = prefs[Keys.SHOW_TUTORIAL_HINTS] ?: true,
      showEquationsInLessons = prefs[Keys.SHOW_EQUATIONS] ?: true,
      preferredLearningLevel = (prefs[Keys.PREFERRED_LEVEL] ?: 1).coerceIn(1, 5),
      favoriteComponentIds =
        prefs[Keys.FAVORITE_COMPONENTS_JSON]?.let { raw ->
          runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
        } ?: emptySet(),
      recentComponentIds =
        prefs[Keys.RECENT_COMPONENTS_JSON]?.let { raw ->
          runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
        } ?: emptyList(),
      customComponents =
        prefs[Keys.CUSTOM_COMPONENTS_JSON]?.let { raw ->
          runCatching { json.decodeFromString<List<CustomComponentDefinition>>(raw) }.getOrNull()
        } ?: emptyList(),
      hierarchicalSubcircuits =
        prefs[Keys.HIERARCHICAL_SUBCIRCUITS_JSON]?.let { raw ->
          runCatching { json.decodeFromString<List<HierarchicalSubcircuitDef>>(raw) }.getOrNull()
        } ?: emptyList(),
      troubleSolvedIds =
        prefs[Keys.TROUBLE_SOLVED_JSON]?.let { raw ->
          runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
        } ?: emptySet(),
      troubleAttempts =
        prefs[Keys.TROUBLE_ATTEMPTS_JSON]?.let { raw ->
          runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrNull()
        } ?: emptyMap(),
      troubleHintsUsed =
        prefs[Keys.TROUBLE_HINTS_JSON]?.let { raw ->
          runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrNull()
        } ?: emptyMap(),
      hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
      languageCode = prefs[Keys.APP_LANGUAGE_CODE]?.takeIf { it.isNotBlank() },
      autoCheckUpdatesEnabled = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
      suppressedUpdateVersions =
        prefs[Keys.SUPPRESSED_UPDATE_VERSIONS]?.let { raw ->
          runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
        } ?: emptySet(),
      customLabDifficulty = prefs[Keys.CUSTOM_LAB_DIFFICULTY] ?: "INTERMEDIATE",
      customLabKnowledgeLevel = prefs[Keys.CUSTOM_LAB_KNOWLEDGE] ?: "BASIC",
    )
  }

  private val safeData: Flow<Preferences> =
    context.voltLabDataStore.data.catch { e ->
      if (e is IOException) emit(emptyPreferences()) else throw e
    }

  val preferences: Flow<EditorPreferences> =
    safeData.map { decodePrefs(it) }

  val preferencesOrNull: Flow<EditorPreferences?> =
    safeData.map { decodePrefs(it) }

  val recoveryJson: Flow<String?> =
    safeData.map { prefs ->
      prefs[Keys.RECOVERY_JSON]?.takeIf { it.isNotBlank() }
    }

  val learningProgress: Flow<LearningProgress> =
    safeData.map { prefs ->
      val raw = prefs[Keys.LEARNING_PROGRESS_JSON]
      if (raw.isNullOrBlank()) LearningProgress()
      else runCatching { json.decodeFromString<LearningProgress>(raw) }.getOrDefault(LearningProgress())
    }

  suspend fun updateThemeMode(mode: ThemeMode) {
    context.voltLabDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun selectAccentPreset(presetId: String) {
    context.voltLabDataStore.edit {
      it[Keys.ACCENT_PRESET] = presetId
      it[Keys.HAS_CUSTOM_ACCENT] = false
    }
  }

  suspend fun setCustomAccentHex(argb: Long) {
    context.voltLabDataStore.edit {
      it[Keys.CUSTOM_ACCENT_HEX] = argb
      it[Keys.HAS_CUSTOM_ACCENT] = true
    }
  }

  suspend fun setOnboardingCompleted(completed: Boolean) {
    context.voltLabDataStore.edit {
      it[Keys.HAS_COMPLETED_ONBOARDING] = completed
    }
  }

  suspend fun updateLanguage(code: String?) {
    context.voltLabDataStore.edit {
      if (code.isNullOrBlank()) it.remove(Keys.APP_LANGUAGE_CODE)
      else it[Keys.APP_LANGUAGE_CODE] = code
    }
  }

  suspend fun setAutoCheckUpdates(enabled: Boolean) {
    context.voltLabDataStore.edit {
      it[Keys.AUTO_CHECK_UPDATES] = enabled
    }
  }

  suspend fun suppressUpdateVersion(versionTag: String) {
    val clean = versionTag.trim().removePrefix("v").removePrefix("V")
    if (clean.isBlank()) return
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.SUPPRESSED_UPDATE_VERSIONS]?.let {
          runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
        } ?: emptySet()
      prefs[Keys.SUPPRESSED_UPDATE_VERSIONS] = json.encodeToString(current + clean)
    }
  }

  suspend fun updatePreferences(transform: (EditorPreferences) -> EditorPreferences) {
    context.voltLabDataStore.edit { prefs ->
      val next = transform(decodePrefs(prefs))
      prefs[Keys.THEME_MODE] = next.themeMode.name
      prefs[Keys.ACCENT_PRESET] = next.accentPresetId
      prefs[Keys.HAS_CUSTOM_ACCENT] = next.customAccentHex != null
      if (next.customAccentHex != null) prefs[Keys.CUSTOM_ACCENT_HEX] = next.customAccentHex
      else prefs.remove(Keys.CUSTOM_ACCENT_HEX)
      prefs[Keys.FONT_FAMILY_ID] = next.fontFamilyId
      prefs[Keys.FONT_SCALE] = next.fontScalePreset.name
      prefs[Keys.UI_DENSITY] = next.uiDensity.name
      prefs[Keys.ANIMATIONS_ENABLED] = next.animationsEnabled
      prefs[Keys.DEFAULT_VIS] = next.defaultVisualization.name
      prefs[Keys.SHOW_GRID] = next.showGrid
      prefs[Keys.SNAP_TO_GRID] = next.snapToGrid
      prefs[Keys.GRID_SPACING] = next.gridSpacingDp.takeIf { it.isFinite() }?.coerceIn(12f, 64f) ?: 24f
      prefs[Keys.SHOW_PIN_LABELS] = next.showPinLabels
      prefs[Keys.SHOW_LIVE_VALUES] = next.showLiveValues
      prefs[Keys.ANIMATE_CURRENT] = next.animateCurrentFlow
      prefs[Keys.HAPTICS] = next.hapticFeedbackEnabled
      prefs[Keys.AUTO_SAVE] = next.autoSaveEnabled
      prefs[Keys.WIRE_ROUTING] = next.wireRoutingStyle.name
      prefs[Keys.DEFAULT_ZOOM] = next.defaultZoom.takeIf { it.isFinite() }?.coerceIn(0.4f, 2.0f) ?: 1.0f
      prefs[Keys.AUTO_CENTER_INSERT] = next.autoCenterOnInsert
      prefs[Keys.DEFAULT_ANALYSIS_MODE] = next.defaultAnalysisMode.name
      prefs[Keys.DEFAULT_DT] = next.defaultTimeStepSec.takeIf { it.isFinite() }?.coerceIn(1e-6, 0.05) ?: 0.0005
      prefs[Keys.DEFAULT_DURATION] = next.defaultDurationSec.takeIf { it.isFinite() }?.coerceIn(0.001, 60.0) ?: 0.2
      prefs[Keys.DEFAULT_SIM_SPEED] = next.defaultSimSpeed.takeIf { it.isFinite() }?.coerceIn(0.25f, 5.0f) ?: 1.0f
      prefs[Keys.MEASUREMENT_DECIMALS] = next.measurementDecimals.coerceIn(1, 5)
      prefs[Keys.AUTO_SIM_ON_EDIT] = next.autoSimulateOnEdit
      prefs[Keys.DEFAULT_PROJECT_GRID] = next.defaultProjectGrid
      prefs[Keys.DEFAULT_PROJECT_SORT] = next.defaultProjectSort
      prefs[Keys.SHOW_TUTORIAL_HINTS] = next.showTutorialHints
      prefs[Keys.SHOW_EQUATIONS] = next.showEquationsInLessons
      prefs[Keys.PREFERRED_LEVEL] = next.preferredLearningLevel.coerceIn(1, 5)
      prefs[Keys.FAVORITE_COMPONENTS_JSON] = json.encodeToString(next.favoriteComponentIds)
      prefs[Keys.RECENT_COMPONENTS_JSON] = json.encodeToString(next.recentComponentIds)
      prefs[Keys.CUSTOM_COMPONENTS_JSON] = json.encodeToString(next.customComponents)
      prefs[Keys.HIERARCHICAL_SUBCIRCUITS_JSON] = json.encodeToString(next.hierarchicalSubcircuits)
      prefs[Keys.TROUBLE_SOLVED_JSON] = json.encodeToString(next.troubleSolvedIds)
      prefs[Keys.TROUBLE_ATTEMPTS_JSON] = json.encodeToString(next.troubleAttempts)
      prefs[Keys.TROUBLE_HINTS_JSON] = json.encodeToString(next.troubleHintsUsed)
      prefs[Keys.HAS_COMPLETED_ONBOARDING] = next.hasCompletedOnboarding
      if (next.languageCode.isNullOrBlank()) prefs.remove(Keys.APP_LANGUAGE_CODE)
      else prefs[Keys.APP_LANGUAGE_CODE] = next.languageCode
      prefs[Keys.AUTO_CHECK_UPDATES] = next.autoCheckUpdatesEnabled
      prefs[Keys.SUPPRESSED_UPDATE_VERSIONS] = json.encodeToString(next.suppressedUpdateVersions)
      prefs[Keys.CUSTOM_LAB_DIFFICULTY] = next.customLabDifficulty
      prefs[Keys.CUSTOM_LAB_KNOWLEDGE] = next.customLabKnowledgeLevel
    }
  }

  suspend fun updateLearningProgress(transform: (LearningProgress) -> LearningProgress) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.LEARNING_PROGRESS_JSON]
          ?.takeIf { it.isNotBlank() }
          ?.let { runCatching { json.decodeFromString<LearningProgress>(it) }.getOrNull() }
          ?: LearningProgress()
      val next = transform(current)
      prefs[Keys.LEARNING_PROGRESS_JSON] = json.encodeToString(next)
    }
  }

  suspend fun saveRecoverySnapshot(jsonStr: String?) {
    context.voltLabDataStore.edit {
      if (jsonStr == null) it.remove(Keys.RECOVERY_JSON)
      else it[Keys.RECOVERY_JSON] = jsonStr
    }
  }

  suspend fun toggleFavoriteComponent(typeId: String) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.FAVORITE_COMPONENTS_JSON]?.let {
          runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
        } ?: emptySet()
      val next = if (typeId in current) current - typeId else current + typeId
      prefs[Keys.FAVORITE_COMPONENTS_JSON] = json.encodeToString(next)
    }
  }

  suspend fun recordRecentComponent(typeId: String) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.RECENT_COMPONENTS_JSON]?.let {
          runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()
      val next = (listOf(typeId) + current.filterNot { it == typeId }).take(10)
      prefs[Keys.RECENT_COMPONENTS_JSON] = json.encodeToString(next)
    }
  }

  suspend fun saveCustomComponent(def: CustomComponentDefinition) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.CUSTOM_COMPONENTS_JSON]?.let {
          runCatching { json.decodeFromString<List<CustomComponentDefinition>>(it) }.getOrNull()
        } ?: emptyList()
      val next = current.filterNot { it.id == def.id } + def
      prefs[Keys.CUSTOM_COMPONENTS_JSON] = json.encodeToString(next)
    }
  }

  suspend fun deleteCustomComponent(id: String) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.CUSTOM_COMPONENTS_JSON]?.let {
          runCatching { json.decodeFromString<List<CustomComponentDefinition>>(it) }.getOrNull()
        } ?: emptyList()
      prefs[Keys.CUSTOM_COMPONENTS_JSON] = json.encodeToString(current.filterNot { it.id == id })
    }
  }

  suspend fun saveHierarchicalSubcircuit(def: HierarchicalSubcircuitDef) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.HIERARCHICAL_SUBCIRCUITS_JSON]?.let {
          runCatching { json.decodeFromString<List<HierarchicalSubcircuitDef>>(it) }.getOrNull()
        } ?: emptyList()
      val next = current.filterNot { it.id == def.id } + def
      prefs[Keys.HIERARCHICAL_SUBCIRCUITS_JSON] = json.encodeToString(next)
    }
  }

  suspend fun deleteHierarchicalSubcircuit(id: String) {
    context.voltLabDataStore.edit { prefs ->
      val current =
        prefs[Keys.HIERARCHICAL_SUBCIRCUITS_JSON]?.let {
          runCatching { json.decodeFromString<List<HierarchicalSubcircuitDef>>(it) }.getOrNull()
        } ?: emptyList()
      prefs[Keys.HIERARCHICAL_SUBCIRCUITS_JSON] = json.encodeToString(current.filterNot { it.id == id })
    }
  }

  suspend fun recordTroubleProgress(challengeId: String, solved: Boolean, hintsUsed: Int) {
    context.voltLabDataStore.edit { prefs ->
      val solvedSet =
        prefs[Keys.TROUBLE_SOLVED_JSON]?.let {
          runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
        } ?: emptySet()
      val attempts =
        prefs[Keys.TROUBLE_ATTEMPTS_JSON]?.let {
          runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
        }?.toMutableMap() ?: mutableMapOf()
      val hints =
        prefs[Keys.TROUBLE_HINTS_JSON]?.let {
          runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
        }?.toMutableMap() ?: mutableMapOf()

      attempts[challengeId] = (attempts[challengeId] ?: 0) + 1
      hints[challengeId] = maxOf(hints[challengeId] ?: 0, hintsUsed)
      val nextSolved = if (solved) solvedSet + challengeId else solvedSet

      prefs[Keys.TROUBLE_ATTEMPTS_JSON] = json.encodeToString(attempts)
      prefs[Keys.TROUBLE_HINTS_JSON] = json.encodeToString(hints)
      prefs[Keys.TROUBLE_SOLVED_JSON] = json.encodeToString(nextSolved)
    }
  }
}
