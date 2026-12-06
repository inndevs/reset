package com.inndevs.reset.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.inndevs.reset.domain.PeriodRibbon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * The dawn behind a hero card. [light] runs from night (0) to first light (1) and is the
 * reward for progress; [seed] fixes the ridge line and stars, so every hero of one tracker
 * shows the same landscape. [horizon] is a fraction of the card height.
 */
@Immutable
data class HeroScene(
    val light: Float,
    val seed: Int,
    val horizon: Float = 0.66f,
    val glowFromEnd: Dp = 74.dp,
    val live: Boolean = true,
)

/** Light for a tracker's own hero: mostly the age of the period on a log scale up to a year, partly the next milestone. */
fun detailLight(elapsedSeconds: Long, milestoneFraction: Float): Float {
    val age = log10(1.0 + elapsedSeconds.coerceAtLeast(0) / 86_400.0) / log10(366.0)
    return (0.15 + 0.85 * (0.6 * age + 0.4 * milestoneFraction)).toFloat().coerceIn(0.15f, 1f)
}

/**
 * Sky, stars, glow, two ridges and a reading scrim, back to front. A new non-null [burstKey]
 * plays the milestone burst once. Decorative only, so it carries no semantics.
 */
@Composable
internal fun HeroBackdrop(scene: HeroScene, burstKey: Any?, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduce = LocalReduceMotion.current
    val light = rememberRising(if (scene.light.isNaN()) 0f else scene.light.coerceIn(0f, 1f))
    val clock = rememberIdleClock(scene.live && idleMotionAllowed())
    val burst = remember { mutableFloatStateOf(IDLE) }
    LaunchedEffect(burstKey) {
        if (burstKey == null || !burstKey.isFreshCelebration()) return@LaunchedEffect
        try {
            burst.play(if (reduce) REDUCED_BURST_MILLIS else BURST_MILLIS)
        } finally {
            burst.floatValue = IDLE
        }
    }
    val seed = scene.seed
    val horizon = scene.horizon
    val glowFromEnd = scene.glowFromEnd
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val w = size.width
            val h = size.height
            val horizonY = horizon * h
            val ridges = Random(seed)
            val far = ridge(ridges, horizonY, 9.dp.toPx(), rtl)
            val near = ridge(ridges, horizonY + 16.dp.toPx(), 12.dp.toPx(), rtl)
            val stars = Stars(Random(seed xor STAR_SALT), w, h, rtl, this)
            val motes = Motes(Random(seed xor MOTE_SALT), w, this)
            val glowX = if (rtl) glowFromEnd.toPx() else w - glowFromEnd.toPx()
            val glowRadius = max(0.55f * w, 1f)
            val glowDrop = 14.dp.toPx()
            val glowLift = 28.dp.toPx()
            val lit = LitBrushes()
            val flare = Brush.radialGradient(
                0f to HeroDawn,
                0.45f to HeroMint.copy(alpha = 0.35f),
                1f to HeroMint.copy(alpha = 0f),
                center = Offset(glowX, horizonY),
                radius = glowRadius,
            )
            val scrim = Brush.horizontalGradient(
                listOf(HeroSurface.copy(alpha = 0.55f), HeroSurface.copy(alpha = 0f)),
                startX = if (rtl) w else 0f,
                endX = if (rtl) 0.4f * w else 0.6f * w,
            )
            val bandWidth = 0.4f * w
            val band = Brush.horizontalGradient(
                listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0f)),
                startX = 0f,
                endX = max(bandWidth, 1f),
            )
            val sway = 8.dp.toPx()
            onDrawBehind {
                val level = light.value
                val seconds = clock.longValue / 1e9f
                val played = burst.floatValue
                lit.update(level, glowX, horizonY + glowDrop - level * glowLift, glowRadius)
                drawRect(lit.sky)
                stars.draw(this, seconds, (1f - level).pow(1.5f))
                drawRect(lit.glow, alpha = (1f + 0.1f * sin(TAU * seconds / 5.2f)) / GLOW_HEADROOM)
                if (played >= 0f) {
                    val extra = if (reduce) 1f - played / REDUCED_BURST_MILLIS
                    else min(played / 140f, 1f) * (1f - played / BURST_MILLIS).pow(2)
                    drawRect(flare, alpha = (0.20f * extra).coerceIn(0f, 1f))
                }
                drawPath(far, HeroRidgeFar)
                drawPath(near, HeroRidgeNear)
                if (played >= 0f && !reduce) {
                    motes.draw(this, played, horizonY, sway)
                    if (played < BAND_MILLIS) {
                        val travel = played / BAND_MILLIS
                        val left = -bandWidth + travel * (1.8f * w)
                        val x = if (rtl) w - left - bandWidth else left
                        withTransform({
                            rotate(if (rtl) -30f else 30f, Offset(x + bandWidth / 2, h / 2))
                            translate(x, 0f)
                        }) {
                            drawRect(
                                band,
                                topLeft = Offset(0f, -h),
                                size = Size(bandWidth, 3 * h),
                                alpha = sin(PI.toFloat() * travel),
                                blendMode = BlendMode.Plus,
                            )
                        }
                    }
                }
                drawRect(scrim)
            }
        },
    )
}

