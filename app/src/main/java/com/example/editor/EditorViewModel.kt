package com.example.editor

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.CircuitMutationResult
import com.example.catalog.ComponentCatalog
import com.example.catalog.DemoCircuitsCatalog
import com.example.catalog.GeometryHelper
import com.example.catalog.WorldPinPosition
import com.example.data.CircuitJsonSerializer
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.model.AnalysisMode
import com.example.model.CanvasAnnotation
import com.example.model.CircuitProject
import com.example.model.ComponentDefinition
import com.example.model.CustomComponentDefinition
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.LocalizedCatalogBundle
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationSnapshotRecord
import com.example.model.SimulationStatus
import com.example.model.TroubleshootingChallenge
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.simulation.CircuitSimulator
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.TheveninResult
import com.example.ui.render.EditorTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

data class EditorUiState(
  val project: CircuitProject = CircuitProject(id = "temp", name = "Loading..."),
  val isLoaded: Boolean = false,
  val isSandboxLesson: Boolean = false,
  val visualizationMode: VisualizationMode = VisualizationMode.SCHEMATIC,
  val overlayMode: ElectricalOverlayMode = ElectricalOverlayMode.NONE,
  val selectedComponentIds: Set<String> = emptySet(),
  val selectedWireId: String? = null,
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
  val circuitRevision: Long = 0L,
  val loadSequence: Long = 0L,
)

