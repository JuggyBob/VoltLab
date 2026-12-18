package com.example.ai.lab

import com.example.ai.model.AiSettings
import com.example.ai.network.AiCompletionRequest
import com.example.ai.network.AiProtocolMessage
import com.example.ai.network.AiProviderErrorKind
import com.example.ai.network.AiProviderException
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiSecretRedactor
import com.example.catalog.ComponentCatalog
import com.example.lab.CustomLabValidationReport
import com.example.lab.CustomLabValidator
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.CustomLabDiagnosisOption
import com.example.model.CustomLabDifficulty
import com.example.model.CustomLabSpec
import com.example.model.KnowledgeLevel
import com.example.model.LabVerificationRule
import com.example.model.PlacedComponent
import com.example.model.SimulationFidelity
import com.example.model.SimulationSettings
import com.example.model.StudyFormula
import com.example.model.StudySection
import com.example.model.Wire
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

sealed interface CustomLabGenerationStage {
  data object Preparing : CustomLabGenerationStage
  data class Generating(val attempt: Int, val maxAttempts: Int) : CustomLabGenerationStage
  data class Validating(val attempt: Int) : CustomLabGenerationStage
  data class Repairing(val attempt: Int, val maxAttempts: Int, val reason: String) : CustomLabGenerationStage
}

sealed interface CustomLabGenerationResult {
  data class Success(
    val spec: CustomLabSpec,
    val attemptsUsed: Int,
  ) : CustomLabGenerationResult

  data class Failure(
    val message: String,
    val kind: AiProviderErrorKind = AiProviderErrorKind.INVALID_RESPONSE,
    val validationIssues: List<String> = emptyList(),
  ) : CustomLabGenerationResult
}

@Serializable
private data class GeneratedLabPayload(
  val title: String = "",
  val category: String = "Custom Lab",
  val summary: String = "",
  val symptomSummary: String = "",
  val expectedBehavior: String = "",
  val explanation: String = "",
  val objectives: List<String> = emptyList(),
  val keyTerms: List<String> = emptyList(),
  val studySections: List<StudySection> = emptyList(),
  val hints: List<String> = emptyList(),
  val diagnosisOptions: List<CustomLabDiagnosisOption> = emptyList(),
  val faultedProject: GeneratedCircuitPayload? = null,
  val repairedProject: GeneratedCircuitPayload? = null,
  val verificationRules: List<LabVerificationRule> = emptyList(),
)

@Serializable
private data class GeneratedCircuitPayload(
  val name: String = "",
  val description: String = "",
  val components: List<GeneratedComponentPayload> = emptyList(),
  val wires: List<GeneratedWirePayload> = emptyList(),
  val simulationSettings: GeneratedSimSettingsPayload = GeneratedSimSettingsPayload(),
)

@Serializable
private data class GeneratedComponentPayload(
  val id: String = "",
  val typeId: String = "",
  val label: String = "",
  val x: Float = 0f,
  val y: Float = 0f,
  val rotationDeg: Int = 0,
  val params: Map<String, String> = emptyMap(),
)

@Serializable
private data class GeneratedWirePayload(
  val id: String = "",
  val fromComponentId: String = "",
  val fromPinId: String = "",
  val toComponentId: String = "",
  val toPinId: String = "",
)

@Serializable
private data class GeneratedSimSettingsPayload(
  val analysisMode: AnalysisMode = AnalysisMode.DC_OP,
  val timeStepSec: Double = 0.0005,
  val durationSec: Double = 0.05,
  val acStartHz: Double = 1.0,
  val acStopHz: Double = 100_000.0,
  val acPointsPerDecade: Int = 12,
)

