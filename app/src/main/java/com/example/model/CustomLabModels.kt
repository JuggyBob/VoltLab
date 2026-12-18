package com.example.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class CustomLabDifficulty {
  BEGINNER,
  INTERMEDIATE,
  ADVANCED,
  EXAM_READY,
}

@Serializable
enum class KnowledgeLevel {
  NONE,
  BASIC,
  INTERMEDIATE,
  ADVANCED,
}

@Serializable
enum class CustomLabStatus {
  NOT_STARTED,
  STUDYING,
  IN_PROGRESS,
  SOLVED,
}

@Serializable
data class StudyFormula(
  val title: String,
  val latex: String,
  val variablesLegend: String = "",
  val workedExample: String = "",
)

@Serializable
data class StudySection(
  val id: String,
  val title: String,
  val summary: String = "",
  val markdownBody: String,
  val formulas: List<StudyFormula> = emptyList(),
  val misconceptionNote: String = "",
  val measurementLink: String = "",
)

@Serializable
data class CustomLabDiagnosisOption(
  val id: String,
  val label: String,
  val isCorrect: Boolean,
)

@Serializable
sealed interface LabVerificationRule {
  val description: String

  @Serializable
  @SerialName("simulation_converged")
  data class SimulationConverged(
    override val description: String = "Circuit converges cleanly without solver errors.",
  ) : LabVerificationRule

  @Serializable
  @SerialName("no_overstress")
  data class NoOverstressErrors(
    override val description: String = "All components operate within safe electrical stress ratings.",
  ) : LabVerificationRule

  @Serializable
  @SerialName("node_voltage_range")
  data class NodeVoltageRange(
    val componentId: String,
    val pinId: String,
    val minVolts: Double,
    val maxVolts: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("differential_voltage_range")
  data class DifferentialVoltageRange(
    val componentIdA: String,
    val pinIdA: String,
    val componentIdB: String,
    val pinIdB: String,
    val minVolts: Double,
    val maxVolts: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("component_current_range")
  data class ComponentCurrentRange(
    val componentId: String,
    val minAmps: Double,
    val maxAmps: Double,
    val useAbsolute: Boolean = true,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("component_voltage_drop_range")
  data class ComponentVoltageDropRange(
    val componentId: String,
    val minVolts: Double,
    val maxVolts: Double,
    val useAbsolute: Boolean = true,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("component_power_range")
  data class ComponentPowerRange(
    val componentId: String,
    val minWatts: Double,
    val maxWatts: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("transient_final_voltage_range")
  data class TransientFinalVoltageRange(
    val componentId: String,
    val pinId: String,
    val minVolts: Double,
    val maxVolts: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("transient_peak_voltage_range")
  data class TransientPeakVoltageRange(
    val componentId: String,
    val pinId: String,
    val minVolts: Double,
    val maxVolts: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("transient_voltage_span_min")
  data class TransientVoltageSpanMin(
    val componentId: String,
    val pinId: String,
    val minSwingVolts: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("ac_magnitude_at_freq_range")
  data class AcMagnitudeAtFreqRange(
    val targetHz: Double,
    val minDb: Double,
    val maxDb: Double,
    override val description: String = "",
  ) : LabVerificationRule

  @Serializable
  @SerialName("component_param_range")
  data class ComponentParamRange(
    val componentId: String,
    val paramKey: String,
    val minValue: Double,
    val maxValue: Double,
    override val description: String = "",
  ) : LabVerificationRule
}

@Serializable
data class CustomLabSpec(
  val id: String,
  val topicPrompt: String,
  val title: String,
  val category: String,
  val summary: String,
  val difficulty: CustomLabDifficulty,
  val knowledgeLevel: KnowledgeLevel,
  val studySections: List<StudySection> = emptyList(),
  val keyTerms: List<String> = emptyList(),
  val symptomSummary: String,
  val expectedBehavior: String,
  val faultedProject: CircuitProject,
  val repairedProject: CircuitProject,
  val verificationRules: List<LabVerificationRule>,
  val hints: List<String> = emptyList(),
  val diagnosisOptions: List<CustomLabDiagnosisOption> = emptyList(),
  val explanation: String = "",
  val objectives: List<String> = emptyList(),
)

@Serializable
data class CustomLabRecord(
  val spec: CustomLabSpec,
  val currentProject: CircuitProject,
  val status: CustomLabStatus = CustomLabStatus.NOT_STARTED,
  val attempts: Int = 0,
  val hintsUsed: Int = 0,
  val lastVerificationPassed: Boolean? = null,
  val lastVerificationMessage: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val solvedAtMillis: Long? = null,
)