class EditorViewModel(
  private val projectRepository: ProjectRepository,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
  private val simulator = CircuitSimulator()
  private val undoRedo = UndoRedoStack()
  private var simJob: Job? = null
  private var simRunId: Long = 0L
  private var autoSaveJob: Job? = null
  private var clipboard: List<PlacedComponent> = emptyList()
  private var clipboardWires: List<Wire> = emptyList()
  private var dragBeforeState: CircuitEditState? = null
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

  fun loadProject(projectId: String, isDemoId: Boolean = false) {
    stopSimulation()
    undoRedo.clear()
    viewModelScope.launch {
      val prefs = preferencesRepository.preferences.first()
      val bundle = localizationBundle
      val newCircuitName = bundle?.ui?.get("vm_new_circuit") ?: "New Circuit"
      val untitledName = bundle?.ui?.get("repo_untitled") ?: "Untitled Circuit"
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
          }
        } else {
          projectRepository.getProject(projectId)?.also {
            projectRepository.markOpened(it.id)
          }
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

      val nextRev = _uiState.value.circuitRevision + 1L
      val nextLoadSeq = _uiState.value.loadSequence + 1L
      _uiState.value =
        EditorUiState(
          project = loaded,
          isLoaded = true,
          isSandboxLesson = false,
          visualizationMode =
            if (isDemoId) loaded.preferredVisualization else prefs.defaultVisualization,
          zoom = prefs.defaultZoom.coerceIn(0.4f, 2.0f),
          simulation = SimulationSnapshot(analysisMode = loaded.simulationSettings.analysisMode),
          circuitRevision = nextRev,
          loadSequence = nextLoadSeq,
        )
      refreshConnectivityWarnings()
    }
  }

  fun loadSandboxProject(project: CircuitProject) {
    stopSimulation()
    undoRedo.clear()
    viewModelScope.launch {
      val prefs = preferencesRepository.preferences.first()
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
        )
      refreshConnectivityWarnings()
    }
  }

  fun loadSandboxAndSimulate(project: CircuitProject) {
    stopSimulation()
    undoRedo.clear()
    viewModelScope.launch {
      val prefs = preferencesRepository.preferences.first()
      val bundle = localizationBundle
      val snap =
        withContext(Dispatchers.Default) {
          when (project.simulationSettings.analysisMode) {
            AnalysisMode.AC_SWEEP -> simulator.runAcAnalysis(project, bundle)
            AnalysisMode.TRANSIENT -> simulator.runTransientBatch(project, project.simulationSettings.durationSec, project.simulationSettings.timeStepSec, bundle)
            AnalysisMode.DC_OP -> simulator.solveDcOperatingPoint(project, bundle)
          }
        }
      val nextRev = _uiState.value.circuitRevision + 1L
      val nextLoadSeq = _uiState.value.loadSequence + 1L
      _uiState.value =
        EditorUiState(
          project = project,
          isLoaded = true,
          isSandboxLesson = true,
          visualizationMode = project.preferredVisualization,
          zoom = prefs.defaultZoom.coerceIn(0.4f, 2.0f),
          simulation = snap,
          circuitRevision = nextRev,
          loadSequence = nextLoadSeq,
        )
    }
  }

  fun verifyTroubleshootingChallenge(
    challenge: TroubleshootingChallenge,
    hintsUsed: Int,
    onResult: (Boolean, String, SimulationSnapshot) -> Unit,
  ) {
    simJob?.cancel()
    viewModelScope.launch {
      val proj = _uiState.value.project
      val bundle = localizationBundle
      val snap =
        withContext(Dispatchers.Default) {
          when (challenge.faultedProject.simulationSettings.analysisMode) {
            AnalysisMode.AC_SWEEP -> simulator.runAcAnalysis(proj, bundle)
            AnalysisMode.TRANSIENT -> simulator.runTransientBatch(proj, proj.simulationSettings.durationSec, proj.simulationSettings.timeStepSec, bundle)
            AnalysisMode.DC_OP -> simulator.solveDcOperatingPoint(proj, bundle)
          }
        }
      val (passed, message) = challenge.verifyFixWithBundle(snap, proj, bundle)
      preferencesRepository.recordTroubleProgress(challenge.id, passed, hintsUsed)
      _uiState.update { it.copy(simulation = snap) }
      onResult(passed, message, snap)
    }
  }

  private fun refreshConnectivityWarnings() {
    val proj = _uiState.value.project
    val bundle = localizationBundle
    val conn = ConnectivityAnalyzer.analyze(proj.components, proj.wires, bundle?.ui, bundle)
    _uiState.update {
      it.copy(
        simulation =
          it.simulation.copy(
            netByTerminal = conn.netByTerminal,
            warnings = conn.warnings,
          )
      )
    }
  }

  private fun commitProjectEdit(
    pushUndo: Boolean = true,
    transform: (CircuitProject) -> CircuitProject,
  ) {
    val current = _uiState.value.project
    if (pushUndo) {
      undoRedo.push(CircuitEditState(current.components, current.wires, current.annotations, current.netLabels))
    }
    val next = transform(current).copy(updatedAtMillis = System.currentTimeMillis())
    _uiState.update {
      it.copy(
        project = next,
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        circuitRevision = it.circuitRevision + 1L,
      )
    }
    if (!_uiState.value.isSandboxLesson) {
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
        preferencesRepository.saveRecoverySnapshot(CircuitJsonSerializer.encode(project))
        delay(600L)
        if (preferencesRepository.preferences.first().autoSaveEnabled) {
          projectRepository.saveProject(project)
        }
      }
  }

  fun saveNow() {
    viewModelScope.launch {
      val proj = _uiState.value.project
      val toSave =
        if (_uiState.value.isSandboxLesson) proj.copy(id = UUID.randomUUID().toString(), isDemo = false)
        else proj
      projectRepository.saveProject(toSave)
      preferencesRepository.saveRecoverySnapshot(null)
      val displayName = localizationBundle?.projectDisplayName(toSave) ?: toSave.name
      showToast(uiStrings()?.format("vm_saved_workbench", displayName) ?: "Saved $displayName to Workbench")
    }
  }

  fun undo() {
    val current = _uiState.value.project
    val prev =
      undoRedo.undo(
        CircuitEditState(current.components, current.wires, current.annotations, current.netLabels)
      ) ?: return
    val next =
      current.copy(
        components = prev.components,
        wires = prev.wires,
        annotations = prev.annotations,
        netLabels = prev.netLabels,
      )
    _uiState.update {
      it.copy(
        project = next,
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        circuitRevision = it.circuitRevision + 1L,
      )
    }
    if (!_uiState.value.isSandboxLesson) scheduleAutoSave(next)
    refreshConnectivityWarnings()
  }

  fun redo() {
    val current = _uiState.value.project
    val nextState =
      undoRedo.redo(
        CircuitEditState(current.components, current.wires, current.annotations, current.netLabels)
      ) ?: return
    val next =
      current.copy(
        components = nextState.components,
        wires = nextState.wires,
        annotations = nextState.annotations,
        netLabels = nextState.netLabels,
      )
    _uiState.update {
      it.copy(
        project = next,
        selectedComponentIds = emptySet(),
        selectedWireId = null,
        canUndo = undoRedo.canUndo,
        canRedo = undoRedo.canRedo,
        circuitRevision = it.circuitRevision + 1L,
      )
    }
    if (!_uiState.value.isSandboxLesson) scheduleAutoSave(next)
    refreshConnectivityWarnings()
  }

  fun setVisualizationMode(mode: VisualizationMode) {
    _uiState.update { it.copy(visualizationMode = mode) }
    commitProjectEdit(pushUndo = false) { it.copy(preferredVisualization = mode) }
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
    _uiState.update { it.copy(selectedComponentIds = ids, selectedWireId = null) }
  }

  fun clearSelectionAndConnect() {
    _uiState.update {
      it.copy(
        selectedComponentIds = emptySet(),
        selectedWireId = null,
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

    for (comp in comps) {
      val def = ComponentCatalog.find(comp.typeId)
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
      )
    }
  }

  fun addComponentAtCenter(def: ComponentDefinition, prefs: EditorPreferences) {
    val cellPx = prefs.gridSpacingDp * _uiState.value.zoom
    val centerWorldX = -_uiState.value.panOffsetPx.x / (cellPx.coerceAtLeast(12f) * 2.5f)
    val centerWorldY = -_uiState.value.panOffsetPx.y / (cellPx.coerceAtLeast(12f) * 2.5f)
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
    val cellPx = prefs.gridSpacingDp * _uiState.value.zoom
    val centerWorldX = -_uiState.value.panOffsetPx.x / (cellPx.coerceAtLeast(12f) * 2.5f)
    val centerWorldY = -_uiState.value.panOffsetPx.y / (cellPx.coerceAtLeast(12f) * 2.5f)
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
    if (dragBeforeState == null && !pushUndoNow) {
      val cur = _uiState.value.project
      dragBeforeState = CircuitEditState(cur.components, cur.wires, cur.annotations, cur.netLabels)
    }
    _uiState.update { st ->
      val updated =
        st.project.components.map { c ->
          val pos = newPositions[c.id]
          if (pos != null) c.copy(x = pos.first, y = pos.second) else c
        }
      st.copy(project = st.project.copy(components = updated))
    }
  }

  fun commitComponentMove() {
    val before = dragBeforeState
    dragBeforeState = null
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
        if (!_uiState.value.isSandboxLesson) scheduleAutoSave(after)
        refreshConnectivityWarnings()
      }
    }
  }

  fun rotateSelected() {
    val ids = _uiState.value.selectedComponentIds
    if (ids.isEmpty()) return
    commitProjectEdit { p ->
      if (ids.size == 1) {
        p.copy(
          components =
            p.components.map { c ->
              if (c.id in ids) c.copy(rotationDeg = (c.rotationDeg + 90) % 360) else c
            }
        )
      } else {
        val sel = p.components.filter { it.id in ids }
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
    val ids = _uiState.value.selectedComponentIds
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
    val compIds = _uiState.value.selectedComponentIds
    val wireId = _uiState.value.selectedWireId
    if (compIds.isEmpty() && wireId == null) return
    commitProjectEdit { p ->
      p.copy(
        components = p.components.filterNot { it.id in compIds },
        wires =
          p.wires.filterNot { w ->
            w.id == wireId || w.fromComponentId in compIds || w.toComponentId in compIds
          },
      )
    }
    _uiState.update { it.copy(selectedComponentIds = emptySet(), selectedWireId = null) }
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
    val newComps =
      clipboard.map { src ->
        val def = ComponentCatalog.find(src.typeId)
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
    val ids = _uiState.value.selectedComponentIds
    if (ids.size < 2) return
    val sel = _uiState.value.project.components.filter { it.id in ids }
    val avgY = kotlin.math.round(sel.map { it.y }.average()).toFloat()
    commitProjectEdit { p ->
      p.copy(components = p.components.map { if (it.id in ids) it.copy(y = avgY) else it })
    }
  }

  fun alignSelectedVerticalCenter() {
    val ids = _uiState.value.selectedComponentIds
    if (ids.size < 2) return
    val sel = _uiState.value.project.components.filter { it.id in ids }
    val avgX = kotlin.math.round(sel.map { it.x }.average()).toFloat()
    commitProjectEdit { p ->
      p.copy(components = p.components.map { if (it.id in ids) it.copy(x = avgX) else it })
    }
  }

  fun distributeSelectedHorizontally() {
    val ids = _uiState.value.selectedComponentIds
    if (ids.size < 3) return
    val sorted = _uiState.value.project.components.filter { it.id in ids }.sortedBy { it.x }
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
    val compMap = proj.components.associateBy { it.id }
    val pts = com.example.catalog.GeometryHelper.wirePointsFor(wire, compMap, ComponentCatalog::find) ?: return
    val mid = pts[pts.size / 2]
    val newWp = WirePoint(mid.x, mid.y + 1f)
    commitProjectEdit { p ->
      p.copy(
        wires =
          p.wires.map { w ->
            if (w.id == wireId) w.copy(waypoints = w.waypoints + newWp) else w
          }
      )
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

  fun beginWireConnect(componentId: String, pinId: String? = null) {
    val comp = _uiState.value.project.components.firstOrNull { it.id == componentId } ?: return
    val def = ComponentCatalog.find(comp.typeId) ?: return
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
    val def = ComponentCatalog.find(comp.typeId) ?: return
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
        val proj = _uiState.value.project
        val bundle = localizationBundle
        val snap = withContext(Dispatchers.Default) { simulator.solveDcOperatingPoint(proj, bundle) }
        if (isActive && simRunId == runId) {
          _uiState.update { it.copy(simulation = snap) }
        }
      }
  }

  private fun runAcSweep() {
    simJob?.cancel()
    val runId = ++simRunId
    simJob =
      viewModelScope.launch {
        val proj = _uiState.value.project
        val bundle = localizationBundle
        val snap = withContext(Dispatchers.Default) { simulator.runAcAnalysis(proj, bundle) }
        if (isActive && simRunId == runId) {
          _uiState.update { it.copy(simulation = snap, showAcPlotSheet = snap.acSweepPoints.isNotEmpty()) }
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
        while (isActive && simRunId == runId) {
          val proj = _uiState.value.project
          val settings = proj.simulationSettings
          val dt = settings.timeStepSec.coerceIn(1e-6, 0.05)
          val speed = settings.speedMultiplier.coerceIn(0.1f, 8f)
          // Target ~25 UI updates per second, advancing ~dt * speed * stepsPerFrame
          val stepsPerTick = ((0.035 * speed) / dt).toInt().coerceIn(1, 20)
          val bundle = localizationBundle
          val snap =
            withContext(Dispatchers.Default) {
              simulator.stepTransient(proj, steps = stepsPerTick, dtSec = dt, localization = bundle)
            }
          if (!isActive || simRunId != runId) break
          _uiState.update { it.copy(simulation = snap) }
          if (snap.status == SimulationStatus.ERROR) break
          delay(38L)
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
    simulator.reset()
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
      p.copy(
        simulationSettings =
          p.simulationSettings.copy(
            analysisMode = analysisMode,
            timeStepSec = timeStepSec.coerceIn(1e-6, 0.05),
            durationSec = durationSec.coerceIn(0.001, 60.0),
            speedMultiplier = speedMultiplier.coerceIn(0.25f, 5.0f),
            acStartHz = acStartHz.coerceAtLeast(0.1),
            acStopHz = acStopHz.coerceAtLeast(acStartHz * 10.0),
          )
      )
    }
  }

  fun runSingleDcOpNow() = runSingleDcOp()

  fun runTransientSnapshot(durationSec: Double, dtSec: Double) {
    simJob?.cancel()
    viewModelScope.launch {
      val proj = _uiState.value.project
      val bundle = localizationBundle
      val snap =
        withContext(Dispatchers.Default) {
          simulator.runTransientBatch(proj, durationSec = durationSec, dtSec = dtSec, localization = bundle)
        }
      _uiState.update { it.copy(simulation = snap) }
    }
  }

  fun runAcSweepCustom(startHz: Double, stopHz: Double, pointsPerDecade: Int) {
    simJob?.cancel()
    viewModelScope.launch {
      val proj =
        _uiState.value.project.copy(
          simulationSettings =
            _uiState.value.project.simulationSettings.copy(
              acStartHz = startHz,
              acStopHz = stopHz,
              acPointsPerDecade = pointsPerDecade,
            )
        )
      val bundle = localizationBundle
      val snap = withContext(Dispatchers.Default) { simulator.runAcAnalysis(proj, bundle) }
      _uiState.update { it.copy(simulation = snap) }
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
    viewModelScope.launch {
      val proj = _uiState.value.project
      val comp = proj.components.firstOrNull { it.id == componentId }
      val bundle = localizationBundle
      val def = comp?.let { ComponentCatalog.find(it.typeId) }
      val paramObj = def?.params?.firstOrNull { it.key == paramKey }
      val paramDisplay = if (def != null && paramObj != null) bundle?.paramLabel(def.typeId, paramObj) ?: paramObj.label else paramKey
      val pts =
        withContext(Dispatchers.Default) {
          simulator.runParameterSweep(proj, componentId, paramKey, startVal, stopVal, steps, logarithmic, probeNetId, bundle)
        }
      _uiState.update {
        it.copy(
          parameterSweepPoints = pts,
          parameterSweepLabel = "${comp?.label ?: (uiStrings()?.get("editor_part_fallback") ?: "Part")}.$paramDisplay",
        )
      }
    }
  }

  fun computeTheveninForNets(netA: Int, netB: Int) {
    viewModelScope.launch {
      val proj = _uiState.value.project
      val bundle = localizationBundle
      val res = withContext(Dispatchers.Default) { EquivalentCircuitSolver.computeTheveninNorton(proj, netA, netB, bundle) }
      _uiState.update { it.copy(theveninResult = res) }
    }
  }

  // --- CANVAS ANNOTATIONS & NET LABELS ---
  fun addAnnotation(text: String, colorTag: String = "amber") {
    val clean = text.trim()
    if (clean.isEmpty()) return
    val cellPx = 24f * _uiState.value.zoom
    val cx = GeometryHelper.snap(-_uiState.value.panOffsetPx.x / (cellPx.coerceAtLeast(12f) * 2.5f), true, 1f)
    val cy = GeometryHelper.snap(-_uiState.value.panOffsetPx.y / (cellPx.coerceAtLeast(12f) * 2.5f) - 2f, true, 1f)
    val ann = CanvasAnnotation(id = UUID.randomUUID().toString(), text = clean, x = cx, y = cy, colorTag = colorTag)
    commitProjectEdit { p -> p.copy(annotations = p.annotations + ann) }
    showToast(uiStrings()?.get("vm_added_note") ?: "Added canvas note")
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
      val proj = _uiState.value.project
      val bundle = localizationBundle
      val solved =
        if (_uiState.value.simulation.nodeVoltages.isNotEmpty()) _uiState.value.simulation
        else withContext(Dispatchers.Default) { simulator.solveDcOperatingPoint(proj, bundle) }
      val defaultName =
        uiStrings()?.format("vm_snapshot_default", proj.snapshots.size + 1)
          ?: "Snapshot ${proj.snapshots.size + 1}"
      val rec =
        SimulationSnapshotRecord(
          id = UUID.randomUUID().toString(),
          name = name.ifBlank { defaultName },
          analysisMode = solved.analysisMode,
          totalPowerWatts = solved.totalPowerWatts,
          nodeCount = solved.nodeVoltages.size,
          projectJson = CircuitJsonSerializer.encode(proj.copy(snapshots = emptyList())),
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
    val parsed = CircuitJsonSerializer.decode(rec.projectJson).getOrNull() ?: return
    commitProjectEdit { p ->
      p.copy(
        components = parsed.components,
        wires = parsed.wires,
        simulationSettings = parsed.simulationSettings,
        annotations = parsed.annotations,
        netLabels = parsed.netLabels,
      )
    }
    showToast(uiStrings()?.format("vm_restored_snapshot", rec.name) ?: "Restored \"${rec.name}\"")
  }

  fun deleteSnapshot(snapshotId: String) {
    commitProjectEdit(pushUndo = false) { p ->
      p.copy(snapshots = p.snapshots.filterNot { it.id == snapshotId })
    }
  }

  fun replaceProjectFromTemplate(template: CircuitProject) {
    stopSimulation()
    commitProjectEdit { p ->
      p.copy(
        components = template.components,
        wires = template.wires,
        simulationSettings = template.simulationSettings,
        annotations = template.annotations,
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
  fun showInfoFor(def: ComponentDefinition?) = _uiState.update { it.copy(infoComponentDef = def) }
  fun showToast(msg: String?) = _uiState.update { it.copy(statusToast = msg) }

  // --- VOLTLAB AI WORKBENCH BRIDGE ---
  fun currentLocalizationBundle(): LocalizedCatalogBundle? = localizationBundle

  fun focusComponentFromAi(componentId: String) {
    val comp = _uiState.value.project.components.firstOrNull { it.id == componentId } ?: return
    val zoom = _uiState.value.zoom.coerceIn(0.6f, 2.2f)
    _uiState.update {
      it.copy(
        highlightedAnalysisIds = setOf(componentId),
        selectedComponentIds = setOf(componentId),
        selectedWireId = null,
        panOffsetPx = Offset(-comp.x * 24f * zoom, -comp.y * 24f * zoom),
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
    val effectiveDuration = (durationSec ?: settings.durationSec).coerceIn(0.001, 60.0)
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
        when (mode) {
          AnalysisMode.DC_OP -> aiSim.solveDcOperatingPoint(projForSim, bundle)
          AnalysisMode.TRANSIENT -> aiSim.runTransientBatch(projForSim, durationSec = effectiveDuration, dtSec = effectiveDt, localization = bundle)
          AnalysisMode.AC_SWEEP -> aiSim.runAcAnalysis(projForSim, bundle)
        }
      }
    _uiState.update { current ->
      if (current.circuitRevision == state.circuitRevision) {
        current.copy(simulation = snap)
      } else {
        current
      }
    }
    return state.circuitRevision to snap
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
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    val paramObj = def?.params?.firstOrNull { it.key == paramKey }
    val paramDisplay = if (def != null && paramObj != null) bundle?.paramLabel(def.typeId, paramObj) ?: paramObj.label else paramKey
    val pts =
      withContext(Dispatchers.Default) {
        CircuitSimulator().runParameterSweep(proj, componentId, paramKey, startVal, stopVal, steps, logarithmic, probeNetId, bundle)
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
  ): AiBatchApplyResult =
    withContext(Dispatchers.Main.immediate) {
      val snapshot = _uiState.value
      if (snapshot.circuitRevision != expectedRevision) {
        return@withContext AiBatchApplyResult.StaleRevision(
          expectedRevision = expectedRevision,
          actualRevision = snapshot.circuitRevision,
        )
      }
      val outcome = mutator(snapshot.project)
      val res =
        outcome.getOrElse { err ->
          return@withContext AiBatchApplyResult.ValidationFailure(err.message ?: "Circuit mutation failed validation.")
        }
      commitProjectEdit(pushUndo = true) { res.updatedProject }
      val selectIds = (res.createdComponentIds + res.touchedComponentIds).filter { id ->
        res.updatedProject.components.any { it.id == id }
      }.toSet()
      if (selectIds.isNotEmpty()) {
        _uiState.update {
          it.copy(
            selectedComponentIds = selectIds,
            highlightedAnalysisIds = selectIds,
          )
        }
      }
      val after = _uiState.value
      AiBatchApplyResult.Success(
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
    simJob?.cancel()
  }
}
