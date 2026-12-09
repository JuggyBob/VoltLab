package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.PreferencesRepository
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AppLanguage
import com.example.ui.VoltLabApp
import com.example.ui.components.VoltLabLatexParser
import com.example.ui.theme.VoltLabTheme
import com.example.update.AvailableAppUpdate
import com.example.update.UpdateDownloadState
import com.example.update.VoltLabUpdateDialog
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ReleasePolishRobolectricTest {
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
  fun `preferences repository persists auto update check and suppressed versions`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PreferencesRepository(context)
    repo.setAutoCheckUpdates(false)
    repo.suppressUpdateVersion("v1.2.3")

    val prefs = repo.preferences.first()
    assertFalse(prefs.autoCheckUpdatesEnabled)
    assertTrue("1.2.3" in prefs.suppressedUpdateVersions)

    repo.setAutoCheckUpdates(true)
  }

  @Test
  fun `all 8 language bundles have complete UI key parity and valid latex formulas`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enRaw = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN)
    assertTrue(enRaw.ui.entries.isNotEmpty())

    for (lang in AppLanguage.entries) {
      val raw = LocalizationManager.loadRawBundleForValidation(context, lang)
      assertEquals(
        "Missing UI keys in ${lang.assetSuffix}",
        enRaw.ui.entries.keys,
        raw.ui.entries.keys,
      )
      assertEquals(149, raw.components.values.sumOf { it.educationalInfo.equations.size })
      assertEquals(61, raw.lessons.values.sumOf { it.equations.size })
      raw.components.values.flatMap { it.educationalInfo.equations }.forEach { eq ->
        val formula = eq.formula
        assertFalse("Blank formula in ${lang.assetSuffix}", formula.isNullOrBlank())
        VoltLabLatexParser.parse(formula!!)
      }
      raw.lessons.values.flatMap { it.equations }.forEach { eq ->
        val formula = eq.formula
        assertFalse("Blank lesson formula in ${lang.assetSuffix}", formula.isNullOrBlank())
        VoltLabLatexParser.parse(formula!!)
      }
    }
  }

  @Test
  fun `settings hub navigates to consolidated Support links and About update controls`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_cat_support").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("support_link_repo").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("support_link_dev_github").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("support_link_yt_juggybob").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("support_link_yt_juggycode").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_subpage_back_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_cat_about").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("about_check_updates_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("about_replay_onboarding_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `update dialog supports download trigger and never show again suppression flag`() {
    var downloadClicked = false
    var dismissedWithSuppress: Boolean? = null

    val sampleUpdate =
      AvailableAppUpdate(
        tagName = "v1.4.0",
        normalizedVersion = "1.4.0",
        releaseTitle = "VoltLab v1.4.0",
        releaseNotes = "- Improved oscilloscope persistence\n- Fixed RC phase label",
        htmlUrl = "https://github.com/JuggyBob/VoltLab/releases/tag/v1.4.0",
        apkAssetName = "VoltLab-v1.4.0-release.apk",
        apkDownloadUrl = "https://github.com/JuggyBob/VoltLab/releases/download/v1.4.0/VoltLab-v1.4.0-release.apk",
        apkSizeBytes = 15_728_640L,
      )

    val enBundle = LocalizationManager.loadEnglishBundle(ApplicationProvider.getApplicationContext<Context>())

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides enBundle.ui) {
        VoltLabTheme {
          VoltLabUpdateDialog(
            update = sampleUpdate,
            downloadState = UpdateDownloadState.Idle,
            onDownloadUpdate = { downloadClicked = true },
            onCancelDownload = {},
            onDismiss = { suppress -> dismissedWithSuppress = suppress },
            onOpenInstallPermissionSettings = {},
            onRetryInstall = {},
            onOpenExternalRelease = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithText("VoltLab Update Available").assertIsDisplayed()
    composeTestRule.onNodeWithText("VoltLab-v1.4.0-release.apk", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_never_show_row").performClick()
    composeTestRule.onNodeWithTag("update_cancel_btn").performClick()

    assertEquals(true, dismissedWithSuppress)
    assertFalse(downloadClicked)
  }

  @Test
  fun `appearance settings color wheel dialog and ai tools carousel expand cleanly`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    skipOnboardingIfShown()

    // Open Appearance Settings -> launch interactive Color Wheel dialog -> apply hex color
    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_cat_appearance").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("accent_presets_row").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("accent_open_wheel_btn").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("color_wheel_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("color_wheel_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("color_wheel_hex_toggle").performClick()
    composeTestRule.onNodeWithTag("color_wheel_hex_input").performTextReplacement("#22C55E")
    composeTestRule.onNodeWithTag("color_wheel_confirm_btn").performClick()
    composeTestRule.waitForIdle()

    // Back to Settings hub -> AI Tools -> verify single horizontal carousel & expandable advanced tuning
    composeTestRule.onNodeWithTag("settings_subpage_back_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_cat_ai_tools").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("ai_provider_carousel").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_provider_status_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_advanced_toggle").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ai_test_connection_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `redesigned editor exposes slim overflow menu and dock analysis instruments`() {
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

    composeTestRule.onNodeWithTag("editor_tools_menu_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sim_settings_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_func_gen_btn").assertIsDisplayed()
  }
}
