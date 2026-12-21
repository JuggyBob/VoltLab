package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.breadboard.BreadboardEngine
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AnalysisMode
import com.example.model.AppLanguage
import com.example.model.BreadboardJumperWire
import com.example.model.BreadboardLayoutState
import com.example.model.CircuitProject
import com.example.model.ComponentToleranceSpec
import com.example.model.EngineeringValueHelper
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshot
import com.example.model.SimulationSnapshotRecord
import com.example.model.ThemeMode
import com.example.model.ToleranceDistribution
import com.example.model.UnitFormatter
import com.example.model.Wire
import com.example.multisim.MultisimImporter
import com.example.toolkit.ElectronicsToolkitEngine
import com.example.ui.components.ExportAndSnapshotsSheet
import com.example.ui.components.VoltLabSearchField
import com.example.ui.theme.VoltLabTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class SnapshotAlignmentAndBugFixTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun dividerProject(): CircuitProject =
    CircuitProject(
      id = "snap_bugfix_div",
      name = "Divider",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "10")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1000")),
          PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "1000")),
          PlacedComponent("g1", "ground", "GND", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "r2", "p1"),
          Wire("w3", "r2", "p2", "v1", "neg"),
          Wire("w4", "v1", "neg", "g1", "gnd"),
        ),
      tolerances =
        mapOf(
          "r1" to ComponentToleranceSpec("r1", "resistance", 5.0, ToleranceDistribution.NORMAL),
          "r2" to ComponentToleranceSpec("r2", "resistance", 5.0, ToleranceDistribution.NORMAL),
        ),
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
    )

  private fun idleUntil(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(15)
    }
    Shadows.shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for async ViewModel update", predicate())
  }

  @Test
  fun snapshotCaptureRow_textFieldAndSaveButtonMatchHeightAndVerticalAlignment() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadRawBundleForValidation(ctx, AppLanguage.EN)
    val proj = dividerProject()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          ExportAndSnapshotsSheet(
            project = proj,
            snapshot = SimulationSnapshot(),
            onSaveSnapshot = {},
            onRestoreSnapshot = {},
            onDeleteSnapshot = {},
            onStatusToast = {},
            onDismiss = {},
          )
        }
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("snapshot_name_input").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("snapshot_name_input").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_snapshot_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.waitForIdle()

    val fieldBounds = composeTestRule.onNodeWithTag("snapshot_name_input").fetchSemanticsNode().boundsInRoot
    val btnBounds = composeTestRule.onNodeWithTag("save_snapshot_btn").fetchSemanticsNode().boundsInRoot
    val density = ctx.resources.displayMetrics.density

    assertEquals("Snapshot input and Save button tops must align", fieldBounds.top, btnBounds.top, 2f)
    assertEquals("Snapshot input and Save button bottoms must align", fieldBounds.bottom, btnBounds.bottom, 2f)
    assertEquals("Snapshot input and Save button heights must match", fieldBounds.height, btnBounds.height, 2f)
    assertTrue(
      "Controls must satisfy at least 48dp touch height (btnHeight=${btnBounds.height})",
      btnBounds.height >= 48f * density - 2f,
    )
  }

  @Test
  fun searchFieldClearButton_meetsMinimum48dpTouchTarget() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadRawBundleForValidation(ctx, AppLanguage.EN)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          VoltLabSearchField(
            value = "resistor",
            onValueChange = {},
            placeholder = "Search",
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    val clearDesc = bundle.ui["cd_clear_search"]
    val touchBounds = composeTestRule.onNodeWithContentDescription(clearDesc).fetchSemanticsNode().touchBoundsInRoot
    val density = ctx.resources.displayMetrics.density
    assertTrue("Clear button touch width >= 48dp (${touchBounds.width})", touchBounds.width >= 48f * density - 2f)
    assertTrue("Clear button touch height >= 48dp (${touchBounds.height})", touchBounds.height >= 48f * density - 2f)
  }

  @Test
  fun editorViewModel_snapshotSaveTrimsAndAvoidsStaleSolve_restoreClearsSelectionAndHandlesBadJson() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(ctx, VoltLabDatabase::class.java).allowMainThreadQueries().build()
    try {
      val vm = EditorViewModel(ProjectRepository(db.projectDao()), PreferencesRepository(ctx))
      vm.loadSandboxProject(dividerProject())
      idleUntil { vm.uiState.value.isLoaded }

      // Save initial snapshot with surrounding whitespace -> trimmed name
      vm.saveSimulationSnapshot("   Baseline Check   ")
      idleUntil { vm.uiState.value.project.snapshots.size == 1 }
      val baselineSnap = vm.uiState.value.project.snapshots.first()
      assertEquals("Baseline Check", baselineSnap.name)
      assertTrue(baselineSnap.totalPowerWatts > 0.0)

      // Modify resistor R1 -> R2 ratio and delete R2 while selecting wire + connecting pin
      vm.selectComponents(setOf("r1"), null)
      vm.beginWireConnect("r1", "p1")
      assertNotNull(vm.uiState.value.wireConnectSource)

      vm.updateSingleParam("r1", "resistance", "3000")
      // Immediately save another snapshot before any UI solve finishes -> must solve fresh (10V^2 / 4kΩ = 25 mW, not 50 mW!)
      vm.saveSimulationSnapshot("Changed R1")
      idleUntil { vm.uiState.value.project.snapshots.size == 2 }
      val changedSnap = vm.uiState.value.project.snapshots.first { it.name == "Changed R1" }
      assertEquals(0.025, changedSnap.totalPowerWatts, 0.002)
      assertEquals(0.050, baselineSnap.totalPowerWatts, 0.002)

      // Restoring baseline should clear dangling selection / wireConnectSource / inspector state
      vm.selectComponents(setOf("r1"), "w1")
      vm.beginWireConnect("r1", "p1")
      vm.restoreSnapshot(baselineSnap.id)
      assertTrue(vm.uiState.value.selectedComponentIds.isEmpty())
      assertNull(vm.uiState.value.selectedWireId)
      assertNull(vm.uiState.value.wireConnectSource)
      assertFalse(vm.uiState.value.showInspectorSheet)

      // Restoring corrupt/empty snapshot emits feedback toast instead of silent no-op
      val badRec = SimulationSnapshotRecord(id = "bad_snap", name = "Corrupt", projectJson = "{bad json")
      vm.saveSimulationSnapshot("Holder")
      idleUntil { vm.uiState.value.project.snapshots.any { it.name == "Holder" } }
      val prevToastId = vm.uiState.value.toastEventId
      // Load sandbox project with an injected corrupt snapshot directly
      val projWithBad = vm.uiState.value.project.copy(snapshots = listOf(badRec))
      vm.loadSandboxProject(projWithBad, "bad_snap_test")
      idleUntil { vm.uiState.value.loadedSandboxKey == "bad_snap_test" }
      vm.restoreSnapshot("bad_snap")
      assertTrue("Corrupt snapshot restore should emit a user-visible toast", vm.uiState.value.toastEventId > prevToastId)

      // Deleting component must also clear its tolerances & dangling wireConnectSource
      vm.selectComponents(setOf("r2"), null)
      vm.beginWireConnect("r2", "p1")
      vm.deleteSelected()
      assertNull(vm.uiState.value.wireConnectSource)
      assertFalse(vm.uiState.value.project.tolerances.containsKey("r2"))
    } finally {
      db.close()
    }
  }

  @Test
  fun multisimToolkitBreadboardAndFormatterFixes_handleEdgeCasesWithoutCrashes() {
    // 1. Multisim XML where 2 components have coordinates and 1 component has null X/Y (previously crashed with NPE)
    val partialCoordXml = """
      <?xml version="1.0" encoding="UTF-8"?>
      <Circuit Title="Partial Coords">
        <Components>
          <Component ID="C1" RefDes="V1" ComponentName="DC_POWER" Type="Source" Value="5V" X="100" Y="100">
            <Pin Name="+" Number="1" Net="VCC" />
            <Pin Name="-" Number="2" Net="0" />
          </Component>
          <Component ID="C2" RefDes="R1" ComponentName="RESISTOR" Type="Resistor" Value="1k" X="300" Y="100">
            <Pin Name="A" Number="1" Net="VCC" />
            <Pin Name="B" Number="2" Net="0" />
          </Component>
          <Component ID="C3" RefDes="R2" ComponentName="RESISTOR" Type="Resistor" Value="2.2k">
            <Pin Name="A" Number="1" Net="VCC" />
            <Pin Name="B" Number="2" Net="0" />
          </Component>
        </Components>
      </Circuit>
    """.trimIndent()
    val msRes = MultisimImporter.importFromBytes(partialCoordXml.toByteArray(StandardCharsets.UTF_8), "partial.ms14")
    assertTrue("Partial-coordinate Multisim import should succeed cleanly", msRes.success)
    assertEquals(4, msRes.project.components.size) // V1, R1, R2 + synthesized GND1

    // 2. Ohm's Law explicit zero-power error message
    val zeroPowerRes = ElectronicsToolkitEngine.solveOhmsLaw(voltage = 5.0, current = null, resistance = null, power = 0.0)
    assertFalse(zeroPowerRes.valid)
    assertTrue(zeroPowerRes.errorNote.orEmpty().contains("0 W"))

    // 3. BreadboardEngine handles invalid jumper hole IDs safely
    val base = dividerProject()
    val withBadJumper =
      base.copy(
        breadboardState =
          BreadboardLayoutState(
            columns = 30,
            jumpers =
              listOf(
                BreadboardJumperWire("j_bad", "ZZ99", "A1"),
                BreadboardJumperWire("j_ok", "a5", "b5"),
              ),
          ),
      )
    val synced = BreadboardEngine.ensureSynchronizedLayout(withBadJumper)
    assertFalse("Invalid jumper hole should be filtered out", synced.jumpers.any { it.id == "j_bad" })
    val keptJumper = synced.jumpers.firstOrNull { it.id == "j_ok" }
    assertNotNull("Valid jumper should be preserved", keptJumper)
    assertEquals("A5", keptJumper!!.fromHole)
    assertEquals("B5", keptJumper.toHole)

    // 4. Plain number formatting stays locale-independent even under Locale.GERMANY
    val prevLocale = UnitFormatter.activeLocale
    try {
      UnitFormatter.activeLocale = Locale.GERMANY
      val formatted4k7 = EngineeringValueHelper.formatPlainNumber(4700.0)
      val formattedPoint33 = EngineeringValueHelper.formatPlainNumber(0.33)
      assertEquals("4700", formatted4k7)
      assertEquals("0.33", formattedPoint33)
      assertFalse(formattedPoint33.contains(','))
      assertTrue(abs((UnitFormatter.parseSI(formattedPoint33) ?: 0.0) - 0.33) < 1e-9)
    } finally {
      UnitFormatter.activeLocale = prevLocale
    }
  }
}
