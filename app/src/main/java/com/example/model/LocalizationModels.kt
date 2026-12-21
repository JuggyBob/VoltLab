package com.example.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguage(
  val code: String,
  val assetSuffix: String,
  val flag: String,
  val nativeName: String,
  val locale: Locale,
  val isCjk: Boolean = false,
) {
  IT("it", "it", "🇮🇹", "Italiano", Locale.ITALIAN, false),
  EN("en", "en", "🇬🇧", "English", Locale.ENGLISH, false),
  RU("ru", "ru", "🇷🇺", "Русский", Locale.forLanguageTag("ru"), false),
  FR("fr", "fr", "🇫🇷", "Français", Locale.FRENCH, false),
  DE("de", "de", "🇩🇪", "Deutsch", Locale.GERMAN, false),
  PT_BR("pt-BR", "pt_br", "🇧🇷", "Português (Brasil)", Locale.forLanguageTag("pt-BR"), false),
  JA("ja", "ja", "🇯🇵", "日本語", Locale.JAPANESE, true),
  ZH_CN("zh-CN", "zh_cn", "🇨🇳", "简体中文", Locale.SIMPLIFIED_CHINESE, true),
  ;

  companion object {
    fun fromCode(code: String?): AppLanguage? {
      if (code.isNullOrBlank()) return null
      val norm = code.trim().replace('_', '-').lowercase(Locale.US)
      return when (norm) {
        "it", "it-it" -> IT
        "en", "en-us", "en-gb" -> EN
        "ru", "ru-ru" -> RU
        "fr", "fr-fr", "fr-ca" -> FR
        "de", "de-de", "de-at", "de-ch" -> DE
        "pt", "pt-br", "pt-pt" -> PT_BR
        "ja", "ja-jp" -> JA
        "zh", "zh-cn", "zh-hans", "zh-hans-cn", "zh-sg" -> ZH_CN
        else -> entries.firstOrNull { it.code.equals(code, ignoreCase = true) }
      }
    }

    fun fromSystemLocale(locale: Locale = Locale.getDefault()): AppLanguage {
      val lang = locale.language.lowercase(Locale.US)
      val country = locale.country.uppercase(Locale.US)
      val script = locale.script
      return when (lang) {
        "it" -> IT
        "en" -> EN
        "ru" -> RU
        "fr" -> FR
        "de" -> DE
        "pt" -> PT_BR
        "ja" -> JA
        "zh" -> {
          if (script.equals("Hant", ignoreCase = true) || country in setOf("TW", "HK", "MO")) {
            EN
          } else {
            ZH_CN
          }
        }
        else -> EN
      }
    }
  }
}

@Serializable
data class ComponentParamTranslation(
  val label: String,
  val helperText: String = "",
)

@Serializable
data class FormulaEntryTranslation(
  val title: String,
  val formula: String? = null,
  val explanation: String,
)

@Serializable
data class EducationalInfoTranslation(
  val purpose: String,
  val operatingPrinciple: String,
  val characteristics: List<String> = emptyList(),
  val applications: List<String> = emptyList(),
  val advantagesAndLimitations: String = "",
  val equations: List<FormulaEntryTranslation> = emptyList(),
  val practicalExample: String = "",
  val datasheetReference: String = "",
)

@Serializable
data class ComponentTranslation(
  val name: String,
  val summary: String,
  val params: Map<String, ComponentParamTranslation> = emptyMap(),
  val educationalInfo: EducationalInfoTranslation,
)

@Serializable
data class LessonStepTranslation(
  val title: String,
  val instruction: String,
  val hint: String,
  val verificationPrompt: String = "",
)

@Serializable
data class QuizQuestionTranslation(
  val prompt: String,
  val options: List<String>,
  val explanation: String,
)

@Serializable
data class LessonTranslation(
  val title: String,
  val summary: String,
  val objectives: List<String> = emptyList(),
  val introduction: String = "",
  val theory: String = "",
  val equations: List<FormulaEntryTranslation> = emptyList(),
  val steps: List<LessonStepTranslation> = emptyList(),
  val experimentPrompts: List<String> = emptyList(),
  val quizQuestions: List<QuizQuestionTranslation> = emptyList(),
  val conclusion: String = "",
)

