package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ui.VoltLabMarkdown
import com.example.ai.ui.buildInlineMarkdownAnnotated
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AppLanguage
import com.example.model.CanvasAnnotation
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.ThemeMode
import com.example.model.Wire
import com.example.ui.components.AcPhasorPanel
import com.example.ui.components.AnnotationEditDialog
import com.example.ui.components.LabReportSheet
import com.example.ui.components.QrCodeAndShareDialog
import com.example.ui.components.VoltLabLatexParser
import com.example.ui.screens.DemosScreen
import com.example.ui.screens.ProjectsScreen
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class UiPolishAndWorkflowRegressionTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun sampleRcCircuit(): CircuitProject =
    CircuitProject(
      id = "polish_rc",
      name = "Polish RC",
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
      annotations =
        listOf(
          CanvasAnnotation(id = "ann_1", text = "Test Point", x = 2f, y = -1f, colorTag = "amber"),
        ),
    )

  @Test
  fun `ai markdown and latex parser convert arrows in prose and math while preserving code`() {
    assertEquals(
      "V_1 ⟶ R_1 → GND",
      VoltLabLatexParser.formatReadableFormula("V_1 \\longrightarrow R_1 \\to GND"),
    )
    assertEquals(
      "A ⟷ B",
      VoltLabLatexParser.formatReadableFormula("A <--> B"),
    )

    val inlineAnnotated =
      buildInlineMarkdownAnnotated(
        input = "Current flows V1 \\longrightarrow R1 --> C1 and `\$V1 \\longrightarrow R1\$` stays raw",
        baseColor = Color.White,
        accentColor = Color.Cyan,
        codeBg = Color.DarkGray,
      ).text
    assertTrue(inlineAnnotated.contains("V1 ⟶ R1 ⟶ C1"))
    assertTrue("Inline code span must stay verbatim", inlineAnnotated.contains("\$V1 \\longrightarrow R1\$"))
    assertFalse(inlineAnnotated.contains("V1 \\longrightarrow R1 --> C1"))

    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          VoltLabMarkdown(
            markdown = """
              Path: **V1 \longrightarrow R1** -> C1 and `$ V1 \longrightarrow R1 $`
              
              ```spice
              V1 in 0 5 ; \longrightarrow raw_code_arrow
              ```
            """.trimIndent(),
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onAllNodesWithText("V1 ⟶ R1", substring = true).fetchSemanticsNodes().let {
      assertTrue("Prose arrow should render as Unicode arrow", it.isNotEmpty())
    }
    composeTestRule.onNodeWithText("V1 in 0 5 ; \\longrightarrow raw_code_arrow", substring = true).assertIsDisplayed()
  }

  @Test
  fun `editor view model supports live annotation drag commit undo and redo`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = VoltLabDatabase.getInstance(context)
    val repo = ProjectRepository(db.projectDao())
    val prefs = PreferencesRepository(context)
    val proj = sampleRcCircuit()
    runBlocking { repo.saveProject(proj) }

    val vm = EditorViewModel(repo, prefs)
    vm.loadProject(proj.id)
    val deadline = System.currentTimeMillis() + 5000L
    while (vm.uiState.value.project.id != proj.id && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    assertEquals(proj.id, vm.uiState.value.project.id)

    vm.selectAnnotation("ann_1")
    assertEquals("ann_1", vm.uiState.value.selectedAnnotationId)

    val revBefore = vm.uiState.value.circuitRevision
    vm.moveAnnotationLive("ann_1", 6f, 3f)
    val movedLive = vm.uiState.value.project.annotations.first { it.id == "ann_1" }
    assertEquals(6f, movedLive.x, 0.001f)
    assertEquals(3f, movedLive.y, 0.001f)

    vm.commitAnnotationMove()
    assertTrue(vm.uiState.value.circuitRevision > revBefore)
    assertTrue(vm.uiState.value.canUndo)

    vm.undo()
    val undone = vm.uiState.value.project.annotations.first { it.id == "ann_1" }
    assertEquals(2f, undone.x, 0.001f)
    assertEquals(-1f, undone.y, 0.001f)
    assertTrue(vm.uiState.value.canRedo)

    vm.redo()
    val redone = vm.uiState.value.project.annotations.first { it.id == "ann_1" }
    assertEquals(6f, redone.x, 0.001f)
    assertEquals(3f, redone.y, 0.001f)
  }

  @Test
  fun `lab report sheet switches cleanly between pdf and word docx format`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val proj = sampleRcCircuit()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          LabReportSheet(
            project = proj,
            snapshot = SimulationSnapshot(),
            onStatusToast = {},
            onDismiss = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(bundle.ui["lab_pdf_save_btn"]).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("lab_format_docx_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(bundle.ui["lab_docx_save_btn"]).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText(bundle.ui["lab_docx_share_btn"]).performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("lab_format_pdf_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(bundle.ui["lab_pdf_save_btn"]).performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `qr share dialog closes via top right x button without bottom close button`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    var dismissed = false

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.LIGHT) {
          QrCodeAndShareDialog(
            project = sampleRcCircuit(),
            onDismiss = { dismissed = true },
            onExportJson = {},
            onExportSpice = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onAllNodesWithText(bundle.ui["common_close"]).assertCountEquals(0)
    composeTestRule.onNodeWithTag("share_qr_close_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(dismissed)
  }

  @Test
  fun `annotation edit dialog uses circular color swatches and saves selected color tag`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    var savedColor: String? = null
    var savedText: String? = null

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          AnnotationEditDialog(
            initial = CanvasAnnotation("a1", "Check Vout", 0f, 0f, colorTag = "amber"),
            onSave = { txt, color ->
              savedText = txt
              savedColor = color
            },
            onDismiss = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ann_swatch_slate").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("annotation_text_input").performTextReplacement("Updated Probe Note")
    composeTestRule.onNodeWithText(bundle.ui["common_save"]).performClick()
    composeTestRule.waitForIdle()

    assertEquals("slate", savedColor)
    assertEquals("Updated Probe Note", savedText)
  }

  @Test
  fun `ac phasor panel applies frequency and toggles collapsible tables`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val proj = sampleRcCircuit()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED) {
          Column(Modifier.width(380.dp).height(700.dp).verticalScroll(rememberScrollState())) {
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
    composeTestRule.onNodeWithTag("phasor_freq_input").performTextReplacement("2.5k")
    composeTestRule.onNodeWithTag("phasor_freq_apply_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(bundle.ui["phasor_nodes_hdr"], substring = true).performScrollTo().performClick()
    composeTestRule.onNodeWithText(bundle.ui["phasor_impedances_hdr"], substring = true).performScrollTo().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `demos screen and projects screen import share and selection flows work cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)
    val db = VoltLabDatabase.getInstance(context)
    val repo = ProjectRepository(db.projectDao())
    val prefs = PreferencesRepository(context)
    val proj = sampleRcCircuit()
    runBlocking {
      repo.saveProject(proj)
      repo.allProjects.first { list -> list.any { it.id == proj.id } }
    }

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          Box {
            ProjectsScreen(
              projectRepository = repo,
              preferencesRepository = prefs,
              onOpenProject = {},
            )
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    // 1. Consolidated import button opens popup with all real options
    composeTestRule.onNodeWithTag("home_import_cta_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("import_option_file").assertIsDisplayed()
    composeTestRule.onNodeWithTag("import_option_multisim").assertIsDisplayed()
    composeTestRule.onNodeWithTag("import_option_spice").assertIsDisplayed()
    composeTestRule.onNodeWithTag("import_option_photo").assertIsDisplayed()
    composeTestRule.onNodeWithTag("import_option_link").assertIsDisplayed()
    composeTestRule.onNodeWithTag("import_dialog_close_btn").performClick()
    composeTestRule.waitForIdle()

    // 2. Three-dot Share action opens Share popup (JSON, Link, QR)
    composeTestRule.onAllNodesWithContentDescription(bundle.ui["cd_project_options"]).onFirst().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(bundle.ui["common_share"]).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("workbench_share_json_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("workbench_share_link_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("workbench_share_qr_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("workbench_share_close_btn").performClick()
    composeTestRule.waitForIdle()

    // 3. Selection mode toggles selection bar cleanly
    composeTestRule.onNodeWithTag("projects_select_mode_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("projects_selection_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("projects_exit_select_btn").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `demos screen renders across theme modes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadBundle(context, AppLanguage.EN)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED) {
          DemosScreen(onOpenDemo = {})
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(bundle.ui["demos_title"]).assertIsDisplayed()
  }
}
