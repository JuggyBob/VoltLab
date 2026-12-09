package com.example.model

enum class TroubleDifficulty(
  val label: String,
  val badge: String,
  val order: Int,
) {
  BEGINNER("Beginner", "LVL 1", 1),
  ELEMENTARY("Elementary", "LVL 2", 2),
  INTERMEDIATE("Intermediate", "LVL 3", 3),
  ADVANCED("Advanced", "LVL 4", 4),
}

data class TroubleDiagnosisOption(
  val id: String,
  val label: String,
  val isCorrect: Boolean,
)

data class TroubleshootingChallenge(
  val id: String,
  val title: String,
  val difficulty: TroubleDifficulty,
  val category: String,
  val symptomSummary: String,
  val expectedBehavior: String,
  val faultedProject: CircuitProject,
  val repairedProject: CircuitProject,
  val hints: List<String>,
  val diagnosisOptions: List<TroubleDiagnosisOption>,
  val explanation: String,
  val verifyFix: (SimulationSnapshot, CircuitProject) -> Pair<Boolean, String>,
  val faultCount: Int = 1,
  val verifyFixLocalized: ((SimulationSnapshot, CircuitProject, LocalizedCatalogBundle?) -> Pair<Boolean, String>)? = null,
) {
  fun verifyFixWithBundle(
    snapshot: SimulationSnapshot,
    project: CircuitProject,
    bundle: LocalizedCatalogBundle? = null,
  ): Pair<Boolean, String> =
    verifyFixLocalized?.invoke(snapshot, project, bundle) ?: verifyFix(snapshot, project)
}
