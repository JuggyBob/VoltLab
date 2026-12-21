package com.example.model

enum class SimulationStatus {
  STOPPED,
  RUNNING,
  PAUSED,
  ERROR,
}

enum class WarningSeverity {
  INFO,
  WARNING,
  ERROR,
}

data class SimulationWarning(
  val severity: WarningSeverity,
  val title: String,
  val message: String,
  val componentId: String? = null,
)

data class PinElectricalState(
  val componentId: String,
  val pinId: String,
  val netId: Int,
  val voltage: Double,
  val currentIntoPin: Double = 0.0,
)

data class ComponentRuntimeState(
  val componentId: String,
  val branchCurrentAmps: Double = 0.0,
  val voltageDropVolts: Double = 0.0,
  val powerWatts: Double = 0.0,
  val storedEnergyJoules: Double = 0.0,
  val operatingRegion: String = "",
  val illumination: Float = 0f, // 0..1 for LEDs, Lamps
  val speedRpm: Float = 0f, // for DC motors
  val angleDeg: Float = 0f, // for Servo / Stepper
  val logicHigh: Boolean? = null, // for logic indicators, switches, gates
  val blown: Boolean = false, // for fuses / breakers
  val energized: Boolean = false, // for relays / buzzers
  val meterReading: String = "",
  val secondaryReading: String = "",
  val sevenSegMask: Int = 0, // 7-bit segment mask a..g
  val activeDigitalLabel: String = "",
  val redGlow: Float = 0f, // 0..1 for RGB LED Red die
  val greenGlow: Float = 0f, // 0..1 for RGB LED Green die
  val blueGlow: Float = 0f, // 0..1 for RGB LED Blue die
)

data class OscilloscopeSample(
  val timeSec: Double,
  val channelVoltages: Map<String, Double>,
  val channelCurrents: Map<String, Double> = emptyMap(),
  val netVoltages: Map<Int, Double> = emptyMap(),
)

data class AcFrequencyPoint(
  val frequencyHz: Double,
  val magnitudeDb: Double,
  val phaseDeg: Double,
  val vOutMag: Double,
)

data class ParameterSweepPoint(
  val paramValue: Double,
  val outputVoltage: Double,
  val outputCurrent: Double,
  val totalPowerWatts: Double,
  val converged: Boolean = true,
)

data class ConnectivityReport(
  val netByTerminal: Map<Pair<String, String>, Int>,
  val groundNetId: Int?,
  val floatingComponents: List<String>,
  val unconnectedPins: List<Pair<String, String>>,
  val warnings: List<SimulationWarning>,
  val netCount: Int,
  val connectedTerminals: Set<Pair<String, String>> = emptySet(),
) {
  fun isConnected(componentId: String, pinId: String): Boolean =
    (componentId to pinId) in connectedTerminals
}

data class SimulationSnapshot(
  val status: SimulationStatus = SimulationStatus.STOPPED,
  val analysisMode: AnalysisMode = AnalysisMode.TRANSIENT,
  val simTimeSec: Double = 0.0,
  val iterationCount: Int = 0,
  val converged: Boolean = true,
  val nodeVoltages: Map<Int, Double> = emptyMap(),
  val pinStates: Map<Pair<String, String>, PinElectricalState> = emptyMap(),
  val netByTerminal: Map<Pair<String, String>, Int> = emptyMap(),
  val componentStates: Map<String, ComponentRuntimeState> = emptyMap(),
  val oscilloscopeHistory: List<OscilloscopeSample> = emptyList(),
  val acSweepPoints: List<AcFrequencyPoint> = emptyList(),
  val warnings: List<SimulationWarning> = emptyList(),
  val totalPowerWatts: Double = 0.0,
  val errorMessage: String? = null,
)
