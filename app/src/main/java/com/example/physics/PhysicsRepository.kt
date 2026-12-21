package com.example.physics

import android.content.Context
import com.example.model.AppLanguage
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lazy-loading offline repository for the 100-lesson Physics of Electronics curriculum.
 * Loads a lightweight index for navigation and parses each module JSON only when needed.
 */
object PhysicsRepository {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }
  private val indexCache = ConcurrentHashMap<AppLanguage, PhysicsIndexBundle>()
  private val moduleCache = ConcurrentHashMap<String, PhysicsModuleBundle>()

  private fun readAssetText(context: Context?, path: String): String? {
    if (context != null) {
      val fromAssets =
        runCatching {
          context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
      if (!fromAssets.isNullOrBlank()) return fromAssets
    }
    return PhysicsRepository::class.java.classLoader
      ?.getResourceAsStream(path)
      ?.bufferedReader(Charsets.UTF_8)
      ?.use { it.readText() }
  }

  private fun moduleFileName(moduleNumber: Int, lang: AppLanguage): String {
    val num = String.format(Locale.ROOT, "%02d", moduleNumber.coerceIn(1, 10))
    return "physics/m${num}_${lang.assetSuffix}.json"
  }

  private fun indexFileName(lang: AppLanguage): String =
    "physics/physics_index_${lang.assetSuffix}.json"

  fun loadIndex(context: Context?, language: AppLanguage): PhysicsIndexBundle {
    indexCache[language]?.let { return it }
    val raw =
      readAssetText(context, indexFileName(language))
        ?: readAssetText(context, indexFileName(AppLanguage.EN))
        ?: return PhysicsIndexBundle(language = language.assetSuffix)
    val decoded = runCatching { json.decodeFromString<PhysicsIndexBundle>(raw) }.getOrNull()
      ?: return PhysicsIndexBundle(language = language.assetSuffix)
    if (decoded.modules.isNotEmpty() && decoded.lessons.isNotEmpty()) {
      indexCache[language] = decoded
    }
    return decoded
  }

  fun loadModule(context: Context?, moduleNumber: Int, language: AppLanguage): PhysicsModuleBundle? {
    val key = "${moduleNumber}_${language.assetSuffix}"
    moduleCache[key]?.let { return it }
    val raw =
      readAssetText(context, moduleFileName(moduleNumber, language))
        ?: readAssetText(context, moduleFileName(moduleNumber, AppLanguage.EN))
        ?: return null
    val decoded = runCatching { json.decodeFromString<PhysicsModuleBundle>(raw) }.getOrNull() ?: return null
    if (decoded.lessons.isNotEmpty()) {
      moduleCache[key] = decoded
    }
    return decoded
  }

  fun loadLesson(context: Context?, lessonId: String, language: AppLanguage): PhysicsLesson? {
    val moduleNum = parseModuleNumber(lessonId) ?: return null
    return loadModule(context, moduleNum, language)?.lessons?.firstOrNull { it.id == lessonId }
  }

  /** Strict loader without English fallback for automated localization validation tests. */
  fun loadIndexRaw(context: Context?, language: AppLanguage): PhysicsIndexBundle? {
    val raw = readAssetText(context, indexFileName(language)) ?: return null
    return runCatching { json.decodeFromString<PhysicsIndexBundle>(raw) }.getOrNull()
  }

  /** Strict loader without English fallback for automated localization validation tests. */
  fun loadModuleRaw(context: Context?, moduleNumber: Int, language: AppLanguage): PhysicsModuleBundle? {
    val raw = readAssetText(context, moduleFileName(moduleNumber, language)) ?: return null
    return runCatching { json.decodeFromString<PhysicsModuleBundle>(raw) }.getOrNull()
  }

  fun parseModuleNumber(lessonId: String): Int? {
    val match = Regex("""phys_m(\d{2})_l\d{2}""").matchEntire(lessonId) ?: return null
    return match.groupValues[1].toIntOrNull()?.takeIf { it in 1..10 }
  }

  fun clearCache() {
    indexCache.clear()
    moduleCache.clear()
  }
}
