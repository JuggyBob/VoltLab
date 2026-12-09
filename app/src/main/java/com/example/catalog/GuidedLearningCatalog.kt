package com.example.catalog

import com.example.model.GuidedLesson
import com.example.model.LearningLevel

object GuidedLearningCatalog {
  val allLessons: List<GuidedLesson> by lazy {
    GuidedLessonsLevel1.lessons +
      GuidedLessonsLevel2.lessons +
      GuidedLessonsLevel3.lessons +
      GuidedLessonsLevel4.lessons +
      GuidedLessonsLevel5.lessons
  }

  fun lessonsForLevel(level: LearningLevel): List<GuidedLesson> =
    allLessons.filter { it.level == level }.sortedBy { it.orderInLevel }

  fun findLesson(id: String): GuidedLesson? =
    allLessons.firstOrNull { it.id == id }

  fun nextLessonAfter(id: String): GuidedLesson? {
    val idx = allLessons.indexOfFirst { it.id == id }
    return if (idx in 0 until allLessons.lastIndex) allLessons[idx + 1] else null
  }
}
