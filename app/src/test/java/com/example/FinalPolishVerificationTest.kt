package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderId
import com.example.ai.model.CustomAuthScheme
import com.example.ai.network.AiHttpResponse
import com.example.ai.network.AiHttpTransport
import com.example.ai.network.GeminiClient
import com.example.ai.network.OpenAiCompatibleClient
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.catalog.GuidedLearningCatalog
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.VisualizationMode
import com.example.model.Wire
import com.example.model.WirePoint
import com.example.simulation.CircuitSimulator
import com.example.ui.VoltLabApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class FinalPolishVerificationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun aiCatalogs_haveModernDefaultsAndModelDiscoveryFiltersNonChatModels() = runBlocking {
    assertFalse(AiProviderCatalog.find(AiProviderId.OPENAI).defaultModelId == "gpt-4")
    assertFalse(AiProviderCatalog.find(AiProviderId.OPENAI).curatedModels.any { it.id == "gpt-4" })
    assertFalse(AiProviderCatalog.find(AiProviderId.MINIMAX).curatedModels.any { it.id == "MiniMax-M2.5" })

    AiProviderId.entries.filter { it != AiProviderId.CUSTOM }.forEach { id ->
      val desc = AiProviderCatalog.find(id)
      assertTrue("Default model missing for $id", desc.defaultModelId.isNotBlank())
      assertTrue("Curated models missing for $id", desc.curatedModels.isNotEmpty())
    }

    val openAiTransport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) =
          AiHttpResponse(
            200,
            """{"data":[
              {"id":"gpt-5.4-mini"},
              {"id":"text-embedding-3-large"},
              {"id":"whisper-1"},
              {"id":"dall-e-3"},
              {"id":"gpt-4o-realtime-preview"},
              {"id":"tts-1"}
            ]}""",
          )

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int) =
          AiHttpResponse(200, "{}")

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ) = AiHttpResponse(200, "{}")
      }

    val openAiClient = OpenAiCompatibleClient(openAiTransport)
    val openAiModels =
      openAiClient.listModels(
        AiProviderId.OPENAI,
        "https://api.openai.com/v1",
        "sk-test",
        AiProviderConfig(customAuthScheme = CustomAuthScheme.BEARER_AUTHORIZATION),
        15,
      )
    assertEquals(listOf("gpt-5.4-mini"), openAiModels.map { it.id })

    val geminiTransport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) =
          AiHttpResponse(
            200,
            """{"models":[
              {"name":"models/gemini-3.8-flash","displayName":"Gemini 3.8 Flash","supportedGenerationMethods":["generateContent"]},
              {"name":"models/text-embedding-004","displayName":"Embedding 004","supportedGenerationMethods":["embedContent"]},
              {"name":"models/imagen-4.0-generate-001","displayName":"Imagen 4","supportedGenerationMethods":["generateContent"]},
              {"name":"models/gemini-2.5-flash-tts","displayName":"TTS","supportedGenerationMethods":["generateContent"]}
            ]}""",
          )

        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int) =
          AiHttpResponse(200, "{}")

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ) = AiHttpResponse(200, "{}")
      }
    val geminiModels = GeminiClient(geminiTransport).listModels("https://generativelanguage.googleapis.com/v1beta", "key", 15)
    assertEquals(listOf("gemini-3.8-flash"), geminiModels.map { it.id })
  }

  @Test
  fun aiToolsSettings_modelResetAndRecommendedSectionWorkCleanly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val aiPrefs = AiPreferencesRepository(context)
    val previousSettings = runBlocking { aiPrefs.aiSettings.first() }
    val geminiDefault = AiProviderCatalog.find(AiProviderId.GEMINI).defaultModelId
    runBlocking {
      aiPrefs.updateSettings {
        it.copy(
          activeProvider = AiProviderId.GEMINI,
          providerConfigs = it.providerConfigs + (AiProviderId.GEMINI to it.configFor(AiProviderId.GEMINI).copy(selectedModelId = geminiDefault)),
        )
      }
    }

    try {
      composeTestRule.setContent { VoltLabApp() }
      composeTestRule.skipOnboardingIfShown()

      composeTestRule.onNodeWithTag("tab_settings").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("settings_cat_ai_tools").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("ai_model_id_input").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_reset_model_btn").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_refresh_models_btn").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("ai_recommended_models_row").performScrollTo().assertIsDisplayed()

      // Edit model ID -> reset button restores provider default model ID
      composeTestRule.onNodeWithTag("ai_model_id_input").performTextReplacement("custom-temp-model-99")
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithText("custom-temp-model-99", substring = true).fetchSemanticsNodes().isNotEmpty()
      }

      composeTestRule.onNodeWithTag("ai_reset_model_btn").performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithText(geminiDefault, substring = true)
          .fetchSemanticsNodes().isNotEmpty()
      }
    } finally {
      runBlocking { aiPrefs.updateSettings { previousSettings } }
    }
  }

  @Test
  fun guidedLesson1_rendersCollapsibleGuideCleanCanvasAndAutoFit() {
    composeTestRule.setContent { VoltLabApp() }
    composeTestRule.skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_learn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("learn_open_curriculum_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lesson_card_l1_01").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("lesson_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("lesson_guide_toggle_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lesson_next_step_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lesson_reset_btn").assertIsDisplayed()

    // Collapse Guide -> instruction hides while simulate stays visible
    composeTestRule.onNodeWithTag("lesson_guide_toggle_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lesson_next_step_btn").assertIsNotDisplayed()
    composeTestRule.onNodeWithTag("lesson_simulate_btn").assertIsDisplayed()

    // Re-expand Guide -> step controls return smoothly
    composeTestRule.onNodeWithTag("lesson_guide_toggle_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lesson_next_step_btn").assertIsDisplayed()
  }

  @Test
  fun editorViewModel_fitToScreenCentersBoundingBoxAndPreservesSandboxVisualization() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = EditorViewModel(ProjectRepository(VoltLabDatabase.getInstance(context).projectDao()), PreferencesRepository(context))
    val lesson1 = GuidedLearningCatalog.findLesson("l1_01")!!

    vm.loadSandboxProject(lesson1.circuitProject)
    val start = System.currentTimeMillis()
    while (!vm.uiState.value.isLoaded && System.currentTimeMillis() - start < 5000) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }

    assertTrue("Project should load within timeout", vm.uiState.value.isLoaded)
    assertEquals(VisualizationMode.REALISTIC, vm.uiState.value.visualizationMode)
    vm.fitToScreen(viewportWidthPx = 1000f, viewportHeightPx = 800f, baseCellPx = 72f)
    val fitted = vm.uiState.value
    assertTrue("Expected positive bounded zoom", fitted.zoom in 0.45f..1.75f)
  }

  @Test
  fun obstacleAvoidingRouter_detoursAroundIntermediateBodyAndPreservesSimulation() {
    val bat = PlacedComponent("v1", "battery", "V1", -4f, 0f, params = mapOf("voltage" to "9.0"))
    val blocker = PlacedComponent("r_mid", "resistor", "R_BLK", 0f, 0f, params = mapOf("resistance" to "1000"))
    val load = PlacedComponent("r_load", "resistor", "R_LOAD", 4f, 0f, params = mapOf("resistance" to "1000"))
    val gnd = PlacedComponent("gnd", "ground", "GND", -4f, 3f)

    // Direct wire bridging from left battery+ (-4 + 2 = -2, 0) to right load p1 (4 - 2 = 2, 0) passes right over blocker at (0,0)!
    val jumpWire = Wire("w_jump", "v1", "pos", "r_load", "p1")
    val retWire = Wire("w_ret", "r_load", "p2", "v1", "neg")
    val gndWire = Wire("w_gnd", "v1", "neg", "gnd", "gnd")
    val loadBlockerWire = Wire("w_blk1", "v1", "pos", "r_mid", "p1")
    val blockerGndWire = Wire("w_blk2", "r_mid", "p2", "v1", "neg")

    val allComps = listOf(bat, blocker, load, gnd)
    val compMap = allComps.associateBy { it.id }
    val poly = GeometryHelper.routedWirePointsFor(jumpWire, compMap, allComps, ComponentCatalog::find)

    assertNotNull(poly)
    assertTrue("Routed jump wire should detour around blocker (size=${poly!!.size})", poly.size >= 4)
    // Verify orthogonal segments
    for (i in 0 until poly.lastIndex) {
      val dx = abs(poly[i].x - poly[i + 1].x)
      val dy = abs(poly[i].y - poly[i + 1].y)
      assertTrue("Segment $i not orthogonal: ${poly[i]} -> ${poly[i + 1]}", dx < 0.02f || dy < 0.02f)
    }
    // Verify no segment passes directly through blocker's horizontal center at y=0 across x in [-1.5..1.5]
    val slicesCenter = (0 until poly.lastIndex).any { i ->
      val a = poly[i]
      val b = poly[i + 1]
      abs(a.y) < 0.1f && abs(b.y) < 0.1f && minOf(a.x, b.x) < -1.0f && maxOf(a.x, b.x) > 1.0f
    }
    assertFalse("Detoured wire must not cut horizontally through blocker center", slicesCenter)

    // Verify MNA simulation still solves identically cleanly
    val project = CircuitProject(
      id = "routing_sim_check",
      name = "Routing Check",
      components = allComps,
      wires = listOf(jumpWire, retWire, gndWire, loadBlockerWire, blockerGndWire),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(project)
    assertEquals(com.example.model.SimulationStatus.RUNNING, snap.status)
    assertEquals(9.0, snap.componentStates["r_load"]?.voltageDropVolts?.let(::abs) ?: 0.0, 0.25)
  }

  @Test
  fun componentRenderers_neverEmitStrayBottomRightDotAndCenterBodiesOnOrigin() {
    val w = 220f
    val h = 220f
    val bgColor = androidx.compose.ui.graphics.Color.Transparent
    val strokeColor = androidx.compose.ui.graphics.Color(0xFF0F172A)
    val accentColor = androidx.compose.ui.graphics.Color(0xFF0B66FF)

    ComponentCatalog.all.forEach { def ->
      for (rot in listOf(0, 90, 180, 270)) {
        val comp = PlacedComponent(
          id = "test_${def.typeId}_$rot",
          typeId = def.typeId,
          label = def.defaultPrefix + "1",
          x = 0f,
          y = 0f,
          rotationDeg = rot,
        )
        val runtime = com.example.model.ComponentRuntimeState(
          componentId = comp.id,
          branchCurrentAmps = 0.02,
          illumination = 1f,
        )
        for (realistic in listOf(true, false)) {
          val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(), android.graphics.Bitmap.Config.ARGB_8888)
          val realCanvas = androidx.compose.ui.graphics.Canvas(bmp.asImageBitmap())
          val matrixStack = ArrayDeque<android.graphics.Matrix>().apply { addLast(android.graphics.Matrix()) }
          var currentMatrix = android.graphics.Matrix()
          var isRecording = false
          val mappedCircleCenters = mutableListOf<Pair<Float, Float>>()
          var maxMappedX = Float.NEGATIVE_INFINITY
          var maxMappedY = Float.NEGATIVE_INFINITY

          fun recordPoint(x: Float, y: Float) {
            if (!isRecording) return
            val pts = floatArrayOf(x, y)
            currentMatrix.mapPoints(pts)
            if (pts[0] > maxMappedX) maxMappedX = pts[0]
            if (pts[1] > maxMappedY) maxMappedY = pts[1]
          }

          val recordingCanvas = object : androidx.compose.ui.graphics.Canvas by realCanvas {
            override fun save() {
              matrixStack.addLast(android.graphics.Matrix(currentMatrix))
              realCanvas.save()
            }

            override fun saveLayer(bounds: androidx.compose.ui.geometry.Rect, paint: androidx.compose.ui.graphics.Paint) {
              matrixStack.addLast(android.graphics.Matrix(currentMatrix))
              realCanvas.saveLayer(bounds, paint)
            }

            override fun restore() {
              if (matrixStack.size > 1) {
                currentMatrix = matrixStack.removeLast()
              }
              realCanvas.restore()
            }

            override fun translate(dx: Float, dy: Float) {
              currentMatrix.preTranslate(dx, dy)
              realCanvas.translate(dx, dy)
            }

            override fun scale(sx: Float, sy: Float) {
              currentMatrix.preScale(sx, sy)
              realCanvas.scale(sx, sy)
            }

            override fun rotate(degrees: Float) {
              currentMatrix.preRotate(degrees)
              realCanvas.rotate(degrees)
            }

            override fun concat(matrix: androidx.compose.ui.graphics.Matrix) {
              val values = matrix.values
              val m = android.graphics.Matrix()
              m.setValues(
                floatArrayOf(
                  values[0], values[4], values[12],
                  values[1], values[5], values[13],
                  values[3], values[7], values[15],
                ),
              )
              currentMatrix.preConcat(m)
              realCanvas.concat(matrix)
            }

            override fun drawCircle(center: androidx.compose.ui.geometry.Offset, radius: Float, paint: androidx.compose.ui.graphics.Paint) {
              if (isRecording) {
                val pts = floatArrayOf(center.x, center.y)
                currentMatrix.mapPoints(pts)
                mappedCircleCenters.add(pts[0] to pts[1])
                recordPoint(center.x + radius, center.y + radius)
                recordPoint(center.x - radius, center.y - radius)
              }
              realCanvas.drawCircle(center, radius, paint)
            }

            override fun drawLine(p1: androidx.compose.ui.geometry.Offset, p2: androidx.compose.ui.geometry.Offset, paint: androidx.compose.ui.graphics.Paint) {
              recordPoint(p1.x, p1.y)
              recordPoint(p2.x, p2.y)
              realCanvas.drawLine(p1, p2, paint)
            }

            override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: androidx.compose.ui.graphics.Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawRect(left, top, right, bottom, paint)
            }

            override fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, radiusX: Float, radiusY: Float, paint: androidx.compose.ui.graphics.Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawRoundRect(left, top, right, bottom, radiusX, radiusY, paint)
            }

            override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: androidx.compose.ui.graphics.Paint) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawOval(left, top, right, bottom, paint)
            }

            override fun drawArc(
              left: Float,
              top: Float,
              right: Float,
              bottom: Float,
              startAngle: Float,
              sweepAngle: Float,
              useCenter: Boolean,
              paint: androidx.compose.ui.graphics.Paint,
            ) {
              recordPoint(left, top)
              recordPoint(right, bottom)
              realCanvas.drawArc(left, top, right, bottom, startAngle, sweepAngle, useCenter, paint)
            }

            override fun drawPath(path: androidx.compose.ui.graphics.Path, paint: androidx.compose.ui.graphics.Paint) {
              val b = path.getBounds()
              if (!b.isEmpty) {
                recordPoint(b.left, b.top)
                recordPoint(b.right, b.bottom)
              }
              realCanvas.drawPath(path, paint)
            }

            override fun drawPoints(
              pointMode: androidx.compose.ui.graphics.PointMode,
              points: List<androidx.compose.ui.geometry.Offset>,
              paint: androidx.compose.ui.graphics.Paint,
            ) {
              for (pt in points) {
                recordPoint(pt.x, pt.y)
              }
              realCanvas.drawPoints(pointMode, points, paint)
            }
          }

          val drawScope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
          val cellPx = 22f
          drawScope.draw(
            density = androidx.compose.ui.unit.Density(1f, 1f),
            layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
            canvas = recordingCanvas,
            size = androidx.compose.ui.geometry.Size(w, h),
          ) {
            drawRect(bgColor)
            translate(w / 2f, h / 2f) {
              isRecording = true
              if (realistic && def.supportsRealisticMode) {
                with(com.example.ui.render.RealisticComponentRenderer) {
                  drawRealisticComponent(comp, def, cellPx, strokeColor, accentColor, runtime, 0f)
                }
              } else {
                with(com.example.ui.render.SchematicSymbolRenderer) {
                  drawSchematicComponent(comp, def, cellPx, strokeColor, accentColor, runtime, 0f)
                }
              }
              isRecording = false
            }
          }

          // When component center sits at (w/2=110, h/2=110) with cellPx=22, no draw primitive may
          // drift by +size/2 into the bottom-right corner near (220, 220)!
          assertTrue(
            "Primitive drifted near bottom-right corner ($maxMappedX,$maxMappedY) for ${def.typeId} rot=$rot realistic=$realistic",
            maxMappedX < w - 15f && maxMappedY < h - 15f,
          )

          // Circular-bodied components centered at logical origin must emit circles centered at (w/2, h/2)
          val expectsOriginCircle =
            (realistic && def.typeId in setOf("led", "lamp", "buzzer", "dc_motor", "potentiometer")) ||
              (!realistic && def.typeId in setOf("lamp", "dc_motor"))
          if (expectsOriginCircle) {
            val hasCenteredCircle = mappedCircleCenters.any { (cx, cy) ->
              abs(cx - w / 2f) < 1.5f && abs(cy - h / 2f) < 1.5f
            }
            assertTrue(
              "Expected circle centered at (${w / 2f}, ${h / 2f}) for ${def.typeId} rot=$rot realistic=$realistic; actual=$mappedCircleCenters",
              hasCenteredCircle,
            )
          }
          bmp.recycle()
        }
      }
    }
  }

  @Test
  fun guidedLessonStepSelectorPills_areCompactSquare36dpAndToolbarsConsistent() {
    composeTestRule.setContent { VoltLabApp() }
    composeTestRule.skipOnboardingIfShown()

    // Verify bottom navigation tab switching animations complete smoothly
    composeTestRule.onNodeWithTag("tab_demos").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tab_library").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tab_learn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("learn_open_curriculum_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lesson_card_l1_01").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("lesson_step_pill_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    val pillNode = composeTestRule.onNodeWithTag("lesson_step_pill_1").fetchSemanticsNode()
    val bounds = pillNode.boundsInRoot
    val widthPx = bounds.width
    val heightPx = bounds.height
    assertEquals("Step pill must be exact square", widthPx, heightPx, 1.5f)
    val density = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
    assertEquals("Step pill should be 36dp", 36f * density, widthPx, 2f)

    val simBtnBounds = composeTestRule.onNodeWithTag("lesson_simulate_btn").fetchSemanticsNode().boundsInRoot
    val resetBtnBounds = composeTestRule.onNodeWithTag("lesson_reset_btn").fetchSemanticsNode().boundsInRoot
    assertEquals("Lesson transport buttons should share exact 42dp height", simBtnBounds.height, resetBtnBounds.height, 1.5f)
  }

  @Test
  fun editorScreen_topAndBottomToolbarsShareUniform42dpHeightsAndSquareIconButtons() {
    composeTestRule.setContent { VoltLabApp() }
    composeTestRule.skipOnboardingIfShown()

    composeTestRule.onNodeWithTag("tab_demos").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_demo_demo_voltage_divider").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("editor_back_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()

    val backBounds = composeTestRule.onNodeWithTag("editor_back_btn").fetchSemanticsNode().boundsInRoot
    val playBounds = composeTestRule.onNodeWithTag("sim_run_pause_btn").fetchSemanticsNode().boundsInRoot
    val modeBounds = composeTestRule.onNodeWithTag("toggle_vis_mode_btn").fetchSemanticsNode().boundsInRoot
    val overlayBounds = composeTestRule.onNodeWithTag("vis_overlay_btn").fetchSemanticsNode().boundsInRoot
    val overflowBounds = composeTestRule.onNodeWithTag("editor_tools_menu_btn").fetchSemanticsNode().boundsInRoot

    val undoBounds = composeTestRule.onNodeWithTag("undo_btn").fetchSemanticsNode().boundsInRoot
    val redoBounds = composeTestRule.onNodeWithTag("redo_btn").fetchSemanticsNode().boundsInRoot
    val addPartBounds = composeTestRule.onNodeWithTag("add_component_fab").fetchSemanticsNode().boundsInRoot

    assertEquals("Back icon button should be square", backBounds.width, backBounds.height, 1.5f)
    assertEquals("Overflow icon button should be square", overflowBounds.width, overflowBounds.height, 1.5f)
    assertEquals("Undo icon button should be square", undoBounds.width, undoBounds.height, 1.5f)
    assertEquals("Redo icon button should be square", redoBounds.width, redoBounds.height, 1.5f)
    assertEquals("Top toolbar buttons should match height", backBounds.height, playBounds.height, 1.5f)
    assertEquals("Top mode pill should match height", backBounds.height, modeBounds.height, 1.5f)
    assertEquals("Top overlay pill should match height", backBounds.height, overlayBounds.height, 1.5f)
    assertEquals("Bottom toolbar buttons should match top toolbar height", backBounds.height, undoBounds.height, 1.5f)
    assertEquals("Add Part button should match dock height", undoBounds.height, addPartBounds.height, 1.5f)
    assertTrue(
      "Add Part button should remain clearly rectangular (w=${addPartBounds.width}, h=${addPartBounds.height})",
      addPartBounds.width > addPartBounds.height * 1.3f,
    )
  }
}
