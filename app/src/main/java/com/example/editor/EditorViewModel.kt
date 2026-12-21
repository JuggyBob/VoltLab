package com.example.editor

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.CircuitMutationResult
import com.example.breadboard.BreadboardEngine
import com.example.catalog.ComponentCatalog
import com.example.catalog.DemoCircuitsCatalog
import com.example.catalog.GeometryHelper
import com.example.catalog.WorldPinPosition
import com.example.data.CircuitJsonSerializer
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.layout.AutoLayoutEngine
import com.example.layout.AutoLayoutPlan
import com.example.model.AnalysisMode
import com.example.model.BreadboardJumperWire
import com.example.model.BreadboardLayoutState
import com.example.model.CanvasAnnotation
import com.example.model.CircuitProject
import com.example.model.ComponentDefinition
import com.example.model.ComponentToleranceSpec
import com.example.lab.CustomLabEvaluationResult
import com.example.lab.CustomLabEvaluator
import com.example.model.CustomComponentDefinition
import com.example.model.CustomLabSpec
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.LocalizedCatalogBundle
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshot
import com.example.model.SimulationSnapshotRecord
import com.example.model.SimulationStatus
import com.example.model.SubcircuitPinMapping
import com.example.model.SubcircuitPortSide
import com.example.model.TroubleshootingChallenge
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.CircuitSimulator
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloEngine
import com.example.simulation.MonteCarloResult
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.TheveninResult
import com.example.simulation.TroubleshootingCoachEngine
import com.example.simulation.TroubleshootingCoachReport
import com.example.spice.SpiceCodec
import com.example.toolkit.GeneratedSubcircuitBlueprint
import com.example.ui.render.EditorTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

enum class TabletDockPanel {
  NONE,
  INSPECTOR,
  OSCILLOSCOPE,
  ANALYSIS_STUDIO,
  MULTIMETER,
  COACH,
  AI,
  SIM_SETTINGS,
}

data class SubcircuitDrillFrame(
  val parentProject: CircuitProject,
  val instanceComponentId: String,
  val subcircuitId: String,
  val subcircuitName: String,
)

data class PendingSubcircuitSaveChoice(
  val editedDef: HierarchicalSubcircuitDef,
  val instanceId: String,
  val sharedInstanceCount: Int,
)

data class EditorUiState(
  val project: CircuitProject = CircuitProject(id = "temp", name = "Loading..."),
  val isLoaded: Boolean = false,
  val isSandboxLesson: Boolean = false,
  val visualizationMode: VisualizationMode = VisualizationMode.SCHEMATIC,
  val overlayMode: ElectricalOverlayMode = ElectricalOverlayMode.NONE,
  val selectedComponentIds: Set<String> = emptySet(),
  val selectedWireId: String? = null,
  val selectedAnnotationId: String? = null,
  val highlightedAnalysisIds: Set<String> = emptySet(),
  val activeTool: EditorTool = EditorTool.INTERACT,
  val panOffsetPx: Offset = Offset.Zero,
  val zoom: Float = 1.0f,
  val simulation: SimulationSnapshot = SimulationSnapshot(),
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val hasClipboard: Boolean = false,
  val infoComponentDef: ComponentDefinition? = null,
  val showPaletteSheet: Boolean = false,
  val showOscilloscopeSheet: Boolean = false,
  val showMultimeterSheet: Boolean = false,
  val showAcPlotSheet: Boolean = false,
  val showAnalysisStudioSheet: Boolean = false,
  val showExportSnapshotsSheet: Boolean = false,
  val showFunctionGenSheet: Boolean = false,
  val showAnnotationDialog: Boolean = false,
  val editingAnnotation: CanvasAnnotation? = null,
  val showInspectorSheet: Boolean = false,
  val showQuickValueDialog: Boolean = false,
  val longPressMenuComponentId: String? = null,
  val wireConnectSource: WorldPinPosition? = null,
  val showSimSettingsSheet: Boolean = false,
  val parameterSweepPoints: List<ParameterSweepPoint> = emptyList(),
  val parameterSweepLabel: String = "",
  val theveninResult: TheveninResult? = null,
  val statusToast: String? = null,
  val toastEventId: Long = 0L,
  val circuitRevision: Long = 0L,
  val loadSequence: Long = 0L,
  val overstressSummary: CircuitOverstressSummary? = null,
  val monteCarloConfig: MonteCarloConfig = MonteCarloConfig(),
  val monteCarloResult: MonteCarloResult? = null,
  val monteCarloRunning: Boolean = false,
  val monteCarloProgress: Pair<Int, Int>? = null,
  val troubleshootingCoachReport: TroubleshootingCoachReport? = null,
  val autoLayoutPreviewPlan: AutoLayoutPlan? = null,
  val activeSubcircuitStack: List<SubcircuitDrillFrame> = emptyList(),
  val pendingSubcircuitSaveChoice: PendingSubcircuitSaveChoice? = null,
  val showCoachSheet: Boolean = false,
  val showSubcircuitDialog: Boolean = false,
  val showQrShareDialog: Boolean = false,
  val showToolkitSheet: Boolean = false,
  val showLabReportSheet: Boolean = false,
  val showPhasorSheet: Boolean = false,
  val phasorInitialFreqHz: Double? = null,
  val showMathSolverSheet: Boolean = false,
  val tabletDockPanel: TabletDockPanel = TabletDockPanel.NONE,
  val tabletDockWidthDp: Float = 380f,
  val loadedSandboxKey: String? = null,
) {
  val isInsideSubcircuit: Boolean get() = activeSubcircuitStack.isNotEmpty()
}

