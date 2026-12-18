package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class VisualizationMode(val label: String) {
  SCHEMATIC("Schematic"),
  REALISTIC("Realistic"),
  BREADBOARD("Breadboard"),
}

@Serializable
enum class ToleranceDistribution(val label: String) {
  UNIFORM("Uniform"),
  NORMAL("Gaussian (Normal)"),
}

@Serializable
data class ComponentToleranceSpec(
  val componentId: String,
  val paramKey: String,
  val percentTolerance: Double = 5.0,
  val distribution: ToleranceDistribution = ToleranceDistribution.NORMAL,
  val minLimit: Double? = null,
  val maxLimit: Double? = null,
)

@Serializable
enum class SubcircuitPortSide {
  LEFT,
  RIGHT,
  TOP,
  BOTTOM,
}

@Serializable
data class SubcircuitPinMapping(
  val pinId: String,
  val pinName: String,
  val internalComponentId: String,
  val internalPinId: String,
  val side: SubcircuitPortSide = SubcircuitPortSide.LEFT,
)

@Serializable
data class HierarchicalSubcircuitDef(
  val id: String,
  val name: String,
  val shortPrefix: String = "BLK",
  val description: String = "",
  val pins: List<SubcircuitPinMapping> = emptyList(),
  val internalComponents: List<PlacedComponent> = emptyList(),
  val internalWires: List<Wire> = emptyList(),
  val internalNetLabels: Map<String, String> = emptyMap(),
  val internalTolerances: Map<String, ComponentToleranceSpec> = emptyMap(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  companion object {
    const val TYPE_ID = "hierarchical_subcircuit"
  }
}

@Serializable
data class BreadboardPartPlacement(
  val componentId: String,
  val pinHoles: Map<String, String> = emptyMap(),
)

@Serializable
data class BreadboardJumperWire(
  val id: String,
  val fromHole: String,
  val toHole: String,
  val colorTag: String = "blue",
  val sourceWireId: String? = null,
)

@Serializable
data class BreadboardLayoutState(
  val columns: Int = 30,
  val placements: Map<String, BreadboardPartPlacement> = emptyMap(),
  val jumpers: List<BreadboardJumperWire> = emptyList(),
)

@Serializable
enum class ElectricalOverlayMode(val label: String, val shortLabel: String) {
  NONE("Standard", "Std"),
  VOLTAGE("Voltage Map", "Volts"),
  CURRENT("Current Flow", "Current"),
  POWER("Power Heatmap", "Power"),
}

@Serializable
enum class AnalysisMode(val label: String) {
  DC_OP("DC Operating Point"),
  TRANSIENT("Transient"),
  AC_SWEEP("AC Frequency Sweep"),
}

@Serializable
data class WirePoint(
  val x: Float,
  val y: Float,
)

@Serializable
data class CanvasAnnotation(
  val id: String,
  val text: String,
  val x: Float,
  val y: Float,
  val fontSizeSp: Float = 13f,
  val colorTag: String = "slate",
)

@Serializable
data class SimulationSnapshotRecord(
  val id: String,
  val name: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val analysisMode: AnalysisMode = AnalysisMode.DC_OP,
  val totalPowerWatts: Double = 0.0,
  val nodeCount: Int = 0,
  val projectJson: String = "",
  val nodeVoltages: Map<Int, Double> = emptyMap(),
  val componentPower: Map<String, Double> = emptyMap(),
  val componentCurrents: Map<String, Double> = emptyMap(),
)

@Serializable
enum class CustomComponentBehavior(val label: String, val description: String) {
  RESISTIVE_LOAD("Resistive Load", "Linear two-terminal ohmic element with configurable resistance."),
  VOLTAGE_SOURCE("DC Voltage Block", "Regulated voltage module driving output rail relative to reference."),
  DIODE_DROP("Non-linear Diode / Clamp", "Unidirectional junction with configurable forward voltage drop."),
  POTENTIOMETER_DIVIDER("Divider / Attenuator", "Three-terminal ratiometric divider module (IN, OUT, GND)."),
}

@Serializable
data class CustomComponentDefinition(
  val id: String,
  val name: String,
  val shortPrefix: String = "SUB",
  val description: String = "",
  val behavior: CustomComponentBehavior = CustomComponentBehavior.RESISTIVE_LOAD,
  val resistanceOhms: Double = 1000.0,
  val voltageVolts: Double = 5.0,
  val forwardDropVolts: Double = 0.7,
  val dividerRatio: Double = 0.5,
)

@Serializable
data class PlacedComponent(
  val id: String,
  val typeId: String,
  val label: String,
  val x: Float,
  val y: Float,
  val rotationDeg: Int = 0,
  val mirrored: Boolean = false,
  val params: Map<String, String> = emptyMap(),
  val annotation: String = "",
  val customComponentId: String? = null,
)

@Serializable
data class Wire(
  val id: String,
  val fromComponentId: String,
  val fromPinId: String,
  val toComponentId: String,
  val toPinId: String,
  val waypoints: List<WirePoint> = emptyList(),
  val colorTag: String = "auto",
)

@Serializable
data class SimulationSettings(
  val analysisMode: AnalysisMode = AnalysisMode.TRANSIENT,
  val timeStepSec: Double = 0.0005,
  val durationSec: Double = 0.2,
  val speedMultiplier: Float = 1.0f,
  val acStartHz: Double = 1.0,
  val acStopHz: Double = 1_000_000.0,
  val acPointsPerDecade: Int = 12,
  val ambientTempC: Double = 25.0,
)

@Serializable
data class CircuitProject(
  val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
  val id: String,
  val name: String,
  val description: String = "",
  val components: List<PlacedComponent> = emptyList(),
  val wires: List<Wire> = emptyList(),
  val simulationSettings: SimulationSettings = SimulationSettings(),
  val preferredVisualization: VisualizationMode = VisualizationMode.SCHEMATIC,
  val isFavorite: Boolean = false,
  val isDemo: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val lastOpenedAtMillis: Long = System.currentTimeMillis(),
  val annotations: List<CanvasAnnotation> = emptyList(),
  val netLabels: Map<String, String> = emptyMap(),
  val snapshots: List<SimulationSnapshotRecord> = emptyList(),
  val tolerances: Map<String, ComponentToleranceSpec> = emptyMap(),
  val subcircuitDefinitions: List<HierarchicalSubcircuitDef> = emptyList(),
  val breadboardState: BreadboardLayoutState? = null,
) {
  companion object {
    const val CURRENT_SCHEMA_VERSION = 2
  }
}

@Serializable
enum class WireRoutingStyle(val label: String) {
  ORTHOGONAL("Orthogonal CAD"),
  DIRECT("Direct Line"),
}

@Serializable
data class EditorPreferences(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val accentPresetId: String = AccentPresets.Monochrome.id,
  val customAccentHex: Long? = null,
  val fontFamilyId: String = "plus_jakarta_sans",
  val fontScalePreset: FontScalePreset = FontScalePreset.STANDARD,
  val uiDensity: UiDensity = UiDensity.COMFORTABLE,
  val animationsEnabled: Boolean = true,
  val defaultVisualization: VisualizationMode = VisualizationMode.SCHEMATIC,
  val showGrid: Boolean = true,
  val snapToGrid: Boolean = true,
  val gridSpacingDp: Float = 24f,
  val showPinLabels: Boolean = true,
  val showLiveValues: Boolean = true,
  val animateCurrentFlow: Boolean = true,
  val hapticFeedbackEnabled: Boolean = true,
  val autoSaveEnabled: Boolean = true,
  val wireRoutingStyle: WireRoutingStyle = WireRoutingStyle.ORTHOGONAL,
  val defaultZoom: Float = 1.0f,
  val autoCenterOnInsert: Boolean = true,
  val defaultAnalysisMode: AnalysisMode = AnalysisMode.TRANSIENT,
  val defaultTimeStepSec: Double = 0.0005,
  val defaultDurationSec: Double = 0.2,
  val defaultSimSpeed: Float = 1.0f,
  val measurementDecimals: Int = 2,
  val autoSimulateOnEdit: Boolean = false,
  val defaultProjectGrid: Boolean = true,
  val defaultProjectSort: String = "MODIFIED",
  val showTutorialHints: Boolean = true,
  val showEquationsInLessons: Boolean = true,
  val preferredLearningLevel: Int = 1,
  val favoriteComponentIds: Set<String> = emptySet(),
  val recentComponentIds: List<String> = emptyList(),
  val customComponents: List<CustomComponentDefinition> = emptyList(),
  val hierarchicalSubcircuits: List<HierarchicalSubcircuitDef> = emptyList(),
  val troubleSolvedIds: Set<String> = emptySet(),
  val troubleAttempts: Map<String, Int> = emptyMap(),
  val troubleHintsUsed: Map<String, Int> = emptyMap(),
  val hasCompletedOnboarding: Boolean = false,
  val languageCode: String? = null,
  val autoCheckUpdatesEnabled: Boolean = true,
  val suppressedUpdateVersions: Set<String> = emptySet(),
  val customLabDifficulty: String = "INTERMEDIATE",
  val customLabKnowledgeLevel: String = "BASIC",
)