@Serializable
data class ChallengeTranslation(
  val title: String,
  val category: String,
  val symptomSummary: String,
  val expectedBehavior: String,
  val hints: List<String> = emptyList(),
  val diagnosisOptions: Map<String, String> = emptyMap(),
  val explanation: String = "",
  val verifyMessages: Map<String, String> = emptyMap(),
)

@Serializable
data class DemoTranslation(
  val title: String,
  val category: String,
  val difficulty: String,
  val description: String,
  val learningObjectives: List<String> = emptyList(),
  val whatToObserve: String = "",
)

@Serializable
data class TemplateTranslation(
  val title: String,
  val category: String,
  val summary: String,
)

@Serializable
data class StarterProjectTranslation(
  val name: String,
  val description: String,
)

@Serializable
data class FontTranslation(
  val subtitle: String,
  val previewSample: String? = null,
)

@Serializable
data class ContentTranslations(
  val challenges: Map<String, ChallengeTranslation> = emptyMap(),
  val demos: Map<String, DemoTranslation> = emptyMap(),
  val templates: Map<String, TemplateTranslation> = emptyMap(),
  val starters: Map<String, StarterProjectTranslation> = emptyMap(),
  val fonts: Map<String, FontTranslation> = emptyMap(),
  val verifyCommon: Map<String, String> = emptyMap(),
)

