package com.example

import com.example.catalog.ComponentCatalog
import com.example.catalog.DemoCircuitsCatalog
import com.example.catalog.GuidedLearningCatalog
import com.example.model.AnalysisMode
import com.example.model.EngineeringValueHelper
import com.example.model.FontScalePreset
import com.example.model.LearningLevel
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.simulation.CircuitSimulator
import com.example.simulation.ConnectivityAnalyzer
import com.example.ui.theme.FontCatalog
import com.example.ui.theme.buildVoltLabTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UXExpansionUnitTest {
  @Test
  fun `font catalog contains over 20 offline bundled families and valid typography scales`() {
    assertTrue("Expected at least 20 font families", FontCatalog.all.size >= 20)
    val uniqueIds = FontCatalog.all.map { it.id }.toSet()
    assertEquals(FontCatalog.all.size, uniqueIds.size)

    for (font in FontCatalog.all) {
      for (scale in FontScalePreset.entries) {
        val typo = buildVoltLabTypography(fontId = font.id, scale = scale.multiplier)
        assertTrue(typo.bodyMedium.fontSize.value > 0f)
        assertTrue(typo.headlineMedium.fontSize.value > typo.bodySmall.fontSize.value)
      }
    }
  }

  @Test
  fun `engineering value helper splits and recombines SI units accurately`() {
    val resDef = ComponentCatalog.find("resistor")!!
    val resSpec = EngineeringValueHelper.primaryParamFor(resDef)!!
    val (rNum, rUnit) = EngineeringValueHelper.splitValueAndUnit(4700.0, resSpec.unitChoices)
    assertEquals("4.7", rNum)
    assertEquals("kΩ", rUnit.label)
    assertEquals("4700", EngineeringValueHelper.combineToRawValue(rNum, rUnit))

    val capDef = ComponentCatalog.find("capacitor")!!
    val capSpec = EngineeringValueHelper.primaryParamFor(capDef)!!
    val (cNum, cUnit) = EngineeringValueHelper.splitValueAndUnit(100e-9, capSpec.unitChoices)
    assertEquals("100", cNum)
    assertEquals("nF", cUnit.label)
    val combinedCap = EngineeringValueHelper.combineToRawValue(cNum, cUnit)!!
    val reparsedCap = UnitFormatter.parseSI(combinedCap)!!
    assertEquals(100e-9, reparsedCap, 1e-12)
  }

  @Test
  fun `guided learning catalog has 5 progressive levels with 10 unique lessons each`() {
    assertEquals(50, GuidedLearningCatalog.allLessons.size)
    assertEquals(50, GuidedLearningCatalog.allLessons.map { it.id }.toSet().size)

    for (level in LearningLevel.entries) {
      val list = GuidedLearningCatalog.lessonsForLevel(level)
      assertEquals("Level ${level.number} should have 10 lessons", 10, list.size)
      list.forEach { lesson ->
        assertTrue("${lesson.id} needs objectives", lesson.objectives.isNotEmpty())
        assertTrue("${lesson.id} needs steps", lesson.steps.isNotEmpty())
        assertTrue("${lesson.id} needs equations", lesson.equations.isNotEmpty())
        assertTrue("${lesson.id} needs quiz questions", lesson.quizQuestions.isNotEmpty())
      }
    }
  }

  @Test
  fun `all 50 guided learning circuits are valid and simulate cleanly without error`() {
    val simulator = CircuitSimulator()
    for (lesson in GuidedLearningCatalog.allLessons) {
      val proj = lesson.circuitProject
      assertTrue("${lesson.id} has empty components", proj.components.isNotEmpty())
      val compMap = proj.components.associateBy { it.id }

      proj.components.forEach { comp ->
        assertNotNull("Unknown component ${comp.typeId} in ${lesson.id}", ComponentCatalog.find(comp.typeId))
      }

      proj.wires.forEach { wire ->
        val c1 = compMap[wire.fromComponentId]
        val c2 = compMap[wire.toComponentId]
        assertNotNull("${lesson.id} wire ${wire.id} missing fromComponent ${wire.fromComponentId}", c1)
        assertNotNull("${lesson.id} wire ${wire.id} missing toComponent ${wire.toComponentId}", c2)
        val d1 = ComponentCatalog.find(c1!!.typeId)!!
        val d2 = ComponentCatalog.find(c2!!.typeId)!!
        assertTrue("${lesson.id} invalid pin ${wire.fromPinId} on ${c1.id}", d1.pins.any { it.id == wire.fromPinId })
        assertTrue("${lesson.id} invalid pin ${wire.toPinId} on ${c2.id}", d2.pins.any { it.id == wire.toPinId })
      }

      val netlist = ConnectivityAnalyzer.analyze(proj.components, proj.wires)
      assertTrue("${lesson.id} failed to produce any electrical nets", netlist.netByTerminal.isNotEmpty())

      val snapshot =
        when (proj.simulationSettings.analysisMode) {
          AnalysisMode.DC_OP -> simulator.solveDcOperatingPoint(proj)
          AnalysisMode.TRANSIENT -> simulator.runTransientBatch(proj, durationSec = 0.004, dtSec = 0.0002)
          AnalysisMode.AC_SWEEP -> simulator.runAcAnalysis(proj)
        }
      assertTrue(
        "${lesson.id} returned simulation error: ${snapshot.errorMessage}",
        snapshot.status != SimulationStatus.ERROR,
      )
    }
  }

  @Test
  fun `all 18 demo circuits remain preserved and intact`() {
    assertEquals(18, DemoCircuitsCatalog.all.size)
  }
}
