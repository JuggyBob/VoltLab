package com.example.editor

import com.example.model.BreadboardLayoutState
import com.example.model.CanvasAnnotation
import com.example.model.ComponentToleranceSpec
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshotRecord
import com.example.model.VisualizationMode
import com.example.model.Wire

data class CircuitEditState(
  val components: List<PlacedComponent>,
  val wires: List<Wire>,
  val annotations: List<CanvasAnnotation> = emptyList(),
  val netLabels: Map<String, String> = emptyMap(),
  val tolerances: Map<String, ComponentToleranceSpec> = emptyMap(),
  val subcircuitDefinitions: List<HierarchicalSubcircuitDef> = emptyList(),
  val breadboardState: BreadboardLayoutState? = null,
  val simulationSettings: SimulationSettings? = null,
  val snapshots: List<SimulationSnapshotRecord>? = null,
  val preferredVisualization: VisualizationMode? = null,
)

class UndoRedoStack(private val maxHistory: Int = 60) {
  private val undoStack = ArrayDeque<CircuitEditState>()
  private val redoStack = ArrayDeque<CircuitEditState>()

  val canUndo: Boolean get() = undoStack.isNotEmpty()
  val canRedo: Boolean get() = redoStack.isNotEmpty()

  fun push(previousState: CircuitEditState) {
    if (maxHistory <= 0) {
      redoStack.clear()
      return
    }
    if (undoStack.lastOrNull() == previousState) {
      redoStack.clear()
      return
    }
    if (undoStack.size >= maxHistory) {
      undoStack.removeFirst()
    }
    undoStack.addLast(previousState)
    redoStack.clear()
  }

  fun undo(currentState: CircuitEditState): CircuitEditState? {
    val prev = undoStack.removeLastOrNull() ?: return null
    redoStack.addLast(currentState)
    return prev
  }

  fun redo(currentState: CircuitEditState): CircuitEditState? {
    val next = redoStack.removeLastOrNull() ?: return null
    undoStack.addLast(currentState)
    return next
  }

  fun clear() {
    undoStack.clear()
    redoStack.clear()
  }
}
