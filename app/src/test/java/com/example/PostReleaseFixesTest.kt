package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.view.WindowManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.ai.agent.VoltLabAgentCallbacks
import com.example.ai.agent.VoltLabAgentEngine
import com.example.ai.agent.VoltLabAgentResult
import com.example.ai.data.AiConversationRepository
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiToolActivityState
import com.example.ai.network.AiCompletionRequest
import com.example.ai.network.AiHttpResponse
import com.example.ai.network.AiHttpTransport
import com.example.ai.network.AiProtocolMessage
import com.example.ai.network.AiProviderRouter
import com.example.ai.network.AiToolCall
import com.example.ai.network.AiToolExecutionMessage
import com.example.ai.network.GeminiClient
import com.example.ai.security.AiKeyVault
import com.example.ai.security.EphemeralAesGcmTestBackend
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.CircuitMutationResult
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.VoltLabToolEngine
import com.example.ai.tools.WorkbenchStateSnapshot
import com.example.ai.ui.VoltLabAiOverlay
import com.example.ai.ui.VoltLabAiViewModel
import com.example.catalog.ComponentCatalog
import com.example.catalog.DemoCircuitsCatalog
import com.example.catalog.GeometryHelper
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.ThemeMode
import com.example.model.VisualizationMode
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.simulation.CircuitSimulator
import com.example.simulation.EquivalentCircuitSolver
import com.example.ui.VoltLabApp
import com.example.ui.components.ComponentPaletteSheet
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
import java.io.File
import java.nio.file.Files
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class PostReleaseFixesTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun dividerProject(): CircuitProject =
    DemoCircuitsCatalog.all.first { it.id == "demo_voltage_divider" }.project

  @Test
  fun geminiClient_toolCallingNeverEmitsRoleFunction_preservesIdsAndThoughtSignatures() = runBlocking {
    val gw = InMemoryCircuitGateway(dividerProject())
    val recordedRequests = mutableListOf<String>()
    var turnCount = 0

    val geminiTransport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          recordedRequests += bodyJson
          turnCount++
          return when (turnCount) {
            1 ->
              // Parallel tool calls including call ids and thoughtSignature
              AiHttpResponse(
                200,
                """
                {
                  "candidates": [{
                    "finishReason": "STOP",
                    "content": {
                      "role": "model",
                      "parts": [
                        {
                          "thoughtSignature": "sig-turn-1",
                          "functionCall": { "id": "call_g1", "name": "get_circuit_overview", "args": {} }
                        },
                        {
                          "functionCall": { "id": "call_g2", "name": "inspect_component", "args": { "componentId": "nonexistent_id" } }
                        }
                      ]
                    }
                  }]
                }
                """.trimIndent(),
              )
            2 ->
              // Second sequential tool call after receiving both tool results under role "user"
              AiHttpResponse(
                200,
                """
                {
                  "candidates": [{
                    "finishReason": "STOP",
                    "content": {
                      "role": "model",
                      "parts": [{
                        "thoughtSignature": "sig-turn-2",
                        "functionCall": { "id": "call_g3", "name": "run_simulation_analysis", "args": { "analysisMode": "DC_OP" } }
                      }]
                    }
                  }]
                }
                """.trimIndent(),
              )
            else ->
              AiHttpResponse(
                200,
                """
                {
                  "candidates": [{
                    "finishReason": "STOP",
                    "content": {
                      "role": "model",
                      "parts": [{ "text": "Circuit inspected cleanly via Gemini tool calls." }]
                    }
                  }]
                }
                """.trimIndent(),
              )
          }
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ): AiHttpResponse {
          recordedRequests += bodyJson
          turnCount++
          if (turnCount == 1) {
            onEvent(
              null,
              """{"candidates":[{"content":{"role":"model","parts":[{"thoughtSignature":"sse-sig-1","functionCall":{"id":"sse_c1","name":"get_circuit_overview","args":{}}}]}}]}""",
            )
            return AiHttpResponse(200, "")
          }
          onEvent(
            null,
            """{"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":"Streamed Gemini analysis complete."}]}}]}""",
          )
          return AiHttpResponse(200, "")
        }
      }

    // 1. Non-streaming multi-turn + parallel + error tool result
    val engine = VoltLabAgentEngine(AiProviderRouter(geminiTransport), gw, VoltLabToolEngine(gw))
    val result =
      engine.runTurn(
        settings = AiSettings(activeProvider = AiProviderId.GEMINI, streamingEnabled = false),
        apiKey = "AIzaTestFakeKey",
        historyMessages = emptyList(),
        userPrompt = "Inspect the circuit",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopAiCallbacks(),
      )

    assertTrue(result is VoltLabAgentResult.Success)
    val ok = result as VoltLabAgentResult.Success
    assertTrue(ok.finalText.contains("Circuit inspected cleanly"))
    assertEquals(3, ok.toolActivities.size)
    assertTrue(ok.toolActivities[0].state == AiToolActivityState.SUCCEEDED)
    assertTrue(ok.toolActivities[1].state == AiToolActivityState.FAILED)
    assertTrue(ok.toolActivities[2].state == AiToolActivityState.SUCCEEDED)

    assertEquals(3, recordedRequests.size)
    for (reqJson in recordedRequests) {
      assertFalse("Payload must never serialize role 'function'", reqJson.contains("\"role\":\"function\""))
      val contents = Json.parseToJsonElement(reqJson).jsonObject["contents"]!!.jsonArray
      for (item in contents) {
        val role = item.jsonObject["role"]!!.jsonPrimitive.content
        assertTrue("Invalid Gemini role: $role", role == "user" || role == "model")
      }
    }

    // Verify turn 2 request preserved both functionCall thoughtSignature/id and returned functionResponse under role "user"
    val turn2Contents = Json.parseToJsonElement(recordedRequests[1]).jsonObject["contents"]!!.jsonArray
    val modelTurn = turn2Contents.first { it.jsonObject["role"]!!.jsonPrimitive.content == "model" }.jsonObject
    val modelParts = modelTurn["parts"]!!.jsonArray
    assertEquals("sig-turn-1", modelParts[0].jsonObject["thoughtSignature"]!!.jsonPrimitive.content)
    assertEquals("call_g1", modelParts[0].jsonObject["functionCall"]!!.jsonObject["id"]!!.jsonPrimitive.content)

    val fnRespTurn =
      turn2Contents.last { it.jsonObject["role"]!!.jsonPrimitive.content == "user" }.jsonObject
    val fnRespParts = fnRespTurn["parts"]!!.jsonArray
    assertEquals(2, fnRespParts.size)
    assertEquals("call_g1", fnRespParts[0].jsonObject["functionResponse"]!!.jsonObject["id"]!!.jsonPrimitive.content)
    assertEquals("get_circuit_overview", fnRespParts[0].jsonObject["functionResponse"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    assertEquals("call_g2", fnRespParts[1].jsonObject["functionResponse"]!!.jsonObject["id"]!!.jsonPrimitive.content)
    assertEquals("inspect_component", fnRespParts[1].jsonObject["functionResponse"]!!.jsonObject["name"]!!.jsonPrimitive.content)

    // 2. Streaming tool-calling roundtrip + follow-up User message after ToolResults coalescing cleanly
    recordedRequests.clear()
    turnCount = 0
    val streamResult =
      engine.runTurn(
        settings = AiSettings(activeProvider = AiProviderId.GEMINI, streamingEnabled = true),
        apiKey = "AIzaTestFakeKey",
        historyMessages = emptyList(),
        userPrompt = "Inspect via SSE",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopAiCallbacks(),
      )
    assertTrue(streamResult is VoltLabAgentResult.Success)
    assertEquals(2, recordedRequests.size)
    assertFalse(recordedRequests[1].contains("\"role\":\"function\""))

    // 3. Direct GeminiClient multi-turn payload with ToolResults immediately followed by User
    val capturedFollowup = mutableListOf<String>()
    val client =
      GeminiClient(
        object : AiHttpTransport {
          override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
          override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
            capturedFollowup += bodyJson
            return AiHttpResponse(200, """{"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":"Done"}]}}]}""")
          }
          override suspend fun postSseStream(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int, onEvent: suspend (String?, String) -> Unit) =
            postJson(url, headers, bodyJson, timeoutSec)
        },
      )
    client.complete(
      baseUrl = "https://generativelanguage.googleapis.com/v1beta",
      apiKey = "k",
      request =
        AiCompletionRequest(
          modelId = "gemini-2.5-flash",
          messages =
            listOf(
              AiProtocolMessage.User("First"),
              AiProtocolMessage.Assistant(
                text = "",
                toolCalls = listOf(AiToolCall("c1", "get_circuit_overview", "{}", mapOf("thought_signature" to "sig", "call_id" to "cid_1"))),
              ),
              AiProtocolMessage.ToolResults(listOf(AiToolExecutionMessage("c1", "get_circuit_overview", """{"ok":true}""", isError = false))),
              AiProtocolMessage.User("Follow up question"),
            ),
          stream = false,
        ),
      onTextDelta = {},
    )
    val mergedContents = Json.parseToJsonElement(capturedFollowup.single()).jsonObject["contents"]!!.jsonArray
    assertEquals(3, mergedContents.size) // user -> model -> merged user(functionResponse + text)
    assertEquals("user", mergedContents[2].jsonObject["role"]!!.jsonPrimitive.content)
    assertEquals(2, mergedContents[2].jsonObject["parts"]!!.jsonArray.size)
  }

  @Test
  fun aiChat_contextualSettingsPopupAndAdjustResizeManifestWorkInPlace() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val actInfo =
      context.packageManager.getActivityInfo(
        ComponentName(context, MainActivity::class.java),
        PackageManager.GET_META_DATA,
      )
    @Suppress("DEPRECATION")
    val expectedSoftInput = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
    assertEquals(
      expectedSoftInput,
      actInfo.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST,
    )

    val tmpDir = Files.createTempDirectory("voltlab_ai_popup").toFile()
    val vault = AiKeyVault(File(tmpDir, "vault/keys.enc"), EphemeralAesGcmTestBackend()).apply {
      saveApiKey(AiProviderId.OPENAI, "sk-openai-existing-1234")
    }
    val prefsRepo = AiPreferencesRepository(context)
    runBlocking { prefsRepo.selectActiveProvider(AiProviderId.OPENAI) }
    val convRepo = AiConversationRepository(File(tmpDir, "chats"))
    val sampleProj = dividerProject()
    val gw = InMemoryCircuitGateway(sampleProj)

    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int) =
          AiHttpResponse(
            200,
            """{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"Divider output is **5.0 V**."}}]}""",
          )
        override suspend fun postSseStream(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int, onEvent: suspend (String?, String) -> Unit) =
          postJson(url, headers, bodyJson, timeoutSec)
      }

    val vm = VoltLabAiViewModel(vault, prefsRepo, convRepo, gw, AiProviderRouter(transport))
    val settings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false)
    vm.syncWorkspaceState(sampleProj, emptySet(), settings)
    val enStrings = LocalizationManager.loadEnglishBundle(context).ui

    try {
      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides enStrings) {
          VoltLabTheme(themeMode = ThemeMode.DARK) {
            VoltLabAiOverlay(
              aiViewModel = vm,
              aiSettings = settings,
              project = sampleProj,
              simulation = SimulationSnapshot(),
              selectedComponentIds = emptySet(),
              onClose = {},
              onSelectComponentFromAi = {},
            )
          }
        }
      }

      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("ai_header_bar").assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_input_field").assertIsDisplayed()

      // Create a chat message first so we verify history persists across opening/closing quick settings
      composeTestRule.onNodeWithTag("ai_suggested_prompt_0").assertIsDisplayed().performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithText("5.0 V", substring = true).fetchSemanticsNodes().isNotEmpty()
      }

      // Open contextual AI settings popup inside chat
      composeTestRule.onNodeWithTag("ai_header_settings_btn").assertIsDisplayed().performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithTag("ai_quick_settings_popup").fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("ai_quick_settings_popup").assertIsDisplayed()

      // Switch provider to XAI, enter & save API key, customize model ID & reset to default
      composeTestRule.onNodeWithTag("ai_quick_provider_row")
        .performScrollToNode(hasTestTag("ai_quick_provider_XAI"))
      composeTestRule.onNodeWithTag("ai_quick_provider_XAI").performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("ai_quick_key_toggle_btn").performScrollTo().performClick()
      composeTestRule.onNodeWithTag("ai_quick_key_input").performScrollTo().performTextInput("xai-test-key-9876")
      composeTestRule.onNodeWithTag("ai_quick_save_key_btn").performScrollTo().performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        vault.getApiKey(AiProviderId.XAI) != null
      }
      assertNotNull(vault.getApiKey(AiProviderId.XAI))

      composeTestRule.onNodeWithTag("ai_quick_model_input").performScrollTo().performTextReplacement("custom-grok-beta")
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("ai_quick_reset_model_btn").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      val xaiDefaultModel = AiProviderCatalog.find(AiProviderId.XAI).defaultModelId
      assertTrue(composeTestRule.onAllNodesWithText(xaiDefaultModel, substring = true).fetchSemanticsNodes().isNotEmpty())

      // Close popup and verify chat header, input composer, and conversation message remain intact
      composeTestRule.onNodeWithTag("ai_quick_settings_close_btn").performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithTag("ai_quick_settings_popup").fetchSemanticsNodes().isEmpty()
      }
      composeTestRule.onNodeWithTag("ai_header_bar").assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_header_thread_title", useUnmergedTree = true).assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_input_field").assertIsDisplayed()
      assertTrue(composeTestRule.onAllNodesWithText("Divider output is", substring = true).fetchSemanticsNodes().size >= 2)
    } finally {
      runBlocking {
        prefsRepo.selectActiveProvider(AiProviderId.GEMINI)
      }
    }
  }

  @Test
  fun componentPaletteSheet_ignoresInnerScrollDownAndPreservesSearchUntilExplicitClose() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadEnglishBundle(context)
    var dismissed = false

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          ComponentPaletteSheet(
            visualizationMode = VisualizationMode.SCHEMATIC,
            onSelectComponent = {},
            onInspectInfo = {},
            onDismiss = { dismissed = true },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("palette_search_input").assertIsDisplayed().performTextInput("Res")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("palette_item_resistor").assertIsDisplayed()

    // Perform downward/upward swipes inside list content — sheet MUST stay open and keep search text
    composeTestRule.onNodeWithTag("palette_item_resistor").performTouchInput {
      swipeDown()
      swipeUp()
      swipeDown()
    }
    composeTestRule.waitForIdle()

    assertFalse("Scrolling or dragging inside sheet must NOT dismiss Add Part popup", dismissed)
    composeTestRule.onNodeWithTag("palette_search_input").assertIsDisplayed().assertTextContains("Res")

    // Explicit close button dismisses cleanly
    composeTestRule.onNodeWithTag("palette_close_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(dismissed)
  }

  @Test
  fun routingCrossingAndManualWireBendEditing_workCorrectlyWithUndoRedo() {
    val divider = dividerProject()
    val routed = GeometryHelper.routeAllWires(divider.wires, divider.components, ComponentCatalog::find)
    assertEquals(divider.wires.size, routed.size)

    // Verify Voltage Divider return wires w6 and w7 do not overlap on any shared collinear segment
    val w6 = routed["w6"]!!
    val w7 = routed["w7"]!!
    fun longSegments(pts: List<WirePoint>): List<Pair<WirePoint, WirePoint>> =
      (0 until pts.lastIndex).map { pts[it] to pts[it + 1] }.filter { (a, b) ->
        kotlin.math.hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()) > 0.6
      }

    var overlapLen = 0f
    for ((a1, b1) in longSegments(w6)) {
      for ((a2, b2) in longSegments(w7)) {
        if (abs(a1.y - b1.y) < 0.05f && abs(a2.y - b2.y) < 0.05f && abs(a1.y - a2.y) < 0.05f) {
          val minX = maxOf(minOf(a1.x, b1.x), minOf(a2.x, b2.x))
          val maxX = minOf(maxOf(a1.x, b1.x), maxOf(a2.x, b2.x))
          if (maxX > minX) overlapLen += (maxX - minX)
        }
        if (abs(a1.x - b1.x) < 0.05f && abs(a2.x - b2.x) < 0.05f && abs(a1.x - a2.x) < 0.05f) {
          val minY = maxOf(minOf(a1.y, b1.y), minOf(a2.y, b2.y))
          val maxY = minOf(maxOf(a1.y, b1.y), maxOf(a2.y, b2.y))
          if (maxY > minY) overlapLen += (maxY - minY)
        }
      }
    }
    assertTrue("Parallel return wires w6 & w7 should not stack on top of each other (overlap=$overlapLen)", overlapLen < 0.5f)

    // Verify orthogonal crossing bridge detection between two distinct nets vs same net
    val crossPolys =
      mapOf(
        "wh" to listOf(WirePoint(-3f, 0f), WirePoint(3f, 0f)),
        "wv_diff" to listOf(WirePoint(0f, -3f), WirePoint(0f, 3f)),
        "wv_same" to listOf(WirePoint(1.5f, -3f), WirePoint(1.5f, 3f)),
      )
    val crossWires =
      listOf(
        Wire("wh", "c1", "p1", "c2", "p1"),
        Wire("wv_diff", "c3", "p1", "c4", "p1"),
        Wire("wv_same", "c5", "p1", "c6", "p1"),
      )
    val nets =
      mapOf(
        ("c1" to "p1") to 1,
        ("c2" to "p1") to 1,
        ("c3" to "p1") to 2,
        ("c4" to "p1") to 2,
        ("c5" to "p1") to 1,
        ("c6" to "p1") to 1,
      )
    val crossings = GeometryHelper.findWireCrossings(crossPolys, crossWires, nets)
    assertEquals(1, crossings["wh"]?.size ?: 0)
    assertEquals(0f, crossings["wh"]!![0].x, 0.01f)
    assertEquals(0f, crossings["wh"]!![0].y, 0.01f)

    // Verify manual midpoint jog, corner drag, corner removal, and EditorViewModel undo/redo
    val straight = listOf(WirePoint(0f, 0f), WirePoint(4f, 0f))
    val bentWaypoints = GeometryHelper.moveWireSegmentMidpoint(straight, 0, WirePoint(2f, 2f))
    assertTrue(bentWaypoints.size >= 2)
    val bentPoly = listOf(straight.first()) + bentWaypoints + listOf(straight.last())
    val movedWaypoints = GeometryHelper.moveWireCorner(bentPoly, 2, WirePoint(2.5f, 3f))
    assertTrue(movedWaypoints.any { abs(it.y - 3f) < 0.05f })
    val reducedWaypoints = GeometryHelper.removeWireCorner(bentPoly, 1)
    assertTrue(reducedWaypoints.size < bentWaypoints.size)

    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = EditorViewModel(ProjectRepository(VoltLabDatabase.getInstance(context).projectDao()), PreferencesRepository(context))
    vm.loadSandboxProject(divider)
    val loadStart = System.currentTimeMillis()
    while (!vm.uiState.value.isLoaded && System.currentTimeMillis() - loadStart < 5000) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    assertTrue(vm.uiState.value.isLoaded)
    val firstWireId = divider.wires.first().id
    vm.selectComponents(emptySet(), firstWireId)

    vm.addBendToSelectedWire()
    val afterAddBend = vm.uiState.value.project.wires.first { it.id == firstWireId }.waypoints
    assertTrue(afterAddBend.isNotEmpty())

    vm.startWireBendEdit()
    vm.updateWireWaypointsLive(firstWireId, listOf(WirePoint(0f, -5f), WirePoint(2f, -5f)))
    vm.commitWireBendEdit()
    assertEquals(listOf(WirePoint(0f, -5f), WirePoint(2f, -5f)), vm.uiState.value.project.wires.first { it.id == firstWireId }.waypoints)

    vm.clearSelectedWireWaypoints()
    assertTrue(vm.uiState.value.project.wires.first { it.id == firstWireId }.waypoints.isEmpty())

    vm.undo()
    assertEquals(2, vm.uiState.value.project.wires.first { it.id == firstWireId }.waypoints.size)
    vm.redo()
    assertTrue(vm.uiState.value.project.wires.first { it.id == firstWireId }.waypoints.isEmpty())
  }

  @Test
  fun workbenchHeadersAndHorizontalOptionSelectors_remainCleanAndSingleRow() {
    composeTestRule.setContent { VoltLabApp() }
    composeTestRule.skipOnboardingIfShown()

    // Workbench must not show redundant "Recent workspaces" section
    assertTrue(composeTestRule.onAllNodesWithTag("projects_recent_header").fetchSemanticsNodes().isEmpty())
    assertTrue(composeTestRule.onAllNodesWithText("Recent workspaces", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

    // Unified page headers across primary tabs
    for (tab in listOf("tab_learn", "tab_demos", "tab_library", "tab_settings")) {
      composeTestRule.onNodeWithTag(tab).performClick()
      composeTestRule.waitForIdle()
    }

    // Open Simulation settings and verify chip selectors render on a single horizontal strip (no multi-row wrap)
    composeTestRule.onNodeWithTag("settings_cat_simulation").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    for (rowTag in listOf("sim_dt_selector_row", "sim_dur_selector_row", "sim_precision_selector_row")) {
      composeTestRule.onNodeWithTag(rowTag).performScrollTo().assertIsDisplayed()
      val bounds = composeTestRule.onNodeWithTag(rowTag).getUnclippedBoundsInRoot()
      val heightDp = bounds.bottom.value - bounds.top.value
      assertTrue("$rowTag wrapped vertically (height=${heightDp}dp)", heightDp <= 56f)
    }
  }
}