class EditorViewModel(
  private val projectRepository: ProjectRepository,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
  private val simulator = CircuitSimulator()
  private val undoRedo = UndoRedoStack()
  private var simJob: Job? = null
  private var loadJob: Job? = null
  private var monteCarloJob: Job? = null
  private var paramSweepJob: Job? = null
  private var toastSeq: Long = 0L
  private var theveninJob: Job? = null
  private var connectivityJob: Job? = null
  private var saveNowJob: Job? = null
  private var loadRequestId: Long = 0L
  private var simRunId: Long = 0L
  private var paramSweepRunId: Long = 0L
  private var theveninRunId: Long = 0L
  @Volatile private var solvedRevision: Long = -1L
  private var autoSaveJob: Job? = null
  private var clipboard: List<PlacedComponent> = emptyList()
  private var clipboardWires: List<Wire> = emptyList()
  private var componentDragBeforeState: CircuitEditState? = null
  private var wireBendBeforeState: CircuitEditState? = null
  private var annotationDragBeforeState: CircuitEditState? = null
  private var lastViewportMetrics: Triple<Float, Float, Float>? = null
  @Volatile private var localizationBundle: LocalizedCatalogBundle? = null

  private val _uiState = MutableStateFlow(EditorUiState())
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private fun uiStrings() = localizationBundle?.ui

  fun updateLocalization(bundle: LocalizedCatalogBundle) {
    val changed = localizationBundle?.language != bundle.language
    localizationBundle = bundle
    if (changed) {
      _uiState.update { st ->
        if (!st.isLoaded && st.project.id == "temp") {
          st.copy(project = st.project.copy(name = bundle.ui["vm_loading"]))
        } else {
          st
        }
      }
      if (_uiState.value.isLoaded && _uiState.value.simulation.status != SimulationStatus.RUNNING) {
        refreshConnectivityWarnings()
      }
    }
  }

  private fun cancelTransientJobsForLoad() {
    stopSimulation()
    loadJob?.cancel()
    monteCarloJob?.cancel()
    monteCarloJob = null
    paramSweepJob?.cancel()
    paramSweepJob = null
    theveninJob?.cancel()
    theveninJob = null
    autoSaveJob?.cancel()
    autoSaveJob = null
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    solvedRevision = -1L
    undoRedo.clear()
  }

  private fun effectiveCellPx(prefs: EditorPreferences? = null): Float {
    val base = lastViewportMetrics?.third ?: prefs?.gridSpacingDp ?: 24f
    val zoom = _uiState.value.zoom.coerceAtLeast(0.35f)
    return (base * zoom).coerceAtLeast(12f)
  }

  fun loadProject(projectId: String, isDemoId: Boolean = false) {
    cancelTransientJobsForLoad()
    val reqId = ++loadRequestId
    loadJob =
      viewModelScope.launch {
        val prefs = preferencesRepository.preferences.first()
        if (!isActive || loadRequestId != reqId) return@launch
        val bundle = localizationBundle
        val newCircuitName = bundle?.ui?.get("vm_new_circuit") ?: "New Circuit"
        val untitledName = bundle?.ui?.get("repo_untitled") ?: "Untitled Circuit"
        var loadFailed = false
        val loaded =
          if (isDemoId) {
            DemoCircuitsCatalog.all.firstOrNull { it.id == projectId }?.project?.let { demoProj ->
              val localizedTitle = bundle?.projectDisplayName(demoProj) ?: demoProj.name
              val localizedDesc = bundle?.projectDisplayDesc(demoProj) ?: demoProj.description
              demoProj.copy(
                id = UUID.randomUUID().toString(),
                name = localizedTitle,
                description = localizedDesc,
                isDemo = false,
              )
            } ?: projectRepository.createBlankProject(newCircuitName, untitledFallback = untitledName).let { blank ->
              blank.copy(
                preferredVisualization = prefs.defaultVisualization,
                simulationSettings =
                  blank.simulationSettings.copy(
                    analysisMode = prefs.defaultAnalysisMode,
                    timeStepSec = prefs.defaultTimeStepSec,
                    durationSec = prefs.defaultDurationSec,
                    speedMultiplier = prefs.defaultSimSpeed,
                  ),
              )
            }
          } else {
            val fetched = projectRepository.getProject(projectId)
            if (fetched != null) {
              projectRepository.markOpened(fetched.id)
              fetched
            } else {
              loadFailed = true
              CircuitProject(
                id = UUID.randomUUID().toString(),
                name = newCircuitName,
                preferredVisualization = prefs.defaultVisualization,
                simulationSettings =
                  SimulationSettings(
                    analysisMode = prefs.defaultAnalysisMode,
                    timeStepSec = prefs.defaultTimeStepSec,
                    durationSec = prefs.defaultDurationSec,
                    speedMultiplier = prefs.defaultSimSpeed,
                  ),
              )
            }
          }

        if (!isActive || loadRequestId != reqId) return@launch
        val nextRev = _uiState.value.circuitRevision + 1L
        val nextLoadSeq = _uiState.value.loadSequence + 1L
        val visMode = if (isDemoId) loaded.preferredVisualization else prefs.defaultVisualization
        val effectiveProj =
          if (visMode == VisualizationMode.BREADBOARD) {
            loaded.copy(breadboardState = BreadboardEngine.ensureSynchronizedLayout(loaded))
          } else {
            loaded
          }
        val toastMsg =
          if (loadFailed) (bundle?.ui?.get("import_toast_failed") ?: "Could not load project")
          else null
        _uiState.value =
          EditorUiState(
            project = effectiveProj,
            isLoaded = true,
            isSandboxLesson = false,
            visualizationMode = visMode,
            zoom = prefs.defaultZoom.coerceIn(0.4f, 2.0f),
            simulation = SimulationSnapshot(analysisMode = effectiveProj.simulationSettings.analysisMode),
            statusToast = toastMsg,
            toastEventId = if (toastMsg != null) ++toastSeq else 0L,
            circuitRevision = nextRev,
            loadSequence = nextLoadSeq,
          )
        refreshConnectivityWarnings()
      }
  }

  fun loadSandboxProjectIfNeeded(project: CircuitProject, sandboxKey: String) {
    val cur = _uiState.value
    if (cur.isLoaded && cur.loadedSandboxKey == sandboxKey) return
    loadSandboxProject(project, sandboxKey)
  }

  fun loadSandboxProject(project: CircuitProject, sandboxKey: String? = null) {
    cancelTransientJobsForLoad()
    val reqId = ++loadRequestId
    loadJob =
      viewModelScope.launch {
        val prefs = preferencesRepository.preferences.first()
        if (!isActive || loadRequestId != reqId) return@launch
        val nextRev = _uiState.value.circuitRevision + 1L
        val nextLoadSeq = _uiState.value.loadSequence + 1L
        _uiState.value =
          EditorUiState(
            project = project,
            isLoaded = true,
            isSandboxLesson = true,
            visualizationMode = project.preferredVisualization,
            zoom = prefs.defaultZoom.coerceIn(0.4f, 2.0f),
            simulation = SimulationSnapshot(analysisMode = project.simulationSettings.analysisMode),
            circuitRevision = nextRev,
            loadSequence = nextLoadSeq,
            loadedSandboxKey = sandboxKey,
          )
        refreshConnectivityWarnings()
      }
  }

  fun loadSandboxAndSimulateIfNeeded(project: CircuitProject, sandboxKey: String) {
    val cur = _uiState.value
    if (cur.isLoaded && cur.loadedSandboxKey == sandboxKey) return
    loadSandboxAndSimulate(project, sandboxKey)
  }

  fun loadSandboxAndSimulate(project: CircuitProject, sandboxKey: String? = null) {
    cancelTransientJobsForLoad()
    val reqId = ++loadRequestId
    loadJob =
      viewModelScope.launch {
        val prefs = preferencesRepository.preferences.first()
        if (!isActive || loadRequestId != reqId) return@launch
        val bundle = localizationBundle
        val snap =
          withContext(Dispatchers.Default) {
            when (project.simulationSettings.analysisMode) {
              AnalysisMode.AC_SWEEP -> simulator.runAcAnalysis(project, bundle)
              AnalysisMode.TRANSIENT -> simulator.runTransientBatch(project, project.simulationSettings.durationSec, project.simulationSettings.timeStepSec, bundle)
              AnalysisMode.DC_OP -> simulator.solveDcOperatingPoint(project, bundle)
            }
          }
        if (!isActive || loadRequestId != reqId) return@launch
        val stress = withContext(Dispatchers.Default) { OverstressAnalyzer.analyze(project, snap) }
        if (!isActive || loadRequestId != reqId) return@launch
        val nextRev = _uiState.value.circuitRevision + 1L
        val nextLoadSeq = _uiState.value.loadSequence + 1L
        solvedRevision = nextRev
        _uiState.value =
          EditorUiState(
            project = project,
            isLoaded = true,
            isSandboxLesson = true,
            visualizationMode = project.preferredVisualization,
            zoom = prefs.defaultZoom.coerceIn(0.4f, 2.0f),
            simulation = snap,
            overstressSummary = stress,
            circuitRevision = nextRev,
            loadSequence = nextLoadSeq,
            loadedSandboxKey = sandboxKey,
          )
      }
  }

  fun verifyTroubleshootingChallenge(
    challenge: TroubleshootingChallenge,
    hintsUsed: Int,
    recordProgress: Boolean = true,
    onResult: (Boolean, String, SimulationSnapshot) -> Unit,
  ) {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val stSnapshot = _uiState.value
        val rev = stSnapshot.circuitRevision
        val challengeSettings = challenge.faultedProject.simulationSettings
        val proj =
          stSnapshot.project.copy(
            simulationSettings =
              stSnapshot.project.simulationSettings.copy(
                analysisMode = challengeSettings.analysisMode,
                timeStepSec = challengeSettings.timeStepSec,
                durationSec = challengeSettings.durationSec,
                acStartHz = challengeSettings.acStartHz,
                acStopHz = challengeSettings.acStopHz,
                acPointsPerDecade = challengeSettings.acPointsPerDecade,
              )
          )
        val bundle = localizationBundle
        val verifySim = CircuitSimulator()
        val snap =
          withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            val guard = {
              ctx.ensureActive()
              if (simRunId != runId) throw kotlinx.coroutines.CancellationException("Superseded")
            }
            when (challengeSettings.analysisMode) {
              AnalysisMode.AC_SWEEP -> verifySim.runAcAnalysis(proj, bundle, checkActive = guard)
              AnalysisMode.TRANSIENT -> verifySim.runTransientBatch(proj, proj.simulationSettings.durationSec, proj.simulationSettings.timeStepSec, bundle, checkActive = guard)
              AnalysisMode.DC_OP -> verifySim.solveDcOperatingPoint(proj, bundle)
            }
          }
        if (!isActive || simRunId != runId) return@launch
        val (passed, message) = withContext(Dispatchers.Default) { challenge.verifyFixWithBundle(snap, proj, bundle) }
        val stress = withContext(Dispatchers.Default) { OverstressAnalyzer.analyze(proj, snap) }
        if (recordProgress) {
          preferencesRepository.recordTroubleProgress(challenge.id, passed, hintsUsed)
        }
        if (!isActive || simRunId != runId) return@launch
        _uiState.update { cur ->
          if (cur.circuitRevision == rev) {
            solvedRevision = rev
            cur.copy(simulation = snap, overstressSummary = stress)
          } else {
            cur
          }
        }
        onResult(passed, message, snap)
      }
  }

  fun verifyCustomLab(
    spec: CustomLabSpec,
    onResult: (CustomLabEvaluationResult, SimulationSnapshot) -> Unit,
  ) {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val stSnapshot = _uiState.value
        val rev = stSnapshot.circuitRevision
        val targetSettings = spec.repairedProject.simulationSettings
        val proj =
          stSnapshot.project.copy(
            simulationSettings =
              stSnapshot.project.simulationSettings.copy(
                analysisMode = targetSettings.analysisMode,
                timeStepSec = targetSettings.timeStepSec,
                durationSec = targetSettings.durationSec,
                acStartHz = targetSettings.acStartHz,
                acStopHz = targetSettings.acStopHz,
                acPointsPerDecade = targetSettings.acPointsPerDecade,
              )
          )
        val bundle = localizationBundle
        val verifySim = CircuitSimulator()
        val snap =
          withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            val guard = {
              ctx.ensureActive()
              if (simRunId != runId) throw kotlinx.coroutines.CancellationException("Superseded")
            }
            when (targetSettings.analysisMode) {
              AnalysisMode.AC_SWEEP -> verifySim.runAcAnalysis(proj, bundle, checkActive = guard)
              AnalysisMode.TRANSIENT ->
                verifySim.runTransientBatch(proj, proj.simulationSettings.durationSec, proj.simulationSettings.timeStepSec, bundle, checkActive = guard)
              AnalysisMode.DC_OP -> verifySim.solveDcOperatingPoint(proj, bundle)
            }
          }
        if (!isActive || simRunId != runId) return@launch
        val stress = withContext(Dispatchers.Default) { OverstressAnalyzer.analyze(proj, snap) }
        val eval = withContext(Dispatchers.Default) { CustomLabEvaluator.evaluate(spec.verificationRules, proj, snap, stress) }
        if (!isActive || simRunId != runId) return@launch
        _uiState.update { cur ->
          if (cur.circuitRevision == rev) {
            solvedRevision = rev
            cur.copy(simulation = snap, overstressSummary = stress)
          } else {
            cur
          }
        }
        onResult(eval, snap)
      }
  }

  private fun refreshConnectivityWarnings() {
    val st = _uiState.value
    val rev = st.circuitRevision
    val loadSeq = st.loadSequence
    val proj = st.project
    val bundle = localizationBundle
    val hadFreshSolve = solvedRevision == rev || st.simulation.status == SimulationStatus.RUNNING
    connectivityJob?.cancel()
    connectivityJob =
      viewModelScope.launch {
        val (conn, stress) =
          withContext(Dispatchers.Default) {
            val c = ConnectivityAnalyzer.analyzeProject(proj, bundle?.ui, bundle)
            if (hadFreshSolve) {
              val prelimSnap = st.simulation.copy(netByTerminal = c.netByTerminal, warnings = c.warnings)
              c to OverstressAnalyzer.analyze(proj, prelimSnap)
            } else {
              c to null
            }
          }
        _uiState.update { cur ->
          if (!isActive || cur.circuitRevision != rev || cur.loadSequence != loadSeq) return@update cur
          val isFresh = solvedRevision == rev || cur.simulation.status == SimulationStatus.RUNNING
          val updatedSnap =
            if (isFresh) {
              cur.simulation.copy(
                netByTerminal = conn.netByTerminal,
                warnings = conn.warnings,
              )
            } else {
              SimulationSnapshot(
                status = cur.simulation.status,
                analysisMode = cur.project.simulationSettings.analysisMode,
                converged = false,
                netByTerminal = conn.netByTerminal,
                warnings = conn.warnings,
              )
            }
          cur.copy(
            simulation = updatedSnap,
            overstressSummary = if (isFresh) stress else null,
          )
        }
      }
  }

  private fun captureEditState(p: CircuitProject): CircuitEditState =
    CircuitEditState(
      components = p.components,
      wires = p.wires,
      annotations = p.annotations,
      netLabels = p.netLabels,
      tolerances = p.tolerances,
      subcircuitDefinitions = p.subcircuitDefinitions,
      breadboardState = p.breadboardState,
      simulationSettings = p.simulationSettings,
      snapshots = p.snapshots,
      preferredVisualization = p.preferredVisualization,
    )

  private fun commitProjectEdit(
    pushUndo: Boolean = true,
    syncBreadboard: Boolean = _uiState.value.visualizationMode == VisualizationMode.BREADBOARD,
    transform: (CircuitProject) -> CircuitProject,
  ) {
    val current = _uiState.value.project
    if (pushUndo) {
      undoRedo.push(captureEditState(current))
    }
    var next = transform(current).copy(updatedAtMillis = System.currentTimeMillis())
    if (syncBreadboard && next.breadboardState != null) {
      next = next.copy(breadboardState = BreadboardEngine.ensureSynchronizedLayout(next))
    }
    _uiState.update {
      it.copy(
        project = next,
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        autoLayoutPreviewPlan = null,
        circuitRevision = it.circuitRevision + 1L,
      )
    }
    if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) {
      scheduleAutoSave(next)
    }
    if (_uiState.value.simulation.status == SimulationStatus.RUNNING) {
      refreshLiveAfterEdit()
    } else {
      viewModelScope.launch {
        val autoSim = preferencesRepository.preferences.first().autoSimulateOnEdit
        if (autoSim && next.simulationSettings.analysisMode == AnalysisMode.DC_OP) {
          runSingleDcOp()
        } else {
          refreshConnectivityWarnings()
        }
      }
    }
  }

  private fun scheduleAutoSave(project: CircuitProject) {
    autoSaveJob?.cancel()
    autoSaveJob =
      viewModelScope.launch {
        delay(250L)
        val encoded = withContext(Dispatchers.Default) { CircuitJsonSerializer.encode(project) }
        preferencesRepository.saveRecoverySnapshot(encoded)
        delay(350L)
        if (preferencesRepository.preferences.first().autoSaveEnabled) {
          projectRepository.saveProject(project)
        }
      }
  }

  fun saveNow() {
    if (_uiState.value.activeSubcircuitStack.isNotEmpty()) {
      showToast(uiStrings()?.get("vm_exit_subcircuit_to_save") ?: "Exit subcircuit block to save project")
      return
    }
    if (saveNowJob?.isActive == true) return
    val state = _uiState.value
    val proj = state.project
    val wasSandbox = state.isSandboxLesson
    val toSave =
      if (wasSandbox) proj.copy(id = UUID.randomUUID().toString(), isDemo = false, updatedAtMillis = System.currentTimeMillis())
      else proj.copy(updatedAtMillis = System.currentTimeMillis())
    if (wasSandbox) {
      _uiState.update { cur ->
        if (cur.project.id == proj.id) cur.copy(project = toSave, isSandboxLesson = false) else cur
      }
    }
    saveNowJob =
      viewModelScope.launch {
        projectRepository.saveProject(toSave)
        preferencesRepository.saveRecoverySnapshot(null)
        val displayName = localizationBundle?.projectDisplayName(toSave) ?: toSave.name
        showToast(uiStrings()?.format("vm_saved_workbench", displayName) ?: "Saved $displayName to Workbench")
      }
  }

  fun undo() {
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    val current = _uiState.value.project
    val prev = undoRedo.undo(captureEditState(current)) ?: return
    val nextVis = prev.preferredVisualization ?: _uiState.value.visualizationMode
    val next =
      current.copy(
        components = prev.components,
        wires = prev.wires,
        annotations = prev.annotations,
        netLabels = prev.netLabels,
        tolerances = prev.tolerances,
        subcircuitDefinitions = prev.subcircuitDefinitions,
        breadboardState = prev.breadboardState,
        simulationSettings = prev.simulationSettings ?: current.simulationSettings,
        snapshots = prev.snapshots ?: current.snapshots,
        preferredVisualization = nextVis,
      )
    val remainingIds = next.components.map { it.id }.toSet()
    _uiState.update {
      it.copy(
        project = next,
        visualizationMode = nextVis,
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        selectedAnnotationId = null,
        highlightedAnalysisIds = it.highlightedAnalysisIds.filter { hid -> hid in remainingIds }.toSet(),
        wireConnectSource = it.wireConnectSource?.takeIf { src -> src.componentId in remainingIds },
        longPressMenuComponentId = it.longPressMenuComponentId?.takeIf { lid -> lid in remainingIds },
        showInspectorSheet = false,
        showQuickValueDialog = false,
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        autoLayoutPreviewPlan = null,
        circuitRevision = it.circuitRevision + 1L,
      )
    }
    if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) scheduleAutoSave(next)
    refreshConnectivityWarnings()
  }

  fun redo() {
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    val current = _uiState.value.project
    val nextState = undoRedo.redo(captureEditState(current)) ?: return
    val nextVis = nextState.preferredVisualization ?: _uiState.value.visualizationMode
    val next =
      current.copy(
        components = nextState.components,
        wires = nextState.wires,
        annotations = nextState.annotations,
        netLabels = nextState.netLabels,
        tolerances = nextState.tolerances,
        subcircuitDefinitions = nextState.subcircuitDefinitions,
        breadboardState = nextState.breadboardState,
        simulationSettings = nextState.simulationSettings ?: current.simulationSettings,
        snapshots = nextState.snapshots ?: current.snapshots,
        preferredVisualization = nextVis,
      )
    val remainingIds = next.components.map { it.id }.toSet()
    _uiState.update {
      it.copy(
        project = next,
        visualizationMode = nextVis,
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        selectedAnnotationId = null,
        highlightedAnalysisIds = it.highlightedAnalysisIds.filter { hid -> hid in remainingIds }.toSet(),
        wireConnectSource = it.wireConnectSource?.takeIf { src -> src.componentId in remainingIds },
        longPressMenuComponentId = it.longPressMenuComponentId?.takeIf { lid -> lid in remainingIds },
        showInspectorSheet = false,
        showQuickValueDialog = false,
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        autoLayoutPreviewPlan = null,
        circuitRevision = it.circuitRevision + 1L,
      )
    }
    if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) scheduleAutoSave(next)
    refreshConnectivityWarnings()
  }

  fun setVisualizationMode(mode: VisualizationMode) {
    _uiState.update { it.copy(visualizationMode = mode) }
    commitProjectEdit(pushUndo = false, syncBreadboard = false) { p ->
      val nextBb =
        if (mode == VisualizationMode.BREADBOARD) BreadboardEngine.ensureSynchronizedLayout(p)
        else p.breadboardState
      p.copy(preferredVisualization = mode, breadboardState = nextBb)
    }
  }

  fun setOverlayMode(mode: ElectricalOverlayMode) {
    _uiState.update { it.copy(overlayMode = mode) }
  }

  fun highlightComponentFromAnalysis(componentId: String?) {
    _uiState.update {
      it.copy(
        highlightedAnalysisIds = if (componentId != null) setOf(componentId) else emptySet(),
        selectedComponentIds = if (componentId != null) setOf(componentId) else it.selectedComponentIds,
      )
    }
  }

  fun selectAll() {
    val ids = _uiState.value.project.components.map { it.id }.toSet()
    _uiState.update { it.copy(selectedComponentIds = ids, selectedWireId = null, selectedAnnotationId = null) }
  }

  fun clearSelectionAndConnect() {
    _uiState.update {
      it.copy(
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        selectedAnnotationId = null,
        highlightedAnalysisIds = emptySet(),
        wireConnectSource = null,
        activeTool = EditorTool.INTERACT,
      )
    }
  }

  fun adjustZoom(multiplier: Float) {
    val nextZ = (_uiState.value.zoom * multiplier).coerceIn(0.35f, 3.2f)
    _uiState.update { it.copy(zoom = nextZ) }
  }

  fun setActiveTool(tool: EditorTool) {
    _uiState.update { it.copy(activeTool = tool) }
  }

  fun updatePanZoom(pan: Offset, zoom: Float) {
    _uiState.update { it.copy(panOffsetPx = pan, zoom = zoom) }
  }

  fun fitToScreen() {
    val metrics = lastViewportMetrics
    if (metrics != null) {
      fitToScreen(metrics.first, metrics.second, metrics.third)
    } else {
      fitToScreen(960f, 720f, 48f)
    }
  }

  fun fitToScreen(viewportWidthPx: Float, viewportHeightPx: Float, baseCellPx: Float) {
    if (viewportWidthPx > 0f && viewportHeightPx > 0f && baseCellPx > 0f) {
      lastViewportMetrics = Triple(viewportWidthPx, viewportHeightPx, baseCellPx)
    }
    val comps = _uiState.value.project.components
    if (comps.isEmpty()) {
      _uiState.update { it.copy(panOffsetPx = Offset.Zero, zoom = 1.0f) }
      return
    }
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    val subcircuits = _uiState.value.project.subcircuitDefinitions
    for (comp in comps) {
      val def = ComponentCatalog.resolve(comp, subcircuits)
      val (bw, bh) =
        if (def != null) GeometryHelper.rotatedBounds(def, comp.rotationDeg)
        else 2f to 2f
      minX = minOf(minX, comp.x - bw * 0.5f)
      maxX = maxOf(maxX, comp.x + bw * 0.5f)
      minY = minOf(minY, comp.y - bh * 0.5f)
      maxY = maxOf(maxY, comp.y + bh * 0.5f)
      def?.pins?.forEach { pin ->
        val wp = GeometryHelper.pinWorldPosition(comp, pin)
        minX = minOf(minX, wp.x)
        maxX = maxOf(maxX, wp.x)
        minY = minOf(minY, wp.y)
        maxY = maxOf(maxY, wp.y)
      }
    }

    // Add breathing room for labels, pins, and wire elbows around outer components
    val paddedMinX = minX - 1.4f
    val paddedMaxX = maxX + 1.4f
    val paddedMinY = minY - 1.6f
    val paddedMaxY = maxY + 1.4f

    val worldW = (paddedMaxX - paddedMinX).coerceAtLeast(4f)
    val worldH = (paddedMaxY - paddedMinY).coerceAtLeast(4f)
    val centerWorldX = (paddedMinX + paddedMaxX) * 0.5f
    val centerWorldY = (paddedMinY + paddedMaxY) * 0.5f

    val usableW = (viewportWidthPx * 0.88f).coerceAtLeast(120f)
    val usableH = (viewportHeightPx * 0.84f).coerceAtLeast(120f)
    val cell = baseCellPx.coerceAtLeast(12f)
    val zoomX = usableW / (worldW * cell)
    val zoomY = usableH / (worldH * cell)
    val targetZoom = minOf(zoomX, zoomY).coerceIn(0.45f, 1.75f)
    val pan = Offset(-centerWorldX * cell * targetZoom, -centerWorldY * cell * targetZoom)
    _uiState.update { it.copy(panOffsetPx = pan, zoom = targetZoom) }
  }

  fun selectComponents(ids: Set<String>, wireId: String?) {
    _uiState.update {
      it.copy(
        selectedComponentIds = ids,
        selectedWireId = wireId,
        selectedAnnotationId = if (ids.isNotEmpty() || wireId != null) null else it.selectedAnnotationId,
      )
    }
  }

  fun addComponentAtCenter(def: ComponentDefinition, prefs: EditorPreferences) {
    val cellPx = effectiveCellPx(prefs)
    val centerWorldX = -_uiState.value.panOffsetPx.x / cellPx
    val centerWorldY = -_uiState.value.panOffsetPx.y / cellPx
    val countOffset = (_uiState.value.project.components.size % 5) - 2
    val x = GeometryHelper.snap(centerWorldX + countOffset * 1f, prefs.snapToGrid, 1f)
    val y = GeometryHelper.snap(centerWorldY + countOffset * 1f, prefs.snapToGrid, 1f)

    val existingLabels = _uiState.value.project.components.map { it.label }.toSet()
    var num = 1
    while ("${def.defaultPrefix}$num" in existingLabels) num++
    val newComp =
      PlacedComponent(
        id = UUID.randomUUID().toString(),
        typeId = def.typeId,
        label = "${def.defaultPrefix}$num",
        x = x,
        y = y,
        params = def.params.associate { it.key to it.defaultValue },
      )
    commitProjectEdit { p -> p.copy(components = p.components + newComp) }
    viewModelScope.launch { preferencesRepository.recordRecentComponent(def.typeId) }
    _uiState.update {
      it.copy(
        selectedComponentIds = if (prefs.autoCenterOnInsert) setOf(newComp.id) else emptySet(),
        selectedWireId = null,
        showPaletteSheet = false,
      )
    }
  }

  fun addCustomComponentAtCenter(customDef: CustomComponentDefinition, prefs: EditorPreferences) {
    val isThreePin = customDef.behavior == com.example.model.CustomComponentBehavior.POTENTIOMETER_DIVIDER
    val typeId = if (isThreePin) "custom_subcircuit_3pin" else "custom_subcircuit_2pin"
    val cellPx = effectiveCellPx(prefs)
    val centerWorldX = -_uiState.value.panOffsetPx.x / cellPx
    val centerWorldY = -_uiState.value.panOffsetPx.y / cellPx
    val x = GeometryHelper.snap(centerWorldX, prefs.snapToGrid, 1f)
    val y = GeometryHelper.snap(centerWorldY, prefs.snapToGrid, 1f)
    val existingLabels = _uiState.value.project.components.map { it.label }.toSet()
    var num = 1
    val prefix = customDef.shortPrefix.ifBlank { "SUB" }
    while ("$prefix$num" in existingLabels) num++
    val newComp =
      PlacedComponent(
        id = UUID.randomUUID().toString(),
        typeId = typeId,
        label = "$prefix$num",
        x = x,
        y = y,
        annotation = customDef.name,
        customComponentId = customDef.id,
        params =
          mapOf(
            "behavior" to customDef.behavior.name,
            "resistanceOhms" to customDef.resistanceOhms.toString(),
            "voltageVolts" to customDef.voltageVolts.toString(),
            "forwardDropVolts" to customDef.forwardDropVolts.toString(),
            "dividerRatio" to customDef.dividerRatio.toString(),
          ),
      )
    commitProjectEdit { p -> p.copy(components = p.components + newComp) }
    _uiState.update {
      it.copy(
        selectedComponentIds = setOf(newComp.id),
        selectedWireId = null,
        showPaletteSheet = false,
      )
    }
    showToast(uiStrings()?.format("vm_placed_custom", customDef.name) ?: "Placed custom block ${customDef.name}")
  }

  fun toggleFavoritePart(typeId: String) {
    viewModelScope.launch { preferencesRepository.toggleFavoriteComponent(typeId) }
  }

  fun saveCustomComponent(def: CustomComponentDefinition) {
    viewModelScope.launch {
      preferencesRepository.saveCustomComponent(def)
      showToast(uiStrings()?.format("vm_saved_custom", def.name) ?: "Saved custom block ${def.name}")
    }
  }

  fun moveComponentsLive(newPositions: Map<String, Pair<Float, Float>>, pushUndoNow: Boolean) {
    if (pushUndoNow) {
      undoRedo.push(captureEditState(_uiState.value.project))
      componentDragBeforeState = null
    } else if (componentDragBeforeState == null) {
      componentDragBeforeState = captureEditState(_uiState.value.project)
    }
    _uiState.update { st ->
      val updated =
        st.project.components.map { c ->
          val pos = newPositions[c.id]
          if (pos != null) c.copy(x = pos.first, y = pos.second) else c
        }
      st.copy(
        project = st.project.copy(components = updated),
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        circuitRevision = if (pushUndoNow) st.circuitRevision + 1L else st.circuitRevision,
      )
    }
    if (pushUndoNow) {
      val after = _uiState.value.project
      if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) {
        scheduleAutoSave(after)
      }
      refreshConnectivityWarnings()
    }
  }

  fun commitComponentMove() {
    val before = componentDragBeforeState
    componentDragBeforeState = null
    if (before != null) {
      val after = _uiState.value.project
      if (before.components != after.components) {
        undoRedo.push(before)
        _uiState.update {
          it.copy(
            canUndo = undoRedo.canUndo,
            canRedo = undoRedo.canRedo,
            circuitRevision = it.circuitRevision + 1L,
          )
        }
        if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) {
          scheduleAutoSave(after)
        }
        refreshConnectivityWarnings()
      }
    }
  }

  fun rotateSelected() {
    val existingIds = _uiState.value.project.components.map { it.id }.toSet()
    val ids = _uiState.value.selectedComponentIds.filter { it in existingIds }.toSet()
    if (ids.size != _uiState.value.selectedComponentIds.size) {
      _uiState.update { it.copy(selectedComponentIds = ids) }
    }
    if (ids.isEmpty()) return
    commitProjectEdit { p ->
      val sel = p.components.filter { it.id in ids }
      if (sel.isEmpty()) return@commitProjectEdit p
      if (sel.size == 1) {
        val targetId = sel.first().id
        p.copy(
          components =
            p.components.map { c ->
              if (c.id == targetId) c.copy(rotationDeg = (c.rotationDeg + 90) % 360) else c
            }
        )
      } else {
        val cx = sel.map { it.x }.average().toFloat()
        val cy = sel.map { it.y }.average().toFloat()
        p.copy(
          components =
            p.components.map { c ->
              if (c.id in ids) {
                val dx = c.x - cx
                val dy = c.y - cy
                val nx = kotlin.math.round(cx - dy)
                val ny = kotlin.math.round(cy + dx)
                c.copy(x = nx, y = ny, rotationDeg = (c.rotationDeg + 90) % 360)
              } else c
            }
        )
      }
    }
  }

  fun mirrorSelected() {
    val existingIds = _uiState.value.project.components.map { it.id }.toSet()
    val ids = _uiState.value.selectedComponentIds.filter { it in existingIds }.toSet()
    if (ids.size != _uiState.value.selectedComponentIds.size) {
      _uiState.update { it.copy(selectedComponentIds = ids) }
    }
    if (ids.isEmpty()) return
    commitProjectEdit { p ->
      p.copy(
        components =
          p.components.map { c ->
            if (c.id in ids) c.copy(mirrored = !c.mirrored) else c
          }
      )
    }
  }

  fun deleteSelected() {
    val state = _uiState.value
    val existingCompIds = state.project.components.map { it.id }.toSet()
    val compIds = state.selectedComponentIds.filter { it in existingCompIds }.toSet()
    val wireId = state.selectedWireId?.takeIf { wid -> state.project.wires.any { it.id == wid } }
    if (compIds.isEmpty() && wireId == null) {
      if (state.selectedComponentIds.isNotEmpty() || state.selectedWireId != null) {
        _uiState.update { it.copy(selectedComponentIds = emptySet(), selectedWireId = null) }
      }
      return
    }
    commitProjectEdit { p ->
      p.copy(
        components = p.components.filterNot { it.id in compIds },
        wires =
          p.wires.filterNot { w ->
            w.id == wireId || w.fromComponentId in compIds || w.toComponentId in compIds
          },
        tolerances = p.tolerances.filterKeys { it !in compIds },
      )
    }
    _uiState.update {
      it.copy(
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        highlightedAnalysisIds = it.highlightedAnalysisIds - compIds,
        wireConnectSource = it.wireConnectSource?.takeIf { src -> src.componentId !in compIds },
        longPressMenuComponentId = it.longPressMenuComponentId?.takeIf { lid -> lid !in compIds },
        showInspectorSheet = false,
        showQuickValueDialog = false,
      )
    }
  }

  fun copySelected() {
    val ids = _uiState.value.selectedComponentIds
    if (ids.isEmpty()) return
    clipboard = _uiState.value.project.components.filter { it.id in ids }
    clipboardWires = _uiState.value.project.wires.filter { it.fromComponentId in ids && it.toComponentId in ids }
    _uiState.update { it.copy(hasClipboard = clipboard.isNotEmpty()) }
    showToast(uiStrings()?.format("vm_copied_parts", clipboard.size) ?: "Copied ${clipboard.size} component(s)")
  }

  fun pasteClipboard() {
    if (clipboard.isEmpty()) return
    val existingLabels = _uiState.value.project.components.map { it.label }.toMutableSet()
    val idMap = mutableMapOf<String, String>()
    val subcircuits = _uiState.value.project.subcircuitDefinitions
    val newComps =
      clipboard.map { src ->
        val def = ComponentCatalog.resolve(src, subcircuits)
        val prefix = def?.defaultPrefix ?: "X"
        var n = 1
        while ("$prefix$n" in existingLabels) n++
        val lbl = "$prefix$n"
        existingLabels.add(lbl)
        val newId = UUID.randomUUID().toString()
        idMap[src.id] = newId
        src.copy(
          id = newId,
          label = lbl,
          x = src.x + 2f,
          y = src.y + 2f,
        )
      }
    val newWires =
      clipboardWires.mapNotNull { w ->
        val newFrom = idMap[w.fromComponentId] ?: return@mapNotNull null
        val newTo = idMap[w.toComponentId] ?: return@mapNotNull null
        w.copy(
          id = UUID.randomUUID().toString(),
          fromComponentId = newFrom,
          toComponentId = newTo,
          waypoints = w.waypoints.map { WirePoint(it.x + 2f, it.y + 2f) },
        )
      }
    commitProjectEdit { p -> p.copy(components = p.components + newComps, wires = p.wires + newWires) }
    _uiState.update { it.copy(selectedComponentIds = newComps.map { c -> c.id }.toSet()) }
  }

  fun duplicateSelected() {
    copySelected()
    pasteClipboard()
  }

  fun alignSelectedHorizontalCenter() {
    val proj = _uiState.value.project
    val sel = proj.components.filter { it.id in _uiState.value.selectedComponentIds }
    if (sel.size < 2) return
    val ids = sel.map { it.id }.toSet()
    val avgY = kotlin.math.round(sel.map { it.y }.average()).toFloat()
    commitProjectEdit { p ->
      p.copy(components = p.components.map { if (it.id in ids) it.copy(y = avgY) else it })
    }
  }

  fun alignSelectedVerticalCenter() {
    val proj = _uiState.value.project
    val sel = proj.components.filter { it.id in _uiState.value.selectedComponentIds }
    if (sel.size < 2) return
    val ids = sel.map { it.id }.toSet()
    val avgX = kotlin.math.round(sel.map { it.x }.average()).toFloat()
    commitProjectEdit { p ->
      p.copy(components = p.components.map { if (it.id in ids) it.copy(x = avgX) else it })
    }
  }

  fun distributeSelectedHorizontally() {
    val proj = _uiState.value.project
    val sorted = proj.components.filter { it.id in _uiState.value.selectedComponentIds }.sortedBy { it.x }
    if (sorted.size < 3) return
    val minX = sorted.first().x
    val maxX = sorted.last().x
    val step = (maxX - minX) / (sorted.size - 1)
    val newXs = sorted.mapIndexed { idx, comp -> comp.id to kotlin.math.round(minX + idx * step) }.toMap()
    commitProjectEdit { p ->
      p.copy(components = p.components.map { c -> newXs[c.id]?.let { nx -> c.copy(x = nx) } ?: c })
    }
  }

  fun createWire(fromCompId: String, fromPinId: String, toCompId: String, toPinId: String) {
    // Prevent duplicate identical wire
    val dup =
      _uiState.value.project.wires.any {
        (it.fromComponentId == fromCompId && it.fromPinId == fromPinId && it.toComponentId == toCompId && it.toPinId == toPinId) ||
          (it.fromComponentId == toCompId && it.fromPinId == toPinId && it.toComponentId == fromCompId && it.toPinId == fromPinId)
      }
    if (dup) return
    val newWire =
      Wire(
        id = UUID.randomUUID().toString(),
        fromComponentId = fromCompId,
        fromPinId = fromPinId,
        toComponentId = toCompId,
        toPinId = toPinId,
      )
    commitProjectEdit { p -> p.copy(wires = p.wires + newWire) }
  }

  fun branchWireAtPoint(
    fromCompId: String,
    fromPinId: String,
    targetWire: Wire,
    splitPoint: WirePoint,
  ) {
    val junctionId = UUID.randomUUID().toString()
    val junction =
      PlacedComponent(
        id = junctionId,
        typeId = "junction",
        label = "J",
        x = splitPoint.x,
        y = splitPoint.y,
      )
    val wA =
      Wire(
        id = UUID.randomUUID().toString(),
        fromComponentId = targetWire.fromComponentId,
        fromPinId = targetWire.fromPinId,
        toComponentId = junctionId,
        toPinId = "node",
        colorTag = targetWire.colorTag,
      )
    val wB =
      Wire(
        id = UUID.randomUUID().toString(),
        fromComponentId = junctionId,
        fromPinId = "node",
        toComponentId = targetWire.toComponentId,
        toPinId = targetWire.toPinId,
        colorTag = targetWire.colorTag,
      )
    val wBranch =
      Wire(
        id = UUID.randomUUID().toString(),
        fromComponentId = fromCompId,
        fromPinId = fromPinId,
        toComponentId = junctionId,
        toPinId = "node",
      )
    commitProjectEdit { p ->
      p.copy(
        components = p.components + junction,
        wires = p.wires.filterNot { it.id == targetWire.id } + listOf(wA, wB, wBranch),
      )
    }
  }

  fun addBendToSelectedWire() {
    val wireId = _uiState.value.selectedWireId ?: return
    val proj = _uiState.value.project
    val wire = proj.wires.firstOrNull { it.id == wireId } ?: return
    val resolveComp: (PlacedComponent) -> ComponentDefinition? = { ComponentCatalog.resolve(it, proj.subcircuitDefinitions) }
    val routedMap = GeometryHelper.routeAllWires(proj.wires, proj.components, ComponentCatalog::find, resolveComponent = resolveComp)
    val pts = routedMap[wireId] ?: GeometryHelper.wirePointsFor(wire, proj.components.associateBy { it.id }, ComponentCatalog::find, resolveComp) ?: return
    if (pts.size < 2) return
    val segIdx =
      (0 until pts.lastIndex).maxByOrNull { i ->
        kotlin.math.hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
      } ?: 0
    val a = pts[segIdx]
    val b = pts[segIdx + 1]
    val isHoriz = kotlin.math.abs(a.y - b.y) <= kotlin.math.abs(a.x - b.x)
    val midX = (a.x + b.x) * 0.5f
    val midY = (a.y + b.y) * 0.5f
    val target = if (isHoriz) WirePoint(midX, midY + 1f) else WirePoint(midX + 1f, midY)
    val nextWaypoints = GeometryHelper.moveWireSegmentMidpoint(pts, segIdx, target)
    commitProjectEdit { p ->
      p.copy(
        wires = p.wires.map { w -> if (w.id == wireId) w.copy(waypoints = nextWaypoints) else w },
      )
    }
  }

  fun startWireBendEdit() {
    if (wireBendBeforeState == null) {
      wireBendBeforeState = captureEditState(_uiState.value.project)
    }
  }

  fun updateWireWaypointsLive(wireId: String, waypoints: List<WirePoint>) {
    _uiState.update { st ->
      val updatedWires = st.project.wires.map { w -> if (w.id == wireId) w.copy(waypoints = waypoints) else w }
      st.copy(project = st.project.copy(wires = updatedWires))
    }
  }

  fun commitWireBendEdit() {
    val before = wireBendBeforeState
    wireBendBeforeState = null
    if (before != null) {
      val after = _uiState.value.project
      if (before.wires != after.wires) {
        undoRedo.push(before)
        _uiState.update {
          it.copy(
            canUndo = undoRedo.canUndo,
            canRedo = undoRedo.canRedo,
            circuitRevision = it.circuitRevision + 1L,
          )
        }
        if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) {
          scheduleAutoSave(after)
        }
        refreshConnectivityWarnings()
      }
    }
  }

  fun removeWireBendCorner(wireId: String, cornerIndex: Int) {
    val proj = _uiState.value.project
    val wire = proj.wires.firstOrNull { it.id == wireId } ?: return
    val resolveComp: (PlacedComponent) -> ComponentDefinition? = { ComponentCatalog.resolve(it, proj.subcircuitDefinitions) }
    val routed = GeometryHelper.routeAllWires(proj.wires, proj.components, ComponentCatalog::find, resolveComponent = resolveComp)[wireId]
      ?: GeometryHelper.wirePointsFor(wire, proj.components.associateBy { it.id }, ComponentCatalog::find, resolveComp)
      ?: return
    val nextWaypoints = GeometryHelper.removeWireCorner(routed, cornerIndex)
    commitProjectEdit { p ->
      p.copy(wires = p.wires.map { w -> if (w.id == wireId) w.copy(waypoints = nextWaypoints) else w })
    }
  }

  fun clearSelectedWireWaypoints() {
    val wireId = _uiState.value.selectedWireId ?: return
    commitProjectEdit { p ->
      p.copy(wires = p.wires.map { w -> if (w.id == wireId) w.copy(waypoints = emptyList()) else w })
    }
  }

  fun setSelectedWireColor(colorTag: String) {
    val wireId = _uiState.value.selectedWireId ?: return
    commitProjectEdit { p ->
      p.copy(wires = p.wires.map { if (it.id == wireId) it.copy(colorTag = colorTag) else it })
    }
  }

  fun updateComponentProperties(
    componentId: String,
    newLabel: String,
    newAnnotation: String,
    newParams: Map<String, String>,
  ) {
    commitProjectEdit { p ->
      p.copy(
        components =
          p.components.map { c ->
            if (c.id == componentId) c.copy(label = newLabel.ifBlank { c.label }, annotation = newAnnotation, params = newParams)
            else c
          }
      )
    }
  }

  fun updateSingleParam(componentId: String, key: String, rawValue: String) {
    commitProjectEdit { p ->
      p.copy(
        components =
          p.components.map { c ->
            if (c.id == componentId) c.copy(params = c.params + (key to rawValue))
            else c
          }
      )
    }
  }

  fun updateComponentParams(componentId: String, updates: Map<String, String>) {
    if (updates.isEmpty()) return
    commitProjectEdit { p ->
      p.copy(
        components =
          p.components.map { c ->
            if (c.id == componentId) c.copy(params = c.params + updates)
            else c
          }
      )
    }
  }

  fun beginWireConnect(componentId: String, pinId: String? = null) {
    val proj = _uiState.value.project
    val comp = proj.components.firstOrNull { it.id == componentId } ?: return
    val def = ComponentCatalog.resolve(comp, proj.subcircuitDefinitions) ?: return
    val pin = (pinId?.let { id -> def.pins.firstOrNull { it.id == id } } ?: def.pins.firstOrNull()) ?: return
    val worldPin = GeometryHelper.pinWorldPosition(comp, pin)
    _uiState.update {
      it.copy(
        wireConnectSource = worldPin,
        selectedComponentIds = setOf(componentId),
        selectedWireId = null,
      )
    }
  }

  fun completeWireConnect(targetCompId: String, targetPinId: String) {
    val src = _uiState.value.wireConnectSource ?: return
    if (src.componentId == targetCompId && src.pin.id == targetPinId) {
      cancelWireConnect()
      return
    }
    createWire(src.componentId, src.pin.id, targetCompId, targetPinId)
    _uiState.update { it.copy(wireConnectSource = null) }
    showToast(uiStrings()?.format("vm_connected_pin", src.pin.name) ?: "Connected ${src.pin.name} → target pin")
  }

  fun cancelWireConnect() {
    _uiState.update { it.copy(wireConnectSource = null) }
  }

  fun toggleInteractiveComponent(comp: PlacedComponent) {
    val proj = _uiState.value.project
    val def = ComponentCatalog.resolve(comp, proj.subcircuitDefinitions) ?: return
    when (comp.typeId) {
      "spst_switch", "push_button", "toggle_switch", "dpst_switch" -> {
        val cur = UnitFormatter.getBool(def, comp.params, "closed")
        updateComponentProperties(comp.id, comp.label, comp.annotation, comp.params + ("closed" to (!cur).toString()))
      }
      "spdt_switch", "dpdt_switch" -> {
        val cur = UnitFormatter.getString(def, comp.params, "position")
        val next = if (cur == "A") "B" else "A"
        updateComponentProperties(comp.id, comp.label, comp.annotation, comp.params + ("position" to next))
      }
      "rotary_switch" -> {
        val cur = UnitFormatter.getString(def, comp.params, "position").toIntOrNull()?.coerceIn(1, 4) ?: 1
        val next = ((cur % 4) + 1).toString()
        updateComponentProperties(comp.id, comp.label, comp.annotation, comp.params + ("position" to next))
      }
      "dip_switch_4" -> {
        val cur = UnitFormatter.getBool(def, comp.params, "sw1")
        updateComponentProperties(comp.id, comp.label, comp.annotation, comp.params + ("sw1" to (!cur).toString()))
      }
      "logic_switch" -> {
        val cur = UnitFormatter.getBool(def, comp.params, "state")
        updateComponentProperties(comp.id, comp.label, comp.annotation, comp.params + ("state" to (!cur).toString()))
      }
      else -> {
        _uiState.update { it.copy(selectedComponentIds = setOf(comp.id), showInspectorSheet = true) }
      }
    }
  }

  // --- SIMULATION CONTROL ---
  fun startSimulation() {
    val currentStatus = _uiState.value.simulation.status
    if (currentStatus == SimulationStatus.RUNNING) return
    val mode = _uiState.value.project.simulationSettings.analysisMode
    when (mode) {
      AnalysisMode.DC_OP -> runSingleDcOp()
      AnalysisMode.AC_SWEEP -> runAcSweep()
      AnalysisMode.TRANSIENT -> runLiveTransient()
    }
  }

  fun togglePlayPauseSimulation() {
    if (_uiState.value.simulation.status == SimulationStatus.RUNNING) {
      pauseSimulation()
    } else {
      startSimulation()
    }
  }

  private fun runSingleDcOp() {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val stSnapshot = _uiState.value
        val rev = stSnapshot.circuitRevision
        val proj = stSnapshot.project
        val bundle = localizationBundle
        val snap = withContext(Dispatchers.Default) { simulator.solveDcOperatingPoint(proj, bundle) }
        val stress = withContext(Dispatchers.Default) { OverstressAnalyzer.analyze(proj, snap) }
        if (isActive && simRunId == runId) {
          _uiState.update { cur ->
            if (cur.circuitRevision == rev) solvedRevision = rev
            cur.copy(simulation = snap, overstressSummary = stress)
          }
        }
      }
  }

  private fun runAcSweep() {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val stSnapshot = _uiState.value
        val rev = stSnapshot.circuitRevision
        val proj = stSnapshot.project
        val bundle = localizationBundle
        val snap = withContext(Dispatchers.Default) { simulator.runAcAnalysis(proj, bundle) }
        val stress = withContext(Dispatchers.Default) { OverstressAnalyzer.analyze(proj, snap) }
        if (isActive && simRunId == runId) {
          _uiState.update { cur ->
            if (cur.circuitRevision == rev) solvedRevision = rev
            cur.copy(
              simulation = snap,
              overstressSummary = stress,
              showAcPlotSheet = snap.acSweepPoints.isNotEmpty(),
            )
          }
        }
      }
  }

  private fun runLiveTransient() {
    simJob?.cancel()
    val runId = ++simRunId
    if (_uiState.value.simulation.status != SimulationStatus.PAUSED) {
      simulator.reset()
    }
    simJob =
      viewModelScope.launch {
        _uiState.update { it.copy(simulation = it.simulation.copy(status = SimulationStatus.RUNNING)) }
        var simDebtSec = 0.0
        var lastTickNs = System.nanoTime()
        while (isActive && simRunId == runId) {
          val nowNs = System.nanoTime()
          val elapsedRealSec = ((nowNs - lastTickNs) / 1_000_000_000.0).coerceIn(0.001, 0.1)
          lastTickNs = nowNs
          val stSnapshot = _uiState.value
          val rev = stSnapshot.circuitRevision
          val proj = stSnapshot.project
          val settings = proj.simulationSettings
          val dt = settings.timeStepSec.coerceIn(1e-6, 0.05)
          val speed = settings.speedMultiplier.coerceIn(0.1f, 8f)
          simDebtSec = (simDebtSec + elapsedRealSec * speed).coerceAtMost(200.0 * dt)
          val stepsNeeded = (simDebtSec / dt).toInt()
          if (stepsNeeded <= 0) {
            val waitMs = (((dt - simDebtSec) / speed) * 1000.0).toLong().coerceIn(10L, 120L)
            delay(waitMs)
            continue
          }
          val stepsToRun = stepsNeeded.coerceAtMost(200)
          simDebtSec -= stepsToRun * dt
          val bundle = localizationBundle
          val (snap, stress) =
            withContext(Dispatchers.Default) {
              val ctx = coroutineContext
              val s = simulator.stepTransient(proj, steps = stepsToRun, dtSec = dt, localization = bundle) { ctx.ensureActive() }
              s to OverstressAnalyzer.analyze(proj, s)
            }
          if (!isActive || simRunId != runId) break
          _uiState.update { cur ->
            if (cur.circuitRevision == rev) solvedRevision = rev
            cur.copy(simulation = snap, overstressSummary = stress)
          }
          if (snap.status == SimulationStatus.ERROR) break
          delay(16L)
        }
      }
  }

  fun pauseSimulation() {
    simRunId++
    simJob?.cancel()
    simJob = null
    _uiState.update {
      if (it.simulation.status == SimulationStatus.RUNNING) {
        it.copy(simulation = it.simulation.copy(status = SimulationStatus.PAUSED))
      } else it
    }
  }

  fun stopSimulation() {
    simRunId++
    simJob?.cancel()
    simJob = null
    solvedRevision = -1L
    simulator.reset()
    _uiState.update {
      it.copy(
        simulation =
          SimulationSnapshot(
            status = SimulationStatus.STOPPED,
            analysisMode = it.project.simulationSettings.analysisMode,
          )
      )
    }
    refreshConnectivityWarnings()
  }

  fun resetSimulation() {
    val wasRunning = _uiState.value.simulation.status == SimulationStatus.RUNNING
    stopSimulation()
    if (wasRunning) startSimulation()
  }

  private fun refreshLiveAfterEdit() {
    if (_uiState.value.simulation.status != SimulationStatus.RUNNING) return
    val mode = _uiState.value.project.simulationSettings.analysisMode
    if (mode == AnalysisMode.DC_OP) {
      runSingleDcOp()
    }
  }

  fun updateSimulationSettings(
    analysisMode: AnalysisMode,
    timeStepSec: Double,
    durationSec: Double,
    speedMultiplier: Float,
    acStartHz: Double,
    acStopHz: Double,
  ) {
    commitProjectEdit(pushUndo = false) { p ->
      val safeDt = (timeStepSec.takeIf { it.isFinite() } ?: p.simulationSettings.timeStepSec).coerceIn(1e-6, 0.05)
      val safeDur = (durationSec.takeIf { it.isFinite() } ?: p.simulationSettings.durationSec).coerceIn(1e-4, 60.0)
      val safeSpeed = (speedMultiplier.takeIf { it.isFinite() } ?: p.simulationSettings.speedMultiplier).coerceIn(0.25f, 5.0f)
      val safeStart = (acStartHz.takeIf { it.isFinite() } ?: p.simulationSettings.acStartHz).coerceAtLeast(0.1)
      val safeStop = (acStopHz.takeIf { it.isFinite() } ?: p.simulationSettings.acStopHz).coerceAtLeast(safeStart * 1.1)
      p.copy(
        simulationSettings =
          p.simulationSettings.copy(
            analysisMode = analysisMode,
            timeStepSec = safeDt,
            durationSec = safeDur,
            speedMultiplier = safeSpeed,
            acStartHz = safeStart,
            acStopHz = safeStop,
          )
      )
    }
  }

  fun runSingleDcOpNow() = runSingleDcOp()

  fun runTransientSnapshot(durationSec: Double, dtSec: Double) {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val stSnapshot = _uiState.value
        val rev = stSnapshot.circuitRevision
        val proj = stSnapshot.project
        val bundle = localizationBundle
        val snapSim = CircuitSimulator()
        val safeDur = (durationSec.takeIf { it.isFinite() && it > 0.0 } ?: proj.simulationSettings.durationSec).coerceIn(1e-4, 60.0)
        val safeDt = (dtSec.takeIf { it.isFinite() && it > 0.0 } ?: proj.simulationSettings.timeStepSec).coerceIn(1e-6, 0.05)
        val (snap, stress) =
          withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            val s =
              snapSim.runTransientBatch(proj, durationSec = safeDur, dtSec = safeDt, localization = bundle) {
                ctx.ensureActive()
                if (simRunId != runId) throw kotlinx.coroutines.CancellationException("Superseded")
              }
            s to OverstressAnalyzer.analyze(proj, s)
          }
        if (isActive && simRunId == runId) {
          _uiState.update { cur ->
            if (cur.circuitRevision == rev) solvedRevision = rev
            cur.copy(simulation = snap, overstressSummary = stress)
          }
        }
      }
  }

  fun runAcSweepCustom(startHz: Double, stopHz: Double, pointsPerDecade: Int) {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val safeStart = (startHz.takeIf { it.isFinite() && it > 0.0 } ?: 1.0).coerceAtLeast(0.1)
        val safeStop = (stopHz.takeIf { it.isFinite() && it > 0.0 } ?: 1e6).coerceAtLeast(safeStart * 1.1)
        val safePpd = pointsPerDecade.coerceIn(4, 60)
        val stSnapshot = _uiState.value
        val rev = stSnapshot.circuitRevision
        val proj =
          stSnapshot.project.copy(
            simulationSettings =
              stSnapshot.project.simulationSettings.copy(
                acStartHz = safeStart,
                acStopHz = safeStop,
                acPointsPerDecade = safePpd,
              )
          )
        val bundle = localizationBundle
        val acSim = CircuitSimulator()
        val (snap, stress) =
          withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            val s =
              acSim.runAcAnalysis(proj, bundle) {
                ctx.ensureActive()
                if (simRunId != runId) throw kotlinx.coroutines.CancellationException("Superseded")
              }
            s to OverstressAnalyzer.analyze(proj, s)
          }
        if (isActive && simRunId == runId) {
          _uiState.update { cur ->
            if (cur.circuitRevision == rev) solvedRevision = rev
            cur.copy(simulation = snap, overstressSummary = stress)
          }
        }
      }
  }

  fun runParameterSweep(
    componentId: String,
    paramKey: String,
    startVal: Double,
    stopVal: Double,
    steps: Int,
    logarithmic: Boolean,
    probeNetId: Int?,
  ) {
    paramSweepJob?.cancel()
    val runId = ++paramSweepRunId
    paramSweepJob =
      viewModelScope.launch {
        val proj = _uiState.value.project
        val comp = proj.components.firstOrNull { it.id == componentId }
        val bundle = localizationBundle
        val def = comp?.let { ComponentCatalog.resolve(it, proj.subcircuitDefinitions) }
        val paramObj = def?.params?.firstOrNull { it.key == paramKey }
        val paramDisplay = if (def != null && paramObj != null) bundle?.paramLabel(def.typeId, paramObj) ?: paramObj.label else paramKey
        val sweepSim = CircuitSimulator()
        val pts =
          withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            sweepSim.runParameterSweep(proj, componentId, paramKey, startVal, stopVal, steps, logarithmic, probeNetId, bundle) {
              ctx.ensureActive()
              if (paramSweepRunId != runId) throw kotlinx.coroutines.CancellationException("Superseded")
            }
          }
        if (isActive && paramSweepRunId == runId) {
          _uiState.update {
            it.copy(
              parameterSweepPoints = pts,
              parameterSweepLabel = "${comp?.label ?: (uiStrings()?.get("editor_part_fallback") ?: "Part")}.$paramDisplay",
            )
          }
        }
      }
  }

  fun computeTheveninForNets(netA: Int, netB: Int) {
    theveninJob?.cancel()
    val runId = ++theveninRunId
    theveninJob =
      viewModelScope.launch {
        val proj = _uiState.value.project
        val bundle = localizationBundle
        val res = withContext(Dispatchers.Default) { EquivalentCircuitSolver.computeTheveninNorton(proj, netA, netB, bundle) }
        if (isActive && theveninRunId == runId) {
          _uiState.update { it.copy(theveninResult = res) }
        }
      }
  }

  // --- CANVAS ANNOTATIONS & NET LABELS ---
  fun addAnnotation(text: String, colorTag: String = "amber") {
    val clean = text.trim()
    if (clean.isEmpty()) return
    val cellPx = effectiveCellPx()
    val cx = GeometryHelper.snap(-_uiState.value.panOffsetPx.x / cellPx, true, 1f)
    val cy = GeometryHelper.snap(-_uiState.value.panOffsetPx.y / cellPx - 2f, true, 1f)
    val ann = CanvasAnnotation(id = UUID.randomUUID().toString(), text = clean, x = cx, y = cy, colorTag = colorTag)
    commitProjectEdit { p -> p.copy(annotations = p.annotations + ann) }
    showToast(uiStrings()?.get("vm_added_note") ?: "Added canvas note")
  }

  fun selectAnnotation(annotationId: String?) {
    _uiState.update {
      it.copy(
        selectedAnnotationId = annotationId,
        selectedComponentIds = if (annotationId != null) emptySet() else it.selectedComponentIds,
        selectedWireId = if (annotationId != null) null else it.selectedWireId,
      )
    }
  }

  fun moveAnnotationLive(annotationId: String, x: Float, y: Float) {
    if (!x.isFinite() || !y.isFinite()) return
    if (annotationDragBeforeState == null) {
      annotationDragBeforeState = captureEditState(_uiState.value.project)
    }
    _uiState.update { st ->
      val updated =
        st.project.annotations.map { ann ->
          if (ann.id == annotationId) ann.copy(x = x, y = y) else ann
        }
      st.copy(
        project = st.project.copy(annotations = updated),
        selectedAnnotationId = annotationId,
        selectedComponentIds = emptySet(),
        selectedWireId = null,
      )
    }
  }

  fun commitAnnotationMove() {
    val before = annotationDragBeforeState
    annotationDragBeforeState = null
    if (before != null) {
      val after = _uiState.value.project
      if (before.annotations != after.annotations) {
        undoRedo.push(before)
        val updatedProj = after.copy(updatedAtMillis = System.currentTimeMillis())
        _uiState.update {
          it.copy(
            project = updatedProj,
            canUndo = undoRedo.canUndo,
            canRedo = undoRedo.canRedo,
            circuitRevision = it.circuitRevision + 1L,
          )
        }
        if (!_uiState.value.isSandboxLesson && _uiState.value.activeSubcircuitStack.isEmpty()) {
          scheduleAutoSave(updatedProj)
        }
      }
    }
  }

  fun updateAnnotation(id: String, text: String, colorTag: String) {
    val clean = text.trim()
    if (clean.isEmpty()) {
      deleteAnnotation(id)
      return
    }
    commitProjectEdit { p ->
      p.copy(annotations = p.annotations.map { if (it.id == id) it.copy(text = clean, colorTag = colorTag) else it })
    }
  }

  fun deleteAnnotation(id: String) {
    _uiState.update {
      if (it.selectedAnnotationId == id) it.copy(selectedAnnotationId = null) else it
    }
    commitProjectEdit { p -> p.copy(annotations = p.annotations.filterNot { it.id == id }) }
  }

  fun setNetLabel(netId: Int, label: String) {
    val key = netId.toString()
    commitProjectEdit { p ->
      val next = p.netLabels.toMutableMap()
      if (label.isBlank()) next.remove(key) else next[key] = label.trim()
      p.copy(netLabels = next)
    }
  }

  // --- SIMULATION SNAPSHOTS ---
  fun saveSimulationSnapshot(name: String) {
    viewModelScope.launch {
      val st = _uiState.value
      val proj = st.project
      val rev = st.circuitRevision
      val loadSeq = st.loadSequence
      val bundle = localizationBundle
      val hasFreshSolve =
        st.simulation.nodeVoltages.isNotEmpty() &&
          (solvedRevision == rev || st.simulation.status == SimulationStatus.RUNNING)
      val (solved, encodedJson) =
        withContext(Dispatchers.Default) {
          val simSnap =
            if (hasFreshSolve) st.simulation
            else CircuitSimulator().solveDcOperatingPoint(proj, bundle)
          val json = CircuitJsonSerializer.encode(proj.copy(snapshots = emptyList()))
          simSnap to json
        }
      val latest = _uiState.value
      if (latest.loadSequence != loadSeq || latest.project.id != proj.id) return@launch
      val defaultName =
        uiStrings()?.format("vm_snapshot_default", latest.project.snapshots.size + 1)
          ?: "Snapshot ${latest.project.snapshots.size + 1}"
      val cleanName = name.trim().ifBlank { defaultName }
      val rec =
        SimulationSnapshotRecord(
          id = UUID.randomUUID().toString(),
          name = cleanName,
          analysisMode = solved.analysisMode,
          totalPowerWatts = solved.totalPowerWatts,
          nodeCount = solved.nodeVoltages.size,
          projectJson = encodedJson,
          nodeVoltages = solved.nodeVoltages,
          componentPower = solved.componentStates.mapValues { it.value.powerWatts },
          componentCurrents = solved.componentStates.mapValues { it.value.branchCurrentAmps },
        )
      commitProjectEdit(pushUndo = false) { p -> p.copy(snapshots = listOf(rec) + p.snapshots) }
      showToast(uiStrings()?.format("vm_saved_snapshot", rec.name) ?: "Saved snapshot \"${rec.name}\"")
    }
  }

  fun restoreSnapshot(snapshotId: String) {
    val current = _uiState.value.project
    val rec = current.snapshots.firstOrNull { it.id == snapshotId } ?: return
    val parsed =
      rec.projectJson.takeIf { it.isNotBlank() }?.let { CircuitJsonSerializer.decode(it).getOrNull() }
    if (parsed == null) {
      showToast(uiStrings()?.get("import_toast_failed") ?: "Failed to restore snapshot")
      return
    }
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    val inBreadboardMode = _uiState.value.visualizationMode == VisualizationMode.BREADBOARD
    commitProjectEdit(syncBreadboard = false) { p ->
      val updated =
        p.copy(
          components = parsed.components,
          wires = parsed.wires,
          simulationSettings = parsed.simulationSettings,
          annotations = parsed.annotations,
          netLabels = parsed.netLabels,
          tolerances = parsed.tolerances,
          subcircuitDefinitions = parsed.subcircuitDefinitions,
          breadboardState = parsed.breadboardState,
        )
      if (inBreadboardMode) {
        updated.copy(breadboardState = BreadboardEngine.ensureSynchronizedLayout(updated))
      } else {
        updated
      }
    }
    _uiState.update {
      it.copy(
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        selectedAnnotationId = null,
        highlightedAnalysisIds = emptySet(),
        wireConnectSource = null,
        longPressMenuComponentId = null,
        showInspectorSheet = false,
        showQuickValueDialog = false,
        activeTool = EditorTool.INTERACT,
      )
    }
    showToast(uiStrings()?.format("vm_restored_snapshot", rec.name) ?: "Restored \"${rec.name}\"")
  }

  fun deleteSnapshot(snapshotId: String) {
    commitProjectEdit(pushUndo = false) { p ->
      p.copy(snapshots = p.snapshots.filterNot { it.id == snapshotId })
    }
  }

  fun renameSnapshot(snapshotId: String, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    commitProjectEdit(pushUndo = false) { p ->
      p.copy(snapshots = p.snapshots.map { if (it.id == snapshotId) it.copy(name = clean) else it })
    }
  }

  fun applyParamToComponents(componentIds: List<String>, paramKey: String, rawValue: String) {
    if (componentIds.isEmpty()) return
    val idSet = componentIds.toSet()
    commitProjectEdit { p ->
      p.copy(
        components = p.components.map { c ->
          if (c.id in idSet) c.copy(params = c.params + (paramKey to rawValue)) else c
        },
      )
    }
  }

  fun focusComponents(componentIds: List<String>) {
    if (componentIds.isEmpty()) return
    _uiState.update { it.copy(selectedComponentIds = componentIds.toSet(), selectedWireId = null) }
  }

  fun pasteSubcircuitDef(sourceDef: com.example.model.HierarchicalSubcircuitDef) {
    commitProjectEdit { p ->
      val (clonedDef, placed) =
        com.example.subcircuit.SubcircuitCloneHelper.instantiateIntoProject(
          sourceDef = sourceDef,
          existingDefs = p.subcircuitDefinitions,
          existingComponents = p.components,
          insertX = 0f,
          insertY = 0f,
        )
      p.copy(
        subcircuitDefinitions = p.subcircuitDefinitions + clonedDef,
        components = p.components + placed,
      )
    }
    showToast(uiStrings()?.format("sublib_pasted_toast", sourceDef.name) ?: "Pasted ${sourceDef.name}")
  }

  fun replaceProjectFromTemplate(template: CircuitProject) {
    stopSimulation()
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    commitProjectEdit { p ->
      p.copy(
        components = template.components,
        wires = template.wires,
        simulationSettings = template.simulationSettings,
        annotations = template.annotations,
        netLabels = template.netLabels,
        tolerances = template.tolerances,
        subcircuitDefinitions = template.subcircuitDefinitions,
        breadboardState = template.breadboardState,
      )
    }
    _uiState.update { it.copy(loadSequence = it.loadSequence + 1L) }
    fitToScreen()
    val displayTitle = localizationBundle?.projectDisplayName(template) ?: template.name
    showToast(uiStrings()?.format("vm_loaded_template", displayTitle) ?: "Loaded template: $displayTitle")
  }

  fun setPaletteVisible(show: Boolean) = _uiState.update { it.copy(showPaletteSheet = show) }
  fun setOscilloscopeVisible(show: Boolean) = _uiState.update { it.copy(showOscilloscopeSheet = show) }
  fun setMultimeterVisible(show: Boolean) = _uiState.update { it.copy(showMultimeterSheet = show) }
  fun setAcPlotVisible(show: Boolean) = _uiState.update { it.copy(showAcPlotSheet = show) }
  fun setAnalysisStudioVisible(show: Boolean) = _uiState.update { it.copy(showAnalysisStudioSheet = show) }
  fun setExportSnapshotsVisible(show: Boolean) = _uiState.update { it.copy(showExportSnapshotsSheet = show) }
  fun setFunctionGenVisible(show: Boolean) = _uiState.update { it.copy(showFunctionGenSheet = show) }
  fun setAnnotationDialogVisible(show: Boolean, editing: CanvasAnnotation? = null) =
    _uiState.update { it.copy(showAnnotationDialog = show, editingAnnotation = editing) }
  fun setInspectorVisible(show: Boolean) = _uiState.update { it.copy(showInspectorSheet = show) }
  fun setQuickValueVisible(show: Boolean) = _uiState.update { it.copy(showQuickValueDialog = show) }
  fun showLongPressMenu(componentId: String?) = _uiState.update { it.copy(longPressMenuComponentId = componentId) }
  fun setSimSettingsVisible(show: Boolean) = _uiState.update { it.copy(showSimSettingsSheet = show) }
  fun setSubcircuitDialogVisible(show: Boolean) = _uiState.update { it.copy(showSubcircuitDialog = show) }
  fun setQrShareVisible(show: Boolean) = _uiState.update { it.copy(showQrShareDialog = show) }
  fun setToolkitVisible(show: Boolean) = _uiState.update { it.copy(showToolkitSheet = show) }
  fun setLabReportVisible(show: Boolean) = _uiState.update { it.copy(showLabReportSheet = show) }
  fun setPhasorVisible(show: Boolean, initialFreqHz: Double? = null) =
    _uiState.update { it.copy(showPhasorSheet = show, phasorInitialFreqHz = if (show) initialFreqHz else null) }
  fun setMathSolverVisible(show: Boolean) = _uiState.update { it.copy(showMathSolverSheet = show) }
  fun showInfoFor(def: ComponentDefinition?) = _uiState.update { it.copy(infoComponentDef = def) }

  fun insertGeneratedSubcircuit(blueprint: GeneratedSubcircuitBlueprint) {
    if (blueprint.components.isEmpty()) return
    val proj = _uiState.value.project
    val minBpX = blueprint.components.minOf { it.x }
    val minBpY = blueprint.components.minOf { it.y }
    val (offsetX, offsetY) =
      if (proj.components.isEmpty()) {
        0f to 0f
      } else {
        val existingMaxX = proj.components.maxOf { it.x }
        val existingMinY = proj.components.minOf { it.y }
        GeometryHelper.snap((existingMaxX + 8f) - minBpX, true, 1f) to
          GeometryHelper.snap(existingMinY - minBpY, true, 1f)
      }

    val existingLabels = proj.components.map { it.label }.toMutableSet()
    val idMap = mutableMapOf<String, String>()
    val newComponents =
      blueprint.components.map { c ->
        val newId = "tk_${UUID.randomUUID().toString().take(8)}"
        idMap[c.id] = newId
        val prefix = c.label.takeWhile { it.isLetter() }.ifBlank { "U" }
        val resolvedLabel =
          if (c.typeId == "ground" || c.typeId == "power_rail") {
            if (c.label !in existingLabels) c.label else "${prefix}${(1..999).first { "$prefix$it" !in existingLabels }}"
          } else if (c.label !in existingLabels) {
            c.label
          } else {
            var idx = 1
            while ("$prefix$idx" in existingLabels) idx++
            "$prefix$idx"
          }
        existingLabels.add(resolvedLabel)
        c.copy(
          id = newId,
          label = resolvedLabel,
          x = GeometryHelper.snap(c.x + offsetX, true, 1f),
          y = GeometryHelper.snap(c.y + offsetY, true, 1f),
        )
      }
    val newWires =
      blueprint.wires.mapNotNull { w ->
        val fromId = idMap[w.fromComponentId] ?: return@mapNotNull null
        val toId = idMap[w.toComponentId] ?: return@mapNotNull null
        w.copy(
          id = UUID.randomUUID().toString(),
          fromComponentId = fromId,
          toComponentId = toId,
          waypoints = w.waypoints.map { pt -> pt.copy(x = pt.x + offsetX, y = pt.y + offsetY) },
        )
      }
    val insertedIds = newComponents.map { it.id }.toSet()
    commitProjectEdit(pushUndo = true) { p ->
      p.copy(
        components = p.components + newComponents,
        wires = p.wires + newWires,
      )
    }
    _uiState.update {
      it.copy(
        selectedComponentIds = insertedIds,
        selectedWireId = null,
        showToolkitSheet = false,
      )
    }
    fitToScreen()
    val toastMsg = uiStrings()?.format("tk_inserted_toast", blueprint.title) ?: "Inserted ${blueprint.title}"
    showToast(toastMsg)
  }
  fun showToast(msg: String?) =
    _uiState.update {
      it.copy(
        statusToast = msg,
        toastEventId = if (msg != null) ++toastSeq else it.toastEventId,
      )
    }

  fun clearToastIfId(eventId: Long) =
    _uiState.update {
      if (it.toastEventId == eventId) it.copy(statusToast = null) else it
    }

  // --- FEATURE A: TOLERANCES & MONTE CARLO ---
  fun updateComponentTolerance(componentId: String, spec: ComponentToleranceSpec?) {
    commitProjectEdit { p ->
      val nextTol = p.tolerances.toMutableMap()
      if (spec == null) nextTol.remove(componentId) else nextTol[componentId] = spec
      p.copy(tolerances = nextTol)
    }
  }

  fun updateMonteCarloConfig(transform: (MonteCarloConfig) -> MonteCarloConfig) {
    _uiState.update { it.copy(monteCarloConfig = transform(it.monteCarloConfig)) }
  }

  fun runMonteCarlo() {
    monteCarloJob?.cancel()
    val cfg = _uiState.value.monteCarloConfig
    val stSnapshot = _uiState.value
    val proj = stSnapshot.project
    val loadSeq = stSnapshot.loadSequence
    val bundle = localizationBundle
    monteCarloJob =
      viewModelScope.launch {
        _uiState.update { it.copy(monteCarloRunning = true, monteCarloProgress = 0 to cfg.trialCount) }
        var errorMsg: String? = null
        val res =
          try {
            withContext(Dispatchers.Default) {
              MonteCarloEngine.run(proj, cfg, bundle) { done, total ->
                _uiState.update { st -> st.copy(monteCarloProgress = done to total) }
              }
            }
          } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
          } catch (e: Exception) {
            errorMsg = e.message?.takeIf { it.isNotBlank() } ?: "Monte Carlo analysis failed"
            null
          } finally {
            _uiState.update { it.copy(monteCarloRunning = false, monteCarloProgress = null) }
          }
        if (errorMsg != null) {
          showToast(errorMsg)
        } else if (res != null) {
          _uiState.update { cur ->
            if (cur.loadSequence == loadSeq) cur.copy(monteCarloResult = res) else cur
          }
        }
      }
  }

  fun cancelMonteCarlo() {
    monteCarloJob?.cancel()
    monteCarloJob = null
    _uiState.update { it.copy(monteCarloRunning = false, monteCarloProgress = null) }
  }

  // --- FEATURE B & C: OVERSTRESS & SPICE ---
  fun exportSpiceNetlist(): String = SpiceCodec.exportNetlist(_uiState.value.project)

  // --- FEATURE D: HIERARCHICAL SUBCIRCUITS ---
  fun createHierarchicalSubcircuit(
    name: String,
    selectedIds: Set<String>,
    selectedPorts: List<SubcircuitPinMapping>,
    shortPrefix: String = "BLK",
  ) {
    val cleanName = name.trim().ifBlank { "Subcircuit" }
    val prefix = shortPrefix.trim().uppercase().take(4).ifBlank { "BLK" }
    val proj = _uiState.value.project
    val selSet = selectedIds.filter { cid -> proj.components.any { it.id == cid } }.toSet()
    if (selSet.isEmpty()) return

    val internalComps = proj.components.filter { it.id in selSet }
    val internalWires = proj.wires.filter { it.fromComponentId in selSet && it.toComponentId in selSet }
    val internalTolerances = proj.tolerances.filterKeys { it in selSet }
    val cx = internalComps.map { it.x }.average().toFloat()
    val cy = internalComps.map { it.y }.average().toFloat()

    // Normalize internal parts and wire waypoints around (0, 0) cleanly
    val recenteredComps = internalComps.map { c -> c.copy(x = c.x - cx, y = c.y - cy) }
    val recenteredWires =
      internalWires.map { w ->
        w.copy(waypoints = w.waypoints.map { pt -> pt.copy(x = pt.x - cx, y = pt.y - cy) })
      }
    val subId = "sub_${UUID.randomUUID().toString().take(8)}"

    val resolvedPins =
      selectedPorts.ifEmpty {
        // Default: expose up to 4 boundary-connected or open terminals on left/right sides
        val boundaryTerminals =
          proj.wires.flatMap { w ->
            listOfNotNull(
              if (w.fromComponentId in selSet && w.toComponentId !in selSet) w.fromComponentId to w.fromPinId else null,
              if (w.toComponentId in selSet && w.fromComponentId !in selSet) w.toComponentId to w.toPinId else null,
            )
          }.distinct()
        val fallbackTerms =
          boundaryTerminals.ifEmpty {
            internalComps.flatMap { c ->
              ComponentCatalog.resolve(c, proj.subcircuitDefinitions)?.pins.orEmpty().map { c.id to it.id }
            }
          }.take(4)
        fallbackTerms.mapIndexed { idx, (cid, pid) ->
          val compLabel = proj.components.firstOrNull { it.id == cid }?.label ?: cid.take(4)
          val compX = proj.components.firstOrNull { it.id == cid }?.x ?: cx
          SubcircuitPinMapping(
            pinId = "p${idx + 1}",
            pinName = "$compLabel.$pid".take(10),
            internalComponentId = cid,
            internalPinId = pid,
            side = if (compX <= cx) SubcircuitPortSide.LEFT else SubcircuitPortSide.RIGHT,
          )
        }
      }

    val def =
      HierarchicalSubcircuitDef(
        id = subId,
        name = cleanName,
        shortPrefix = prefix,
        description = "Reusable hierarchical module (${recenteredComps.size} parts, ${resolvedPins.size} pins)",
        pins = resolvedPins,
        internalComponents = recenteredComps,
        internalWires = recenteredWires,
        internalTolerances = internalTolerances,
      )

    val existingLabels = proj.components.map { it.label }.toSet()
    var n = 1
    while ("$prefix$n" in existingLabels) n++
    val instanceId = UUID.randomUUID().toString()
    val instanceComp =
      PlacedComponent(
        id = instanceId,
        typeId = HierarchicalSubcircuitDef.TYPE_ID,
        label = "$prefix$n",
        x = GeometryHelper.snap(cx, true, 1f),
        y = GeometryHelper.snap(cy, true, 1f),
        customComponentId = subId,
        annotation = cleanName,
        params = mapOf("subcircuitId" to subId),
      )

    // Reconnect wires crossing the boundary between selSet and outside to the new instance external pins
    val pinLookup = resolvedPins.associateBy { it.internalComponentId to it.internalPinId }
    val compById = proj.components.associateBy { it.id }
    val adj = mutableMapOf<Pair<String, String>, MutableSet<Pair<String, String>>>()
    for (w in proj.wires) {
      val a = w.fromComponentId to w.fromPinId
      val b = w.toComponentId to w.toPinId
      adj.getOrPut(a) { hashSetOf() }.add(b)
      adj.getOrPut(b) { hashSetOf() }.add(a)
    }
    fun resolvePortForBoundaryTerminal(term: Pair<String, String>): SubcircuitPinMapping? {
      pinLookup[term]?.let { return it }
      val visited = hashSetOf(term)
      val queue = ArrayDeque<Pair<String, String>>()
      queue.add(term)
      while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        pinLookup[cur]?.let { return it }
        for (nxt in adj[cur].orEmpty()) {
          if (!visited.add(nxt)) continue
          if (nxt.first in selSet || compById[nxt.first]?.typeId == "junction") {
            queue.add(nxt)
          }
        }
      }
      return null
    }
    val outsideWires =
      proj.wires.mapNotNull { w ->
        val fIn = w.fromComponentId in selSet
        val tIn = w.toComponentId in selSet
        when {
          fIn && tIn -> null
          !fIn && !tIn -> w
          fIn && !tIn -> {
            val mapped = resolvePortForBoundaryTerminal(w.fromComponentId to w.fromPinId) ?: return@mapNotNull null
            w.copy(fromComponentId = instanceId, fromPinId = mapped.pinId, waypoints = emptyList())
          }
          else -> {
            val mapped = resolvePortForBoundaryTerminal(w.toComponentId to w.toPinId) ?: return@mapNotNull null
            w.copy(toComponentId = instanceId, toPinId = mapped.pinId, waypoints = emptyList())
          }
        }
      }

    commitProjectEdit { p ->
      p.copy(
        components = p.components.filterNot { it.id in selSet } + instanceComp,
        wires = outsideWires,
        tolerances = p.tolerances.filterKeys { it !in selSet },
        subcircuitDefinitions = p.subcircuitDefinitions + def,
      )
    }
    viewModelScope.launch {
      preferencesRepository.saveHierarchicalSubcircuit(def)
    }
    _uiState.update {
      it.copy(
        selectedComponentIds = setOf(instanceId),
        selectedWireId = null,
        showSubcircuitDialog = false,
      )
    }
    showToast(
      uiStrings()?.format("vm_subcircuit_created", cleanName, instanceComp.label)
        ?: "Created subcircuit $cleanName (${instanceComp.label})"
    )
  }

  fun addHierarchicalSubcircuitAtCenter(def: HierarchicalSubcircuitDef, prefs: EditorPreferences) {
    val cellPx = effectiveCellPx(prefs)
    val centerWorldX = -_uiState.value.panOffsetPx.x / cellPx
    val centerWorldY = -_uiState.value.panOffsetPx.y / cellPx
    val x = GeometryHelper.snap(centerWorldX, prefs.snapToGrid, 1f)
    val y = GeometryHelper.snap(centerWorldY, prefs.snapToGrid, 1f)
    val existingLabels = _uiState.value.project.components.map { it.label }.toSet()
    var num = 1
    val prefix = def.shortPrefix.ifBlank { "BLK" }
    while ("$prefix$num" in existingLabels) num++
    val newComp =
      PlacedComponent(
        id = UUID.randomUUID().toString(),
        typeId = HierarchicalSubcircuitDef.TYPE_ID,
        label = "$prefix$num",
        x = x,
        y = y,
        annotation = def.name,
        customComponentId = def.id,
        params = mapOf("subcircuitId" to def.id),
      )
    commitProjectEdit { p ->
      val updatedDefs =
        if (p.subcircuitDefinitions.any { it.id == def.id }) p.subcircuitDefinitions
        else p.subcircuitDefinitions + def
      p.copy(components = p.components + newComp, subcircuitDefinitions = updatedDefs)
    }
    _uiState.update {
      it.copy(
        selectedComponentIds = setOf(newComp.id),
        selectedWireId = null,
        showPaletteSheet = false,
      )
    }
  }

  fun enterSubcircuit(instanceId: String) {
    val curProj = _uiState.value.project
    val inst = curProj.components.firstOrNull { it.id == instanceId } ?: return
    if (inst.typeId != HierarchicalSubcircuitDef.TYPE_ID) return
    val subId = inst.customComponentId ?: inst.params["subcircuitId"] ?: return
    val def = curProj.subcircuitDefinitions.firstOrNull { it.id == subId } ?: return

    stopSimulation()
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    undoRedo.clear()
    val childProj =
      CircuitProject(
        id = "drill_${def.id}",
        name = def.name,
        description = "Internal schematic of ${inst.label} (${def.name})",
        components = def.internalComponents,
        wires = def.internalWires,
        netLabels = def.internalNetLabels,
        tolerances = def.internalTolerances,
        subcircuitDefinitions = curProj.subcircuitDefinitions,
        simulationSettings = curProj.simulationSettings,
      )
    val frame = SubcircuitDrillFrame(curProj, instanceId, subId, def.name)
    _uiState.update {
      it.copy(
        project = childProj,
        activeSubcircuitStack = it.activeSubcircuitStack + frame,
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        canUndo = false,
        canRedo = false,
        showInspectorSheet = false,
        visualizationMode = VisualizationMode.SCHEMATIC,
        loadSequence = it.loadSequence + 1L,
      )
    }
    refreshConnectivityWarnings()
  }

  fun attemptExitSubcircuit() {
    val stack = _uiState.value.activeSubcircuitStack
    val topFrame = stack.lastOrNull() ?: return
    val childProj = _uiState.value.project
    val parentProj = topFrame.parentProject
    val origDef = parentProj.subcircuitDefinitions.firstOrNull { it.id == topFrame.subcircuitId }
    if (origDef == null) {
      resolveExitSubcircuit(updateAllInstances = true)
      return
    }
    val changed =
      origDef.internalComponents != childProj.components ||
        origDef.internalWires != childProj.wires ||
        origDef.internalTolerances != childProj.tolerances
    val sharedCount =
      parentProj.components.count {
        it.typeId == HierarchicalSubcircuitDef.TYPE_ID &&
          (it.customComponentId == topFrame.subcircuitId || it.params["subcircuitId"] == topFrame.subcircuitId)
      }
    if (!changed || sharedCount <= 1) {
      resolveExitSubcircuit(updateAllInstances = true)
    } else {
      val editedDef =
        origDef.copy(
          internalComponents = childProj.components,
          internalWires = childProj.wires,
          internalNetLabels = childProj.netLabels,
          internalTolerances = childProj.tolerances,
          updatedAtMillis = System.currentTimeMillis(),
        )
      _uiState.update {
        it.copy(
          pendingSubcircuitSaveChoice =
            PendingSubcircuitSaveChoice(
              editedDef = editedDef,
              instanceId = topFrame.instanceComponentId,
              sharedInstanceCount = sharedCount,
            )
        )
      }
    }
  }

  fun cancelExitSubcircuit() {
    _uiState.update { it.copy(pendingSubcircuitSaveChoice = null) }
  }

  fun resolveExitSubcircuit(updateAllInstances: Boolean) {
    val stack = _uiState.value.activeSubcircuitStack
    val topFrame = stack.lastOrNull() ?: return
    val childProj = _uiState.value.project
    val parentProj = topFrame.parentProject
    val origDef = parentProj.subcircuitDefinitions.firstOrNull { it.id == topFrame.subcircuitId }

    val updatedParent =
      if (origDef == null) {
        parentProj
      } else if (updateAllInstances) {
        val editedDef =
          origDef.copy(
            internalComponents = childProj.components,
            internalWires = childProj.wires,
            internalNetLabels = childProj.netLabels,
            internalTolerances = childProj.tolerances,
            updatedAtMillis = System.currentTimeMillis(),
          )
        parentProj.copy(
          subcircuitDefinitions = parentProj.subcircuitDefinitions.map { if (it.id == editedDef.id) editedDef else it }
        )
      } else {
        // Fork unlinked subcircuit copy for just this instance
        val newSubId = "sub_${UUID.randomUUID().toString().take(8)}"
        val forkedDef =
          origDef.copy(
            id = newSubId,
            name = "${origDef.name} (Copy)",
            internalComponents = childProj.components,
            internalWires = childProj.wires,
            internalNetLabels = childProj.netLabels,
            internalTolerances = childProj.tolerances,
            updatedAtMillis = System.currentTimeMillis(),
          )
        parentProj.copy(
          components =
            parentProj.components.map { c ->
              if (c.id == topFrame.instanceComponentId) {
                c.copy(
                  customComponentId = newSubId,
                  annotation = forkedDef.name,
                  params = c.params + ("subcircuitId" to newSubId),
                )
              } else c
            },
          subcircuitDefinitions = parentProj.subcircuitDefinitions + forkedDef,
        )
      }

    stopSimulation()
    componentDragBeforeState = null
    wireBendBeforeState = null
    annotationDragBeforeState = null
    undoRedo.clear()
    _uiState.update {
      it.copy(
        project = updatedParent,
        activeSubcircuitStack = stack.dropLast(1),
        pendingSubcircuitSaveChoice = null,
        selectedComponentIds = setOf(topFrame.instanceComponentId),
        selectedWireId = null,
        canUndo = false,
        canRedo = false,
        loadSequence = it.loadSequence + 1L,
      )
    }
    if (stack.size == 1 && !_uiState.value.isSandboxLesson) {
      scheduleAutoSave(updatedParent)
    }
    refreshConnectivityWarnings()
  }

  // --- FEATURE E: INTERACTIVE BREADBOARD ---
  fun moveBreadboardPin(componentId: String, pinId: String, targetHoleId: String) {
    val curProject = _uiState.value.project
    val previewBb = BreadboardEngine.ensureSynchronizedLayout(curProject)
    val parsed = BreadboardEngine.parseHole(targetHoleId, previewBb.columns) ?: return
    val currentHole = previewBb.placements[componentId]?.pinHoles?.get(pinId)
    if (currentHole == parsed.id) return
    val occupiedByPin =
      previewBb.placements.any { (cid, pl) ->
        pl.pinHoles.any { (pid, hid) -> !(cid == componentId && pid == pinId) && hid == parsed.id }
      }
    val occupiedByJumper = previewBb.jumpers.any { it.fromHole == parsed.id || it.toHole == parsed.id }
    if (occupiedByPin || occupiedByJumper) {
      showToast(uiStrings()?.format("vm_bb_hole_occupied", parsed.id) ?: "Hole ${parsed.id} is already occupied")
      return
    }
    commitProjectEdit(syncBreadboard = false) { p ->
      val currentBb = BreadboardEngine.ensureSynchronizedLayout(p)
      val curPart = currentBb.placements[componentId] ?: return@commitProjectEdit p
      val updatedPart = curPart.copy(pinHoles = curPart.pinHoles + (pinId to parsed.id))
      val nextBb = currentBb.copy(placements = currentBb.placements + (componentId to updatedPart))
      BreadboardEngine.syncProjectWiresFromBreadboard(p, nextBb)
    }
  }

  fun addBreadboardJumper(fromHoleId: String, toHoleId: String, colorTag: String = "blue") {
    val previewBb = BreadboardEngine.ensureSynchronizedLayout(_uiState.value.project)
    val fromParsed = BreadboardEngine.parseHole(fromHoleId, previewBb.columns) ?: return
    val toParsed = BreadboardEngine.parseHole(toHoleId, previewBb.columns) ?: return
    if (fromParsed.id == toParsed.id) return
    val occupiedHoles =
      previewBb.placements.values.flatMap { it.pinHoles.values }.toSet() +
        previewBb.jumpers.flatMap { listOf(it.fromHole, it.toHole) }
    if (fromParsed.id in occupiedHoles || toParsed.id in occupiedHoles) {
      showToast(uiStrings()?.get("vm_bb_jumper_empty") ?: "Jumper holes must be empty")
      return
    }
    commitProjectEdit(syncBreadboard = false) { p ->
      val currentBb = BreadboardEngine.ensureSynchronizedLayout(p)
      val newJumper =
        BreadboardJumperWire(
          id = "bb_j_${UUID.randomUUID().toString().take(8)}",
          fromHole = fromParsed.id,
          toHole = toParsed.id,
          colorTag = colorTag,
        )
      val nextBb = currentBb.copy(jumpers = currentBb.jumpers + newJumper)
      BreadboardEngine.syncProjectWiresFromBreadboard(p, nextBb)
    }
  }

  fun removeBreadboardJumper(jumperId: String) {
    commitProjectEdit(syncBreadboard = false) { p ->
      val currentBb = BreadboardEngine.ensureSynchronizedLayout(p)
      val nextBb = currentBb.copy(jumpers = currentBb.jumpers.filterNot { it.id == jumperId })
      BreadboardEngine.syncProjectWiresFromBreadboard(p, nextBb)
    }
  }

  fun resetBreadboardLayout() {
    commitProjectEdit(syncBreadboard = false) { p ->
      val fresh = BreadboardEngine.ensureSynchronizedLayout(p.copy(breadboardState = null))
      p.copy(breadboardState = fresh)
    }
    showToast(uiStrings()?.get("vm_bb_reset") ?: "Reset breadboard layout to match schematic")
  }

  // --- FEATURE G: AUTO-ARRANGE ---
  fun previewAutoArrange() {
    val plan = AutoLayoutEngine.plan(_uiState.value.project)
    _uiState.update { it.copy(autoLayoutPreviewPlan = plan) }
  }

  fun confirmAutoArrange() {
    val plan = AutoLayoutEngine.plan(_uiState.value.project)
    _uiState.update { it.copy(autoLayoutPreviewPlan = null) }
    commitProjectEdit { plan.updatedProject }
    fitToScreen()
    showToast(uiStrings()?.format("vm_auto_arranged", plan.movedComponents) ?: "Arranged ${plan.movedComponents} component(s)")
  }

  fun dismissAutoArrangePreview() {
    _uiState.update { it.copy(autoLayoutPreviewPlan = null) }
  }

  // --- FEATURE H: TROUBLESHOOTING COACH ---
  fun refreshTroubleshootingCoach() {
    val st = _uiState.value
    val bundle = localizationBundle
    viewModelScope.launch {
      val report =
        withContext(Dispatchers.Default) {
          TroubleshootingCoachEngine.analyze(st.project, st.simulation, bundle)
        }
      _uiState.update { it.copy(troubleshootingCoachReport = report) }
    }
  }

  fun setCoachVisible(show: Boolean) {
    if (show) refreshTroubleshootingCoach()
    _uiState.update { it.copy(showCoachSheet = show) }
  }

  fun highlightCoachTargets(componentIds: Set<String>) {
    _uiState.update {
      it.copy(
        highlightedAnalysisIds = componentIds,
        selectedComponentIds = if (componentIds.size == 1) componentIds else it.selectedComponentIds,
      )
    }
  }

  // --- FEATURE J: TABLET SIDE DOCK ---
  fun setTabletDockPanel(panel: TabletDockPanel) {
    if (panel == TabletDockPanel.COACH) refreshTroubleshootingCoach()
    _uiState.update { it.copy(tabletDockPanel = panel) }
  }

  fun setTabletDockWidthDp(widthDp: Float) {
    _uiState.update { it.copy(tabletDockWidthDp = widthDp.coerceIn(280f, 560f)) }
  }

  // --- VOLTLAB AI WORKBENCH BRIDGE ---
  fun currentLocalizationBundle(): LocalizedCatalogBundle? = localizationBundle

  fun focusComponentFromAi(componentId: String) {
    val comp = _uiState.value.project.components.firstOrNull { it.id == componentId } ?: return
    val baseCell = lastViewportMetrics?.third ?: 24f
    val zoom = _uiState.value.zoom.coerceIn(0.6f, 2.2f)
    _uiState.update {
      it.copy(
        highlightedAnalysisIds = setOf(componentId),
        selectedComponentIds = setOf(componentId),
        selectedWireId = null,
        panOffsetPx = Offset(-comp.x * baseCell * zoom, -comp.y * baseCell * zoom),
      )
    }
  }

  suspend fun runSimulationForAi(
    mode: AnalysisMode,
    durationSec: Double? = null,
    timeStepSec: Double? = null,
    acStartHz: Double? = null,
    acStopHz: Double? = null,
    acPointsPerDecade: Int? = null,
  ): Pair<Long, SimulationSnapshot> {
    simRunId++
    simJob?.cancel()
    simJob = null
    val state = _uiState.value
    val settings = state.project.simulationSettings
    val effectiveDuration = (durationSec ?: settings.durationSec).coerceIn(1e-4, 60.0)
    val effectiveDt = (timeStepSec ?: settings.timeStepSec).coerceIn(1e-6, 0.05)
    val effectiveAcStart = (acStartHz ?: settings.acStartHz).coerceAtLeast(0.1)
    val effectiveAcStop = (acStopHz ?: settings.acStopHz).coerceAtLeast(effectiveAcStart * 1.1)
    val effectivePpd = (acPointsPerDecade ?: settings.acPointsPerDecade).coerceIn(4, 50)
    val projForSim =
      state.project.copy(
        simulationSettings =
          settings.copy(
            analysisMode = mode,
            durationSec = effectiveDuration,
            timeStepSec = effectiveDt,
            acStartHz = effectiveAcStart,
            acStopHz = effectiveAcStop,
            acPointsPerDecade = effectivePpd,
          )
      )
    val bundle = localizationBundle
    val aiSim = CircuitSimulator()
    val snap =
      withContext(Dispatchers.Default) {
        val ctx = coroutineContext
        val guard = { ctx.ensureActive() }
        when (mode) {
          AnalysisMode.DC_OP -> aiSim.solveDcOperatingPoint(projForSim, bundle)
          AnalysisMode.TRANSIENT -> aiSim.runTransientBatch(projForSim, durationSec = effectiveDuration, dtSec = effectiveDt, localization = bundle, checkActive = guard)
          AnalysisMode.AC_SWEEP -> aiSim.runAcAnalysis(projForSim, bundle, checkActive = guard)
        }
      }
    val stress = withContext(Dispatchers.Default) { OverstressAnalyzer.analyze(projForSim, snap) }
    _uiState.update { current ->
      if (current.circuitRevision == state.circuitRevision) {
        solvedRevision = state.circuitRevision
        current.copy(simulation = snap, overstressSummary = stress)
      } else {
        current
      }
    }
    return state.circuitRevision to snap
  }

  suspend fun runMonteCarloForAi(config: MonteCarloConfig): MonteCarloResult {
    val proj = _uiState.value.project
    val bundle = localizationBundle
    val res = withContext(Dispatchers.Default) { MonteCarloEngine.run(proj, config, bundle) }
    _uiState.update { it.copy(monteCarloResult = res) }
    return res
  }

  fun computeOverstressForAi(): CircuitOverstressSummary {
    val st = _uiState.value
    return OverstressAnalyzer.analyze(st.project, st.simulation)
  }

  fun computeCoachForAi(): TroubleshootingCoachReport {
    val st = _uiState.value
    return TroubleshootingCoachEngine.analyze(st.project, st.simulation, localizationBundle)
  }

  suspend fun runParameterSweepForAi(
    componentId: String,
    paramKey: String,
    startVal: Double,
    stopVal: Double,
    steps: Int,
    logarithmic: Boolean,
    probeNetId: Int?,
  ): List<ParameterSweepPoint> {
    val proj = _uiState.value.project
    val comp = proj.components.firstOrNull { it.id == componentId }
    val bundle = localizationBundle
    val def = comp?.let { ComponentCatalog.resolve(it, proj.subcircuitDefinitions) }
    val paramObj = def?.params?.firstOrNull { it.key == paramKey }
    val paramDisplay = if (def != null && paramObj != null) bundle?.paramLabel(def.typeId, paramObj) ?: paramObj.label else paramKey
    val pts =
      withContext(Dispatchers.Default) {
        val ctx = coroutineContext
        val guard = { ctx.ensureActive() }
        CircuitSimulator().runParameterSweep(proj, componentId, paramKey, startVal, stopVal, steps, logarithmic, probeNetId, bundle, checkActive = guard)
      }
    _uiState.update {
      it.copy(
        parameterSweepPoints = pts,
        parameterSweepLabel = "${comp?.label ?: "Part"}.$paramDisplay",
      )
    }
    return pts
  }

  suspend fun computeTheveninForAi(netA: Int, netB: Int): TheveninResult {
    val proj = _uiState.value.project
    val bundle = localizationBundle
    val res = withContext(Dispatchers.Default) { EquivalentCircuitSolver.computeTheveninNorton(proj, netA, netB, bundle) }
    _uiState.update { it.copy(theveninResult = res) }
    return res
  }

  suspend fun applyAiBatchMutation(
    expectedRevision: Long,
    mutator: (CircuitProject) -> Result<CircuitMutationResult>,
  ): AiBatchApplyResult {
    val preCommit =
      withContext(Dispatchers.Main.immediate) {
        val snapshot = _uiState.value
        if (snapshot.circuitRevision != expectedRevision) {
          return@withContext AiBatchApplyResult.StaleRevision(
            expectedRevision = expectedRevision,
            actualRevision = snapshot.circuitRevision,
          ) to null
        }
        val outcome = mutator(snapshot.project)
        val res =
          outcome.getOrElse { err ->
            return@withContext AiBatchApplyResult.ValidationFailure(err.message ?: "Circuit mutation failed validation.") to null
          }
        commitProjectEdit(pushUndo = true) { res.updatedProject }
        val selectIds = (res.createdComponentIds + res.touchedComponentIds).filter { id ->
          res.updatedProject.components.any { it.id == id }
        }.toSet()
        val updatedProj = _uiState.value.project
        val newRev = _uiState.value.circuitRevision
        null to Triple(res, selectIds, updatedProj to newRev)
      }
    preCommit.first?.let { return it }
    val (res, selectIds, projAndRev) = preCommit.second!!
    val (updatedProj, newRev) = projAndRev
    val bundle = localizationBundle
    val (freshSnap, freshStress) =
      withContext(Dispatchers.Default) {
        val conn = ConnectivityAnalyzer.analyzeProject(updatedProj, bundle?.ui, bundle)
        val simSnap =
          if (updatedProj.simulationSettings.analysisMode == AnalysisMode.DC_OP) {
            simulator.solveDcOperatingPoint(updatedProj, bundle)
          } else {
            SimulationSnapshot(
              status = SimulationStatus.STOPPED,
              analysisMode = updatedProj.simulationSettings.analysisMode,
              netByTerminal = conn.netByTerminal,
              warnings = conn.warnings,
            )
          }
        val stress =
          if (updatedProj.simulationSettings.analysisMode == AnalysisMode.DC_OP) {
            OverstressAnalyzer.analyze(updatedProj, simSnap)
          } else null
        simSnap to stress
      }
    _uiState.update { cur ->
      if (cur.circuitRevision != newRev) {
        cur
      } else {
        solvedRevision =
          if (updatedProj.simulationSettings.analysisMode == AnalysisMode.DC_OP) newRev else -1L
        cur.copy(
          simulation = freshSnap,
          overstressSummary = freshStress,
          selectedComponentIds = if (selectIds.isNotEmpty()) selectIds else cur.selectedComponentIds,
          highlightedAnalysisIds = if (selectIds.isNotEmpty()) selectIds else cur.highlightedAnalysisIds,
        )
      }
    }
    val after = _uiState.value
    return AiBatchApplyResult.Success(
      newRevision = after.circuitRevision,
      updatedProject = after.project,
      simulation = after.simulation,
      createdComponentIds = res.createdComponentIds,
      touchedComponentIds = res.touchedComponentIds,
      summary = res.summary,
    )
  }

  override fun onCleared() {
    super.onCleared()
    loadJob?.cancel()
    simJob?.cancel()
    monteCarloJob?.cancel()
    paramSweepJob?.cancel()
    theveninJob?.cancel()
    connectivityJob?.cancel()
    autoSaveJob?.cancel()
    saveNowJob?.cancel()
  }
}
