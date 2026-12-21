package com.example.data

import android.content.Context
import com.example.model.UiStrings
import com.example.learning.ConceptMasteryStat
import com.example.learning.DrillCard
import com.example.learning.QuickDrillGenerator
import com.example.learning.SpacedRepetitionEngine
import com.example.model.CustomLabRecord
import com.example.model.EditorPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class StoredConceptStat(
  val topicKey: String,
  val attempts: Int = 0,
  val correct: Int = 0,
  val streak: Int = 0,
  val lastSeenAtMillis: Long = 0L,
)

class ReviewRepository(
  private val dao: ReviewCardDao,
  context: Context? = null,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }
  private val prefs = context?.applicationContext?.getSharedPreferences("voltlab_drill_stats", Context.MODE_PRIVATE)
  private val _conceptMastery = MutableStateFlow<Map<String, ConceptMasteryStat>>(loadConceptStats())
  val conceptMastery: StateFlow<Map<String, ConceptMasteryStat>> = _conceptMastery.asStateFlow()

  private val recentHistoryLimit = 48
  private val recentIds = ArrayDeque<String>()

  val allCards: Flow<List<DrillCard>> =
    dao.observeAll().map { entities -> entities.map { it.toModel() } }

  suspend fun ensureSeeded(
    preferences: EditorPreferences,
    customLabs: List<CustomLabRecord>,
  ) = withContext(Dispatchers.IO) {
    val seed = SpacedRepetitionEngine.buildSeedDeck(preferences, customLabs)
    dao.insertAllIgnore(seed.map { it.toEntity() })
  }

  suspend fun getSessionDeck(
    maxCards: Int = 6,
    preferences: EditorPreferences = EditorPreferences(),
    customLabs: List<CustomLabRecord> = emptyList(),
    strings: UiStrings? = null,
    completedLessonIds: Set<String> = emptySet(),
  ): List<DrillCard> =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val due = dao.getDue(now).map { it.toModel() }.take(maxCards)
      if (due.size >= maxCards) {
        rememberSeen(due.map { it.id })
        return@withContext due
      }
      val needed = maxCards - due.size
      val procedural =
        QuickDrillGenerator.generateBatch(
          count = needed,
          preferences = preferences,
          customLabs = customLabs,
          mastery = _conceptMastery.value,
          recentIds = snapshotRecentIds() + due.map { it.id }.toSet(),
          strings = strings,
          nowMillis = now,
          completedLessonIds = completedLessonIds,
        )
      rememberSeen((due + procedural).map { it.id })
      due + procedural
    }

  suspend fun getFreshPracticeDeck(
    count: Int = 6,
    preferences: EditorPreferences = EditorPreferences(),
    customLabs: List<CustomLabRecord> = emptyList(),
    focusTopic: String? = null,
    strings: UiStrings? = null,
    completedLessonIds: Set<String> = emptySet(),
  ): List<DrillCard> =
    withContext(Dispatchers.Default) {
      val generated =
        QuickDrillGenerator.generateBatch(
          count = count,
          preferences = preferences,
          customLabs = customLabs,
          mastery = _conceptMastery.value,
          recentIds = snapshotRecentIds(),
          strings = strings,
          nowMillis = System.currentTimeMillis(),
          focusTopic = focusTopic,
          completedLessonIds = completedLessonIds,
        )
      rememberSeen(generated.map { it.id })
      generated
    }

  suspend fun addExamWeaknessCard(
    topicTitle: String,
    sourceId: String,
    explanation: String,
    strings: UiStrings? = null,
  ) =
    withContext(Dispatchers.IO) {
      val id = "exam_$sourceId"
      val now = System.currentTimeMillis()
      val correctAns =
        strings?.getOrNull("drill_exam_ans")
          ?: "Verify expected node voltages, currents, and protection margins methodically"
      val card =
        DrillCard(
          id = id,
          topicKey = "exam_${topicTitle.lowercase().take(24)}",
          sourceType = "exam",
          sourceId = sourceId,
          cardType = "mcq",
          prompt = strings?.format("drill_exam_prompt", topicTitle)
            ?: "Exam Review ($topicTitle): what was the key takeaway from this practical test?",
          choices = listOf(
            correctAns,
            strings?.getOrNull("drill_exam_w1") ?: "Bypass fuses or protection elements",
            strings?.getOrNull("drill_exam_w2") ?: "Guess random component values under time pressure",
            strings?.getOrNull("drill_exam_w3") ?: "Skip ground connections",
          ),
          correctAnswer = correctAns,
          explanation = explanation.ifBlank {
            strings?.getOrNull("drill_exam_exp_fallback")
              ?: "Systematic probing finds faults faster than trial-and-error edits."
          },
          dueAtMillis = now,
        )
      dao.upsert(card.toEntity())
    }

  suspend fun recordReview(
    cardId: String,
    quality: Int,
    topicKeyOverride: String? = null,
    correctOverride: Boolean? = null,
  ) =
    withContext(Dispatchers.IO) {
      val existing = dao.getById(cardId)
      val isCorrect = correctOverride ?: (quality >= 3)
      val topicKey = topicKeyOverride ?: existing?.topicKey
      if (!topicKey.isNullOrBlank()) {
        recordConceptAttempt(topicKey, isCorrect)
      }
      if (existing == null) return@withContext
      val res =
        SpacedRepetitionEngine.schedule(
          currentEase = existing.easeFactor,
          currentIntervalDays = existing.intervalDays,
          currentRepetitions = existing.repetitions,
          currentLapses = existing.lapses,
          quality = quality,
        )
      dao.upsert(
        existing.copy(
          easeFactor = res.easeFactor,
          intervalDays = res.intervalDays,
          repetitions = res.repetitions,
          lapses = res.lapses,
          dueAtMillis = res.dueAtMillis,
          lastReviewedAtMillis = System.currentTimeMillis(),
          lastQuality = res.lastQuality,
        ),
      )
    }

  @Synchronized
  fun recordConceptAttempt(topicKey: String, correct: Boolean, nowMillis: Long = System.currentTimeMillis()) {
    val normalized = normalizeTopicKey(topicKey)
    val current = _conceptMastery.value.toMutableMap()
    val prev = current[normalized] ?: ConceptMasteryStat(topicKey = normalized)
    current[normalized] =
      prev.copy(
        attempts = prev.attempts + 1,
        correct = prev.correct + if (correct) 1 else 0,
        streak = if (correct) prev.streak + 1 else 0,
        lastSeenAtMillis = nowMillis,
      )
    _conceptMastery.value = current
    saveConceptStats(current)
  }

  private fun normalizeTopicKey(raw: String): String =
    when {
      raw == "resistor_color" -> "resistor_color_4"
      raw.startsWith("troubleshoot_") || raw.startsWith("lab_") || raw.startsWith("exam_") -> "circuit_analysis"
      else -> raw
    }

  @Synchronized
  private fun snapshotRecentIds(): Set<String> = recentIds.toSet()

  @Synchronized
  private fun rememberSeen(ids: List<String>) {
    ids.forEach { id ->
      recentIds.remove(id)
      recentIds.addLast(id)
    }
    while (recentIds.size > recentHistoryLimit) {
      recentIds.removeFirst()
    }
  }

  private fun loadConceptStats(): Map<String, ConceptMasteryStat> {
    val raw = prefs?.getString("concept_stats_json", null) ?: return emptyMap()
    return runCatching {
      json.decodeFromString<List<StoredConceptStat>>(raw).associate {
        it.topicKey to ConceptMasteryStat(it.topicKey, it.attempts, it.correct, it.streak, it.lastSeenAtMillis)
      }
    }.getOrDefault(emptyMap())
  }

  private fun saveConceptStats(map: Map<String, ConceptMasteryStat>) {
    prefs ?: return
    val encoded =
      runCatching {
        json.encodeToString(
          map.values.map {
            StoredConceptStat(it.topicKey, it.attempts, it.correct, it.streak, it.lastSeenAtMillis)
          },
        )
      }.getOrNull() ?: return
    prefs.edit().putString("concept_stats_json", encoded).apply()
  }

  private fun ReviewCardEntity.toModel(): DrillCard =
    DrillCard(
      id = id,
      topicKey = topicKey,
      sourceType = sourceType,
      sourceId = sourceId,
      cardType = cardType,
      prompt = prompt,
      choices = runCatching { json.decodeFromString<List<String>>(choicesJson) }.getOrDefault(emptyList()),
      correctAnswer = correctAnswer,
      explanation = explanation,
      metaJson = metaJson,
      easeFactor = easeFactor,
      intervalDays = intervalDays,
      repetitions = repetitions,
      lapses = lapses,
      dueAtMillis = dueAtMillis,
      lastReviewedAtMillis = lastReviewedAtMillis,
      lastQuality = lastQuality,
    )

  private fun DrillCard.toEntity(): ReviewCardEntity =
    ReviewCardEntity(
      id = id,
      topicKey = topicKey,
      sourceType = sourceType,
      sourceId = sourceId,
      cardType = cardType,
      prompt = prompt,
      choicesJson = json.encodeToString(choices),
      correctAnswer = correctAnswer,
      explanation = explanation,
      metaJson = metaJson,
      easeFactor = easeFactor,
      intervalDays = intervalDays,
      repetitions = repetitions,
      lapses = lapses,
      dueAtMillis = dueAtMillis,
      lastReviewedAtMillis = lastReviewedAtMillis,
      lastQuality = lastQuality,
    )
}
