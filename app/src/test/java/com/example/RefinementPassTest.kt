package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.catalog.GuidedLearningCatalog
import com.example.data.CheckpointComparisonEngine
import com.example.data.ReviewRepository
import com.example.data.VoltLabDatabase
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.learning.ConceptMasteryStat
import com.example.learning.DrillCard
import com.example.learning.QuickDrillGenerator
import com.example.learning.ResistorSpec
import com.example.model.AnalysisMode
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.EditorPreferences
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.ThemeMode
import com.example.model.Wire
import com.example.ui.screens.QuickDrillScreen
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class RefinementPassTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun baseDivider(): CircuitProject =
    CircuitProject(
      id = "ref_pass_div",
      name = "Ref Divider",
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
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
    )

  // --- 1. Infinite Procedural Quick Drills ---

  @Test
  fun `resistor spec parses and formats 4-band and 5-band values including sub-ohm and precision tolerances`() {
    val r4 = ResistorSpec.parseMeta("4,7,2,5")
    assertNotNull(r4)
    assertEquals(4, r4!!.bands)
    assertEquals(4700.0, r4.resistanceOhms, 1e-6)
    assertEquals("4.7 kΩ ±5%", r4.formatWithTolerance())
    assertEquals("4,7,2,5", r4.toMeta())

    val r4Sub = ResistorSpec.parseMeta("2,2,-1,10")
    assertNotNull(r4Sub)
    assertEquals(2.2, r4Sub!!.resistanceOhms, 1e-6)
    assertEquals("2.2 Ω ±10%", r4Sub.formatWithTolerance())

    val r4Milli = ResistorSpec.parseMeta("3,3,-2,1")
    assertNotNull(r4Milli)
    assertEquals(0.33, r4Milli!!.resistanceOhms, 1e-6)
    assertEquals("330 mΩ ±1%", r4Milli.formatWithTolerance())

    val r5 = ResistorSpec.parseMeta("1,0,0,1,1")
    assertNotNull(r5)
    assertEquals(5, r5!!.bands)
    assertEquals(1000.0, r5.resistanceOhms, 1e-6)
    assertEquals("1 kΩ ±1%", r5.formatWithTolerance())

    val r5Prec = ResistorSpec.parseMeta("4,9,9,0,101")
    assertNotNull(r5Prec)
    assertEquals(499.0, r5Prec!!.resistanceOhms, 1e-6)
    assertEquals("499 Ω ±0.1%", r5Prec.formatWithTolerance())

    // Invalid specs rejected
    assertNull(ResistorSpec.parseMeta("0,5,2,5")) // leading zero invalid
    assertNull(ResistorSpec.parseMeta("4,7,2,99")) // invalid tolerance code
    assertNull(ResistorSpec.parseMeta("4,7,2")) // wrong band count
  }

  @Test
  fun `generator covers all 13 topics passes validation and is deterministic per seed`() {
    val topics = QuickDrillGenerator.allConceptTopics
    assertEquals(13, topics.size)

    val batchA = QuickDrillGenerator.generateBatch(count = 12, seed = 42L, nowMillis = 1000L)
    val batchB = QuickDrillGenerator.generateBatch(count = 12, seed = 42L, nowMillis = 1000L)
    assertEquals(batchA.map { it.id }, batchB.map { it.id })
    assertEquals(batchA.map { it.correctAnswer }, batchB.map { it.correctAnswer })

    topics.forEach { topic ->
      val focused =
        QuickDrillGenerator.generateBatch(
          count = 8,
          seed = 100L + topic.hashCode(),
          focusTopic = topic,
          completedLessonIds = GuidedLearningCatalog.allLessons.take(4).map { it.id }.toSet(),
        )
      assertTrue("Topic '$topic' should generate cards", focused.isNotEmpty())
      focused.forEach { card ->
        assertTrue("Card failed validation for $topic: $card", QuickDrillGenerator.validate(card))
        assertFalse("Unformatted placeholder in prompt for $topic: ${card.prompt}", card.prompt.contains("%s") || card.prompt.contains("%d"))
        assertFalse("Unformatted placeholder in explanation for $topic: ${card.explanation}", card.explanation.contains("%s") || card.explanation.contains("%d"))
      }
    }
  }

  @Test
  fun `generator avoids repeating recent ids across sequential rounds`() {
    val round1 = QuickDrillGenerator.generateBatch(count = 8, seed = 7L)
    val seen = round1.map { it.id }.toSet()
    val round2 = QuickDrillGenerator.generateBatch(count = 8, seed = 8L, recentIds = seen)
    val overlap = round2.map { it.id }.intersect(seen)
    assertTrue("Expected zero repeat IDs between rounds, got overlap=$overlap", overlap.isEmpty())
  }

  @Test
  fun `validate rejects malformed cards duplicate choices nan and mismatched resistor meta`() {
    val good =
      DrillCard(
        id = "t1",
        topicKey = "ohms_law",
        sourceType = "procedural",
        sourceId = "ohm",
        cardType = "mcq",
        prompt = "What is I for 10 V / 1 kΩ?",
        choices = listOf("10 mA", "1 mA", "100 mA", "5 mA"),
        correctAnswer = "10 mA",
        explanation = "I = V/R.",
      )
    assertTrue(QuickDrillGenerator.validate(good))
    assertFalse(QuickDrillGenerator.validate(good.copy(prompt = "  ")))
    assertFalse(QuickDrillGenerator.validate(good.copy(choices = listOf("10 mA", "1 mA", "100 mA"))))
    assertFalse(QuickDrillGenerator.validate(good.copy(choices = listOf("10 mA", "10 mA", "1 mA", "5 mA"))))
    assertFalse(QuickDrillGenerator.validate(good.copy(choices = listOf("NaN A", "1 mA", "100 mA", "10 mA"))))
    assertFalse(QuickDrillGenerator.validate(good.copy(correctAnswer = "99 mA")))

    val badB2v =
      good.copy(
        cardType = "resistor_color",
        sourceId = "rc4_b2v",
        metaJson = "4,7,2,5",
        choices = listOf("1 kΩ ±5%", "2 kΩ ±5%", "3 kΩ ±5%", "4 kΩ ±5%"),
        correctAnswer = "1 kΩ ±5%",
      )
    assertFalse(QuickDrillGenerator.validate(badB2v))

    val badV2b =
      good.copy(
        cardType = "resistor_value_to_bands",
        metaJson = "4,7,2,5",
        choices = listOf("1,0,2,5", "2,2,2,5", "3,3,2,5", "6,8,2,5"),
        correctAnswer = "1,0,2,5",
      )
    assertFalse(QuickDrillGenerator.validate(badV2b))
  }

  @Test
  fun `generator produces localized cards with no leftover format specifiers`() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    listOf(AppLanguage.EN, AppLanguage.IT, AppLanguage.JA, AppLanguage.ZH_CN).forEach { lang ->
      val strings = LocalizationManager.loadRawBundleForValidation(ctx, lang).ui
      val batch =
        QuickDrillGenerator.generateBatch(
          count = 20,
          seed = 2026L + lang.ordinal,
          strings = strings,
        )
      assertEquals(20, batch.size)
      batch.forEach { card ->
        assertTrue("Invalid card in $lang: ${card.id}", QuickDrillGenerator.validate(card))
        assertFalse("Leftover specifier in $lang prompt: ${card.prompt}", Regex("""%[sd]""").containsMatchIn(card.prompt))
        assertFalse("Leftover specifier in $lang explain: ${card.explanation}", Regex("""%[sd]""").containsMatchIn(card.explanation))
      }
    }
  }

  // --- 2. ReviewRepository Mastery & Hybrid Session Deck ---

  @Test
  fun `review repository persists concept mastery and tops up due deck with procedural cards`() = runBlocking {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    ctx.getSharedPreferences("voltlab_drill_stats", Context.MODE_PRIVATE).edit().clear().commit()

    val db = Room.inMemoryDatabaseBuilder(ctx, VoltLabDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo1 = ReviewRepository(db.reviewCardDao(), ctx)
      repo1.recordConceptAttempt("resistor_color_5", correct = true, nowMillis = 1000L)
      repo1.recordConceptAttempt("resistor_color_5", correct = true, nowMillis = 2000L)
      repo1.recordConceptAttempt("ohms_law", correct = false, nowMillis = 3000L)

      val stat = repo1.conceptMastery.value["resistor_color_5"]
      assertNotNull(stat)
      assertEquals(2, stat!!.attempts)
      assertEquals(2, stat.correct)
      assertEquals(2, stat.streak)
      assertEquals(1.0, stat.accuracy, 1e-6)

      // Reload from SharedPreferences via fresh repository instance
      val repo2 = ReviewRepository(db.reviewCardDao(), ctx)
      assertEquals(2, repo2.conceptMastery.value["resistor_color_5"]?.attempts)
      assertEquals(0, repo2.conceptMastery.value["ohms_law"]?.correct)

      // With empty Room DB, getSessionDeck still returns 6 validated procedural cards
      val deck = repo2.getSessionDeck(maxCards = 6, preferences = EditorPreferences())
      assertEquals(6, deck.size)
      assertTrue(deck.all { QuickDrillGenerator.validate(it) })

      // Fresh practice deck respects focusTopic
      val fresh = repo2.getFreshPracticeDeck(count = 4, focusTopic = "rc_constant")
      assertEquals(4, fresh.size)
      assertTrue(fresh.all { it.topicKey == "rc_constant" })
    } finally {
      db.close()
    }
  }

  // --- 3. Checkpoint Comparison Structural vs Electrical Accuracy ---

  @Test
  fun `checkpoint comparison surfaces unconnected added resistor and wire diffs even when power delta is zero`() {
    val projA = baseDivider()
    val projB =
      projA.copy(
        components = projA.components + PlacedComponent("r3", "resistor", "R3", 4f, 0f, params = mapOf("resistance" to "4700")),
      )

    val report = CheckpointComparisonEngine.compareProjects("A", projA, "B", projB, runAcAndTransient = false)
    assertTrue("Adding R3 must flag structural change", report.hasStructuralChanges)
    assertFalse("Unconnected R3 must not invent electrical delta", report.hasElectricalDelta)
    assertTrue(report.addedComponents.contains("R3"))
    assertTrue(report.addedComponentDetails.any { it.contains("R3") && it.contains("4.7 kΩ") })
    assertEquals(4, projA.components.size) // immutability check
    assertEquals(5, projB.components.size)

    // Identical snapshots report neither structural nor electrical diff
    val sameReport = CheckpointComparisonEngine.compareProjects("A", projA, "A2", projA, runAcAndTransient = false)
    assertFalse(sameReport.hasStructuralChanges)
    assertFalse(sameReport.hasElectricalDelta)
    assertTrue(sameReport.addedWires.isEmpty())
    assertTrue(sameReport.removedWires.isEmpty())

    // Wire removal is reported with explicit endpoint edge labels
    val projC = projA.copy(wires = projA.wires.dropLast(1))
    val wireReport = CheckpointComparisonEngine.compareProjects("A", projA, "C", projC, runAcAndTransient = false)
    assertTrue(wireReport.hasStructuralChanges)
    assertEquals(1, wireReport.wiresRemoved)
    assertEquals(1, wireReport.removedWires.size)
  }

  @Test
  fun `checkpoint comparison preserves duplicate component labels without dropping diffs`() {
    val projA = baseDivider()
    val projB =
      projA.copy(
        components =
          projA.components + listOf(
            PlacedComponent("dup_1", "resistor", "R1", 4f, 0f, params = mapOf("resistance" to "1000")),
          ),
      )
    val report = CheckpointComparisonEngine.compareProjects("A", projA, "B", projB, runAcAndTransient = false)
    assertTrue("Adding a duplicate-labeled R1 must still register as a structural change", report.hasStructuralChanges)
    assertTrue("Expected added or changed component when duplicate label R1 is inserted", report.addedComponents.isNotEmpty() || report.changedComponents.isNotEmpty())
  }

  // --- 4. QuickDrillScreen Compose UI Smoke Test ---

  @Test
  fun `quick drill screen displays fresh practice trigger and handles card interaction`() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    ctx.getSharedPreferences("voltlab_drill_stats", Context.MODE_PRIVATE).edit().clear().commit()
    val db = Room.inMemoryDatabaseBuilder(ctx, VoltLabDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo = ReviewRepository(db.reviewCardDao(), ctx)
      val bundle = LocalizationManager.loadRawBundleForValidation(ctx, AppLanguage.EN)

      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides bundle.ui, LocalLocalizedCatalog provides bundle) {
          VoltLabTheme(themeMode = ThemeMode.DARK) {
            QuickDrillScreen(
              reviewRepository = repo,
              preferences = EditorPreferences(animationsEnabled = false),
              customLabs = emptyList(),
              onBack = {},
            )
          }
        }
      }
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithTag("drill_choice_0").fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("drill_choice_0").assertIsDisplayed().performClick()
      composeTestRule.waitUntil(timeoutMillis = 3000) {
        composeTestRule.onAllNodesWithTag("drill_explanation_card").fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("drill_fresh_btn").assertIsDisplayed().performClick()
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        composeTestRule.onAllNodesWithTag("drill_choice_0").fetchSemanticsNodes().isNotEmpty() &&
          composeTestRule.onAllNodesWithTag("drill_explanation_card").fetchSemanticsNodes().isEmpty()
      }
      composeTestRule.waitForIdle()
    } finally {
      db.close()
    }
  }
}
