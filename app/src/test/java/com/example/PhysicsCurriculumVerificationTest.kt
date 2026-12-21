package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppLanguage
import com.example.physics.PhysicsDemoEngine
import com.example.physics.PhysicsDemoMode
import com.example.physics.PhysicsDemoParam
import com.example.physics.PhysicsDemoSpec
import com.example.physics.PhysicsProgressRepository
import com.example.physics.PhysicsQuizEvaluator
import com.example.physics.PhysicsQuizQuestion
import com.example.physics.PhysicsQuizType
import com.example.physics.PhysicsRepository
import com.example.ui.components.VoltLabLatexParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhysicsCurriculumVerificationTest {

  private val expectedDemoIds = setOf(
    "sim_ohms_law",
    "sim_series_resistors",
    "sim_parallel_resistors",
    "sim_voltage_divider_load",
    "sim_max_power_transfer",
    "sim_rc_transient",
    "sim_rl_transient",
    "sim_rlc_transient",
    "sim_ac_rc_filter",
    "sim_ac_rlc_resonance",
    "sim_ac_power_factor",
    "sim_diode_iv",
    "sim_half_wave_rectifier",
    "sim_zener_regulator",
    "sim_bjt_common_emitter",
    "sim_opamp_inverting",
    "model_coulomb_field",
    "model_conductor_drift",
    "model_capacitor_field",
    "model_magnetic_field",
    "model_faraday_flux",
    "model_phasor_diagram",
    "model_energy_bands",
    "model_pn_junction",
    "model_mosfet_channel",
    "model_transmission_line",
  )

  @Test
  fun `all 8 languages have 10 modules and 100 distinct complete lessons`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    PhysicsRepository.clearCache()

    val enIndex = PhysicsRepository.loadIndexRaw(context, AppLanguage.EN)
    assertNotNull("Missing EN index", enIndex)
    assertEquals(10, enIndex!!.modules.size)
    assertEquals(100, enIndex.lessons.size)
    assertEquals(100, enIndex.lessons.map { it.id }.toSet().size)

    val demoUsage = mutableMapOf<String, PhysicsDemoMode>()

    for (lang in AppLanguage.entries) {
      val idx = PhysicsRepository.loadIndexRaw(context, lang)
      assertNotNull("Missing physics index for ${lang.assetSuffix}", idx)
      assertEquals("Module count mismatch in ${lang.assetSuffix}", 10, idx!!.modules.size)
      assertEquals("Lesson count mismatch in ${lang.assetSuffix}", 100, idx.lessons.size)
      assertEquals("Duplicate IDs in ${lang.assetSuffix}", 100, idx.lessons.map { it.id }.toSet().size)

      for (m in idx.modules) {
        assertTrue("Blank module title in ${lang.assetSuffix}/${m.id}", m.title.isNotBlank())
        assertTrue("Blank module subtitle in ${lang.assetSuffix}/${m.id}", m.subtitle.isNotBlank())
        assertTrue("Blank module description in ${lang.assetSuffix}/${m.id}", m.description.isNotBlank())
        assertEquals("Module ${m.number} should have 10 lessons", 10, m.lessonIds.size)

        val modBundle = PhysicsRepository.loadModuleRaw(context, m.number, lang)
        assertNotNull("Missing module ${m.number} for ${lang.assetSuffix}", modBundle)
        assertEquals(10, modBundle!!.lessons.size)

        for (lesson in modBundle.lessons) {
          assertTrue("Blank title ${lesson.id}", lesson.title.isNotBlank())
          assertTrue("Blank summary ${lesson.id}", lesson.summary.isNotBlank())
          assertTrue("Empty objectives ${lesson.id}", lesson.objectives.isNotEmpty())
          assertTrue("Empty physicalExplanation ${lesson.id}", lesson.physicalExplanation.isNotEmpty())
          assertTrue("Empty assumptions ${lesson.id}", lesson.assumptions.isNotEmpty())
          assertTrue("Empty realWorldExamples ${lesson.id}", lesson.realWorldExamples.isNotEmpty())
          assertTrue("Empty formulas ${lesson.id}", lesson.formulas.isNotEmpty())
          assertTrue("Blank worked example result ${lesson.id}", lesson.workedExample.result.isNotBlank())
          assertTrue("Empty misconceptions ${lesson.id}", lesson.misconceptions.isNotEmpty())
          assertTrue("Empty takeaways ${lesson.id}", lesson.takeaways.isNotEmpty())
          assertTrue("Unknown demoId ${lesson.demo.demoId}", lesson.demo.demoId in expectedDemoIds)
          assertTrue("Quiz count out of 3..5 for ${lesson.id}", lesson.quiz.size in 3..5)

          if (lang == AppLanguage.EN) {
            demoUsage[lesson.demo.demoId] = lesson.demo.mode
            lesson.formulas.forEach { f ->
              assertTrue("Blank latex in ${lesson.id}", f.latex.isNotBlank())
              VoltLabLatexParser.parse(f.latex)
            }
            lesson.quiz.forEach { q ->
              assertTrue("Blank quiz prompt in ${q.id}", q.prompt.isNotBlank())
              assertTrue("Blank quiz explanation in ${q.id}", q.explanation.isNotBlank())
              if (q.type == PhysicsQuizType.NUMERIC) {
                assertNotNull("Missing numericAnswer in ${q.id}", q.numericAnswer)
              } else {
                assertTrue("Quiz options too few in ${q.id}", q.options.size >= 3)
                assertTrue("Invalid correctIndex in ${q.id}", q.correctIndex in q.options.indices)
              }
            }
          }
        }
      }
    }

    assertEquals("All 26 demo evaluators must be referenced by the curriculum", expectedDemoIds, demoUsage.keys)
    assertEquals(16, demoUsage.values.count { it == PhysicsDemoMode.LIVE_SIMULATOR })
    assertEquals(10, demoUsage.values.count { it == PhysicsDemoMode.CONCEPTUAL_MODEL })
  }

  @Test
  fun `all 26 physics demos evaluate finite values converge for sims and respond to parameter changes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val seen = mutableMapOf<String, PhysicsDemoSpec>()
    for (m in 1..10) {
      val mod = PhysicsRepository.loadModuleRaw(context, m, AppLanguage.EN)!!
      for (lesson in mod.lessons) {
        seen.putIfAbsent(lesson.demo.demoId, lesson.demo)
      }
    }
    assertEquals(26, seen.size)

    for ((demoId, spec) in seen) {
      val defaults = PhysicsDemoEngine.defaultParams(spec)
      val baseResult = PhysicsDemoEngine.evaluate(spec, defaults, phaseRad = 0.4)
      assertEquals("Mode mismatch for $demoId", spec.mode, baseResult.mode)
      if (spec.mode == PhysicsDemoMode.LIVE_SIMULATOR) {
        assertTrue("LIVE_SIMULATOR did not converge for $demoId", baseResult.converged)
      }
      assertTrue("Empty readouts for $demoId", baseResult.readouts.isNotEmpty())
      for (trace in baseResult.traces) {
        for ((x, y) in trace.points) {
          assertTrue("Non-finite X in $demoId", x.isFinite())
          assertTrue("Non-finite Y in $demoId", y.isFinite())
        }
      }
      assertTrue("Invalid y-range in $demoId", baseResult.yMax > baseResult.yMin)

      // Mutate first param within bounds and verify response changes
      val firstParam: PhysicsDemoParam = spec.params.first()
      val mutatedVal = if (defaults[firstParam.key] == firstParam.max) firstParam.min else firstParam.max
      val changed = PhysicsDemoEngine.evaluate(spec, defaults + (firstParam.key to mutatedVal), phaseRad = 1.2)
      assertTrue(
        "Demo $demoId did not respond to changing ${firstParam.key}",
        changed.readouts != baseResult.readouts || changed.traces != baseResult.traces || changed.scalarState != baseResult.scalarState,
      )
    }
  }

  @Test
  fun `quiz evaluator handles MCQ numeric locale units unicode minus and tolerance`() {
    val mcq = PhysicsQuizQuestion(
      id = "q_mcq",
      type = PhysicsQuizType.MCQ,
      prompt = "Test?",
      options = listOf("A", "B", "C"),
      correctIndex = 1,
      explanation = "B is right",
    )
    assertTrue(PhysicsQuizEvaluator.isCorrect(mcq, 1, ""))
    assertFalse(PhysicsQuizEvaluator.isCorrect(mcq, 0, ""))
    assertFalse(PhysicsQuizEvaluator.isCorrect(mcq, null, ""))

    val num = PhysicsQuizQuestion(
      id = "q_num",
      type = PhysicsQuizType.NUMERIC,
      prompt = "Value?",
      numericAnswer = -4.7,
      numericUnit = "V",
      numericTolerancePct = 2.0,
      explanation = "-4.7 V",
    )
    assertTrue(PhysicsQuizEvaluator.isCorrect(num, null, "-4.7"))
    assertTrue(PhysicsQuizEvaluator.isCorrect(num, null, "−4,72 V"))
    assertTrue(PhysicsQuizEvaluator.isCorrect(num, null, "-4.65V"))
    assertFalse(PhysicsQuizEvaluator.isCorrect(num, null, "-5.2"))
    assertFalse(PhysicsQuizEvaluator.isCorrect(num, null, "abc"))
  }

  @Test
  fun `physics progress repository persists isolated completion recent and quiz scores`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PhysicsProgressRepository(context)
    repo.resetAll()

    repo.recordLessonOpened("phys_m01", "phys_m01_l02")
    repo.recordQuizAttempt("phys_m01_l02", score = 2, total = 3)
    repo.setLessonCompleted("phys_m01_l01", true)

    val state = repo.progress.first()
    assertEquals("phys_m01_l02", state.lastLessonId)
    assertTrue(state.isCompleted("phys_m01_l01"))
    assertTrue(state.isCompleted("phys_m01_l02")) // 2/3 >= 0.65 auto-completes
    assertEquals(2, state.bestScore("phys_m01_l02"))
    assertEquals(1, state.attempts("phys_m01_l02"))

    repo.resetAll()
    val cleared = repo.progress.first()
    assertTrue(cleared.completedLessonIds.isEmpty())
    assertNotEquals("phys_m01_l02", cleared.lastLessonId)
  }
}