/** Sky and glow depend on the light level, which changes rarely: rebuilt only when it moved visibly. */
private class LitBrushes {
    private var level = Float.NaN
    var sky: Brush = SolidColor(HeroSurface)
        private set
    var glow: Brush = sky
        private set

    fun update(light: Float, glowX: Float, glowY: Float, radius: Float) {
        if (!level.isNaN() && abs(light - level) < 0.004f) return
        level = light
        sky = Brush.verticalGradient(0f to HeroNight, 0.45f to HeroSurface, 1f to lerp(HeroSurface, HeroDaybreak, light))
        // Stops carry the headroom for the brightest moment of the breath; the draw alpha scales them back.
        glow = Brush.radialGradient(
            0f to HeroDawn.copy(alpha = GLOW_HEADROOM * (0.04f + 0.18f * light)),
            0.45f to HeroMint.copy(alpha = GLOW_HEADROOM * (0.05f + 0.07f * light)),
            1f to HeroMint.copy(alpha = 0f),
            center = Offset(glowX, glowY),
            radius = radius,
        )
    }
}

/** Twelve seeded stars in the top 55 % and the end-side 65 % of the card. */
private class Stars(random: Random, width: Float, height: Float, rtl: Boolean, scope: CacheDrawScope) {
    private val x = FloatArray(COUNT)
    private val y = FloatArray(COUNT)
    private val radius = FloatArray(COUNT)
    private val alpha = FloatArray(COUNT)
    private val period = FloatArray(COUNT)
    private val phase = FloatArray(COUNT)

    init {
        with(scope) {
            for (i in 0 until COUNT) {
                val fromStart = 0.35f + 0.65f * random.nextFloat()
                x[i] = (if (rtl) 1f - fromStart else fromStart) * width
                y[i] = 0.55f * random.nextFloat() * height
                radius[i] = (0.6f + 0.7f * random.nextFloat()).dp.toPx()
                alpha[i] = 0.12f + 0.33f * random.nextFloat()
                period[i] = 3f + 4f * random.nextFloat()
                phase[i] = TAU * random.nextFloat()
            }
        }
    }

    fun draw(scope: DrawScope, seconds: Float, visibility: Float) {
        if (visibility <= 0.01f) return
        for (i in 0 until COUNT) {
            val twinkle = 0.10f * sin(TAU * seconds / period[i] + phase[i])
            scope.drawCircle(HeroInk, radius[i], Offset(x[i], y[i]), ((alpha[i] + twinkle) * visibility).coerceIn(0f, 1f))
        }
    }

    private companion object {
        const val COUNT = 12
    }
}

/** Sixteen seeded motes that rise from the horizon between 100 and 1500 ms of a burst. */
private class Motes(random: Random, width: Float, scope: CacheDrawScope) {
    private val x = FloatArray(COUNT)
    private val radius = FloatArray(COUNT)
    private val rise = FloatArray(COUNT)
    private val phase = FloatArray(COUNT)
    private val start = FloatArray(COUNT)
    private val duration = FloatArray(COUNT)
    private val warm = BooleanArray(COUNT)

    init {
        with(scope) {
            for (i in 0 until COUNT) {
                x[i] = (0.06f + 0.88f * random.nextFloat()) * width
                radius[i] = (1.5f + 1.5f * random.nextFloat()).dp.toPx()
                rise[i] = (50f + 60f * random.nextFloat()).dp.toPx()
                phase[i] = TAU * random.nextFloat()
                start[i] = 100f + 600f * random.nextFloat()
                duration[i] = 600f + 200f * random.nextFloat()
                warm[i] = random.nextFloat() < 0.6f
            }
        }
    }

    fun draw(scope: DrawScope, millis: Float, horizonY: Float, sway: Float) {
        for (i in 0 until COUNT) {
            val p = (millis - start[i]) / duration[i]
            if (p <= 0f || p >= 1f) continue
            val eased = 1f - (1f - p) * (1f - p)
            val alpha = 0.9f * min(p / 0.2f, 1f) * min((1f - p) / 0.5f, 1f)
            scope.drawCircle(
                if (warm[i]) HeroDawn else HeroMint,
                radius[i],
                Offset(x[i] + sway * sin(TAU * p + phase[i]), horizonY - rise[i] * eased),
                alpha,
            )
        }
    }

    private companion object {
        const val COUNT = 16
    }
}

