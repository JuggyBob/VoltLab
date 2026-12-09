package com.example.catalog

import com.example.model.TroubleDifficulty
import com.example.model.TroubleshootingChallenge

object TroubleshootingCatalog {
  val all: List<TroubleshootingChallenge> by lazy {
    TroubleshootingChallengesPart1.challenges +
      TroubleshootingChallengesPart2.challenges +
      TroubleshootingChallengesPart3.challenges
  }

  val categories: List<String> by lazy {
    all.map { it.category }.distinct().sorted()
  }

  fun find(id: String): TroubleshootingChallenge? = all.firstOrNull { it.id == id }

  fun byDifficulty(difficulty: TroubleDifficulty): List<TroubleshootingChallenge> =
    all.filter { it.difficulty == difficulty }
}
