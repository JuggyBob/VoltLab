package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.physics.PhysicsProgressRepository
import com.example.physics.PhysicsQuizType
import com.example.physics.PhysicsRepository
import com.example.ui.screens.physics.PhysicsHubScreen
import com.example.ui.screens.physics.PhysicsLessonScreen
import com.example.ui.screens.physics.PhysicsModuleScreen
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class PhysicsUiScreensTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `physics hub renders overview resume and opens module card in light theme`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    val repo = PhysicsProgressRepository(context)
    runBlocking { repo.resetAll() }
    var openedModule: Int? = null

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui, LocalAppLanguage provides AppLanguage.EN) {
        VoltLabTheme(themeMode = ThemeMode.LIGHT, animationsEnabled = false) {
          PhysicsHubScreen(
            progressRepository = repo,
            onOpenModule = { openedModule = it },
            onOpenLesson = {},
            onNavigateBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("physics_resume_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("physics_module_card_1").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, openedModule)
  }

  @Test
  fun `physics module screen lists lessons and opens lesson in dark theme`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    val repo = PhysicsProgressRepository(context)
    var openedLesson: String? = null

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui, LocalAppLanguage provides AppLanguage.EN) {
        VoltLabTheme(themeMode = ThemeMode.DARK, animationsEnabled = false) {
          PhysicsModuleScreen(
            moduleNumber = 1,
            progressRepository = repo,
            onOpenLesson = { openedLesson = it },
            onNavigateBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("physics_lesson_card_phys_m01_l01").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("phys_m01_l01", openedLesson)
  }

  @Test
  fun `physics lesson screen switches tabs interacts with demo and submits quiz in AMOLED theme`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadEnglishBundle(context)
    val repo = PhysicsProgressRepository(context)
    runBlocking { repo.resetAll() }
    val lesson = PhysicsRepository.loadLesson(context, "phys_m01_l06", AppLanguage.EN)!!

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides en.ui, LocalAppLanguage provides AppLanguage.EN) {
        VoltLabTheme(themeMode = ThemeMode.AMOLED, animationsEnabled = false) {
          PhysicsLessonScreen(
            lessonId = lesson.id,
            progressRepository = repo,
            onOpenLesson = {},
            onNavigateBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // Formulas tab
    composeTestRule.onNodeWithTag("physics_tab_formulas").performClick()
    composeTestRule.waitForIdle()

    // Lab tab (read-only live simulator demo)
    composeTestRule.onNodeWithTag("physics_tab_lab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_demo_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("physics_demo_reset_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Summary tab
    composeTestRule.onNodeWithTag("physics_tab_summary").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_mark_complete_btn").performScrollTo().assertIsDisplayed()

    // Quiz tab: full-screen paged one-question-at-a-time flow
    composeTestRule.onNodeWithTag("physics_tab_quiz").performClick()
    composeTestRule.waitForIdle()

    // Duplicate lesson Prev/Next footer must be hidden while inside Quiz
    composeTestRule.onNodeWithTag("physics_prev_lesson_btn").assertDoesNotExist()
    composeTestRule.onNodeWithTag("physics_quiz_prev_btn").assertIsNotEnabled()

    // Walk through every question using Next, answering each
    lesson.quiz.forEachIndexed { idx, q ->
      composeTestRule.onNodeWithTag("physics_quiz_q_${q.id}").assertIsDisplayed()
      if (q.type == PhysicsQuizType.NUMERIC) {
        composeTestRule.onNodeWithTag("physics_quiz_num_${q.id}").performScrollTo().performTextReplacement(q.numericAnswer!!.toString())
      } else {
        composeTestRule.onNodeWithTag("physics_quiz_opt_${q.id}_${q.correctIndex}").performScrollTo().performClick()
      }
      composeTestRule.waitForIdle()

      // Verify instant Check works on first question
      if (idx == 0) {
        composeTestRule.onNodeWithTag("physics_quiz_check_one_btn").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("physics_quiz_feedback_${q.id}").performScrollTo().assertIsDisplayed()
      }

      if (idx < lesson.quiz.lastIndex) {
        composeTestRule.onNodeWithTag("physics_quiz_next_btn").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
      }
    }

    // Back one question and forward again to verify Previous button
    composeTestRule.onNodeWithTag("physics_quiz_prev_btn").assertIsEnabled().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_next_btn").assertIsEnabled().performClick()
    composeTestRule.waitForIdle()

    // Finish Quiz -> animated Results Summary page -> Review -> Retry
    composeTestRule.onNodeWithTag("physics_quiz_submit_btn").assertIsEnabled().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_results_page").assertIsDisplayed()
    composeTestRule.onNodeWithTag("physics_quiz_review_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_q_${lesson.quiz.first().id}").assertIsDisplayed()

    // Jump back to results via Finish/Results button on last question & retry
    composeTestRule.onNodeWithTag("physics_quiz_step_${lesson.quiz.lastIndex}").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_submit_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_retry_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_q_${lesson.quiz.first().id}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("physics_quiz_step_${lesson.quiz.lastIndex}").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("physics_quiz_submit_btn").assertIsNotEnabled()
  }
}
