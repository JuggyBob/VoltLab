package com.example.model

enum class ComponentCategory(
  val displayName: String,
  val shortName: String,
) {
  PASSIVE("Passive Components", "Passive"),
  SEMICONDUCTORS("Semiconductors", "Semis"),
  INTEGRATED_CIRCUITS("Integrated Circuits", "ICs"),
  SOURCES("Sources & Generators", "Sources"),
  ELECTROMECHANICAL("Electromechanical", "Electro"),
  INSTRUMENTS("Measurement Instruments", "Meters"),
  DIGITAL("Digital Electronics", "Digital"),
  MICROCONTROLLERS("Microcontrollers & Boards", "MCUs"),
  CONNECTORS("Connectors & Misc", "Misc"),
}

enum class SimulationFidelity(
  val label: String,
  val description: String,
) {
  FULL_ELECTRICAL("Full MNA Model", "Solved directly in Modified Nodal Analysis equations"),
  MIXED_SIGNAL("Mixed-Signal Co-Sim", "Co-simulated analog thresholds + digital state machine"),
  BEHAVIORAL_FIRMWARE("Behavioral Firmware", "Simulates selectable firmware driving real electrical GPIO pins"),
  PASSIVE_HELPER("Wiring / Reference", "Ideal electrical node, ground reference, or mechanical connector"),
}

enum class ParamType {
  DOUBLE,
  INT,
  BOOLEAN,
  CHOICE,
}

data class ParamDefinition(
  val key: String,
  val label: String,
  val type: ParamType,
  val defaultValue: String,
  val unit: String = "",
  val min: Double? = null,
  val max: Double? = null,
  val choices: List<String> = emptyList(),
  val helperText: String = "",
)

data class ParamValidationResult(
  val isValid: Boolean,
  val errorMessage: String? = null,
)

data class PinDefinition(
  val id: String,
  val name: String,
  val offsetX: Float,
  val offsetY: Float,
  val isPositivePower: Boolean = false,
  val isGround: Boolean = false,
)

data class EducationalInfo(
  val purpose: String,
  val operatingPrinciple: String,
  val characteristics: List<String>,
  val applications: List<String>,
  val advantagesAndLimitations: String,
  val equations: List<FormulaEntry>,
  val practicalExample: String,
  val datasheetReference: String = "",
)

data class FormulaEntry(
  val title: String,
  val formula: String,
  val explanation: String,
)

data class ComponentDefinition(
  val typeId: String,
  val name: String,
  val defaultPrefix: String,
  val category: ComponentCategory,
  val summary: String,
  val fidelity: SimulationFidelity,
  val widthUnits: Float = 4f,
  val heightUnits: Float = 2f,
  val pins: List<PinDefinition>,
  val params: List<ParamDefinition> = emptyList(),
  val educationalInfo: EducationalInfo,
  val supportsRealisticMode: Boolean = true,
  val supportsMirror: Boolean = true,
)

data class DemoCircuit(
  val id: String,
  val title: String,
  val category: String,
  val difficulty: String,
  val description: String,
  val learningObjectives: List<String>,
  val whatToObserve: String,
  val project: CircuitProject,
)
