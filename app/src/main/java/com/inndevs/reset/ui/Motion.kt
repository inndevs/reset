package com.inndevs.reset.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/** True when the system animator scale is zero. Everything decorative then holds a static pose. */
val LocalReduceMotion: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

object Motion {
    const val Quick = 180
    const val Standard = 320
    const val Settle = 700
    val SettleEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

/**
 * [text] with each changed character rolling upward, for counters that only grow. Pass
 * [roll] false when the value went down, such as after a restart, so nothing rewinds.
 */
@Composable
fun RollingDigits(text: String, style: TextStyle, modifier: Modifier = Modifier, roll: Boolean = true) {
    if (LocalReduceMotion.current) {
        Text(text, modifier, style = style, maxLines = 1)
        return
    }
    // A row would reverse the digits in right-to-left layouts.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
            text.forEachIndexed { index, character ->
                // Keyed from the end, so the last digit keeps its slot when the number grows a digit.
                key(text.length - index) {
                    AnimatedContent(
                        targetState = character,
                        transitionSpec = {
                            val change = if (roll) {
                                slideInVertically { it / 2 } + fadeIn(tween(220)) togetherWith
                                    slideOutVertically { -it / 2 } + fadeOut(tween(140))
                            } else {
                                fadeIn(tween(220)) togetherWith fadeOut(tween(140))
                            }
                            change using SizeTransform(clip = false)
                        },
                        label = "digit",
                    ) { Text(it.toString(), style = style, maxLines = 1) }
                }
            }
        }
    }
}

/** True while the screen is resumed and motion is allowed: the only time idle animation may run. */
@Composable
internal fun idleMotionAllowed(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return state == Lifecycle.State.RESUMED && !LocalReduceMotion.current
}

/**
 * Animation time in nanoseconds that advances only while [running] and never jumps after a
 * pause. Read it in a draw lambda only, so a tick redraws without recomposing. Idle motion is
 * slow, so the value moves about thirty times a second however fast the display refreshes.
 * It waits for frames as an infinite animation, which UI tests switch off instead of
 * waiting for it to end.
 */
@Composable
internal fun rememberIdleClock(running: Boolean): LongState {
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val base = clock.longValue
        var first = -1L
        while (true) withInfiniteAnimationFrameNanos { frame ->
            if (first < 0) first = frame
            val time = base + frame - first
            if (time - clock.longValue >= IDLE_FRAME_NANOS) clock.longValue = time
        }
    }
    return clock
}

/**
 * [target] as a value that eases upward over [Motion.Settle] and snaps on any decrease, so
 * progress and light never visibly drain. Steps too small to see snap as well, which keeps a
 * value that creeps every second from animating all the time.
 */
@Composable
internal fun rememberRising(target: Float): State<Float> {
    val reduce = LocalReduceMotion.current
    val value = remember { Animatable(target) }
    LaunchedEffect(target, reduce) {
        if (reduce || target - value.value < RISING_STEP) value.snapTo(target)
        else value.animateTo(target, tween(Motion.Settle, easing = Motion.SettleEasing))
    }
    return value.asState()
}

internal const val RISING_STEP = 0.01f
private const val IDLE_FRAME_NANOS = 30_000_000L
