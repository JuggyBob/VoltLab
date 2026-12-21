package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.VoltLabThemeTokens

/**
 * Shared motion presets for VoltLab's benchtop UI.
 * Every helper collapses cleanly to instant transitions when [animationsEnabled] is false.
 */
object VoltLabMotion {
  fun dur(animationsEnabled: Boolean, ms: Int): Int = if (animationsEnabled) ms else 0

  fun <T> spec(animationsEnabled: Boolean, ms: Int = 180) =
    if (animationsEnabled) tween<T>(durationMillis = ms, easing = FastOutSlowInEasing) else snap()

  fun <T> snappySpring(animationsEnabled: Boolean) =
    if (animationsEnabled) spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    else snap()

  fun expandEnter(animationsEnabled: Boolean, ms: Int = 190): EnterTransition =
    if (!animationsEnabled) EnterTransition.None
    else fadeIn(tween(ms, easing = FastOutSlowInEasing)) + expandVertically(tween(ms, easing = FastOutSlowInEasing))

  fun shrinkExit(animationsEnabled: Boolean, ms: Int = 140): ExitTransition =
    if (!animationsEnabled) ExitTransition.None
    else fadeOut(tween(ms)) + shrinkVertically(tween(ms))

  fun popEnter(animationsEnabled: Boolean, ms: Int = 180): EnterTransition =
    if (!animationsEnabled) EnterTransition.None
    else fadeIn(tween(ms)) + scaleIn(initialScale = 0.86f, animationSpec = snappySpring(true))

  fun popExit(animationsEnabled: Boolean, ms: Int = 120): ExitTransition =
    if (!animationsEnabled) ExitTransition.None
    else fadeOut(tween(ms)) + scaleOut(targetScale = 0.9f, animationSpec = tween(ms))

  fun <S> tabTransform(animationsEnabled: Boolean, forward: Boolean = true): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (!animationsEnabled) {
      EnterTransition.None togetherWith ExitTransition.None
    } else {
      val dir = if (forward) 1 else -1
      (fadeIn(tween(180)) + slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { (it * 0.08f * dir).toInt() }) togetherWith
        (fadeOut(tween(130)) + slideOutHorizontally(tween(160)) { (-it * 0.06f * dir).toInt() })
    }
  }

  fun <S> stepTransform(animationsEnabled: Boolean): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (!animationsEnabled) {
      EnterTransition.None togetherWith ExitTransition.None
    } else {
      (fadeIn(tween(220)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { (it * 0.14f).toInt() }) togetherWith
        (fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { (-it * 0.10f).toInt() })
    }
  }
}

/**
 * Tactile haptic feedback helper using Android view constants with safe API-level fallbacks.
 */
class VoltLabHaptic(private val perform: (Int) -> Unit) {
  fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)
  fun tap() = perform(HapticFeedbackConstants.KEYBOARD_TAP)
  fun confirm() =
    perform(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
      else HapticFeedbackConstants.VIRTUAL_KEY,
    )
  fun reject() =
    perform(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
      else HapticFeedbackConstants.LONG_PRESS,
    )
}

@Composable
fun rememberVoltLabHaptic(enabled: Boolean = true): VoltLabHaptic {
  val view = LocalView.current
  return remember(view, enabled) {
    VoltLabHaptic { code ->
      if (enabled) {
        view.performHapticFeedback(code)
      }
    }
  }
}

/**
 * Subtle breathing dot indicator for live audio output, mic capture, or urgent exam timer.
 * Stays statically visible when [active] is false or reduced motion is enabled.
 */
@Composable
fun VoltLabPulseDot(
  color: Color,
  active: Boolean,
  size: Dp = 8.dp,
  animationsEnabled: Boolean = VoltLabThemeTokens.current.animationsEnabled,
  modifier: Modifier = Modifier,
) {
  val alpha: Float
  val scale: Float
  if (active && animationsEnabled) {
    val inf = rememberInfiniteTransition(label = "voltlab_pulse_dot")
    val p by
      inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_alpha",
      )
    val s by
      inf.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_scale",
      )
    alpha = p
    scale = s
  } else {
    alpha = 1f
    scale = 1f
  }
  Box(
    modifier =
      modifier
        .size(size)
        .scale(scale)
        .alpha(alpha)
        .clip(CircleShape)
        .background(color),
  )
}

/**
 * Press-bounce modifier for primary cards, pills, and instrument buttons.
 */
@Composable
fun Modifier.voltLabPressScale(
  interactionSource: MutableInteractionSource,
  pressedScale: Float = 0.96f,
  animationsEnabled: Boolean = VoltLabThemeTokens.current.animationsEnabled,
): Modifier {
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (pressed && animationsEnabled) pressedScale else 1f,
      animationSpec = VoltLabMotion.snappySpring(animationsEnabled),
      label = "voltlab_press_scale",
    )
  return this.scale(scale)
}