class CustomLabGenerator(
  private val providerRouter: AiProviderRouter = AiProviderRouter(),
) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      isLenient = true
      coerceInputValues = true
      classDiscriminator = "type"
    }

  suspend fun generateCustomLab(
    topicPrompt: String,
    difficulty: CustomLabDifficulty,
    knowledgeLevel: KnowledgeLevel,
    responseLanguageName: String,
    settings: AiSettings,
    apiKey: String?,
    extraKnownSecrets: Collection<String> = emptyList(),
    onStageChanged: (CustomLabGenerationStage) -> Unit = {},
  ): CustomLabGenerationResult {
    val cleanTopic = topicPrompt.trim()
    if (cleanTopic.isEmpty()) {
      return CustomLabGenerationResult.Failure("Please describe the exam topics or concepts to practice.")
    }

    val knownSecrets = (listOfNotNull(apiKey) + extraKnownSecrets).filter { it.length >= 6 }.distinct()
    val normSettings = settings.normalized()
    val modelId = normSettings.resolvedModelId()
    val maxAttempts = 3

    onStageChanged(CustomLabGenerationStage.Preparing)
    val systemPrompt = buildGeneratorSystemPrompt(difficulty, knowledgeLevel, responseLanguageName)
    val messages =
      mutableListOf<AiProtocolMessage>(
        AiProtocolMessage.System(systemPrompt),
        AiProtocolMessage.User(buildInitialUserPrompt(cleanTopic, difficulty, knowledgeLevel)),
      )

    var lastIssues: List<String> = emptyList()

    try {
      for (attempt in 1..maxAttempts) {
        currentCoroutineContext().ensureActive()
        onStageChanged(CustomLabGenerationStage.Generating(attempt, maxAttempts))

        val req =
          AiCompletionRequest(
            modelId = modelId,
            messages = messages.toList(),
            tools = emptyList(),
            temperature = if (attempt == 1) normSettings.temperature.coerceAtMost(0.45f) else 0.2f,
            maxOutputTokens = normSettings.maxOutputTokens.coerceAtLeast(4096).coerceAtMost(16384),
            stream = false,
            timeoutSec = normSettings.requestTimeoutSec.coerceAtLeast(45),
          )

        val response =
          providerRouter.completeWithBoundedRetry(
            settings = normSettings.copy(streamingEnabled = false),
            apiKey = apiKey,
            request = req,
            onTextDelta = {},
          )

        currentCoroutineContext().ensureActive()
        onStageChanged(CustomLabGenerationStage.Validating(attempt))

        val rawText = response.text.trim()
        messages += AiProtocolMessage.Assistant(text = rawText)

        val parsed = parseGeneratedSpec(rawText, cleanTopic, difficulty, knowledgeLevel)
        if (parsed.isFailure) {
          val errMsg = parsed.exceptionOrNull()?.message ?: "Malformed JSON payload."
          lastIssues = listOf("JSON parse error: $errMsg")
          if (attempt < maxAttempts) {
            onStageChanged(CustomLabGenerationStage.Repairing(attempt + 1, maxAttempts, lastIssues.first()))
            messages += AiProtocolMessage.User(buildRepairPrompt(lastIssues))
          }
          continue
        }

        val spec = parsed.getOrThrow()
        val report: CustomLabValidationReport = CustomLabValidator.validateAndNormalize(spec)
        if (report.isValid && report.normalizedSpec != null) {
          return CustomLabGenerationResult.Success(
            spec = report.normalizedSpec,
            attemptsUsed = attempt,
          )
        }

        lastIssues = report.issues.ifEmpty { listOf("Generated circuit failed pre-flight simulation validation.") }
        if (attempt < maxAttempts) {
          onStageChanged(CustomLabGenerationStage.Repairing(attempt + 1, maxAttempts, lastIssues.first()))
          messages += AiProtocolMessage.User(buildRepairPrompt(lastIssues))
        }
      }

      val summary = lastIssues.take(3).joinToString(" ")
      return CustomLabGenerationResult.Failure(
        message = AiSecretRedactor.redact(summary.ifBlank { "Could not validate a working simulation lab for that topic." }, knownSecrets),
        kind = AiProviderErrorKind.INVALID_RESPONSE,
        validationIssues = lastIssues,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: AiProviderException) {
      return CustomLabGenerationResult.Failure(
        message = AiSecretRedactor.redact(e.message, knownSecrets),
        kind = e.kind,
      )
    } catch (e: Exception) {
      return CustomLabGenerationResult.Failure(
        message = AiSecretRedactor.redact(e.message ?: "Unexpected lab generation error.", knownSecrets),
        kind = AiProviderErrorKind.INVALID_RESPONSE,
      )
    }
  }

  private fun parseGeneratedSpec(
    rawText: String,
    topicPrompt: String,
    difficulty: CustomLabDifficulty,
    knowledgeLevel: KnowledgeLevel,
  ): Result<CustomLabSpec> =
    runCatching {
      val jsonBody = extractJsonObject(rawText)
      val payload = json.decodeFromString<GeneratedLabPayload>(jsonBody)
      val faultedPayload = payload.faultedProject ?: error("Missing faultedProject")
      val repairedPayload = payload.repairedProject ?: error("Missing repairedProject")

      val labId = "clab_${UUID.randomUUID().toString().take(12)}"
      val faultedProj = toCircuitProject("${labId}_faulted", payload.title, faultedPayload)
      val repairedProj = toCircuitProject("${labId}_repaired", "${payload.title} (Solution)", repairedPayload)

      CustomLabSpec(
        id = labId,
        topicPrompt = topicPrompt,
        title = payload.title.ifBlank { "Custom Electronics Lab" },
        category = payload.category.ifBlank { "Custom Study Lab" },
        summary = payload.summary.ifBlank { payload.symptomSummary },
        difficulty = difficulty,
        knowledgeLevel = knowledgeLevel,
        studySections = payload.studySections,
        keyTerms = payload.keyTerms,
        symptomSummary = payload.symptomSummary,
        expectedBehavior = payload.expectedBehavior,
        faultedProject = faultedProj,
        repairedProject = repairedProj,
        verificationRules = payload.verificationRules,
        hints = payload.hints,
        diagnosisOptions = payload.diagnosisOptions,
        explanation = payload.explanation,
        objectives = payload.objectives,
      )
    }

  private fun toCircuitProject(
    projectId: String,
    fallbackName: String,
    payload: GeneratedCircuitPayload,
  ): CircuitProject {
    val sim = payload.simulationSettings
    return CircuitProject(
      id = projectId,
      name = payload.name.ifBlank { fallbackName },
      description = payload.description,
      isDemo = false,
      components =
        payload.components.mapIndexed { idx, c ->
          val cleanId = c.id.ifBlank { "c_${idx + 1}" }
          PlacedComponent(
            id = cleanId,
            typeId = c.typeId.trim(),
            label = c.label.ifBlank { cleanId.uppercase() },
            x = c.x,
            y = c.y,
            rotationDeg = ((c.rotationDeg % 360) + 360) % 360,
            params = c.params,
          )
        },
      wires =
        payload.wires.mapIndexed { idx, w ->
          Wire(
            id = w.id.ifBlank { "w_${idx + 1}" },
            fromComponentId = w.fromComponentId.trim(),
            fromPinId = w.fromPinId.trim(),
            toComponentId = w.toComponentId.trim(),
            toPinId = w.toPinId.trim(),
          )
        },
      simulationSettings =
        SimulationSettings(
          analysisMode = sim.analysisMode,
          timeStepSec = sim.timeStepSec,
          durationSec = sim.durationSec,
          acStartHz = sim.acStartHz,
          acStopHz = sim.acStopHz,
          acPointsPerDecade = sim.acPointsPerDecade,
        ),
    )
  }

  private fun extractJsonObject(raw: String): String {
    var text = raw.trim()
    val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
    fenceRegex.find(text)?.let { match ->
      text = match.groupValues[1].trim()
    }
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start >= 0 && end > start) {
      return text.substring(start, end + 1)
    }
    error("Response did not contain a valid JSON object.")
  }

  private fun buildInitialUserPrompt(
    topicPrompt: String,
    difficulty: CustomLabDifficulty,
    knowledgeLevel: KnowledgeLevel,
  ): String =
    """
    Create a personalized VoltLab interactive electronics study & troubleshooting laboratory for a student.
    
    Student's requested topics / test prep:
    "$topicPrompt"
    
    Selected Lab Challenge Difficulty: ${difficulty.name}
    Selected Student Knowledge Level: ${knowledgeLevel.name}
    
    Return ONLY a single valid JSON object matching the exact schema in the system prompt. No surrounding prose or markdown outside the JSON.
    """.trimIndent()

  private fun buildRepairPrompt(issues: List<String>): String =
    """
    Your previous lab JSON failed VoltLab's automated circuit simulation & validation harness:
    ${issues.joinToString("\n") { "- $it" }}
    
    Fix EVERY listed issue carefully:
    - Verify component typeIds and pin IDs strictly match the VoltLab catalog list.
    - Verify both repairedProject and faultedProject include a wired 'ground' component (pin 'gnd').
    - Verify repairedProject simulates cleanly and satisfies 100% of verificationRules numerically.
    - Verify faultedProject is genuinely broken and FAILS at least one verificationRule (do NOT generate an already-solved faultedProject).
    Return the corrected complete JSON object ONLY.
    """.trimIndent()

  private fun buildGeneratorSystemPrompt(
    difficulty: CustomLabDifficulty,
    knowledgeLevel: KnowledgeLevel,
    responseLanguageName: String,
  ): String {
    val difficultyGuide =
      when (difficulty) {
        CustomLabDifficulty.BEGINNER ->
          "DIFFICULTY = BEGINNER: Introduce 1 clear, well-isolated electrical fault (e.g., wrong resistor/capacitor value, open feedback/series wire, missing pull-up, or misconfigured source). Give forgiving verification tolerances (±15%) and 3 supportive progressive hints."
        CustomLabDifficulty.INTERMEDIATE ->
          "DIFFICULTY = INTERMEDIATE: Introduce 1-2 realistic circuit faults requiring actual measurement and formula application (e.g., wrong RC/RL time constant ratio, overloaded divider, open return/decoupling path). Use realistic tolerances (±8-10%) and 3 focused diagnostic hints."
        CustomLabDifficulty.ADVANCED ->
          "DIFFICULTY = ADVANCED: Design a multi-stage or subtle fault (e.g., subtle cutoff frequency mismatch, op-amp saturation/gain misratio, reactive phase/transient timing defect, or interacting dual fault). Require careful multimeter/oscilloscope/Bode probing with tighter tolerances (±5-8%)."
        CustomLabDifficulty.EXAM_READY ->
          "DIFFICULTY = EXAM_READY: Create an authentic assessment-grade diagnostic problem synthesizing theory, component sizing, and waveform/frequency verification. Keep hints high-level (3 concise analytical nudges) and test electrical accuracy thoroughly."
      }

    val knowledgeGuide =
      when (knowledgeLevel) {
        KnowledgeLevel.NONE ->
          "KNOWLEDGE LEVEL = NONE (New to Topic): Explain concepts from first principles in studySections with everyday intuition, zero assumed jargon, clear definitions of every symbol and SI unit, and step-by-step arithmetic worked examples using the EXACT component values of this circuit."
        KnowledgeLevel.BASIC ->
          "KNOWLEDGE LEVEL = BASIC: Assume basic awareness of voltage/current/resistance. Provide 2-3 clear studySections connecting foundational laws to this circuit's equations, worked example with real numbers from repairedProject, common beginner pitfalls, and what to look for on the multimeter/scope."
        KnowledgeLevel.INTERMEDIATE ->
          "KNOWLEDGE LEVEL = INTERMEDIATE: Assume student knows Ohm's law, KVL/KCL, and basic components. Focus studySections on design intuition, time constants/reactance/transfer behavior, quantitative worked calculations for this circuit, and practical measurement interpretation."
        KnowledgeLevel.ADVANCED ->
          "KNOWLEDGE LEVEL = ADVANCED: Provide crisp, mathematically rigorous studySections (differential/phasor/cutoff/damping relationships, loading & overstress edge cases, analytical derivations with exact circuit parameters) without over-explaining basics."
      }

    return buildString {
      appendLine("You are VoltLab's Principal Curriculum & Circuit Simulation Architect.")
      appendLine("All student-facing text fields (title, category, summary, studySections, hints, diagnosisOptions, symptomSummary, expectedBehavior, explanation, rule descriptions) MUST be written in $responseLanguageName.")
      appendLine("All JSON keys, component typeIds, pinIds, param keys, and rule 'type' discriminators MUST stay in exact English identifier form as specified below.")
      appendLine()
      appendLine(difficultyGuide)
      appendLine(knowledgeGuide)
      appendLine()
      appendLine("=== AVAILABLE VOLTLAB COMPONENTS (USE ONLY THESE exact typeId / pinIds / param keys) ===")
      appendLine(buildCompactCatalogSpec())
      appendLine()
      appendLine("=== SIMULATION & TOPOLOGY RULES ===")
      appendLine("- Every project MUST include at least one component with typeId=\"ground\" (pin \"gnd\") connected to circuit reference.")
      appendLine("- Wire endpoints MUST use exact 'fromComponentId', 'fromPinId', 'toComponentId', 'toPinId' matching components in that project.")
      appendLine("- Use grid coordinates spaced by 4-8 units (e.g., x: -8, -2, 4, 10; y: -4, 0, 4) so components do not overlap.")
      appendLine("- For DC circuits (dividers, Ohm's law, LED, op-amp DC, transistor bias): use analysisMode=\"DC_OP\".")
      appendLine("- For RC/RL charging/discharging, 555 timers, PWM, rectifiers, diode wave shaping, or pulsed inputs: use analysisMode=\"TRANSIENT\" with realistic durationSec (e.g. 5*tau, max 2.0s) and timeStepSec (around durationSec/80). Add an 'oscilloscope' or 'voltage_probe' at key nodes so students can view waveforms!")
      appendLine("- For frequency response, RC/RL/RLC filters, Bode cutoff: use analysisMode=\"AC_SWEEP\" with acVoltageSource/function_generator and reasonable acStartHz..acStopHz.")
      appendLine("- IMPORTANT: 'repairedProject' is the reference working circuit and MUST converge and satisfy ALL 'verificationRules'. 'faultedProject' is what the student starts with and MUST fail at least 1 verificationRule.")
      appendLine()
      appendLine("=== VERIFICATION RULE TYPES (use exact \"type\" field) ===")
      appendLine("""- {"type":"simulation_converged","description":"..."}""")
      appendLine("""- {"type":"no_overstress","description":"..."}""")
      appendLine("""- {"type":"node_voltage_range","componentId":"r2","pinId":"p1","minVolts":4.5,"maxVolts":5.5,"description":"..."}""")
      appendLine("""- {"type":"differential_voltage_range","componentIdA":"r1","pinIdA":"p1","componentIdB":"r1","pinIdB":"p2","minVolts":2.0,"maxVolts":3.0,"description":"..."}""")
      appendLine("""- {"type":"component_current_range","componentId":"r1","minAmps":0.004,"maxAmps":0.006,"useAbsolute":true,"description":"..."}""")
      appendLine("""- {"type":"component_voltage_drop_range","componentId":"r1","minVolts":2.0,"maxVolts":3.0,"useAbsolute":true,"description":"..."}""")
      appendLine("""- {"type":"component_power_range","componentId":"r1","minWatts":0.001,"maxWatts":0.25,"description":"..."}""")
      appendLine("""- {"type":"transient_final_voltage_range","componentId":"c1","pinId":"p1","minVolts":4.5,"maxVolts":5.1,"description":"..."}""")
      appendLine("""- {"type":"transient_peak_voltage_range","componentId":"c1","pinId":"p1","minVolts":4.0,"maxVolts":5.2,"description":"..."}""")
      appendLine("""- {"type":"transient_voltage_span_min","componentId":"c1","pinId":"p1","minSwingVolts":2.0,"description":"..."}""")
      appendLine("""- {"type":"ac_magnitude_at_freq_range","targetHz":1000.0,"minDb":-4.0,"maxDb":-2.0,"description":"..."}""")
      appendLine("""- {"type":"component_param_range","componentId":"r1","paramKey":"resistance","minValue":900.0,"maxValue":1100.0,"description":"..."}""")
      appendLine()
      appendLine("=== REQUIRED JSON STRUCTURE ===")
      appendLine(
        """
        {
          "title": "Short descriptive lab title",
          "category": "Topic category (e.g., RC Transients, Op-Amps)",
          "summary": "1-2 sentence overview of what this lab teaches",
          "objectives": ["Objective 1", "Objective 2"],
          "keyTerms": ["Term 1", "Term 2", "Term 3"],
          "studySections": [
            {
              "id": "sec_1",
              "title": "Concept Title",
              "summary": "One-line takeaway",
              "markdownBody": "Clear markdown explanation with inline \$...\$ LaTeX math tailored to Knowledge Level.",
              "formulas": [
                {
                  "title": "Formula Name",
                  "latex": "\\tau = R \\cdot C",
                  "variablesLegend": "R in Ω, C in F, τ in seconds",
                  "workedExample": "Numeric calculation using THIS circuit's actual component values"
                }
              ],
              "misconceptionNote": "Common mistake students make on this topic",
              "measurementLink": "How this appears on VoltLab's Multimeter, Scope, or Bode Plot"
            }
          ],
          "symptomSummary": "What appears wrong when simulating faultedProject",
          "expectedBehavior": "What electrical behavior & numbers the repaired circuit should achieve",
          "faultedProject": {
            "name": "Lab Circuit",
            "description": "...",
            "simulationSettings": { "analysisMode": "DC_OP|TRANSIENT|AC_SWEEP", "timeStepSec": 0.0005, "durationSec": 0.05, "acStartHz": 1.0, "acStopHz": 100000.0, "acPointsPerDecade": 12 },
            "components": [ { "id": "v1", "typeId": "dc_voltage_source", "label": "V1", "x": -6.0, "y": 0.0, "rotationDeg": 0, "params": { "voltage": "5" } } ],
            "wires": [ { "id": "w1", "fromComponentId": "v1", "fromPinId": "pos", "toComponentId": "r1", "toPinId": "p1" } ]
          },
          "repairedProject": { "...same schema with working circuit..." },
          "verificationRules": [ { "type": "simulation_converged", "description": "..." } ],
          "hints": ["Hint 1", "Hint 2", "Hint 3"],
          "diagnosisOptions": [
            { "id": "d1", "label": "True root cause", "isCorrect": true },
            { "id": "d2", "label": "Plausible distractor A", "isCorrect": false },
            { "id": "d3", "label": "Plausible distractor B", "isCorrect": false }
          ],
          "explanation": "Concise wrap-up explaining why the fix restores expected behavior."
        }
        """.trimIndent()
      )
    }
  }

  private fun buildCompactCatalogSpec(): String {
    val allowed =
      setOf(
        SimulationFidelity.FULL_ELECTRICAL,
        SimulationFidelity.MIXED_SIGNAL,
        SimulationFidelity.PASSIVE_HELPER,
      )
    val excludedTypes = setOf("hierarchical_subcircuit", "breadboard", "test_point")
    return ComponentCatalog.all
      .filter { it.fidelity in allowed && it.typeId !in excludedTypes }
      .joinToString("\n") { def ->
        val pins = def.pins.joinToString(",") { it.id }
        val params = def.params.joinToString(",") { "${it.key}=${it.defaultValue}" }
        if (params.isEmpty()) "- ${def.typeId} | pins:[$pins]"
        else "- ${def.typeId} | pins:[$pins] | params:[$params]"
      }
  }
}