data class LocalizedCatalogBundle(
  val language: AppLanguage = AppLanguage.EN,
  val ui: UiStrings = UiStrings(),
  val components: Map<String, ComponentTranslation> = emptyMap(),
  val lessons: Map<String, LessonTranslation> = emptyMap(),
  val content: ContentTranslations = ContentTranslations(),
) {
  fun componentName(def: ComponentDefinition): String = components[def.typeId]?.name ?: def.name
  fun componentSummary(def: ComponentDefinition): String = components[def.typeId]?.summary ?: def.summary
  fun paramLabel(typeId: String, param: ParamDefinition): String =
    components[typeId]?.params?.get(param.key)?.label ?: param.label
  fun paramHelper(typeId: String, param: ParamDefinition): String =
    components[typeId]?.params?.get(param.key)?.helperText?.takeIf { it.isNotBlank() } ?: param.helperText

  fun educationalInfo(def: ComponentDefinition): EducationalInfo {
    val tr = components[def.typeId]?.educationalInfo ?: return def.educationalInfo
    val orig = def.educationalInfo
    return EducationalInfo(
      purpose = tr.purpose.ifBlank { orig.purpose },
      operatingPrinciple = tr.operatingPrinciple.ifBlank { orig.operatingPrinciple },
      characteristics = tr.characteristics.ifEmpty { orig.characteristics },
      applications = tr.applications.ifEmpty { orig.applications },
      advantagesAndLimitations = tr.advantagesAndLimitations.ifBlank { orig.advantagesAndLimitations },
      equations =
        orig.equations.mapIndexed { idx, eq ->
          val te = tr.equations.getOrNull(idx)
          if (te == null) {
            eq
          } else {
            FormulaEntry(
              title = te.title.ifBlank { eq.title },
              formula = te.formula?.takeIf { it.isNotBlank() } ?: eq.formula,
              explanation = te.explanation.ifBlank { eq.explanation },
            )
          }
        },
      practicalExample = tr.practicalExample.ifBlank { orig.practicalExample },
      datasheetReference = tr.datasheetReference.ifBlank { orig.datasheetReference },
    )
  }

  fun lesson(lesson: GuidedLesson): GuidedLesson {
    val tr = lessons[lesson.id] ?: return lesson
    return lesson.copy(
      title = tr.title.ifBlank { lesson.title },
      summary = tr.summary.ifBlank { lesson.summary },
      objectives = tr.objectives.ifEmpty { lesson.objectives },
      introduction = tr.introduction.ifBlank { lesson.introduction },
      theory = tr.theory.ifBlank { lesson.theory },
      equations =
        lesson.equations.mapIndexed { idx, eq ->
          val te = tr.equations.getOrNull(idx)
          if (te == null) {
            eq
          } else {
            FormulaEntry(
              title = te.title.ifBlank { eq.title },
              formula = te.formula?.takeIf { it.isNotBlank() } ?: eq.formula,
              explanation = te.explanation.ifBlank { eq.explanation },
            )
          }
        },
      steps =
        lesson.steps.mapIndexed { idx, st ->
          val ts = tr.steps.getOrNull(idx)
          if (ts == null) {
            st
          } else {
            st.copy(
              title = ts.title.ifBlank { st.title },
              instruction = ts.instruction.ifBlank { st.instruction },
              hint = ts.hint.ifBlank { st.hint },
              verificationPrompt = ts.verificationPrompt.ifBlank { st.verificationPrompt },
            )
          }
        },
      experimentPrompts = tr.experimentPrompts.ifEmpty { lesson.experimentPrompts },
      quizQuestions =
        lesson.quizQuestions.mapIndexed { idx, q ->
          val tq = tr.quizQuestions.getOrNull(idx)
          if (tq == null) {
            q
          } else {
            q.copy(
              prompt = tq.prompt.ifBlank { q.prompt },
              options = if (tq.options.size == q.options.size) tq.options else q.options,
              explanation = tq.explanation.ifBlank { q.explanation },
            )
          }
        },
      conclusion = tr.conclusion.ifBlank { lesson.conclusion },
    )
  }

  fun demo(demo: DemoCircuit): DemoCircuit {
    val tr = content.demos[demo.id] ?: return demo
    return demo.copy(
      title = tr.title.ifBlank { demo.title },
      category = tr.category.ifBlank { demo.category },
      difficulty = tr.difficulty.ifBlank { demo.difficulty },
      description = tr.description.ifBlank { demo.description },
      learningObjectives = tr.learningObjectives.ifEmpty { demo.learningObjectives },
      whatToObserve = tr.whatToObserve.ifBlank { demo.whatToObserve },
    )
  }

  fun challenge(ch: TroubleshootingChallenge): TroubleshootingChallenge {
    val tr = content.challenges[ch.id] ?: return ch
    return ch.copy(
      title = tr.title.ifBlank { ch.title },
      category = tr.category.ifBlank { ch.category },
      symptomSummary = tr.symptomSummary.ifBlank { ch.symptomSummary },
      expectedBehavior = tr.expectedBehavior.ifBlank { ch.expectedBehavior },
      hints = tr.hints.ifEmpty { ch.hints },
      diagnosisOptions =
        ch.diagnosisOptions.map { opt ->
          opt.copy(label = tr.diagnosisOptions[opt.id]?.takeIf { it.isNotBlank() } ?: opt.label)
        },
      explanation = tr.explanation.ifBlank { ch.explanation },
    )
  }

  fun challengeVerifyMessage(challengeId: String, key: String, fallback: String, vararg args: Any): String {
    val tpl = content.challenges[challengeId]?.verifyMessages?.get(key)
      ?: content.verifyCommon[key]
      ?: fallback
    return if (args.isEmpty()) tpl else runCatching { String.format(language.locale, tpl, *args) }.getOrDefault(tpl)
  }

  fun templateTitle(id: String, fallback: String): String =
    content.templates[id]?.title?.takeIf { it.isNotBlank() } ?: fallback

  fun templateCategory(id: String, fallback: String): String =
    content.templates[id]?.category?.takeIf { it.isNotBlank() } ?: fallback

  fun templateSummary(id: String, fallback: String): String =
    content.templates[id]?.summary?.takeIf { it.isNotBlank() } ?: fallback

  fun starterProjectName(id: String, fallback: String): String =
    content.starters[id]?.name?.takeIf { it.isNotBlank() } ?: fallback

  fun starterProjectDesc(id: String, fallback: String): String =
    content.starters[id]?.description?.takeIf { it.isNotBlank() } ?: fallback

  fun projectDisplayName(project: CircuitProject): String {
    if (project.isDemo) {
      content.demos[project.id]?.title?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return content.starters[project.id]?.name?.takeIf { it.isNotBlank() } ?: project.name
  }

  fun projectDisplayDesc(project: CircuitProject): String {
    if (project.isDemo) {
      content.demos[project.id]?.description?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return content.starters[project.id]?.description?.takeIf { it.isNotBlank() } ?: project.description
  }

  fun fontSubtitle(font: AppFontDefinition): String =
    content.fonts[font.id]?.subtitle?.takeIf { it.isNotBlank() } ?: font.subtitle

  fun fontPreviewSample(font: AppFontDefinition): String =
    content.fonts[font.id]?.previewSample?.takeIf { it.isNotBlank() } ?: font.previewSample
}

data class UiStrings(
  val entries: Map<String, String> = emptyMap(),
  @Transient val language: AppLanguage = AppLanguage.EN,
  @Transient private val fallback: Map<String, String> = emptyMap(),
) {
  operator fun get(key: String): String = entries[key] ?: fallback[key] ?: key

  fun getOrNull(key: String): String? = entries[key] ?: fallback[key]

  fun format(key: String, vararg args: Any): String {
    val tpl = get(key)
    return if (args.isEmpty()) tpl else runCatching { String.format(language.locale, tpl, *args) }.getOrDefault(tpl)
  }

  fun formatShortDate(millis: Long): String {
    val pattern = get("date_short_format").takeIf { it != "date_short_format" && it.isNotBlank() } ?: "MMM d"
    return runCatching { SimpleDateFormat(pattern, language.locale).format(Date(millis)) }
      .getOrElse { SimpleDateFormat("MMM d", language.locale).format(Date(millis)) }
  }

  fun formatTime(millis: Long): String {
    val pattern = get("time_format").takeIf { it != "time_format" && it.isNotBlank() } ?: "HH:mm:ss"
    return runCatching { SimpleDateFormat(pattern, language.locale).format(Date(millis)) }
      .getOrElse { SimpleDateFormat("HH:mm:ss", language.locale).format(Date(millis)) }
  }

  // Enums & Canonical Value Labels
  fun themeMode(mode: ThemeMode): String = get("enum_theme_${mode.name.lowercase(Locale.US)}")
  fun accentPresetName(presetId: String, fallbackName: String): String =
    entries["accent_$presetId"] ?: fallback["accent_$presetId"] ?: fallbackName
  fun fontCategory(cat: FontCategory): String = get("enum_font_cat_${cat.name.lowercase(Locale.US)}")
  fun fontScaleLabel(preset: FontScalePreset): String = get("enum_font_scale_${preset.name.lowercase(Locale.US)}")
  fun uiDensityLabel(d: UiDensity): String = get("enum_density_${d.name.lowercase(Locale.US)}")
  fun uiDensitySummary(d: UiDensity): String = get("enum_density_summary_${d.name.lowercase(Locale.US)}")
  fun visModeLabel(mode: VisualizationMode): String = get("enum_vis_${mode.name.lowercase(Locale.US)}")
  fun overlayLabel(mode: ElectricalOverlayMode): String = get("enum_overlay_${mode.name.lowercase(Locale.US)}")
  fun overlayShortLabel(mode: ElectricalOverlayMode): String = get("enum_overlay_short_${mode.name.lowercase(Locale.US)}")
  fun analysisModeLabel(mode: AnalysisMode): String = get("enum_analysis_${mode.name.lowercase(Locale.US)}")
  fun analysisModeShortLabel(mode: AnalysisMode): String = get("enum_analysis_short_${mode.name.lowercase(Locale.US)}")
  fun wireRoutingLabel(style: WireRoutingStyle): String = get("enum_wire_${style.name.lowercase(Locale.US)}")
  fun customBehaviorLabel(b: CustomComponentBehavior): String = get("enum_custom_beh_${b.name.lowercase(Locale.US)}")
  fun customBehaviorDesc(b: CustomComponentBehavior): String = get("enum_custom_beh_desc_${b.name.lowercase(Locale.US)}")
  fun componentCategory(cat: ComponentCategory): String = get("enum_comp_cat_${cat.name.lowercase(Locale.US)}")
  fun componentCategoryShort(cat: ComponentCategory): String = get("enum_comp_cat_short_${cat.name.lowercase(Locale.US)}")
  fun simulationFidelity(f: SimulationFidelity): String = get("enum_fidelity_${f.name.lowercase(Locale.US)}")
  fun simulationFidelityDesc(f: SimulationFidelity): String = get("enum_fidelity_desc_${f.name.lowercase(Locale.US)}")
  fun learningLevelTitle(lvl: LearningLevel): String = get("enum_level_title_${lvl.number}")
  fun learningLevelShort(lvl: LearningLevel): String = get("enum_level_short_${lvl.number}")
  fun learningLevelSubtitle(lvl: LearningLevel): String = get("enum_level_sub_${lvl.number}")
  fun learningLevelBadge(lvl: LearningLevel): String = get("enum_level_badge_${lvl.number}")
  fun troubleDifficultyLabel(diff: TroubleDifficulty): String = get("enum_trouble_diff_${diff.name.lowercase(Locale.US)}")
  fun troubleDifficultyShort(diff: TroubleDifficulty): String = get("enum_trouble_diff_short_${diff.name.lowercase(Locale.US)}")
  fun troubleDifficultyBadge(diff: TroubleDifficulty): String = format("trouble_lvl_badge", diff.order)
  fun customLabDifficultyLabel(diff: CustomLabDifficulty): String = get("enum_clab_diff_${diff.name.lowercase(Locale.US)}")
  fun customLabDifficultyDesc(diff: CustomLabDifficulty): String = get("enum_clab_diff_desc_${diff.name.lowercase(Locale.US)}")
  fun knowledgeLevelLabel(level: KnowledgeLevel): String = get("enum_clab_know_${level.name.lowercase(Locale.US)}")
  fun knowledgeLevelDesc(level: KnowledgeLevel): String = get("enum_clab_know_desc_${level.name.lowercase(Locale.US)}")
  fun customLabStatusLabel(status: CustomLabStatus): String = get("enum_clab_status_${status.name.lowercase(Locale.US)}")
  fun projectSortLabel(sortName: String): String = get("enum_sort_${sortName.lowercase(Locale.US)}")

  fun choiceLabel(canonical: String): String {
    val key =
      when (canonical) {
        "Sine" -> "choice_sine"
        "Square" -> "choice_square"
        "Triangle" -> "choice_triangle"
        "Sawtooth" -> "choice_sawtooth"
        "Pulse" -> "choice_pulse"
        "DC" -> "choice_dc"
        "Linear" -> "choice_linear"
        "Logarithmic" -> "choice_logarithmic"
        "Output" -> "choice_output"
        "Input" -> "choice_input"
        "Voltage" -> "choice_voltage"
        "Current" -> "choice_current"
        "Resistance" -> "choice_resistance"
        "Continuity" -> "choice_continuity"
        "Diode" -> "choice_diode"
        "Red" -> "choice_red"
        "Green" -> "choice_green"
        "Blue" -> "choice_blue"
        "Yellow" -> "choice_yellow"
        "White" -> "choice_white"
        "Amber" -> "choice_amber"
        "Cyan" -> "choice_cyan"
        "Blink (D13)" -> "choice_fw_blink"
        "PWM Fade (D9)" -> "choice_fw_pwm"
        "Button -> LED (D2->D13)" -> "choice_fw_button"
        "Traffic Light (D9,D12,D13)" -> "choice_fw_traffic"
        "Analog Threshold (A0->D13)" -> "choice_fw_analog"
        "Servo Sweep (D9)" -> "choice_fw_servo"
        "A" -> return "A"
        "B" -> return "B"
        else -> null
      }
    return if (key != null && (entries.containsKey(key) || fallback.containsKey(key))) get(key) else canonical
  }

  fun operatingRegionLabel(raw: String): String {
    if (raw.isBlank()) return ""
    return when {
      raw == "Open" -> get("region_open")
      raw == "Closed" -> get("region_closed")
      raw == "Tripped (Open)" -> get("region_tripped")
      raw == "Intact" -> get("region_intact")
      raw == "Cutoff" -> get("region_cutoff")
      raw == "Forward" -> get("region_forward")
      raw == "Zener Clamp" -> get("region_zener_clamp")
      raw == "Active" -> get("region_active")
      raw == "Linear" -> get("region_linear")
      raw == "Charging" -> get("region_charging")
      raw == "Energized" -> get("region_energized")
      raw == "De-energized" -> get("region_deenergized")
      raw == "HIGH" -> get("region_high")
      raw == "LOW" -> get("region_low")
      raw == "Astable" -> get("region_astable")
      raw == "Regulating" -> get("region_regulating")
      raw.startsWith("Lit (") -> get("region_lit_prefix") + raw.removePrefix("Lit")
      raw.startsWith("Reactive E=") -> format("region_reactive_energy", raw.removePrefix("Reactive E="))
      raw.startsWith("Magnetic E=") -> format("region_magnetic_energy", raw.removePrefix("Magnetic E="))
      raw.startsWith("Custom Ratio ") ->
        raw.removePrefix("Custom Ratio ").removeSuffix("%").toIntOrNull()?.let { format("region_custom_ratio", it) } ?: raw
      else -> CustomComponentBehavior.entries.firstOrNull { it.name == raw }?.let { customBehaviorLabel(it) } ?: raw
    }
  }
}
