package com.example

import com.example.catalog.ComponentCatalog
import com.example.catalog.DemoCircuitsCatalog
import com.example.catalog.GeometryHelper
import com.example.data.CircuitJsonSerializer
import com.example.editor.CircuitEditState
import com.example.editor.UndoRedoStack
import com.example.model.PinDefinition
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.model.WirePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorAndPersistenceTest {
  @Test
  fun `circuit json serializer performs lossless round trip and rejects corrupt json`() {
    val demo = DemoCircuitsCatalog.all.first().project
    val subDef =
      com.example.model.HierarchicalSubcircuitDef(
        id = "sub_rt_1",
        name = "AttenPad",
        shortPrefix = "ATT",
        pins =
          listOf(
            com.example.model.SubcircuitPinMapping("in", "IN", "sr1", "p1", com.example.model.SubcircuitPortSide.LEFT),
            com.example.model.SubcircuitPinMapping("out", "OUT", "sr1", "p2", com.example.model.SubcircuitPortSide.RIGHT),
          ),
        internalComponents = listOf(PlacedComponent("sr1", "resistor", "Rs", 0f, 0f, params = mapOf("resistance" to "220"))),
        internalWires = emptyList(),
      )
    val richBase =
      demo.copy(
        id = "full_rt_proj",
        name = "Lossless Full Roundtrip",
        description = "Verifies all persisted project fields",
        isDemo = false,
        isFavorite = true,
        preferredVisualization = com.example.model.VisualizationMode.BREADBOARD,
        components =
          demo.components.mapIndexed { idx, c ->
            c.copy(rotationDeg = (idx * 90) % 360, mirrored = idx % 2 == 1, annotation = "note_$idx")
          },
        wires =
          demo.wires.mapIndexed { idx, w ->
            w.copy(
              waypoints = if (idx == 0) listOf(WirePoint(1f, -2f), WirePoint(3f, -2f)) else emptyList(),
              colorTag = if (idx == 0) "blue" else "default",
            )
          },
        annotations =
          listOf(
            com.example.model.CanvasAnnotation(id = "ann_1", text = "Check Bias", x = 2.5f, y = 3.5f, colorTag = "amber"),
          ),
        netLabels = mapOf("1" to "VIN", "2" to "VOUT"),
        snapshots =
          listOf(
            com.example.model.SimulationSnapshotRecord(
              id = "snap_1",
              name = "Baseline",
              createdAtMillis = 123456789L,
              analysisMode = com.example.model.AnalysisMode.TRANSIENT,
              totalPowerWatts = 0.0125,
              nodeCount = 2,
              nodeVoltages = mapOf(1 to 5.0, 2 to 2.5),
            ),
          ),
        tolerances =
          mapOf(
            demo.components.first().id to
              com.example.model.ComponentToleranceSpec(
                componentId = demo.components.first().id,
                paramKey = "resistance",
                percentTolerance = 1.0,
                distribution = com.example.model.ToleranceDistribution.NORMAL,
              ),
          ),
        subcircuitDefinitions = listOf(subDef),
        simulationSettings =
          com.example.model.SimulationSettings(
            analysisMode = com.example.model.AnalysisMode.AC_SWEEP,
            timeStepSec = 2.5e-4,
            durationSec = 0.05,
            speedMultiplier = 1.5f,
            acStartHz = 20.0,
            acStopHz = 50000.0,
            acPointsPerDecade = 25,
          ),
      )
    val fullProject =
      richBase.copy(
        breadboardState = com.example.breadboard.BreadboardEngine.ensureSynchronizedLayout(richBase),
      )

    val encoded = CircuitJsonSerializer.encode(fullProject)
    val decoded = CircuitJsonSerializer.decode(encoded).getOrThrow()
    assertEquals(fullProject, decoded)

    val secondProject = demo.copy(id = "demo_copy", isDemo = false)
    val workspaceEncoded = CircuitJsonSerializer.encodeWorkspace(listOf(fullProject, secondProject))
    val workspaceDecoded = CircuitJsonSerializer.decodeWorkspace(workspaceEncoded).getOrThrow()
    assertEquals(2, workspaceDecoded.size)
    assertEquals(fullProject, workspaceDecoded[0])
    assertEquals(secondProject, workspaceDecoded[1])

    val invalid = CircuitJsonSerializer.decode("{not_valid_json")
    assertTrue(invalid.isFailure)
  }

  @Test
  fun `undo redo stack preserves edit history and clears redo on new mutation`() {
    val stack = UndoRedoStack()
    val s0 = CircuitEditState(emptyList(), emptyList())
    val c1 = PlacedComponent("c1", "resistor", "R1", 0f, 0f)
    val s1 = CircuitEditState(listOf(c1), emptyList())
    val c2 = PlacedComponent("c2", "capacitor", "C1", 4f, 0f)
    val s2 = CircuitEditState(listOf(c1, c2), emptyList())

    stack.push(s0)
    stack.push(s1)
    assertTrue(stack.canUndo)
    assertFalse(stack.canRedo)

    val undone1 = stack.undo(s2)
    assertEquals(s1, undone1)
    assertTrue(stack.canRedo)

    val redone = stack.redo(s1)
    assertEquals(s2, redone)

    // Undo back to s1 then push a new branch -> redo must clear
    stack.undo(s2)
    stack.push(s1)
    assertFalse(stack.canRedo)
    assertNull(stack.redo(s1))
  }

  @Test
  fun `unit formatter parses and formats SI prefixes accurately`() {
    assertEquals(4700.0, UnitFormatter.parseSI("4.7k")!!, 1e-6)
    assertEquals(10e-6, UnitFormatter.parseSI("10u")!!, 1e-12)
    assertEquals(100e-9, UnitFormatter.parseSI("100n")!!, 1e-15)
    assertEquals(2.2e6, UnitFormatter.parseSI("2.2M")!!, 1.0)
    assertNull(UnitFormatter.parseSI("abc"))

    val formatted = UnitFormatter.formatSI(4700.0, "Ω")
    assertTrue("Expected kΩ formatting, got $formatted", formatted.contains("4.7") && formatted.contains("kΩ"))

    val rDef = ComponentCatalog.find("resistor")!!
    val badValidation = UnitFormatter.validateParams(rDef, mapOf("resistance" to "-5"))
    assertFalse(badValidation["resistance"]!!.isValid)

    val goodValidation = UnitFormatter.validateParams(rDef, mapOf("resistance" to "4.7k"))
    assertTrue(goodValidation["resistance"]!!.isValid)
  }

  @Test
  fun `geometry helper computes rotated pin positions and orthogonal polylines`() {
    val comp = PlacedComponent("r1", "resistor", "R1", x = 5f, y = 2f, rotationDeg = 90)
    val pin = PinDefinition("p1", "1", offsetX = -2f, offsetY = 0f)
    val world = GeometryHelper.pinWorldPosition(comp, pin)
    // 90 deg CW: (x, y) -> (-y, x) => (-2, 0) -> (0, -2) => world (5, 0)
    assertEquals(5f, world.x, 0.001f)
    assertEquals(0f, world.y, 0.001f)

    val poly = GeometryHelper.computeWirePolyline(WirePoint(0f, 0f), WirePoint(4f, 2f), emptyList())
    assertTrue(poly.size >= 3)
    for (i in 0 until poly.size - 1) {
      val a = poly[i]
      val b = poly[i + 1]
      val orthogonal = kotlin.math.abs(a.x - b.x) < 0.01f || kotlin.math.abs(a.y - b.y) < 0.01f
      assertTrue("Wire segment must be orthogonal", orthogonal)
    }
  }

  @Test
  fun `component catalog and demo circuits have complete valid metadata and zero broken pins`() {
    assertTrue("Catalog should contain comprehensive component set", ComponentCatalog.all.size >= 80)
    assertEquals(ComponentCatalog.all.size, ComponentCatalog.all.map { it.typeId }.distinct().size)

    for (def in ComponentCatalog.all) {
      assertTrue("${def.typeId} should have educational purpose", def.educationalInfo.purpose.isNotBlank())
      assertEquals("${def.typeId} duplicate pin IDs", def.pins.size, def.pins.map { it.id }.distinct().size)
    }

    assertTrue("Should provide 18 demo circuits", DemoCircuitsCatalog.all.size >= 18)
    for (demo in DemoCircuitsCatalog.all) {
      val compMap = demo.project.components.associateBy { it.id }
      for (comp in demo.project.components) {
        assertNotNull("Unknown type ${comp.typeId} in ${demo.id}", ComponentCatalog.find(comp.typeId))
      }
      for (wire in demo.project.wires) {
        val c1 = compMap[wire.fromComponentId]
        val c2 = compMap[wire.toComponentId]
        assertNotNull("Broken wire source in ${demo.id}: ${wire.fromComponentId}", c1)
        assertNotNull("Broken wire dest in ${demo.id}: ${wire.toComponentId}", c2)
        val d1 = ComponentCatalog.find(c1!!.typeId)!!
        val d2 = ComponentCatalog.find(c2!!.typeId)!!
        assertTrue("Missing pin ${wire.fromPinId} on ${c1.typeId} in ${demo.id}", d1.pins.any { it.id == wire.fromPinId })
        assertTrue("Missing pin ${wire.toPinId} on ${c2.typeId} in ${demo.id}", d2.pins.any { it.id == wire.toPinId })
      }
    }
  }
}
