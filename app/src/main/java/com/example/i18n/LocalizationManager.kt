package com.example.i18n

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.AppLanguage
import com.example.model.ChallengeTranslation
import com.example.model.ComponentTranslation
import com.example.model.ContentTranslations
import com.example.model.LessonTranslation
import com.example.model.LocalizedCatalogBundle
import com.example.model.UiStrings
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

object LocalizationManager {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }
  private val cache = ConcurrentHashMap<AppLanguage, LocalizedCatalogBundle>()

  @Volatile
  private var cachedEnglishBundle: LocalizedCatalogBundle? = null

  private fun loadAssetText(context: Context?, path: String): String? {
    if (context != null) {
      val fromAssets =
        runCatching {
          context.assets.open(path).bufferedReader().use { it.readText() }
        }.getOrNull()
      if (!fromAssets.isNullOrBlank()) return fromAssets
    }
    return LocalizationManager::class.java.classLoader
      ?.getResourceAsStream(path)
      ?.bufferedReader()
      ?.use { it.readText() }
  }

  private fun loadUiMap(context: Context?, lang: AppLanguage): Map<String, String> {
    val raw = loadAssetText(context, "i18n/ui_${lang.assetSuffix}.json") ?: return emptyMap()
    return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
  }

  private fun loadComponentsMap(context: Context?, lang: AppLanguage): Map<String, ComponentTranslation> {
    val raw = loadAssetText(context, "i18n/components_${lang.assetSuffix}.json") ?: return emptyMap()
    return runCatching { json.decodeFromString<Map<String, ComponentTranslation>>(raw) }.getOrDefault(emptyMap())
  }

  private fun loadLessonsMap(context: Context?, lang: AppLanguage): Map<String, LessonTranslation> {
    val raw = loadAssetText(context, "i18n/lessons_${lang.assetSuffix}.json") ?: return emptyMap()
    return runCatching { json.decodeFromString<Map<String, LessonTranslation>>(raw) }.getOrDefault(emptyMap())
  }

  private fun loadContent(context: Context?, lang: AppLanguage): ContentTranslations {
    val raw = loadAssetText(context, "i18n/content_${lang.assetSuffix}.json") ?: return ContentTranslations()
    return runCatching { json.decodeFromString<ContentTranslations>(raw) }.getOrDefault(ContentTranslations())
  }

  fun loadEnglishBundle(context: Context?): LocalizedCatalogBundle {
    cachedEnglishBundle?.let { return it }
    val enUi = loadUiMap(context, AppLanguage.EN)
    val enComp = loadComponentsMap(context, AppLanguage.EN)
    val enLessons = loadLessonsMap(context, AppLanguage.EN)
    val enContent = loadContent(context, AppLanguage.EN)
    val bundle =
      LocalizedCatalogBundle(
        language = AppLanguage.EN,
        ui = UiStrings(entries = enUi, language = AppLanguage.EN, fallback = enUi),
        components = enComp,
        lessons = enLessons,
        content = enContent,
      )
    if (enUi.isNotEmpty() && enComp.isNotEmpty() && enLessons.isNotEmpty()) {
      cachedEnglishBundle = bundle
      cache[AppLanguage.EN] = bundle
    }
    return bundle
  }

  fun loadRawBundleForValidation(context: Context?, language: AppLanguage): LocalizedCatalogBundle {
    val ui = loadUiMap(context, language)
    val components = loadComponentsMap(context, language)
    val lessons = loadLessonsMap(context, language)
    val content = loadContent(context, language)
    return LocalizedCatalogBundle(
      language = language,
      ui = UiStrings(entries = ui, language = language, fallback = emptyMap()),
      components = components,
      lessons = lessons,
      content = content,
    )
  }

  fun loadBundle(context: Context?, language: AppLanguage): LocalizedCatalogBundle {
    cache[language]?.let { return it }
    val en = loadEnglishBundle(context)
    if (language == AppLanguage.EN) return en

    val uiMap = loadUiMap(context, language)
    val compMap = loadComponentsMap(context, language)
    val lessonsMap = loadLessonsMap(context, language)
    val langContent = loadContent(context, language)

    val mergedComp = HashMap<String, ComponentTranslation>(en.components.size + compMap.size).apply {
      putAll(en.components)
      putAll(compMap)
    }
    val mergedLessons = HashMap<String, LessonTranslation>(en.lessons.size + lessonsMap.size).apply {
      putAll(en.lessons)
      putAll(lessonsMap)
    }
    val mergedChallenges = HashMap<String, ChallengeTranslation>(en.content.challenges.size + langContent.challenges.size).apply {
      putAll(en.content.challenges)
      langContent.challenges.forEach { (id, ch) ->
        val fallbackVerify = en.content.challenges[id]?.verifyMessages.orEmpty()
        put(id, ch.copy(verifyMessages = fallbackVerify + ch.verifyMessages))
      }
    }
    val mergedContent =
      ContentTranslations(
        challenges = mergedChallenges,
        demos = en.content.demos + langContent.demos,
        templates = en.content.templates + langContent.templates,
        starters = en.content.starters + langContent.starters,
        fonts = en.content.fonts + langContent.fonts,
        verifyCommon = en.content.verifyCommon + langContent.verifyCommon,
      )

    val bundle =
      LocalizedCatalogBundle(
        language = language,
        ui = UiStrings(entries = uiMap, language = language, fallback = en.ui.entries),
        components = mergedComp,
        lessons = mergedLessons,
        content = mergedContent,
      )
    if (uiMap.isNotEmpty()) {
      cache[language] = bundle
    }
    return bundle
  }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.EN }
val LocalStrings = staticCompositionLocalOf { UiStrings() }
val LocalLocalizedCatalog = staticCompositionLocalOf { LocalizedCatalogBundle() }
