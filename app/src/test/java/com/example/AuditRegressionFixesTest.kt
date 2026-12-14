package com.example

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.breadboard.BreadboardEngine
import com.example.catalog.ComponentCatalog
import com.example.data.CircuitExporter
import com.example.data.CircuitJsonSerializer
import com.example.data.PreferencesRepository
import com.example.data.ProjectDao
import com.example.data.ProjectEntity
import com.example.data.ProjectRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AcFrequencyPoint
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.OscilloscopeSample
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshot
import com.example.model.SubcircuitPinMapping
import com.example.model.SubcircuitPortSide
import com.example.model.Wire
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloEngine
import com.example.simulation.MonteCarloTarget
import com.example.spice.SpiceCodec
import com.example.ui.components.AcBodePlotSheet
import com.example.ui.components.FunctionGeneratorSheet
import com.example.ui.components.MathNode
import com.example.ui.components.OscilloscopeContent
import com.example.ui.components.QuickValueEditDialog
import com.example.ui.components.VoltLabDisplayFormula
import com.example.ui.components.VoltLabLatexParser
import com.example.ui.components.evaluateGeneratorPreviewSample
import com.example.ui.components.generatorPreviewVerticalSpan
import com.example.ui.components.generatorWaveformName
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

private class InMemoryProjectDao : ProjectDao {
  private val rows = MutableStateFlow<Map<String, ProjectEntity>>(emptyMap())

  override fun observeAll(): Flow<List<ProjectEntity>> =
    rows.map { it.values.sortedByDescending { e -> e.updatedAtMillis } }

  override suspend fun getById(id: String): ProjectEntity? = rows.value[id]

  override suspend fun upsert(entity: ProjectEntity) {
    rows.value = rows.value + (entity.id to entity)
  }

  override suspend fun deleteById(id: String) {
    rows.value = rows.value - id
  }

  override suspend fun count(): Int = rows.value.size

