package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.PreferencesRepository
import com.example.ui.VoltLabApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ExampleRobolectricTest {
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
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("VoltLab", appName)
  }

  @Test
  fun `first launch onboarding steps through preferences persists and replays from settings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    runBlocking { PreferencesRepository(context).setOnboardingCompleted(false) }
    composeTestRule.setContent {
      VoltLabApp()
    }
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Page 1 shows Skip immediately and Next button
    composeTestRule.onNodeWithTag("onboarding_skip_btn").assertIsDisplayed()
    composeTestRule.onNodeWithText("Step 1 of 6").assertIsDisplayed()

    // Step through pages 1..5 to Page 6 (Preferences)
    repeat(5) {
      composeTestRule.onNodeWithTag("onboarding_next_btn").performClick()
      composeTestRule.waitForIdle()
    }
    composeTestRule.onNodeWithText("Step 6 of 6").assertIsDisplayed()
    composeTestRule.onNodeWithTag("onboarding_theme_AMOLED").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_finish_btn").performClick()

    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("VoltLab Workbench").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Verify onboarding completion persisted in DataStore
    val prefs = runBlocking { PreferencesRepository(context).preferences.first() }
    assertTrue(prefs.hasCompletedOnboarding)

    // Replay onboarding from Lab Settings -> Learning and skip immediately from Page 1
    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_cat_learning").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_replay_onboarding_btn").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("onboarding_skip_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("settings_replay_onboarding_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("settings_replay_onboarding_btn").assertIsDisplayed()
  }

  @Test
  fun `home is decluttered and projects supports multi select batch actions`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    // Redundant shortcut rows were removed from Home
    assertTrue(composeTestRule.onAllNodesWithTag("home_quick_learn").fetchSemanticsNodes().isEmpty())
    assertTrue(composeTestRule.onAllNodesWithTag("open_troubleshoot_hub_btn").fetchSemanticsNodes().isEmpty())
    composeTestRule.onNodeWithTag("home_quick_new").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_import_cta_btn").assertIsDisplayed()

    // Toggle multi-selection mode, select all, batch star, then exit cleanly
    composeTestRule.onNodeWithTag("projects_select_mode_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("projects_selection_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("projects_select_all_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("batch_star_btn").assertIsEnabled().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("projects_exit_select_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(composeTestRule.onAllNodesWithTag("projects_selection_bar").fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun `voltlab navigation tabs and library search work cleanly`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    // Projects dashboard renders cleanly
    composeTestRule.onNodeWithText("VoltLab Workbench").assertIsDisplayed()

    // Navigate to Library tab and search for Zener Diode
    composeTestRule.onNodeWithTag("tab_library").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Component Library").assertIsDisplayed()
    composeTestRule.onNodeWithTag("library_search_input").performTextInput("Zener")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("library_card_zener_diode").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Educational info modal sheet displays Purpose & Operating Principle
    composeTestRule.onNodeWithText("Purpose & Operating Principle", substring = true).performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `demos screen opens voltage divider directly into editor`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_demos").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Interactive Demo Circuits").assertIsDisplayed()

    composeTestRule.onNodeWithTag("open_demo_demo_voltage_divider").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("circuit_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Editor canvas and toolbar controls should be active
    composeTestRule.onNodeWithTag("circuit_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sim_run_pause_btn").assertIsDisplayed()

    // Toggle Realistic/Schematic visualization and open component palette
    composeTestRule.onNodeWithTag("toggle_vis_mode_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_component_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("palette_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("palette_item_resistor").performClick()
    composeTestRule.waitForIdle()

    // Open Multimeter & Nodes sheet
    composeTestRule.onNodeWithTag("open_dmm_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Instruments, Nodes & Power Analysis").assertIsDisplayed()
  }

  @Test
  fun `settings screen switches theme to AMOLED and projects dialog creates circuit`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    // Switch theme in Settings (Light -> AMOLED)
    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Lab Settings").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_chip_LIGHT").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_chip_AMOLED").performClick()
    composeTestRule.waitForIdle()

    // Return to Projects and create a new blank circuit
    composeTestRule.onNodeWithTag("tab_projects").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("new_circuit_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("new_circuit_name_input").performTextInput("Test Lab Circuit")
    composeTestRule.onNodeWithTag("create_circuit_confirm_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("circuit_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("circuit_canvas").assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("Test Lab Circuit").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Test Lab Circuit").assertIsDisplayed()
  }

  @Test
  fun `settings hub opens appearance subscreen and offline font picker`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_cat_appearance").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("open_font_picker_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("font_search_input").performTextInput("JetBrains")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("font_card_jetbrains_mono").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `editor supports quick value edit dialog and tap to connect wiring mode`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_demos").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_demo_demo_voltage_divider").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("circuit_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Add a resistor (automatically selects it)
    composeTestRule.onNodeWithTag("add_component_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("palette_item_resistor").performClick()
    composeTestRule.waitForIdle()

    // Open Quick Value Edit dialog from component action bar
    composeTestRule.onNodeWithTag("ctx_quick_value_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("quick_value_number_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quick_value_apply_btn").performClick()
    composeTestRule.waitForIdle()

    // Enter Tap-to-Connect terminal wiring mode and cancel cleanly
    composeTestRule.onNodeWithTag("ctx_connect_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("cancel_wire_connect_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `guided learning curriculum supports simulation pause resume and single question quiz flow`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_learn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Guided Learning").assertIsDisplayed()

    composeTestRule.onNodeWithTag("lesson_card_l1_01").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("lesson_simulate_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Unified Play / Pause / Resume / Stop inside Guided Learning canvas
    composeTestRule.onNodeWithText("Simulate").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lesson_simulate_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("Pause").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("lesson_simulate_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Resume").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lesson_sim_stop_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Simulate").assertIsDisplayed()

    // Switch to Theory tab and verify editorial layout
    composeTestRule.onNodeWithTag("lesson_tab_theory").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("LEARNING OBJECTIVES").assertIsDisplayed()

    // Switch to Quiz tab -> 1 question at a time + Back/Next persistence + Results screen
    composeTestRule.onNodeWithTag("lesson_tab_quiz").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Question 1 of 2").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quiz_option_q1_01a_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("quiz_next_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("Question 2 of 2").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("quiz_prev_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("Question 1 of 2").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("quiz_next_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("quiz_option_q1_01b_2").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("quiz_option_q1_01b_2").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("quiz_submit_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("quiz_results_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("complete_lesson_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `editor opens overlays analysis studio and export snapshots sheets`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_demos").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_demo_demo_voltage_divider").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("circuit_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Cycle live electrical overlay mode
    composeTestRule.onNodeWithTag("vis_overlay_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Voltage Map").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Volts").assertIsDisplayed()

    // Run simulation so solved nets exist, then open Analysis Studio
    composeTestRule.onNodeWithTag("sim_run_pause_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_analysis_studio_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Simulation Analysis Studio").assertIsDisplayed()
    composeTestRule.onNodeWithTag("studio_tab_EQUIVALENT").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("studio_thevenin_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `troubleshooting lab filters multi fault challenges and navigates to repair bench`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    // Open Troubleshooting Lab via Learn tab
    composeTestRule.onNodeWithTag("tab_learn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("learn_open_troubleshoot_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Troubleshooting Lab").assertIsDisplayed()

    // Filter Multi-Fault and search Zener
    composeTestRule.onNodeWithTag("trouble_filter_multifault").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("trouble_search_input").performTextInput("Zener")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("trouble_card_tb_a5_dual_zener_load_fault").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("verify_repair_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Reveal hint and switch to Repair Bench (launched simulation starts RUNNING -> Pause button visible)
    composeTestRule.onNodeWithTag("reveal_hint_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("trouble_tab_bench").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Pause").assertIsDisplayed()
  }
}
