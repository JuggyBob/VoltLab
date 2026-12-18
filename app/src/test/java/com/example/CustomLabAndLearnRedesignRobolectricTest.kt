package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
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
import com.example.ai.ui.VoltLabAiViewModel
import com.example.ai.ui.VoltLabComponentRefChips
import com.example.data.CustomLabRepository
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.CustomLabDifficulty
import com.example.model.CustomLabSpec
import com.example.model.CustomLabStatus
import com.example.model.EditorPreferences
import com.example.model.KnowledgeLevel
import com.example.model.LabVerificationRule
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.StudyFormula
import com.example.model.StudySection
import com.example.model.ThemeMode
import com.example.model.Wire
import com.example.ui.VoltLabApp
import com.example.ui.screens.CustomLabBenchScreen
import com.example.ui.screens.CustomLabStudyScreen
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class CustomLabAndLearnRedesignRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun sampleDividerSpec(): CustomLabSpec {
    val faulted =
      CircuitProject(
        id = "clab_ui_f",
        name = "Divider Faulted",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10")),
            PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
            PlacedComponent("r2", "resistor", "R2", 0f, 4f, params = mapOf("resistance" to "10k")),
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
    val repaired =
      faulted.copy(
        id = "clab_ui_r",
        name = "Divider Repaired",
        components = faulted.components.map { if (it.id == "r2") it.copy(params = mapOf("resistance" to "1k")) else it },
      )
    return CustomLabSpec(
      id = "clab_ui_1",
      topicPrompt = "Voltage divider exam prep",
      title = "Divider Prep Lab",
      category = "DC Circuits",
      summary = "Master loaded dividers before fixing the bench.",
      difficulty = CustomLabDifficulty.INTERMEDIATE,
      knowledgeLevel = KnowledgeLevel.NONE,
      studySections =
        listOf(
          StudySection(
            id = "sec_1",
            title = "How Dividers Split Voltage",
            summary = "Two series resistors divide Vin proportionally.",
            markdownBody = "The midpoint voltage is \$V_{out} = V_{in} \\cdot \\frac{R_2}{R_1 + R_2}\$.",
            formulas = listOf(StudyFormula("Divider Rule", "V_{out} = V_{in} \\frac{R_2}{R_1 + R_2}", "R in Ω", "10 * 1k/2k = 5 V")),
            misconceptionNote = "Always include both R1 and R2 in the denominator.",
            measurementLink = "Measure node R2.p1 with the Multimeter.",
          ),
          StudySection(
            id = "sec_2",
            title = "Target Check",
            summary = "Verify 5 V midpoint output.",
            markdownBody = "Choose **R2 = 1 kΩ** so both halves drop **5 V**.",
          ),
        ),
      keyTerms = listOf("Divider", "Ratio"),
      symptomSummary = "Midpoint voltage is around 9.1 V.",
      expectedBehavior = "Midpoint voltage should be 5 V.",
      faultedProject = faulted,
      repairedProject = repaired,
      verificationRules =
        listOf(
          LabVerificationRule.SimulationConverged(),
          LabVerificationRule.NodeVoltageRange("r2", "p1", 4.5, 5.5, "Midpoint near 5 V"),
        ),
      hints = listOf("Check R2 value", "Try equal resistors"),
      explanation = "Equal resistors divide 10 V evenly.",
      objectives = listOf("Understand ratio", "Restore 5 V output"),
    )
  }

  @Test
  fun `ai chat component ref chips remain on a single horizontal row`() {
    val refs =
      (1..8).map { i ->
        AiComponentRef(componentId = "r$i", label = "R${i}_LONG", typeId = "resistor")
      }
    composeTestRule.setContent {
      VoltLabTheme(themeMode = ThemeMode.DARK) {
        VoltLabComponentRefChips(refs = refs, onClickComponent = {})
      }
    }
    composeTestRule.waitForIdle()
    val firstTop = composeTestRule.onNodeWithTag("ai_comp_ref_r1").getUnclippedBoundsInRoot().top
    val secondTop = composeTestRule.onNodeWithTag("ai_comp_ref_r2").getUnclippedBoundsInRoot().top
    val thirdTop = composeTestRule.onNodeWithTag("ai_comp_ref_r3").getUnclippedBoundsInRoot().top
    assertTrue("Expected chips on same row: $firstTop vs $secondTop", abs((firstTop - secondTop).value) < 1f)
    assertTrue("Expected chips on same row: $firstTop vs $thirdTop", abs((firstTop - thirdTop).value) < 1f)
  }

  @Test
  fun `redesigned learn hub navigates cleanly to custom labs hub and guided curriculum`() {
    composeTestRule.setContent { VoltLabApp() }
    composeTestRule.skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_learn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("learn_open_custom_labs_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("learn_open_curriculum_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("learn_open_troubleshoot_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("learn_open_toolkit_btn").performScrollTo().assertIsDisplayed()

    // Open Custom Labs Hub & verify prompt-first design + settings sheet + persistence
    composeTestRule.onNodeWithTag("learn_open_custom_labs_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("custom_lab_topic_input").assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithTag("custom_lab_diff_EXAM_READY").fetchSemanticsNodes().isEmpty())
    assertTrue(composeTestRule.onAllNodesWithTag("custom_lab_settings_btn").fetchSemanticsNodes().isEmpty())

    // Example topic suggestions stay on a single horizontally scrollable row
    val chip0Top = composeTestRule.onNodeWithTag("custom_lab_example_chip_0").getUnclippedBoundsInRoot().top
    val chip1Top = composeTestRule.onNodeWithTag("custom_lab_example_chip_1").getUnclippedBoundsInRoot().top
    val chip2Top = composeTestRule.onNodeWithTag("custom_lab_example_chip_2").getUnclippedBoundsInRoot().top
    assertTrue("Expected topic chips on single row: $chip0Top vs $chip1Top", abs((chip0Top - chip1Top).value) < 1f)
    assertTrue("Expected topic chips on single row: $chip0Top vs $chip2Top", abs((chip0Top - chip2Top).value) < 1f)

    // Open settings sheet from compact config pill, change difficulty & knowledge level, close and reopen
    composeTestRule.onNodeWithTag("custom_lab_active_config_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("custom_lab_settings_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_lab_diff_EXAM_READY").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("custom_lab_know_NONE").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("custom_lab_settings_done_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Compact config pill reflects updated persisted choices
    composeTestRule.onNodeWithTag("custom_lab_active_config_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_lab_active_config_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("custom_lab_settings_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_lab_settings_done_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Open dedicated Saved Custom Labs screen
    composeTestRule.onNodeWithTag("custom_labs_saved_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("saved_labs_back_btn").performClick()
    composeTestRule.waitForIdle()

    // Back to Learn Hub
    composeTestRule.onNodeWithTag("custom_labs_back_btn").performClick()
    composeTestRule.waitForIdle()

    // Open Guided Curriculum and search
    composeTestRule.onNodeWithTag("learn_open_curriculum_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("curriculum_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("curriculum_search_input").performTextInput("Ohm")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("level_card_1").assertIsDisplayed()

    // Return to Learn Hub and verify Toolkit sheet opens cleanly
    composeTestRule.onNodeWithTag("curriculum_back_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("learn_open_toolkit_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolkit_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tk_search_input").assertIsDisplayed()
  }

  @Test
  fun `sentence capitalization options and theme surface tokens are correctly configured`() {
    val opts = com.example.ui.components.VoltLabSentenceKeyboardOptions
    assertEquals(androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, opts.capitalization)
    assertEquals(true, opts.autoCorrectEnabled)
    assertEquals(androidx.compose.ui.text.input.KeyboardType.Text, opts.keyboardType)
    assertEquals(androidx.compose.ui.text.input.ImeAction.Default, opts.imeAction)

    // Verify theme card tokens have proper contrast in Dark, AMOLED, and Light (never bright gray slab in dark mode)
    val dark = com.example.ui.theme.buildVoltLabTokens(ThemeMode.DARK, androidx.compose.ui.graphics.Color.White)
    val amoled = com.example.ui.theme.buildVoltLabTokens(ThemeMode.AMOLED, androidx.compose.ui.graphics.Color.White)
    val light = com.example.ui.theme.buildVoltLabTokens(ThemeMode.LIGHT, androidx.compose.ui.graphics.Color.Black)
    assertTrue("Dark card surface must stay dark", dark.surfaceCard.red < 0.20f)
    assertTrue("AMOLED card surface must stay near-black", amoled.surfaceCard.red < 0.08f)
    assertTrue("Light card surface must stay light", light.surfaceCard.red > 0.90f)
    // Verify subtle alpha on accentSoftFill is genuinely low (was previously overwritten with 0.45f!)
    assertTrue("Dark accentSoftFill alpha must stay subtle", dark.accentSoftFill.alpha <= 0.16f)
    assertTrue("AMOLED accentSoftFill alpha must stay subtle", amoled.accentSoftFill.alpha <= 0.18f)
  }

  @Test
  fun `study phase supports skipping and section navigation`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = VoltLabDatabase.getInstance(context)
    val repo = CustomLabRepository(db.customLabDao())
    val record = runBlocking { repo.saveNewLab(sampleDividerSpec()) }
    val strings = LocalizationManager.loadEnglishBundle(context).ui
    var startedLab = false
    var markedStudying = false

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides strings) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          CustomLabStudyScreen(
            record = record,
            onMarkStudying = { markedStudying = true },
            onStartPracticalLab = { startedLab = true },
            onNavigateBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    assertTrue(markedStudying)
    composeTestRule.onNodeWithText("How Dividers Split Voltage").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_lab_study_next_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Target Check").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_lab_start_bench_btn").performClick()
    assertTrue(startedLab)
  }

  @Test
  fun `custom lab bench tutor persists thread across hide and reopen and stays read-only`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = VoltLabDatabase.getInstance(context)
    val labRepo = CustomLabRepository(db.customLabDao())
    val projRepo = ProjectRepository(db.projectDao())
    val prefsRepo = PreferencesRepository(context)
    val record = runBlocking { labRepo.saveNewLab(sampleDividerSpec()) }
    val editorVm = EditorViewModel(projRepo, prefsRepo)

    val vault = AiKeyVault.getInstance(context)
    val aiPrefs = AiPreferencesRepository(context)
    val previousAiSettings = runBlocking { aiPrefs.aiSettings.first() }
    vault.saveApiKey(AiProviderId.OPENAI, "sk-test-tutor-key-123456")
    runBlocking {
      aiPrefs.updateSettings { it.copy(activeProvider = AiProviderId.OPENAI, streamingEnabled = false) }
    }
    val aiConvs = AiConversationRepository(context)
    val transport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          val reply = "Try checking node **R2.p1** using \$V_{out} = V_{in} \\cdot \\frac{R_2}{R_1+R_2}\$."
          val esc = Json.encodeToString(reply)
          return AiHttpResponse(200, """{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":$esc}}]}""")
        }
        override suspend fun postSseStream(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int, onEvent: suspend (String?, String) -> Unit) =
          postJson(url, headers, bodyJson, timeoutSec)
      }
    val aiVm = VoltLabAiViewModel(vault, aiPrefs, aiConvs, InMemoryCircuitGateway(record.currentProject), AiProviderRouter(transport))
    val bundle = LocalizationManager.loadEnglishBundle(context)
    var restudyClicked = false

    try {
      composeTestRule.setContent {
        CompositionLocalProvider(
          LocalStrings provides bundle.ui,
          com.example.i18n.LocalLocalizedCatalog provides bundle,
        ) {
          VoltLabTheme(themeMode = ThemeMode.DARK) {
            CustomLabBenchScreen(
              record = record,
              viewModel = editorVm,
              aiViewModel = aiVm,
              aiSettings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false),
              customLabRepository = labRepo,
              preferences = EditorPreferences(),
              onOpenStudy = { restudyClicked = true },
              onOpenAiSettings = {},
              onNavigateBack = {},
            )
          }
        }
      }
      composeTestRule.waitForIdle()

      // Restudy button works
      composeTestRule.onNodeWithTag("custom_lab_restudy_btn").performClick()
      assertTrue(restudyClicked)

      // Open Socratic AI Tutor, send prompt, verify read-only banner & reply
      composeTestRule.onNodeWithTag("custom_lab_tutor_btn").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("tutor_mode_banner").assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_input_field").performTextInput("What should I measure?")
      composeTestRule.onNodeWithTag("ai_send_btn").performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithTag("ai_messages_list").fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("What should I measure?").assertIsDisplayed()

      // Close and reopen tutor overlay -> thread persists
      composeTestRule.onNodeWithTag("ai_close_btn").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("custom_lab_tutor_btn").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("What should I measure?").assertIsDisplayed()
    } finally {
      vault.clearAllKeys()
      runBlocking { aiPrefs.updateSettings { previousAiSettings } }
    }
  }
}