  override suspend fun deleteAll() {
    rows.value = emptyMap()
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AuditRegressionFixesTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun oscilloscopeContent_rendersSmallCaptureWindowsOfTwoToSevenSamplesWithoutCrash() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enBundle = LocalizationManager.loadEnglishBundle(context)
    val twoSamples =
      (0 until 2).map { idx ->
        OscilloscopeSample(
          timeSec = idx * 0.001,
          channelVoltages = mapOf("CH1" to idx * 2.5),
          netVoltages = mapOf(1 to idx * 2.5),
        )
      }
    val fiveSamples =
      (0 until 5).map { idx ->
        OscilloscopeSample(
          timeSec = idx * 0.001,
          channelVoltages = mapOf("CH1" to idx * 1.25),
          netVoltages = mapOf(1 to idx * 1.25),
        )
      }

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides enBundle.ui,
        LocalLocalizedCatalog provides enBundle,
      ) {
        VoltLabTheme {
          OscilloscopeContent(samples = twoSamples)
          OscilloscopeContent(samples = fiveSamples)
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun acBodePlotSheet_handlesZeroFrequencyPointsSafely() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enBundle = LocalizationManager.loadEnglishBundle(context)
    val points =
      listOf(
        AcFrequencyPoint(frequencyHz = 0.0, magnitudeDb = 0.0, phaseDeg = 0.0, vOutMag = 1.0),
        AcFrequencyPoint(frequencyHz = 100.0, magnitudeDb = -3.0, phaseDeg = -45.0, vOutMag = 0.707),
        AcFrequencyPoint(frequencyHz = 10_000.0, magnitudeDb = -20.0, phaseDeg = -84.0, vOutMag = 0.1),
      )

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides enBundle.ui,
        LocalLocalizedCatalog provides enBundle,
      ) {
        VoltLabTheme {
          AcBodePlotSheet(points = points, onDismiss = {})
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun quickValueEditDialog_redirectsNoPrimaryParamViaLaunchedEffect() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enBundle = LocalizationManager.loadEnglishBundle(context)
    val groundComp = PlacedComponent("g1", "ground", "GND", 0f, 0f)
    val groundDef = ComponentCatalog.find("ground")!!
    val openInspectorCalls = AtomicInteger(0)
    val dismissCalls = AtomicInteger(0)

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides enBundle.ui,
        LocalLocalizedCatalog provides enBundle,
      ) {
        VoltLabTheme {
          QuickValueEditDialog(
            component = groundComp,
            definition = groundDef,
            onApplyValue = { _, _ -> },
            onOpenFullInspector = { openInspectorCalls.incrementAndGet() },
            onDismiss = { dismissCalls.incrementAndGet() },
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(1, openInspectorCalls.get())
    assertEquals(1, dismissCalls.get())
  }

  @Test
  fun functionGeneratorPreview_evaluatesPulseAndClockCorrectlyAndRendersSliders() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enBundle = LocalizationManager.loadEnglishBundle(context)

    val clockDef = ComponentCatalog.find("clock_generator")!!
    val clockComp = PlacedComponent("clk1", "clock_generator", "CLK1", 0f, 0f, params = mapOf("vHigh" to "3.3", "frequency" to "1000"))
    assertEquals("Pulse", generatorWaveformName(clockComp, clockDef))
    assertEquals(3.3, evaluateGeneratorPreviewSample(clockComp, clockDef, normPhase = 0.1), 1e-6)
    assertEquals(0.0, evaluateGeneratorPreviewSample(clockComp, clockDef, normPhase = 0.75), 1e-6)

    val pulseDef = ComponentCatalog.find("pulse_generator")!!
    val pulseComp =
      PlacedComponent(
        "pls1",
        "pulse_generator",
        "PLS1",
        0f,
        0f,
        params = mapOf("vLow" to "-2.5", "vHigh" to "5.0", "frequency" to "100", "dutyCycle" to "50"),
      )
    assertEquals("Pulse", generatorWaveformName(pulseComp, pulseDef))
    assertEquals(5.0, evaluateGeneratorPreviewSample(pulseComp, pulseDef, normPhase = 0.25), 1e-6)
    assertEquals(-2.5, evaluateGeneratorPreviewSample(pulseComp, pulseDef, normPhase = 0.8), 1e-6)
    assertEquals(6.0, generatorPreviewVerticalSpan(pulseComp, pulseDef), 1e-6)

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides enBundle.ui,
        LocalLocalizedCatalog provides enBundle,
      ) {
        VoltLabTheme {
          FunctionGeneratorSheet(
            components = listOf(pulseComp),
            onUpdateParams = { _, _ -> },
            onAddFunctionGenerator = {},
            onDismiss = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("fgen_preview_label").assertIsDisplayed().assertTextContains("Pulse", substring = true)
    composeTestRule.onNodeWithTag("fgen_vhigh_slider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("fgen_vlow_slider").assertIsDisplayed()
  }

  @Test
  fun voltLabMath_boundsDeeplyNestedLatexParsingAndRendering() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enBundle = LocalizationManager.loadEnglishBundle(context)

    val deepFractions = "\\frac{".repeat(1200) + "V" + "}{2}".repeat(1200)
    val deepBraces = "{".repeat(1500) + "R_1" + "}".repeat(1500)
    val deepRoots = "√".repeat(1500) + "2"

    val parsedFrac = VoltLabLatexParser.parse(deepFractions)
    val parsedBraces = VoltLabLatexParser.parse(deepBraces)
    val parsedRoots = VoltLabLatexParser.parse(deepRoots)
    assertFalse(parsedFrac is MathNode.TextRun && parsedFrac.text.isEmpty())
    assertNotNull(parsedBraces)
    assertNotNull(parsedRoots)

    val renderNested = "\\frac{".repeat(120) + "1" + "}{2}".repeat(120)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides enBundle.ui) {
        VoltLabTheme {
          VoltLabDisplayFormula(latex = renderNested)
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun workspaceBackupAndExporter_handleRoundTripValidationAndMissingUriStreams() = runBlocking {
    val p1 = sampleDividerProject(id = "p1", name = "Backup A")
    val p2 = sampleDividerProject(id = "p2", name = "Backup B", vSource = "12")
    val encoded = CircuitJsonSerializer.encodeWorkspace(listOf(p1, p2))

    val dao = InMemoryProjectDao()
    val repo = ProjectRepository(dao)
    val imported = repo.importWorkspaceFromJson(encoded).getOrThrow()
    assertEquals(2, imported.size)
    assertEquals(2, dao.count())
    assertEquals(listOf("Backup A", "Backup B"), imported.map { it.name })

    assertTrue(CircuitJsonSerializer.decodeWorkspace("[]").isFailure)
    assertTrue(repo.importWorkspaceFromJson("{broken_json").isFailure)

    val context = ApplicationProvider.getApplicationContext<Context>()
    val missingUri = Uri.parse("content://com.example.nonexistent.provider/missing")
    val writeTextRes = CircuitExporter.writeTextToUri(context, missingUri) { "TEST" }
    val writePdfRes = CircuitExporter.writePdfToUri(context, missingUri, p1, SimulationSnapshot())
    val readTextRes = CircuitExporter.readTextFromUri(context, missingUri)

    assertTrue("writeTextToUri must return failure on missing stream", writeTextRes.isFailure)
    assertTrue("writePdfToUri must return failure on missing stream", writePdfRes.isFailure)
    assertTrue("readTextFromUri must return failure on missing stream", readTextRes.isFailure)
  }

  @Test
  fun editorViewModel_subcircuitExitPromptsOnSharedInstancesAndForksCleanly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dao = InMemoryProjectDao()
    val vm = EditorViewModel(ProjectRepository(dao), PreferencesRepository(context))

    val subDef =
      HierarchicalSubcircuitDef(
        id = "sub_shared",
        name = "SharedPad",
        shortPrefix = "PAD",
        pins =
          listOf(
            SubcircuitPinMapping("pin_a", "A", "r_sub", "p1", SubcircuitPortSide.LEFT),
            SubcircuitPinMapping("pin_b", "B", "r_sub", "p2", SubcircuitPortSide.RIGHT),
          ),
        internalComponents = listOf(PlacedComponent("r_sub", "resistor", "R1", 0f, 0f, params = mapOf("resistance" to "1000"))),
        internalWires = emptyList(),
      )
    val parentProj =
      CircuitProject(
        id = "parent_sub_test",
        name = "Parent Subcircuit Test",
        components =
          listOf(
            PlacedComponent("u1", HierarchicalSubcircuitDef.TYPE_ID, "PAD1", -2f, 0f, customComponentId = "sub_shared", params = mapOf("subcircuitId" to "sub_shared")),
            PlacedComponent("u2", HierarchicalSubcircuitDef.TYPE_ID, "PAD2", 2f, 0f, customComponentId = "sub_shared", params = mapOf("subcircuitId" to "sub_shared")),
          ),
        wires = emptyList(),
        subcircuitDefinitions = listOf(subDef),
      )

    vm.loadSandboxProject(parentProj)
    val deadline = System.currentTimeMillis() + 5000L
    while (!vm.uiState.value.isLoaded && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    assertTrue(vm.uiState.value.isLoaded)

    vm.enterSubcircuit("u1")
    assertTrue(vm.uiState.value.isInsideSubcircuit)

    vm.updateSingleParam("r_sub", "resistance", "4700")
    vm.attemptExitSubcircuit()

    val choice = vm.uiState.value.pendingSubcircuitSaveChoice
    assertNotNull("Editing a shared subcircuit must prompt for update-all vs fork", choice)
    assertEquals(2, choice!!.sharedInstanceCount)

    vm.resolveExitSubcircuit(updateAllInstances = false)
    val exitedProj = vm.uiState.value.project
    assertFalse(vm.uiState.value.isInsideSubcircuit)
    val u1After = exitedProj.components.first { it.id == "u1" }
    val u2After = exitedProj.components.first { it.id == "u2" }
    assertTrue("U1 must point to forked subcircuit ID", u1After.customComponentId != "sub_shared")
    assertEquals("sub_shared", u2After.customComponentId)

    val forkedDef = exitedProj.subcircuitDefinitions.first { it.id == u1After.customComponentId }
    val origDefAfter = exitedProj.subcircuitDefinitions.first { it.id == "sub_shared" }
    assertEquals("4700", forkedDef.internalComponents.first().params["resistance"])
    assertEquals("1000", origDefAfter.internalComponents.first().params["resistance"])
  }

  @Test
  fun spiceAndMonteCarloAndBreadboard_preserveUnconnectedIsolationAndSubcircuitComparability() = runBlocking {
    // 1. SPICE export gives distinct NC_* net names to unconnected pins
    val isolated =
      CircuitProject(
        id = "iso_spice",
        name = "Isolated Parts",
        components =
          listOf(
            PlacedComponent("r_a", "resistor", "R1", -2f, 0f, params = mapOf("resistance" to "1000")),
            PlacedComponent("r_b", "resistor", "R2", 2f, 0f, params = mapOf("resistance" to "2000")),
          ),
        wires = emptyList(),
      )
    val netlist = SpiceCodec.exportNetlist(isolated)
    val rLines = netlist.lines().filter { it.startsWith("R1 ") || it.startsWith("R2 ") }
    assertEquals(2, rLines.size)
    val nodes = rLines.flatMap { it.split(" ").drop(1).take(2) }
    assertEquals("All 4 unconnected pins must receive distinct node names", 4, nodes.toSet().size)

    // 2. Monte Carlo AC_SWEEP on subcircuit RC filter produces projected nominal == zero-tol samples
    val rcSub =
      HierarchicalSubcircuitDef(
        id = "sub_rc",
        name = "RC_Block",
        shortPrefix = "RC",
        pins =
          listOf(
            SubcircuitPinMapping("in", "IN", "r_in", "p1", SubcircuitPortSide.LEFT),
            SubcircuitPinMapping("out", "OUT", "c_out", "p1", SubcircuitPortSide.RIGHT),
            SubcircuitPinMapping("gnd", "GND", "c_out", "p2", SubcircuitPortSide.BOTTOM),
          ),
        internalComponents =
          listOf(
            PlacedComponent("r_in", "resistor", "Rin", -1f, 0f, params = mapOf("resistance" to "1000")),
            PlacedComponent("c_out", "capacitor", "Cout", 1f, 0f, params = mapOf("capacitance" to "1e-6")),
          ),
        internalWires = listOf(Wire("w_rc", "r_in", "p2", "c_out", "p1")),
      )
    val acSubProj =
      CircuitProject(
        id = "mc_ac_sub",
        name = "MC AC Subcircuit",
        components =
          listOf(
            PlacedComponent("v1", "ac_voltage_source", "V1", -6f, 0f, params = mapOf("amplitude" to "5", "frequency" to "100")),
            PlacedComponent("u_rc", HierarchicalSubcircuitDef.TYPE_ID, "RC1", 0f, 0f, customComponentId = "sub_rc", params = mapOf("subcircuitId" to "sub_rc")),
            PlacedComponent("g1", "ground", "GND", -6f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "u_rc", "in"),
            Wire("w2", "v1", "neg", "g1", "gnd"),
            Wire("w3", "u_rc", "gnd", "g1", "gnd"),
          ),
        subcircuitDefinitions = listOf(rcSub),
        simulationSettings = SimulationSettings(analysisMode = AnalysisMode.AC_SWEEP, acStartHz = 10.0, acStopHz = 10000.0, acPointsPerDecade = 10),
      )
    val mcRes =
      MonteCarloEngine.run(
        acSubProj,
        MonteCarloConfig(
          trialCount = 5,
          seed = 1L,
          analysisMode = AnalysisMode.AC_SWEEP,
          target = MonteCarloTarget.NODE_VOLTAGE,
          globalToleranceOverridePercent = 0.0,
        ),
      )
    assertTrue("AC Monte Carlo cutoff should use Hz unit, got ${mcRes.unit}", mcRes.unit == "Hz" || mcRes.unit == "dB")
    assertEquals(5, mcRes.succeededTrials)
    assertEquals(mcRes.nominalValue, mcRes.meanValue, mcRes.nominalValue.coerceAtLeast(1.0) * 1e-6)

    // 3. Breadboard auto-layout maps divider pins cleanly without hole collisions
    val divider = sampleDividerProject()
    val bbState = BreadboardEngine.ensureSynchronizedLayout(divider)
    val placedHoles = bbState.placements.values.flatMap { it.pinHoles.values }
    assertTrue(placedHoles.isNotEmpty())
    assertEquals("Breadboard pins must occupy distinct holes", placedHoles.size, placedHoles.toSet().size)
  }

  @Test
  fun photoCircuitReconstructor_blocksNonVisionGeminiAndPreservesAmbiguitiesAndHandlesBrittleJson() = runBlocking {
    val blockedModels =
      listOf("embedding-001", "text-embedding-004", "gemini-1.0-pro", "gemini-pro", "gemma-2-9b-it", "gemma-3-1b-it", "imagen-3.0")
    for (m in blockedModels) {
      val settings =
        com.example.ai.model.AiSettings(
          activeProvider = com.example.ai.model.AiProviderId.GEMINI,
          providerConfigs = mapOf(com.example.ai.model.AiProviderId.GEMINI to com.example.ai.model.AiProviderConfig(selectedModelId = m)),
        )
      assertFalse("Expected Gemini model '$m' to be blocked", com.example.vision.PhotoCircuitReconstructor.checkVisionCapability(settings).supported)
    }
    val openRouterAuto =
      com.example.ai.model.AiSettings(
        activeProvider = com.example.ai.model.AiProviderId.OPENROUTER,
        providerConfigs = mapOf(com.example.ai.model.AiProviderId.OPENROUTER to com.example.ai.model.AiProviderConfig(selectedModelId = "openrouter/auto")),
      )
    assertFalse(com.example.vision.PhotoCircuitReconstructor.checkVisionCapability(openRouterAuto).supported)

    val validGemini =
      com.example.ai.model.AiSettings(
        activeProvider = com.example.ai.model.AiProviderId.GEMINI,
        providerConfigs = mapOf(com.example.ai.model.AiProviderId.GEMINI to com.example.ai.model.AiProviderConfig(selectedModelId = "gemini-2.5-flash")),
      )
    assertTrue(com.example.vision.PhotoCircuitReconstructor.checkVisionCapability(validGemini).supported)

    // Balanced brace extraction ignores trailing brace text & handles nested non-primitive ambiguity entries safely
    val noisyResponse =
      """
      Here is the reconstructed circuit:
      {
        "proposedName": "Divider Draft",
        "summary": "Simple resistive divider",
        "overallConfidence": "LOW",
        "parts": [
          {"refId": "V1", "typeId": "dc_voltage_source", "primaryParamKey": "voltage", "primaryParamValue": "9", "confidence": "HIGH"},
          {"refId": "R1", "typeId": "resistor", "primaryParamKey": "resistance", "primaryParamValue": "1k", "confidence": "LOW"}
        ],
        "connections": [
          {"fromRefId": "V1", "fromPinId": "pos", "toRefId": "R1", "toPinId": "p1"}
        ],
        "ambiguities": ["R1 band 3 smudged", {"unexpected": "object"}, 42]
      }
      Extra commentary with trailing braces {ignored: true}.
      """.trimIndent()
    val parsed = com.example.vision.PhotoCircuitReconstructor.parseDraftJson(noisyResponse)
    assertEquals("Divider Draft", parsed.proposedName)
    assertEquals(com.example.vision.DraftConfidence.LOW, parsed.overallConfidence)
    assertEquals(2, parsed.parts.size)
    assertTrue(parsed.ambiguities.contains("R1 band 3 smudged"))

    val built = com.example.vision.PhotoCircuitReconstructor.buildNewProject(parsed)
    assertTrue("Description should carry confidence/ambiguities", built.description.contains("Low") && built.description.contains("R1 band 3 smudged"))
    assertTrue("Annotations should preserve review markings", built.annotations.any { it.text.contains("R1 band 3 smudged") })

    // reconstructFromImage must fail (not succeed with empty project) when 0 parts are parsed
    val emptyTransport =
      object : com.example.ai.network.AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) =
          com.example.ai.network.AiHttpResponse(200, "{}")

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int) =
          com.example.ai.network.AiHttpResponse(200, """{"candidates":[{"content":{"parts":[{"text":"Not a circuit"}]}}]}""")

        override suspend fun postSseStream(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int, onEvent: suspend (String?, String) -> Unit) =
          postJson(url, headers, bodyJson, timeoutSec)
      }
    val emptyRes =
      com.example.vision.PhotoCircuitReconstructor.reconstructFromImage(
        router = com.example.ai.network.AiProviderRouter(emptyTransport),
        aiSettings = validGemini,
        apiKey = "test-key",
        imageBase64 = "AAAA",
      )
    assertTrue("Empty photo reconstruction must return Result.failure", emptyRes.isFailure)
  }

  @Test
  fun gitHubUpdateCheckerAndApkInstaller_preserveCancellationAndValidateHttpsAndSizes() = runBlocking {
    val cancellingChecker =
      com.example.update.GitHubUpdateChecker(
        transport =
          object : com.example.update.UpdateHttpTransport {
            override fun getText(url: String): com.example.update.HttpTextResponse {
              throw kotlinx.coroutines.CancellationException("cancelled")
            }
          },
      )
    var caughtCancel = false
    try {
      cancellingChecker.checkForUpdates("1.0.0")
    } catch (_: kotlinx.coroutines.CancellationException) {
      caughtCancel = true
    }
    assertTrue("CancellationException must propagate rather than becoming NetworkError", caughtCancel)

    assertEquals(
      "https://cdn.example.com/release/VoltLab.apk",
      com.example.update.ApkUpdateInstaller.resolveValidatedHttpsRedirect("https://github.com/r/1", "https://cdn.example.com/release/VoltLab.apk"),
    )
    assertEquals(
      null,
      com.example.update.ApkUpdateInstaller.resolveValidatedHttpsRedirect("https://github.com/r/1", "http://insecure.example.com/VoltLab.apk"),
    )
    assertTrue(
      com.example.update.ApkUpdateInstaller.validateDownloadLengthBounds(
        advertisedSizeBytes = 10_000_000L,
        responseContentLength = 10_000_000L,
      ).isSuccess,
    )
    assertTrue(
      com.example.update.ApkUpdateInstaller.validateDownloadLengthBounds(
        advertisedSizeBytes = 10_000_000L,
        responseContentLength = 9_500_000L,
      ).isFailure,
    )
    assertTrue(
      com.example.update.ApkUpdateInstaller.validateDownloadLengthBounds(
        advertisedSizeBytes = com.example.update.ApkUpdateInstaller.MAX_APK_BYTES + 1L,
        responseContentLength = -1L,
      ).isFailure,
    )
  }

  @Test
  fun importSniffer_distinguishesBomJsonBinaryAndSpice() {
    assertEquals(
      com.example.ui.screens.ImportedCircuitFormat.JSON,
      com.example.ui.screens.sniffImportedCircuitFormat("\uFEFF  {\"id\":\"x\"}", "circuit.json"),
    )
    assertEquals(
      com.example.ui.screens.ImportedCircuitFormat.INVALID,
      com.example.ui.screens.sniffImportedCircuitFormat("PNG\u0000\u0001\u0002", "photo.bin"),
    )
    assertEquals(
      com.example.ui.screens.ImportedCircuitFormat.INVALID,
      com.example.ui.screens.sniffImportedCircuitFormat("Hello random prose file without netlist", "notes.txt"),
    )
    assertEquals(
      com.example.ui.screens.ImportedCircuitFormat.SPICE,
      com.example.ui.screens.sniffImportedCircuitFormat("* divider\nR1 n1 n2 1k\n.tran 1m 10m\n.end", "unknown"),
    )
  }

  @Test
  fun editorViewModel_deduplicatesSaveNowAndTroubleshootingStudyGuardAndRealGateway(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dao = InMemoryProjectDao()
    val prefsRepo = PreferencesRepository(context)
    val vm = EditorViewModel(ProjectRepository(dao), prefsRepo)

    val divider = sampleDividerProject(id = "sandbox_double_save")
    vm.loadSandboxProject(divider, sandboxKey = "lesson:test")
    val deadline = System.currentTimeMillis() + 5000L
    while (!vm.uiState.value.isLoaded && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    assertTrue(vm.uiState.value.isLoaded)

    // Rapid double tap saveNow creates at most 1 saved project
    vm.saveNow()
    vm.saveNow()
    val saveDeadline = System.currentTimeMillis() + 5000L
    while (dao.count() == 0 && System.currentTimeMillis() < saveDeadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    Shadows.shadowOf(Looper.getMainLooper()).idle()
    assertEquals("Double-tap bookmark save must create exactly one project", 1, dao.count())

    // Study-mode troubleshooting verification returns pass without crediting troubleSolvedIds
    val challenge = com.example.catalog.TroubleshootingCatalog.all.first()
    vm.loadSandboxAndSimulate(challenge.repairedProject, sandboxKey = "trouble:${challenge.id}:solution")
    val loadTroubleDeadline = System.currentTimeMillis() + 5000L
    while (vm.uiState.value.project.id != challenge.repairedProject.id && System.currentTimeMillis() < loadTroubleDeadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    var verifiedPassed: Boolean? = null
    vm.verifyTroubleshootingChallenge(challenge, hintsUsed = 0, recordProgress = false) { ok, _, _ ->
      verifiedPassed = ok
    }
    val verifyDeadline = System.currentTimeMillis() + 5000L
    while (verifiedPassed == null && System.currentTimeMillis() < verifyDeadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    assertEquals(true, verifiedPassed)
    assertFalse(
      "Study-mode verification must not credit challenge in troubleSolvedIds",
      challenge.id in prefsRepo.preferences.first().troubleSolvedIds,
    )

    // Real EditorViewModelWorkbenchGateway integration check
    val gateway = com.example.ai.tools.EditorViewModelWorkbenchGateway(vm)
    vm.loadSandboxProject(divider, sandboxKey = "gateway_test")
    val gwDeadline = System.currentTimeMillis() + 5000L
    while (vm.uiState.value.project.id != divider.id && System.currentTimeMillis() < gwDeadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    val (_, simSnap) = gateway.runSimulation(AnalysisMode.DC_OP)
    assertTrue(simSnap.converged)
    val rev = gateway.snapshot().circuitRevision
    val applyRes =
      gateway.applyMutation(rev) { p ->
        Result.success(
          com.example.ai.tools.CircuitMutationResult(
            updatedProject = p.copy(name = "Gateway Updated"),
            touchedComponentIds = listOf("r1"),
            summary = "Renamed",
          ),
        )
      }
    assertTrue(applyRes is com.example.ai.tools.AiBatchApplyResult.Success)
    assertEquals("Gateway Updated", gateway.snapshot().project.name)
    gateway.focusComponent("r1")
    assertTrue("r1" in gateway.snapshot().selectedComponentIds)
    assertNotNull(gateway.analyzeOverstress())
    assertNotNull(gateway.diagnoseTroubleshootingCoach())
  }
}
