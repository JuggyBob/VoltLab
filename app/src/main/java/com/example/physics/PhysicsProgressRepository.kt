package com.example.physics

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.physicsProgressDataStore by preferencesDataStore(name = "voltlab_physics_progress")

/**
 * Isolated persistence repository for the Physics of Electronics learning path.
 * Uses its own DataStore file so Guided Learning, Troubleshooting, Quick Drill,
 * and Workbench project data remain completely untouched.
 */
class PhysicsProgressRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val stateKey = stringPreferencesKey("physics_progress_json")

  val progress: Flow<PhysicsProgressState> =
    context.physicsProgressDataStore.data
      .catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
      }
      .map { prefs ->
        val raw = prefs[stateKey]
        if (raw.isNullOrBlank()) PhysicsProgressState()
        else runCatching { json.decodeFromString<PhysicsProgressState>(raw) }.getOrDefault(PhysicsProgressState())
      }

  suspend fun recordLessonOpened(moduleId: String, lessonId: String) {
    updateState { current ->
      val updatedRecent = (listOf(lessonId) + current.visitedLessonIds.filterNot { it == lessonId }).take(12)
      current.copy(
        lastLessonId = lessonId,
        lastModuleId = moduleId,
        visitedLessonIds = updatedRecent,
      )
    }
  }

  suspend fun setLessonCompleted(lessonId: String, completed: Boolean) {
    updateState { current ->
      val nextSet = if (completed) current.completedLessonIds + lessonId else current.completedLessonIds - lessonId
      current.copy(completedLessonIds = nextSet)
    }
  }

  suspend fun recordQuizAttempt(lessonId: String, score: Int, total: Int, autoCompletePassRatio: Float = 0.65f) {
    updateState { current ->
      val prevBest = current.quizBestScores[lessonId] ?: 0
      val nextBest = maxOf(prevBest, score)
      val nextAttempts = current.quizAttempts.toMutableMap().apply {
        this[lessonId] = (this[lessonId] ?: 0) + 1
      }
      val nextScores = current.quizBestScores.toMutableMap().apply {
        this[lessonId] = nextBest
      }
      val nextTotals = current.quizTotals.toMutableMap().apply {
        this[lessonId] = total
      }
      val passed = total > 0 && (score.toFloat() / total.toFloat()) >= autoCompletePassRatio
      val nextCompleted = if (passed) current.completedLessonIds + lessonId else current.completedLessonIds
      current.copy(
        completedLessonIds = nextCompleted,
        quizBestScores = nextScores,
        quizTotals = nextTotals,
        quizAttempts = nextAttempts,
      )
    }
  }

  suspend fun resetModule(lessonIds: Collection<String>) {
    val drop = lessonIds.toSet()
    updateState { current ->
      current.copy(
        completedLessonIds = current.completedLessonIds - drop,
        visitedLessonIds = current.visitedLessonIds.filterNot { it in drop },
        quizBestScores = current.quizBestScores.filterKeys { it !in drop },
        quizTotals = current.quizTotals.filterKeys { it !in drop },
        quizAttempts = current.quizAttempts.filterKeys { it !in drop },
        lastLessonId = current.lastLessonId?.takeIf { it !in drop },
      )
    }
  }

  suspend fun resetAll() {
    context.physicsProgressDataStore.edit { it.remove(stateKey) }
  }

  private suspend fun updateState(transform: (PhysicsProgressState) -> PhysicsProgressState) {
    context.physicsProgressDataStore.edit { prefs ->
      val current =
        prefs[stateKey]
          ?.takeIf { it.isNotBlank() }
          ?.let { runCatching { json.decodeFromString<PhysicsProgressState>(it) }.getOrNull() }
          ?: PhysicsProgressState()
      prefs[stateKey] = json.encodeToString(transform(current))
    }
  }
}
