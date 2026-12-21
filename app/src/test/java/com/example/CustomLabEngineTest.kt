package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.ai.lab.CustomLabGenerationResult
import com.example.ai.lab.CustomLabGenerator
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.network.AiHttpResponse
import com.example.ai.network.AiHttpTransport
import com.example.ai.network.AiProviderRouter
import com.example.data.CustomLabRepository
import com.example.data.VoltLabDatabase
import com.example.lab.CustomLabEvaluator
import com.example.lab.CustomLabValidator
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.CustomLabDifficulty
import com.example.model.CustomLabSpec
import com.example.model.CustomLabStatus
import com.example.model.KnowledgeLevel
import com.example.model.LabVerificationRule
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.StudyFormula
import com.example.model.StudySection
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomLabEngineTest {

  private fun dividerProject(id: String, r2Value: String): CircuitProject =
    CircuitProject(
      id = id,
      name = "Divider Lab",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
          PlacedComponent("r2", "resistor", "R2", 0f, 4f, params = mapOf("resistance" to r2Value)),
          PlacedComponent("g1", "ground", "GND", 0f, 8f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "r2", "p1"),
          Wire("w3", "r2", "p2", "g1", "gnd"),
          Wire("w4", "v1", "neg", "g1", "gnd"),
        ),
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
    )

  private fun sampleDividerSpec(
    id: String = "clab_test_1",
    faultedR2: String = "10k",
    repairedR2: String = "1k",
    difficulty: CustomLabDifficulty = CustomLabDifficulty.INTERMEDIATE,
    knowledge: KnowledgeLevel = KnowledgeLevel.BASIC,
  ): CustomLabSpec =
    CustomLabSpec(
      id = id,
      topicPrompt = "Loaded voltage divider",
      title = "5 V Reference Divider",
      category = "DC Circuits",
      summary = "Fix R2 so Vout equals 5 V.",
      difficulty = difficulty,
      knowledgeLevel = knowledge,
      studySections =
        listOf(
          StudySection(
            id = "s1",
            title = "Divider Ratio",
            summary = "R1 and R2 split Vin proportionally.",
            markdownBody = "Use \$V_{out} = V_{in} \\cdot \\frac{R_2}{R_1 + R_2}\$.",
            formulas = listOf(StudyFormula("Voltage Divider", "V_{out} = V_{in} \\frac{R_2}{R_1 + R_2}", "R1, R2 in Ω", "10 * 1k/(1k+1k) = 5V")),
            misconceptionNote = "Do not forget R1 is in the denominator.",
            measurementLink = "Probe R2.p1 with the Multimeter.",
          )
        ),
      keyTerms = listOf("Voltage Divider", "Ohm's Law"),
      symptomSummary = "Output node is too high (~9.1 V).",
      expectedBehavior = "Output node R2.p1 sits near 5 V.",
      faultedProject = dividerProject("${id}_f", faultedR2),
      repairedProject = dividerProject("${id}_r", repairedR2),
      verificationRules =
        listOf(
          LabVerificationRule.SimulationConverged(),
          LabVerificationRule.NodeVoltageRange("r2", "p1", 4.5, 5.5, "Vout near 5 V"),
          LabVerificationRule.ComponentCurrentRange("r1", 0.004, 0.006, true, "Branch current ~5 mA"),
          LabVerificationRule.ComponentPowerRange("r1", 0.01, 0.05, "Power ~25 mW"),
          LabVerificationRule.ComponentParamRange("r2", "resistance", 900.0, 1100.0, "R2 near 1 kΩ"),
        ),
      hints = listOf("Measure V(R2.p1)", "Use equal resistors for 50%", "Change R2 to 1k"),
      explanation = "Setting R2 = R1 = 1 kΩ halves the 10 V supply.",
      objectives = listOf("Diagnose ratio error", "Restore 5 V output"),
    )

  @Test
  fun `validator accepts valid divider lab and rejects invalid catalog types or already-solved fault`() {
    val validSpec = sampleDividerSpec()
    val validReport = CustomLabValidator.validateAndNormalize(validSpec)
    assertTrue("Expected valid report but got: ${validReport.issues}", validReport.isValid)
    assertNotNull(validReport.normalizedSpec)

    // Already-solved faulted circuit must be rejected
    val solvedFaultReport = CustomLabValidator.validateAndNormalize(sampleDividerSpec(faultedR2 = "1k", repairedR2 = "1k"))
    assertFalse(solvedFaultReport.isValid)
    assertTrue(solvedFaultReport.issues.any { it.contains("already passes", ignoreCase = true) || it.contains("fault", ignoreCase = true) })

    // Unknown component type must be rejected
    val badCompSpec =
      validSpec.copy(
        repairedProject =
          validSpec.repairedProject.copy(
            components = validSpec.repairedProject.components + PlacedComponent("x1", "imaginary_flux_cap", "X1", 4f, 0f)
          )
      )
    val badCompReport = CustomLabValidator.validateAndNormalize(badCompSpec)
    assertFalse(badCompReport.isValid)
    assertTrue(badCompReport.issues.any { it.contains("imaginary_flux_cap") })

    // Missing ground must be rejected
    val noGroundSpec =
      validSpec.copy(
        repairedProject =
          validSpec.repairedProject.copy(
            components = validSpec.repairedProject.components.filterNot { it.typeId == "ground" },
            wires = validSpec.repairedProject.wires.filterNot { it.toComponentId == "g1" || it.fromComponentId == "g1" },
          )
      )
    val noGroundReport = CustomLabValidator.validateAndNormalize(noGroundSpec)
    assertFalse(noGroundReport.isValid)
    assertTrue(noGroundReport.issues.any { it.contains("ground", ignoreCase = true) })
  }

  @Test
  fun `evaluator accurately checks faulted fails and repaired passes all rules`() {
    val spec = sampleDividerSpec()
    val sim = CircuitSimulator()

    val faultSnap = sim.solveDcOperatingPoint(spec.faultedProject)
    val faultEval = CustomLabEvaluator.evaluate(spec.verificationRules, spec.faultedProject, faultSnap)
    assertFalse(faultEval.passed)
    assertTrue(faultEval.outcomes.any { !it.passed })

    val repairSnap = sim.solveDcOperatingPoint(spec.repairedProject)
    val repairEval = CustomLabEvaluator.evaluate(spec.verificationRules, spec.repairedProject, repairSnap)
    assertTrue("Expected pass: ${repairEval.summary}", repairEval.passed)
    assertEquals(repairEval.totalCount, repairEval.passedCount)
  }

  @Test
  fun `generator retries and repairs invalid first attempt and passes distinct difficulty and knowledge instructions`() = runBlocking {
    val recordedBodies = mutableListOf<String>()
    var callCount = 0

    val invalidFirstJson =
      """
      {
        "title": "Bad First Try",
        "category": "DC",
        "summary": "Broken",
        "symptomSummary": "Wrong",
        "expectedBehavior": "5V",
        "faultedProject": { "name": "F", "components": [], "wires": [] },
        "repairedProject": { "name": "R", "components": [], "wires": [] },
        "verificationRules": []
      }
      """.trimIndent()

    val validSecondJson =
      """
      ```json
      {
        "title": "RC Time Constant Lab",
        "category": "DC Circuits",
        "summary": "Adjust R2 to hit 5 V divider target.",
        "objectives": ["Verify voltage divider rule"],
        "keyTerms": ["Voltage Divider"],
        "studySections": [
          {
            "id": "sec_1",
            "title": "Divider Equation",
            "summary": "Half ratio gives 5 V.",
            "markdownBody": "With equal resistors, output is half.",
            "formulas": [
              { "title": "Ratio", "latex": "V_{out}=V_{in}\\frac{R_2}{R_1+R_2}", "variablesLegend": "R in Ω", "workedExample": "5 V" }
            ],
            "misconceptionNote": "Check units.",
            "measurementLink": "Read R2.p1."
          }
        ],
        "symptomSummary": "Vout reads 9.1 V instead of 5 V.",
        "expectedBehavior": "Vout reads 5 V.",
        "faultedProject": {
          "name": "Faulted",
          "simulationSettings": { "analysisMode": "DC_OP" },
          "components": [
            { "id": "v1", "typeId": "dc_voltage_source", "label": "V1", "x": -6, "y": 0, "params": { "voltage": "10" } },
            { "id": "r1", "typeId": "resistor", "label": "R1", "x": 0, "y": -2, "params": { "resistance": "1k" } },
            { "id": "r2", "typeId": "resistor", "label": "R2", "x": 0, "y": 4, "params": { "resistance": "10k" } },
            { "id": "g1", "typeId": "ground", "label": "GND", "x": 0, "y": 8, "params": {} }
          ],
          "wires": [
            { "id": "w1", "fromComponentId": "v1", "fromPinId": "pos", "toComponentId": "r1", "toPinId": "p1" },
            { "id": "w2", "fromComponentId": "r1", "fromPinId": "p2", "toComponentId": "r2", "toPinId": "p1" },
            { "id": "w3", "fromComponentId": "r2", "fromPinId": "p2", "toComponentId": "g1", "toPinId": "gnd" },
            { "id": "w4", "fromComponentId": "v1", "fromPinId": "neg", "toComponentId": "g1", "toPinId": "gnd" }
          ]
        },
        "repairedProject": {
          "name": "Repaired",
          "simulationSettings": { "analysisMode": "DC_OP" },
          "components": [
            { "id": "v1", "typeId": "dc_voltage_source", "label": "V1", "x": -6, "y": 0, "params": { "voltage": "10" } },
            { "id": "r1", "typeId": "resistor", "label": "R1", "x": 0, "y": -2, "params": { "resistance": "1k" } },
            { "id": "r2", "typeId": "resistor", "label": "R2", "x": 0, "y": 4, "params": { "resistance": "1k" } },
            { "id": "g1", "typeId": "ground", "label": "GND", "x": 0, "y": 8, "params": {} }
          ],
          "wires": [
            { "id": "w1", "fromComponentId": "v1", "fromPinId": "pos", "toComponentId": "r1", "toPinId": "p1" },
            { "id": "w2", "fromComponentId": "r1", "fromPinId": "p2", "toComponentId": "r2", "toPinId": "p1" },
            { "id": "w3", "fromComponentId": "r2", "fromPinId": "p2", "toComponentId": "g1", "toPinId": "gnd" },
            { "id": "w4", "fromComponentId": "v1", "fromPinId": "neg", "toComponentId": "g1", "toPinId": "gnd" }
          ]
        },
        "verificationRules": [
          { "type": "simulation_converged", "description": "Converges" },
          { "type": "node_voltage_range", "componentId": "r2", "pinId": "p1", "minVolts": 4.5, "maxVolts": 5.5, "description": "Vout ~5V" }
        ],
        "hints": ["Measure R2.p1", "Compare R1 and R2", "Set R2 to 1k"],
        "diagnosisOptions": [
          { "id": "d1", "label": "R2 too large", "isCorrect": true },
          { "id": "d2", "label": "Source shorted", "isCorrect": false }
        ],
        "explanation": "Equal resistors divide 10 V to 5 V."
      }
      ```
      """.trimIndent()

    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          recordedBodies += bodyJson
          callCount++
          val content = if (callCount == 1) invalidFirstJson else validSecondJson
          val escaped = Json.encodeToString(content)
          return AiHttpResponse(200, """{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":$escaped}}]}""")
        }
        override suspend fun postSseStream(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int, onEvent: suspend (String?, String) -> Unit) =
          postJson(url, headers, bodyJson, timeoutSec)
      }

    val generator = CustomLabGenerator(AiProviderRouter(transport))
    val settings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false)
    val stages = mutableListOf<String>()

    val res =
      generator.generateCustomLab(
        topicPrompt = "Divider & RC timing",
        difficulty = CustomLabDifficulty.EXAM_READY,
        knowledgeLevel = KnowledgeLevel.NONE,
        responseLanguageName = "English",
        settings = settings,
        apiKey = "sk-test-secret-123456",
        onStageChanged = { stages += it.javaClass.simpleName },
      )

    assertTrue("Expected success but got: $res", res is CustomLabGenerationResult.Success)
    val success = res as CustomLabGenerationResult.Success
    assertEquals(2, success.attemptsUsed)
    assertEquals(CustomLabDifficulty.EXAM_READY, success.spec.difficulty)
    assertEquals(KnowledgeLevel.NONE, success.spec.knowledgeLevel)
    assertTrue(stages.contains("Repairing"))
    assertTrue(recordedBodies.first().contains("DIFFICULTY = EXAM_READY"))
    assertTrue(recordedBodies.first().contains("KNOWLEDGE LEVEL = NONE"))
  }

  @Test
  fun `room migration 1 to 2 preserves circuit_projects and repository isolates multiple custom labs`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_test_${System.nanoTime()}.db"
    val dbFile = context.getDatabasePath(dbName)
    if (dbFile.exists()) dbFile.delete()

    // Create v1 database manually with one existing project row
    val helperConfig =
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbName)
        .callback(
          object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
              db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS circuit_projects (
                  id TEXT NOT NULL PRIMARY KEY,
                  name TEXT NOT NULL,
                  description TEXT NOT NULL,
                  componentCount INTEGER NOT NULL,
                  wireCount INTEGER NOT NULL,
                  createdAtMillis INTEGER NOT NULL,
                  updatedAtMillis INTEGER NOT NULL,
                  lastOpenedAtMillis INTEGER NOT NULL,
                  isFavorite INTEGER NOT NULL,
                  projectJson TEXT NOT NULL
                )
                """.trimIndent()
              )
              db.execSQL(
                "INSERT INTO circuit_projects (id, name, description, componentCount, wireCount, createdAtMillis, updatedAtMillis, lastOpenedAtMillis, isFavorite, projectJson) VALUES ('p1', 'Saved V1', 'Kept', 0, 0, 100, 100, 100, 0, '{}')"
              )
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
          }
        )
        .build()
    val v1Db = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
    v1Db.writableDatabase.close()

    // Reopen through Room v3 with MIGRATION_1_2 + MIGRATION_2_3
    val v2Db =
      Room.databaseBuilder(context, VoltLabDatabase::class.java, dbName)
        .addMigrations(VoltLabDatabase.MIGRATION_1_2, VoltLabDatabase.MIGRATION_2_3)
        .allowMainThreadQueries()
        .build()
    try {
      val keptProject = v2Db.projectDao().getById("p1")
      assertNotNull(keptProject)
      assertEquals("Saved V1", keptProject?.name)

      val repo = CustomLabRepository(v2Db.customLabDao())
      val specA = sampleDividerSpec("lab_a", difficulty = CustomLabDifficulty.BEGINNER, knowledge = KnowledgeLevel.NONE)
      val specB = sampleDividerSpec("lab_b", difficulty = CustomLabDifficulty.ADVANCED, knowledge = KnowledgeLevel.ADVANCED)
      repo.saveNewLab(specA)
      repo.saveNewLab(specB)

      // Mark A studying & update its workbench circuit without affecting B
      repo.markStudying("lab_a")
      val editedA = specA.repairedProject
      repo.updateWorkbenchProject("lab_a", editedA, hintsUsed = 2)
      repo.recordVerificationResult("lab_a", editedA, passed = true, message = "All passed", hintsUsed = 2)

      val all = repo.allLabs.first()
      assertEquals(2, all.size)

      val loadedA = repo.getLab("lab_a")!!
      val loadedB = repo.getLab("lab_b")!!
      assertEquals(CustomLabStatus.SOLVED, loadedA.status)
      assertEquals(2, loadedA.hintsUsed)
      assertEquals("1k", loadedA.currentProject.components.first { it.id == "r2" }.params["resistance"])
      assertEquals(CustomLabStatus.NOT_STARTED, loadedB.status)
      assertEquals("10k", loadedB.currentProject.components.first { it.id == "r2" }.params["resistance"])

      // Reset A restores faulted project
      repo.resetLabToFaulted("lab_a")
      val resetA = repo.getLab("lab_a")!!
      assertEquals("10k", resetA.currentProject.components.first { it.id == "r2" }.params["resistance"])

      // Delete B keeps A
      repo.deleteLab("lab_b")
      assertEquals(1, repo.allLabs.first().size)
    } finally {
      v2Db.close()
      dbFile.delete()
    }
  }
}
