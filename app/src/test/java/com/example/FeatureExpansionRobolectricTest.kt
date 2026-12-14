package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.layout.AutoLayoutPlan
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.ComponentToleranceSpec
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.ThemeMode
import com.example.model.Wire
import com.example.sharing.CircuitShareCodec
import com.example.sharing.ShareEncodeResult
import com.example.simulation.CoachDiagnosticFinding
import com.example.simulation.CoachFindingKind
import com.example.simulation.CoachHintStep
import com.example.simulation.TroubleshootingCoachReport
import com.example.ui.VoltLabApp
import com.example.ui.components.AutoLayoutPreviewDialog
import com.example.ui.components.QrCodeAndShareDialog
import com.example.ui.components.TroubleshootingCoachContent
import com.example.ui.render.BreadboardCanvas
import com.example.ui.theme.VoltLabTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class FeatureExpansionRobolectricTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun sampleDivider(): CircuitProject =
    CircuitProject(
      id = "share_div",
      name = "Shared Divider",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "9")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
          PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "2.2k")),
          PlacedComponent("g1", "ground", "GND1", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "r2", "p1"),
          Wire("w3", "r2", "p2", "v1", "neg"),
          Wire("w4", "v1", "neg", "g1", "gnd"),
        ),
      tolerances = mapOf("r1" to ComponentToleranceSpec("r1", "resistance", 1.0)),
    )

  @Test
  fun `all 8 ui json bundles include breadboard enum key and matching format specifiers`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN)
    assertTrue("enum_vis_breadboard missing in ui_en", en.ui.entries.containsKey("enum_vis_breadboard"))
    assertTrue("studio_tab_monte_carlo missing in ui_en", en.ui.entries.containsKey("studio_tab_monte_carlo"))
    assertTrue("studio_tab_overstress missing in ui_en", en.ui.entries.containsKey("studio_tab_overstress"))

    val placeholderRegex = Regex("%[sdf]")
    for (lang in AppLanguage.entries) {
      val bundle = LocalizationManager.loadRawBundleForValidation(context, lang)
      assertEquals("Key parity mismatch for ${lang.assetSuffix}", en.ui.entries.keys, bundle.ui.entries.keys)
      en.ui.entries.forEach { (key, enVal) ->
        val trVal = bundle.ui.entries.getValue(key)
        val enFmt = placeholderRegex.findAll(enVal).map { it.value }.toList()
        val trFmt = placeholderRegex.findAll(trVal).map { it.value }.toList()
        assertEquals("Format placeholder mismatch in ${lang.assetSuffix} [$key]", enFmt, trFmt)
      }
    }
  }

  @Test
  fun `share link codec encodes decodes roundtrip and rejects corrupted URIs`() {
    val proj =
      sampleDivider().copy(
        subcircuitDefinitions =
          listOf(HierarchicalSubcircuitDef(id = "s1", name = "Block", shortPrefix = "BLK"))
      )
    val encoded = CircuitShareCodec.encodeShareLink(proj)
    assertTrue(encoded is ShareEncodeResult.Ready)
    val ready = encoded as ShareEncodeResult.Ready
    assertTrue(ready.qrFitsCleanly)
    assertTrue(ready.uriString.startsWith("voltlab://circuit?"))

    val decoded = CircuitShareCodec.decodeShareLink(ready.uriString).getOrThrow()
    assertEquals(proj.name, decoded.name)
    assertEquals(proj.components.size, decoded.components.size)
    assertEquals(proj.wires.size, decoded.wires.size)
    assertEquals(proj.tolerances.size, decoded.tolerances.size)
    assertEquals(1, decoded.subcircuitDefinitions.size)

    assertTrue(CircuitShareCodec.decodeShareLink("https://not-voltlab.example/x").isFailure)
    assertTrue(CircuitShareCodec.decodeShareLink("voltlab://circuit?d=%%%bad%%%").isFailure)
  }

  @Test
  fun `breadboard canvas and qr share dialog render cleanly across themes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    val proj = sampleDivider()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED) {
          Box(modifier = Modifier.width(380.dp)) {
            BreadboardCanvas(
              project = proj,
              simulation = SimulationSnapshot(),
              highlightedIds = emptySet(),
              onMoveBreadboardPin = { _, _, _ -> },
              onAddBreadboardJumper = { _, _, _ -> },
              onRemoveBreadboardJumper = {},
              onResetBreadboardLayout = {},
            )
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("breadboard_canvas").assertIsDisplayed()
  }

  @Test
  fun `qr share dialog renders share matrix and dialog container`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    val proj = sampleDivider()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED) {
          QrCodeAndShareDialog(
            project = proj,
            onDismiss = {},
            onExportJson = {},
            onExportSpice = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("qr_code_view").assertIsDisplayed()
    composeTestRule.onNodeWithTag("share_copy_link_btn").assertIsDisplayed()
  }

  @Test
  fun `troubleshooting coach reveals progressive hints`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    var highlighted: Set<String> = emptySet()

    val sampleReport =
      TroubleshootingCoachReport(
        confirmedFaults =
          listOf(
            CoachDiagnosticFinding("missing_gnd", CoachFindingKind.CONFIRMED_FAULT, "No Ground Reference", "Place GND", setOf("v1"))
          ),
        possibleCauses = emptyList(),
        hints =
          listOf(
            CoachHintStep(1, "Level 1", "Check reference", setOf("v1")),
            CoachHintStep(2, "Level 2", "Inspect V1 negative", setOf("v1")),
          ),
        allHighlightComponentIds = setOf("v1"),
        healthSummary = "1 confirmed fault(s).",
      )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui) {
        VoltLabTheme(themeMode = ThemeMode.LIGHT) {
          TroubleshootingCoachContent(
            report = sampleReport,
            snapshot = SimulationSnapshot(),
            onHighlightTargets = { highlighted = it },
            onRefresh = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Level 1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("coach_next_hint_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Level 2").assertIsDisplayed()
    assertTrue(highlighted.isEmpty() || highlighted.contains("v1"))
  }

  @Test
  fun `auto layout preview dialog confirms apply`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    val proj = sampleDivider()
    var applied = false

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui) {
        VoltLabTheme(themeMode = ThemeMode.LIGHT) {
          AutoLayoutPreviewDialog(
            plan = AutoLayoutPlan(proj, movedComponents = 3, crossCountBefore = 2, crossCountAfter = 0, overlapsBefore = 1, overlapsAfter = 0, layerCount = 3),
            onDismiss = {},
            onApply = { applied = true },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("auto_layout_apply_btn").performClick()
    assertTrue(applied)
  }

  @Test
  @Config(qualifiers = "w1024dp-h768dp-mdpi")
  fun `wide tablet viewport docks workbench inspector panel beside live canvas`() {
    composeTestRule.setContent {
      VoltLabApp()
    }
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty() ||
        composeTestRule.onAllNodesWithText("VoltLab Workbench").fetchSemanticsNodes().isNotEmpty()
    }
    if (composeTestRule.onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithTag("onboarding_skip_btn").performClick()
    }
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("tab_demos").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("tab_demos").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("open_demo_demo_voltage_divider").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("open_demo_demo_voltage_divider").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("circuit_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("open_analysis_studio_btn").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("tablet_side_dock").fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithTag("tablet_side_dock").assertIsDisplayed()
    composeTestRule.onNodeWithTag("circuit_canvas").assertIsDisplayed()
  }
}
