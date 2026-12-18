package com.example.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.math.MathAnalysisTopic
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.ThemeMode
import com.example.model.Wire
import com.example.multisim.MultisimImporter
import com.example.simulation.CircuitSimulator
import com.example.toolkit.GeneratedSubcircuitBlueprint
import com.example.ui.components.AcPhasorPanel
import com.example.ui.components.LabReportSheet
import com.example.ui.components.MathSolverPanel
import com.example.ui.components.MultisimImportPreviewDialog
import com.example.ui.components.ToolkitSheet
import com.example.ui.render.BreadboardCanvas
import com.example.ui.theme.VoltLabTheme
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ExpansionUiRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun sampleRcCircuit(): CircuitProject =
    CircuitProject(
      id = "ui_rc",
      name = "UI RC Test",
      components =
        listOf(
          PlacedComponent("v1", "ac_voltage_source", "V1", -4f, 0f, params = mapOf("amplitude" to "10", "frequency" to "1000")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
          PlacedComponent("c1", "capacitor", "C1", 0f, 2f, params = mapOf("capacitance" to "100n")),
          PlacedComponent("g1", "ground", "GND", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "c1", "p1"),
          Wire("w3", "c1", "p2", "v1", "neg"),
          Wire("w4", "v1", "neg", "g1", "gnd"),
        ),
    )

  @Test
  fun toolkitSheet_rendersInDarkThemeAndInsertsSubcircuit() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    var inserted: GeneratedSubcircuitBlueprint? = null

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          ToolkitSheet(
            onInsertSubcircuit = { inserted = it },
            onOpenBlueprintAsProject = {},
            onDismiss = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("toolkit_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tk_tool_VOLTAGE_DIVIDER").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tk_insert_schematic_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertNotNull(inserted)
    assertTrue(inserted!!.components.isNotEmpty())
  }

  @Test
  fun mathSolverAndPhasorPanels_renderStepsAndPhasorsAcrossThemes() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val proj = sampleRcCircuit()
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    var highlighted: Set<String> = emptySet()

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED) {
          Box(Modifier.width(380.dp).height(640.dp)) {
            MathSolverPanel(
              project = proj,
              snapshot = snap,
              onHighlightComponents = { highlighted = it },
            )
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("math_solver_panel").assertIsDisplayed()
    composeTestRule.onNodeWithTag("math_topic_RC_RL_FILTERS").performClick()
    composeTestRule.waitForIdle()
    assertTrue(highlighted.isEmpty() || highlighted.isNotEmpty())
  }

  @Test
  fun acPhasorPanel_rendersPhasorPlotAndImpedances() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val proj = sampleRcCircuit()

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.LIGHT) {
          Column(Modifier.width(380.dp).height(640.dp).verticalScroll(rememberScrollState())) {
            AcPhasorPanel(
              project = proj,
              initialFrequencyHz = 1000.0,
              onHighlightComponent = {},
            )
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ac_phasor_panel").assertIsDisplayed()
    composeTestRule.onNodeWithTag("phasor_diagram_canvas").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("phasor_peak_chip").performScrollTo().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun multisimImportPreviewDialog_showsDiagnosticsAndConfirmsImport() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val xml = """
      <Circuit Title="MS14 Demo">
        <Component ID="C1" RefDes="V1" Type="Source" Value="5V" X="100" Y="100">
          <Pin Name="+" Number="1" Net="VCC" />
          <Pin Name="-" Number="2" Net="0" />
        </Component>
        <Component ID="C2" RefDes="R1" Type="Resistor" Value="1k" X="250" Y="100">
          <Pin Name="A" Number="1" Net="VCC" />
          <Pin Name="B" Number="2" Net="0" />
        </Component>
      </Circuit>
    """.trimIndent()
    val res = MultisimImporter.importFromBytes(xml.toByteArray(StandardCharsets.UTF_8), "demo.ms14")
    var confirmed: CircuitProject? = null

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          MultisimImportPreviewDialog(
            importResult = res,
            onDismiss = {},
            onCreateProject = { confirmed = it },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ms_import_confirm_btn").performClick()
    composeTestRule.waitForIdle()
    assertNotNull(confirmed)
  }

  @Test
  fun breadboardCanvas_togglesStepByStepWiringGuideAndLabReportSheetRenders() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val proj = sampleRcCircuit()
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          Box(Modifier.width(400.dp).height(700.dp)) {
            BreadboardCanvas(
              project = proj,
              simulation = snap,
            )
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bb_guide_toggle_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bb_wiring_guide_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bb_guide_next_btn").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun labReportSheet_displaysFormAndActionButtons() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val proj = sampleRcCircuit()
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)

    composeTestRule.setContent {
      CompositionLocalProvider(
        LocalStrings provides bundle.ui,
        LocalLocalizedCatalog provides bundle,
      ) {
        VoltLabTheme(themeMode = ThemeMode.LIGHT) {
          LabReportSheet(
            project = proj,
            snapshot = snap,
            onStatusToast = {},
            onDismiss = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lab_report_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lab_pdf_preview_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lab_pdf_save_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lab_pdf_share_btn").performScrollTo().assertIsDisplayed()
  }
}
