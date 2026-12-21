package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ai.model.AiChatMessage
import com.example.ai.model.AiChatRole
import com.example.ai.model.AiConversationThread
import com.example.ai.ui.AiChatTitleHelper
import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.ElectricalOverlayMode
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.Wire
import com.example.ui.components.FunctionGeneratorSheet
import com.example.ui.components.VoltLabSentenceKeyboardOptions
import com.example.ui.components.normalizeProseLatexArtifacts
import com.example.ui.render.BreadboardCanvas
import com.example.ui.render.BreadboardViewportMath
import com.example.ui.theme.VoltLabTheme
import androidx.compose.ui.text.input.KeyboardCapitalization
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class StabilizationV210RegressionTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun breadboardViewportMath_sanitizesNonFiniteAndExtremeValues() {
    assertEquals(1.0f, BreadboardViewportMath.safeZoom(Float.NaN), 0.001f)
    assertEquals(1.0f, BreadboardViewportMath.safeZoom(Float.POSITIVE_INFINITY), 0.001f)
    assertEquals(1.0f, BreadboardViewportMath.safeZoom(Float.NEGATIVE_INFINITY), 0.001f)
    assertEquals(1.0f, BreadboardViewportMath.safeZoom(0f), 0.001f)
    assertEquals(1.0f, BreadboardViewportMath.safeZoom(-2.5f), 0.001f)
    assertEquals(BreadboardViewportMath.MIN_ZOOM, BreadboardViewportMath.safeZoom(0.01f), 0.001f)
    assertEquals(BreadboardViewportMath.MAX_ZOOM, BreadboardViewportMath.safeZoom(99f), 0.001f)

    val safeOff = BreadboardViewportMath.safeOffset(Offset(Float.NaN, Float.POSITIVE_INFINITY))
    assertEquals(0f, safeOff.x, 0.001f)
    assertEquals(0f, safeOff.y, 0.001f)

    val (z, pan) =
      BreadboardViewportMath.applyTransformGesture(
        currentZoom = Float.NaN,
        currentPan = Offset(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY),
        centroid = Offset(Float.NaN, 120f),
        panDelta = Offset(50f, Float.NaN),
        zoomFactor = 0f,
        canvasWidth = 800f,
        canvasHeight = 600f,
        cols = 30,
        spacing = 26f,
      )
    assertTrue(z.isFinite() && z in BreadboardViewportMath.MIN_ZOOM..BreadboardViewportMath.MAX_ZOOM)
    assertTrue(pan.x.isFinite() && pan.y.isFinite())

    // Quantized font sizes stay within bounded integer sp buckets
    val bucketA = BreadboardViewportMath.quantizedFontSizeSp(9f, 1.11f, 6f, 16f)
    val bucketB = BreadboardViewportMath.quantizedFontSizeSp(9f, 1.12f, 6f, 16f)
    assertEquals(bucketA, bucketB, 0.0001f)
    assertEquals(bucketA, bucketA.toInt().toFloat(), 0.0001f)

    // Viewport culling handles NaN and offscreen rectangles safely
    assertFalse(BreadboardViewportMath.isRectVisible(Offset(Float.NaN, 0f), Size(20f, 20f), 400f, 400f))
    assertFalse(BreadboardViewportMath.isRectVisible(Offset(-500f, 0f), Size(20f, 20f), 400f, 400f))
    assertTrue(BreadboardViewportMath.isRectVisible(Offset(100f, 100f), Size(20f, 20f), 400f, 400f))

    // Jumper control point stays finite even with degenerate spacing/zoom
    val ctrl = BreadboardViewportMath.jumperControlWorld(Offset(10f, 20f), Offset(50f, 40f), Float.NaN, 0f)
    assertTrue(ctrl.x.isFinite() && ctrl.y.isFinite())
  }

  @Test
  fun breadboardCanvas_zoomControlsWorkWithoutCrashOnDenseCircuit() {
    val components =
      (0 until 12).map { i ->
        PlacedComponent(
          id = "r$i",
          typeId = if (i == 0) "dc_voltage_source" else "resistor",
          label = if (i == 0) "V1" else "R$i",
          x = (i * 4).toFloat(),
          y = 0f,
          params = if (i == 0) mapOf("voltage" to "9") else mapOf("resistance" to "${(i + 1) * 100}"),
        )
      }
    val wires =
      (0 until 11).map { i ->
        Wire(
          id = "w$i",
          fromComponentId = "r$i",
          fromPinId = "p2",
          toComponentId = "r${i + 1}",
          toPinId = "p1",
        )
      }
    val denseProject = CircuitProject(id = "dense_bb", name = "Dense Breadboard", components = components, wires = wires)

    composeTestRule.setContent {
      VoltLabTheme {
        BreadboardCanvas(
          project = denseProject,
          simulation = SimulationSnapshot(),
          overlayMode = ElectricalOverlayMode.VOLTAGE,
          selectedComponentIds = setOf("r1"),
          highlightedIds = emptySet(),
          onSelectComponent = {},
          onMoveBreadboardPin = { _, _, _ -> },
          onAddBreadboardJumper = { _, _, _ -> },
          onRemoveBreadboardJumper = {},
          onResetBreadboardLayout = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("bb_zoom_pill").assertIsDisplayed()
    repeat(6) { composeTestRule.onNodeWithTag("bb_zoom_in_btn").performClick() }
    repeat(4) { composeTestRule.onNodeWithTag("bb_zoom_out_btn").performClick() }
    composeTestRule.onNodeWithTag("bb_reset_view_btn").performClick()
  }

  @Test
  fun normalizeProseLatexArtifacts_cleansMalformedTokensWithoutBreakingValidMathOrCurrency() {
    assertEquals("Resistance is 10 kΩ total.", normalizeProseLatexArtifacts("Resistance is 10 k\\text{}Omega\$ total."))
    assertEquals("Use a 4.7 μF cap", normalizeProseLatexArtifacts("Use a 4.7 \\text{ }mu\$F cap"))
    assertEquals("Use 10 μF and 5Ω.", normalizeProseLatexArtifacts("Use 10 \\text{}mu\$F and 5\\text{}Omega\$."))
    assertEquals("10kΩ and 4.7μF", normalizeProseLatexArtifacts("10k\\Omega\$ and 4.7\\mu\$F"))
    assertEquals("Bold **10kΩ** resistor", normalizeProseLatexArtifacts("Bold **10k\\Omega** resistor"))
    assertEquals("Math: \$\\Omega\$", normalizeProseLatexArtifacts("Math: \$\\text{}Omega\$"))
    assertEquals("Drop is Δ V across 10kΩ.", normalizeProseLatexArtifacts("Drop is \\Delta V across 10k\\Omega."))
    assertEquals("Remove empty  tag", normalizeProseLatexArtifacts("Remove empty \\text{} tag"))
    // Valid inline/display math and currency and inline code remain intact
    assertEquals("Costs \$5 and \$10", normalizeProseLatexArtifacts("Costs \$5 and \$10"))
    val codeSpan = "Code `\\text{}Omega\$` stays verbatim"
    assertEquals(codeSpan, normalizeProseLatexArtifacts(codeSpan))
    assertEquals("Law: \$V = I \\cdot R\$", normalizeProseLatexArtifacts("Law: \$V = I \\cdot R\$"))
    assertEquals("Display: \$\$\\tau = R C\$\$", normalizeProseLatexArtifacts("Display: \$\$\\tau = R C\$\$"))
    assertEquals("Inline: \\(f_c = 1/(2\\pi RC)\\)", normalizeProseLatexArtifacts("Inline: \\(f_c = 1/(2\\pi RC)\\)"))
  }

  @Test
  fun aiChatTitleHelper_sanitizesAndFallbacksCleanly() {
    val fallback = AiChatTitleHelper.fallbackTitle("  How does this RC filter cut off 1 kHz?\nThanks! ", "New chat")
    assertTrue(fallback.startsWith("How does this RC filter"))

    assertEquals(
      "RC Low-Pass Cutoff",
      AiChatTitleHelper.sanitizeTitle("Title: \"**RC Low-Pass Cutoff**!\"\nExtra explanation line", fallback),
    )
    assertEquals(fallback, AiChatTitleHelper.sanitizeTitle("   ", fallback))
    assertEquals(fallback, AiChatTitleHelper.sanitizeTitle("?", fallback))

    val longTitle = "A".repeat(80)
    val sanitizedLong = AiChatTitleHelper.sanitizeTitle(longTitle, fallback)
    assertEquals(AiChatTitleHelper.MAX_TITLE_CHARS, sanitizedLong.length)
    assertTrue(sanitizedLong.endsWith("…"))

    // Backward-compatible deserialization of legacy threads lacking new fields
    val json = Json { ignoreUnknownKeys = true }
    val legacyJson = """{"id":"t1","projectId":"p1","title":"Old Thread","messages":[]}"""
    val decoded = json.decodeFromString<AiConversationThread>(legacyJson)
    assertEquals("Old Thread", decoded.title)
    assertFalse(decoded.isAutoGeneratedTitle)
    assertNull(decoded.titleGeneratedAtMillis)

    // Round-trip preserves auto-generated title metadata
    val modern =
      AiConversationThread(
        id = "t2",
        projectId = "p1",
        title = "Divider Voltage Drop",
        messages = listOf(AiChatMessage(id = "m1", role = AiChatRole.USER, text = "Check R1")),
        isAutoGeneratedTitle = true,
        titleGeneratedAtMillis = 123456L,
      )
    val roundTripped = json.decodeFromString<AiConversationThread>(json.encodeToString(modern))
    assertTrue(roundTripped.isAutoGeneratedTitle)
    assertEquals(123456L, roundTripped.titleGeneratedAtMillis)
  }

  @Test
  fun searchFieldDefault_enablesSentenceCapitalization() {
    assertEquals(KeyboardCapitalization.Sentences, VoltLabSentenceKeyboardOptions.capitalization)
  }

  @Test
  fun functionGeneratorSheet_rendersAlignedControlsAndLivePreview() {
    val def = ComponentCatalog.find("function_generator")!!
    val fgen =
      PlacedComponent(
        id = "fg1",
        typeId = def.typeId,
        label = "FG1",
        x = 0f,
        y = 0f,
        params = mapOf("waveform" to "Sine", "frequency" to "1000", "amplitude" to "5", "offset" to "0", "dutyCycle" to "50", "phase" to "0"),
      )

    composeTestRule.setContent {
      VoltLabTheme {
        FunctionGeneratorSheet(
          components = listOf(fgen),
          onUpdateParams = { _, _ -> },
          onAddFunctionGenerator = {},
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("fgen_preview_label").assertIsDisplayed()
  }
}
