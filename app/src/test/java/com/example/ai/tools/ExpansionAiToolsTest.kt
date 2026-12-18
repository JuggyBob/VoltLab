package com.example.ai.tools

import com.example.InMemoryCircuitGateway
import com.example.ai.model.AiPermissionMode
import com.example.ai.network.AiToolCall
import com.example.sampleDividerProject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpansionAiToolsTest {

  @Test
  fun schemasIncludeAllFourNewReadOnlyEducationalTools() {
    val specs = VoltLabToolSchemas.specs(allowMutations = false).map { it.name }.toSet()
    assertTrue("solve_circuit_math" in specs)
    assertTrue("analyze_ac_phasors" in specs)
    assertTrue("get_breadboard_wiring_guide" in specs)
    assertTrue("electronics_calculator_helper" in specs)
  }

  private fun runReadTool(engine: VoltLabToolEngine, name: String, argsJson: String): AiToolExecutionOutcome {
    val pre = engine.precheck(AiToolCall("call_$name", name, argsJson), AiPermissionMode.EXPLAIN)
    assertTrue("Expected ReadyReadOnly for $name, got $pre", pre is AiToolPrecheckResult.ReadyReadOnly)
    return kotlinx.coroutines.runBlocking {
      engine.executeReadOnly(pre as AiToolPrecheckResult.ReadyReadOnly)
    }
  }

  @Test
  fun execute_newReadOnlyTools_returnsGroundedResultsWithoutMutatingRevision() {
    val gw = InMemoryCircuitGateway(sampleDividerProject())
    val initialRev = gw.snapshot().circuitRevision
    val engine = VoltLabToolEngine(gw)

    val mathOut = runReadTool(engine, "solve_circuit_math", """{"topic":"VOLTAGE_DIVIDER"}""")
    assertFalse(mathOut.isError)
    val mathJson = Json.parseToJsonElement(mathOut.resultJson).jsonObject
    assertTrue(mathJson["success"]!!.jsonPrimitive.boolean)
    assertTrue(mathJson["steps"]!!.jsonArray.isNotEmpty())
    assertTrue(mathJson["comparisons"]!!.jsonArray.isNotEmpty())

    val phasorOut = runReadTool(engine, "analyze_ac_phasors", """{"frequencyHz":1000,"convention":"RMS"}""")
    assertFalse(phasorOut.isError)
    val phasorJson = Json.parseToJsonElement(phasorOut.resultJson).jsonObject
    assertTrue(phasorJson["success"]!!.jsonPrimitive.boolean)
    assertTrue(phasorJson["nodePhasors"]!!.jsonArray.isNotEmpty())

    val guideOut = runReadTool(engine, "get_breadboard_wiring_guide", "{}")
    assertFalse(guideOut.isError)
    val guideJson = Json.parseToJsonElement(guideOut.resultJson).jsonObject
    assertTrue(guideJson["success"]!!.jsonPrimitive.boolean)
    assertTrue(guideJson["steps"]!!.jsonArray.isNotEmpty())

    val calcOut =
      runReadTool(
        engine,
        "electronics_calculator_helper",
        """{"mode":"LED_RESISTOR","voltageV":5.0,"forwardVoltageV":2.0,"currentA":0.015}""",
      )
    assertFalse(calcOut.isError)
    val calcJson = Json.parseToJsonElement(calcOut.resultJson).jsonObject
    assertTrue(calcJson["success"]!!.jsonPrimitive.boolean)
    assertNotNull(calcJson["nearestE24Ohms"])

    assertEquals(initialRev, gw.snapshot().circuitRevision)
  }
}
