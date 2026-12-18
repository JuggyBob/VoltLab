package com.example.breadboard

import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BreadboardWiringGuideTest {

  @Test
  fun generate_ordersPowerPrepIcPolarizedPassiveJumpersAndSafetyCheck() {
    val proj =
      CircuitProject(
        id = "bb_guide_test",
        name = "LED + 555 Circuit",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -8f, 0f, params = mapOf("voltage" to "5")),
            PlacedComponent("u1", "timer_555", "U1", 0f, 0f),
            PlacedComponent("r1", "resistor", "R1", -4f, -3f, params = mapOf("resistance" to "470")),
            PlacedComponent("d1", "led", "LED1", 5f, 0f),
            PlacedComponent("c1", "capacitor_electrolytic", "C1", -4f, 4f, params = mapOf("capacitance" to "10u")),
            PlacedComponent("g1", "ground", "GND", 0f, 6f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "u1", "vcc"),
            Wire("w2", "v1", "pos", "r1", "p1"),
            Wire("w3", "r1", "p2", "d1", "anode"),
            Wire("w4", "d1", "cathode", "g1", "gnd"),
            Wire("w5", "u1", "gnd", "g1", "gnd"),
            Wire("w6", "c1", "p1", "u1", "thresh"),
            Wire("w7", "c1", "p2", "g1", "gnd"),
            Wire("w8", "v1", "neg", "g1", "gnd"),
          ),
      )

    val plan = BreadboardWiringGuide.generate(proj)
    assertTrue(plan.steps.size >= 6)
    assertEquals((1..plan.steps.size).toList(), plan.steps.map { it.stepNumber })
    assertEquals(WiringStepType.POWER_PREP, plan.steps.first().type)
    assertEquals(WiringStepType.SAFETY_CHECK, plan.steps.last().type)

    // Verify IC comes before polarized parts and polarized before passive resistors
    val icIdx = plan.steps.indexOfFirst { it.type == WiringStepType.IC_PLACEMENT }
    val polIdx = plan.steps.indexOfFirst { it.type == WiringStepType.POLARIZED_PART }
    val pasIdx = plan.steps.indexOfFirst { it.type == WiringStepType.PASSIVE_PART }
    assertTrue(icIdx in 1 until polIdx)
    assertTrue(polIdx < pasIdx)

    // Verify polarity warnings on LED and electrolytic capacitor
    val ledStep = plan.steps.first { "d1" in it.highlightComponentIds }
    assertFalse(ledStep.polarityWarning.isNullOrBlank())
    assertTrue(ledStep.highlightHoles.size == 2)
    val capStep = plan.steps.first { "c1" in it.highlightComponentIds }
    assertFalse(capStep.polarityWarning.isNullOrBlank())
    assertTrue(plan.hardwareNotes.isNotEmpty())
  }
}
