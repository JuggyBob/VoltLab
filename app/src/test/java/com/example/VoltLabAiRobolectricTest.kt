package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.test.core.app.ApplicationProvider
import com.example.ai.data.AiConversationRepository
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.network.AiHttpResponse
import com.example.ai.network.AiHttpTransport
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiKeyVault
import com.example.ai.security.EphemeralAesGcmTestBackend
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.CircuitMutationResult
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.WorkbenchStateSnapshot
import com.example.ai.ui.VoltLabAiOverlay
import com.example.ai.ui.VoltLabAiViewModel
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AnalysisMode
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.ThemeMode
import com.example.simulation.CircuitSimulator
import com.example.simulation.EquivalentCircuitSolver
import com.example.ui.VoltLabApp
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class VoltLabAiRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun skipOnboardingIfShown() {
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty() ||
        composeTestRule.onAllNodesWithText("VoltLab Workbench").fetchSemanticsNodes().isNotEmpty()
    }
    if (composeTestRule.onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithTag("onboarding_skip_btn").performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithText("VoltLab Workbench").fetchSemanticsNodes().isNotEmpty()
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun settingsAiTools_supportsAllProvidersEncryptedKeyEntryAndCustomFields() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AiKeyVault.getInstance(context).clearAllKeys()

    composeTestRule.setContent { VoltLabApp() }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_cat_ai_tools").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Enter API key for Gemini and verify masked preview appears (not plaintext)
    composeTestRule.onNodeWithTag("ai_set_key_btn").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("ai_key_input_field").performScrollTo().performTextInput("AIzaSyRobolectricTestKey1234")
    composeTestRule.onNodeWithTag("ai_save_key_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("ai_key_status_text").assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithText("AIzaSyRobolectricTestKey1234", substring = true).fetchSemanticsNodes().isEmpty())
    assertTrue(composeTestRule.onAllNodesWithText("1234", substring = true).fetchSemanticsNodes().isNotEmpty())

    // Switch to xAI -> region presets visible (DataStore update emits asynchronously)
    composeTestRule.onNodeWithTag("ai_provider_carousel")
      .performScrollTo()
      .performScrollToNode(hasTestTag("ai_provider_chip_XAI"))
    composeTestRule.onNodeWithTag("ai_provider_chip_XAI").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("ai_region_chip_global").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("ai_region_chip_global").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_region_chip_us").performScrollTo().assertIsDisplayed()

    // Switch to Custom -> custom Base URL field visible (CUSTOM is at end of horizontal LazyRow)
    composeTestRule.onNodeWithTag("ai_provider_carousel")
      .performScrollTo()
      .performScrollToNode(hasTestTag("ai_provider_chip_CUSTOM"))
    composeTestRule.onNodeWithTag("ai_provider_chip_CUSTOM").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("ai_custom_base_url").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("ai_custom_base_url").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun editorScreen_launchesVoltLabAiOverlayAndRendersPromptsMarkdownLatexAndComponentChips() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tmpDir = Files.createTempDirectory("voltlab_ai_ui").toFile()
    val vault = AiKeyVault(File(tmpDir, "vault/keys.enc"), EphemeralAesGcmTestBackend()).apply {
      saveApiKey(AiProviderId.OPENAI, "sk-robolectric-test-12345")
    }
    val prefsRepo = AiPreferencesRepository(context)
    runBlocking { prefsRepo.selectActiveProvider(AiProviderId.OPENAI) }
    val convRepo = AiConversationRepository(File(tmpDir, "chats"))

    val sampleProj =
      CircuitProject(
        id = "ui_proj",
        name = "RC Filter Lab",
        components =
          listOf(
            PlacedComponent("r1", "resistor", "R1", 0f, 0f, params = mapOf("resistance" to "1000")),
            PlacedComponent("c1", "capacitor", "C1", 4f, 0f, params = mapOf("capacitance" to "1e-6")),
          ),
      )

    var clickedComponent: AiComponentRef? = null
    val gateway =
      object : CircuitWorkbenchGateway {
        override fun snapshot() = WorkbenchStateSnapshot(sampleProj, SimulationSnapshot(), 1L, setOf("r1"))
        override suspend fun runSimulation(mode: AnalysisMode, durationSec: Double?, timeStepSec: Double?, acStartHz: Double?, acStopHz: Double?, acPointsPerDecade: Int?) =
          1L to SimulationSnapshot()
        override suspend fun runParameterSweep(componentId: String, paramKey: String, startVal: Double, stopVal: Double, steps: Int, logarithmic: Boolean, probeNetId: Int?) =
          emptyList<ParameterSweepPoint>()
        override suspend fun computeThevenin(netA: Int, netB: Int) = EquivalentCircuitSolver.computeTheveninNorton(sampleProj, netA, netB)
        override suspend fun applyMutation(expectedRevision: Long, mutator: (CircuitProject) -> Result<CircuitMutationResult>) =
          AiBatchApplyResult.StaleRevision(expectedRevision, 1L)
        override fun focusComponent(componentId: String) {}
      }

    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          val latexReply =
            "The cutoff frequency of R1 and C1 is:\n\n" +
              "\$\$f_c = \\frac{1}{2 \\pi R C}\$\$\n\n" +
              "At \$R_1 = 1\\text{ k}\\Omega\$, check R1."
          val escapedReply = kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.serializer(), latexReply)
          return AiHttpResponse(
            200,
            """{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":$escapedReply}}]}""",
          )
        }
        override suspend fun postSseStream(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int, onEvent: suspend (String?, String) -> Unit) =
          postJson(url, headers, bodyJson, timeoutSec)
      }

    val vm = VoltLabAiViewModel(vault, prefsRepo, convRepo, gateway, AiProviderRouter(transport))
    val settings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false)
    vm.syncWorkspaceState(sampleProj, setOf("r1"), settings)

    val enStrings = LocalizationManager.loadEnglishBundle(context).ui

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides enStrings) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED) {
          VoltLabAiOverlay(
            aiViewModel = vm,
            aiSettings = settings,
            project = sampleProj,
            simulation = SimulationSnapshot(),
            selectedComponentIds = setOf("r1"),
            onClose = {},
            onOpenAiSettings = {},
            onSelectComponentFromAi = { clickedComponent = it },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ai_suggested_prompt_0").assertIsDisplayed().performClick()

    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("ai_comp_ref_r1").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("ai_comp_ref_r1").performScrollTo().assertIsDisplayed().performClick()
    assertEquals("r1", clickedComponent?.componentId)
  }

  @Test
  fun all8Languages_haveCompleteAiLocalizationKeys() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enUi = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN).ui.entries
    val aiKeys = enUi.keys.filter { it.startsWith("ai_") }
    assertTrue("Expected >= 80 ai_ keys, got ${aiKeys.size}", aiKeys.size >= 80)

    for (lang in AppLanguage.entries) {
      val ui = LocalizationManager.loadRawBundleForValidation(context, lang).ui.entries
      for (k in aiKeys) {
        assertFalse("Blank key $k in ${lang.assetSuffix}", ui[k].isNullOrBlank())
      }
    }
  }
}
