package com.example.editor

import com.example.model.CanvasAnnotation
import com.example.model.PlacedComponent
import com.example.model.Wire

data class CircuitEditState(
  val components: List<PlacedComponent>,
  val wires: List<Wire>,
  val annotations: List<CanvasAnnotation> = emptyList(),
  val netLabels: Map<String, String> = emptyMap(),
)

class UndoRedoStack(private val maxHistory: Int = 60) {
  private val undoStack = ArrayDeque<CircuitEditState>()
  private val redoStack = ArrayDeque<CircuitEditState>()

  val canUndo: Boolean get() = undoStack.isNotEmpty()
  val canRedo: Boolean get() = redoStack.isNotEmpty()

  fun push(previousState: CircuitEditState) {
    if (undoStack.lastOrNull() == previousState) return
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