/** A ridge filled to the bottom. Sampled along the reading direction, so right-to-left layouts mirror it. */
private fun CacheDrawScope.ridge(random: Random, base: Float, amplitude: Float, rtl: Boolean): Path {
    val f1 = 0.8f + 0.6f * random.nextFloat()
    val f2 = 2.1f + 1.2f * random.nextFloat()
    val p1 = TAU * random.nextFloat()
    val p2 = TAU * random.nextFloat()
    val w = size.width
    val path = Path()
    if (w <= 0f) return path
    val step = 8.dp.toPx()
    path.moveTo(0f, size.height)
    var x = 0f
    while (true) {
        val along = (if (rtl) w - x else x) / w
        path.lineTo(x, base - amplitude * (0.6f * sin(TAU * along * f1 + p1) + 0.4f * sin(TAU * along * f2 + p2)))
        if (x >= w) break
        x = min(x + step, w)
    }
    path.lineTo(w, size.height)
    path.close()
    return path
}

/** Runs from 0 to [millis] in real time, so the short reduced-motion fade still shows at animator scale zero. */
private suspend fun MutableFloatState.play(millis: Float) {
    val begin = withFrameNanos { it }
    floatValue = 0f
    do {
        val now = withFrameNanos { (it - begin) / 1e6f }
        floatValue = min(now, millis)
    } while (now < millis)
}

/**
 * Replaces every linear progress indicator: a rounded track and a fill that lightens toward
 * its head. It fills the width it is given, grows over [Motion.Settle] and snaps down, and
 * mirrors in right-to-left layouts. [glow] adds a head dot with a soft halo that may draw
 * outside the bar.
 */
@Composable
fun ResetProgressBar(
    fraction: Float,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    glow: Boolean = false,
) {
    val target = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
    val shown = rememberRising(target)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(
        modifier.progressSemantics(target).fillMaxWidth().height(height).drawWithCache {
            val w = size.width
            val h = size.height
            val corner = CornerRadius(h / 2)
            val head = lerp(color, Color.White, 0.25f)
            val haloRadius = 10.dp.toPx()
            val halo = Brush.radialGradient(listOf(head.copy(alpha = 0.30f), head.copy(alpha = 0f)), Offset.Zero, haloRadius)
            val dotRadius = (h + 2.dp.toPx()) / 2
            var fillWidth = -1f
            var fill: Brush = SolidColor(color)
            onDrawBehind {
                drawRoundRect(track, cornerRadius = corner)
                val value = shown.value
                if (value <= 0f || w <= 0f) return@onDrawBehind
                val length = max(value * w, min(h, w))
                val left = if (rtl) w - length else 0f
                if (abs(length - fillWidth) >= 1f) {
                    fillWidth = length
                    fill = Brush.horizontalGradient(
                        listOf(color, head),
                        startX = if (rtl) w else 0f,
                        endX = if (rtl) w - length else length,
                    )
                }
                val headX = if (rtl) left + h / 2 else left + length - h / 2
                if (glow) translate(headX, h / 2) { drawCircle(halo, haloRadius, Offset.Zero) }
                drawRoundRect(fill, Offset(left, 0f), Size(length, h), corner)
                if (glow) drawCircle(head, dotRadius, Offset(headX, h / 2))
            }
        },
    )
}

/**
 * A period at a glance: abstinent stretches in [color] on a [track] of gaps, with each
 * restart as a thin [notch] in the colour of the card behind. It has no semantics; the
 * row above it carries the same facts as text.
 */
@Composable
fun PeriodRibbonBar(ribbon: PeriodRibbon, color: Color, track: Color, notch: Color, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(
        modifier.fillMaxWidth().height(12.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val radius = min(6.dp.toPx(), w / 2)
            val outline = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(radius))) }
            val notchWidth = 2.dp.toPx()
            val visible = 1.5.dp.toPx()
            onDrawBehind {
                clipPath(outline) {
                    drawRect(track)
                    for (i in ribbon.stretches.indices) {
                        val stretch = ribbon.stretches[i]
                        val start = stretch.first.coerceIn(0f, 1f) * w
                        val length = max(stretch.second.coerceIn(0f, 1f) * w - start, visible)
                        drawRect(color, Offset(if (rtl) w - start - length else start, 0f), Size(length, h))
                    }
                    for (i in ribbon.restarts.indices) {
                        val at = ribbon.restarts[i].coerceIn(0f, 1f)
                        // Kept off the rounded ends: a restart moments ago would otherwise cut the cap off and leave the bar looking clipped.
                        val centre = ((if (rtl) 1f - at else at) * w).coerceIn(radius, w - radius)
                        drawRect(notch, Offset(centre - notchWidth / 2, 0f), Size(notchWidth, h))
                    }
                }
            }
        },
    )
}

private const val TAU = (2 * PI).toFloat()
private const val IDLE = -1f
private const val BURST_MILLIS = 1600f
private const val BAND_MILLIS = 900f
private const val REDUCED_BURST_MILLIS = 250f
private const val GLOW_HEADROOM = 1.1f
private const val STAR_SALT = 0x5747
private const val MOTE_SALT = 0x304D
private val HeroDaybreak = Color(0xFF1E4A3C)
