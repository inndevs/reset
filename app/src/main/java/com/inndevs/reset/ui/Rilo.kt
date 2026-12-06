package com.inndevs.reset.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rotate
import androidx.compose.ui.graphics.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.inndevs.reset.domain.Celebration
import com.inndevs.reset.domain.CompanionCue
import com.inndevs.reset.domain.Milestone
import com.inndevs.reset.domain.RiloMood
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Colours of the companion. [face] fills the inside of the ring on a surface and is null on
 * the hero, where the backdrop shows through. The alpha of [track] and [cheek] is kept and
 * scaled by the pose.
 */
@Immutable
data class RiloPalette(val ring: Color, val track: Color, val face: Color?, val eyes: Color, val cheek: Color) {
    companion object {
        val Hero = RiloPalette(HeroMint, HeroMint.copy(alpha = 0.16f), null, HeroInk, HeroDawn)

        @Composable
        fun surface(): RiloPalette {
            val scheme = MaterialTheme.colorScheme
            val dark = scheme.surface.luminance() < 0.2f
            return RiloPalette(
                ring = scheme.primary,
                track = scheme.primary.copy(alpha = if (dark) 0.16f else 0.14f),
                face = scheme.primaryContainer,
                eyes = scheme.onPrimaryContainer,
                cheek = HeroDawn.copy(alpha = if (dark) 0.9f else 0.8f),
            )
        }
    }
}

enum class BubbleTail { TopEnd, Start, None }

/**
 * Rilo, the brand ring as a character. With [progress] the body is a progress ring that
 * starts at the tuft; without it the body is the open brand ring. A new non-null
 * [celebrateKey] plays the milestone celebration once: the smile becomes the brand check
 * and back. [quiet] drops every hop. [greet] hops twice on entry; [interactive] hops on a
 * tap and must stay off inside clickable containers.
 *
 * One canvas, drawn from state that is read in the draw phase only. Hidden from
 * accessibility and never mirrored. Give it a square size of at least 32 dp; below that
 * it is the static brand mark.
 */
@Composable
fun Rilo(
    mood: RiloMood,
    modifier: Modifier = Modifier,
    palette: RiloPalette = RiloPalette.Hero,
    progress: Float? = null,
    celebrateKey: Any? = null,
    quiet: Boolean = false,
    greet: Boolean = false,
    interactive: Boolean = false,
) {
    RiloFigure(mood, modifier, palette, progress, celebrateKey, quiet, greet, interactive, grounded = progress == null)
}

/**
 * The hero ring: Rilo with [fraction] as its body, or the brand ring when [fraction] is
 * null. [glyph] sits in a small badge at the bottom end. With the companion switched off
 * this is the plain progress ring with the glyph in its centre.
 */
@Composable
fun RiloRing(
    fraction: Float?,
    mood: RiloMood,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    celebrateKey: Any? = null,
    quiet: Boolean = false,
    glyph: (@Composable () -> Unit)? = null,
) {
    if (!LocalCompanion.current.enabled) {
        PlainRing(fraction ?: 1f, modifier, size, glyph)
        return
    }
    Box(modifier.size(size)) {
        RiloFigure(mood, Modifier.matchParentSize(), RiloPalette.Hero, fraction, celebrateKey, quiet, grounded = false)
        if (glyph != null) {
            // Centred on the lower end of the ring, which spans the middle 69 % of the box.
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = -size * 0.11f, y = -size * 0.11f).size(28.dp)
                    .background(HeroRidgeFar, CircleShape).border(1.5.dp, HeroSurface, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(16.dp), propagateMinConstraints = true) { glyph() } }
        }
    }
}

/** The ring from before the companion: it starts at the top and holds the glyph in its centre. */
@Composable
private fun PlainRing(fraction: Float, modifier: Modifier, size: Dp, glyph: (@Composable () -> Unit)?) {
    val shown = rememberRising(if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f))
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Spacer(
            Modifier.size(size * PLAIN_RING_SCALE).drawWithCache {
                val width = 8.dp.toPx()
                val track = Stroke(width)
                val arc = Stroke(width, cap = StrokeCap.Round)
                val topLeft = Offset(width / 2, width / 2)
                val diameter = Size(this.size.minDimension - width, this.size.minDimension - width)
                onDrawBehind {
                    drawArc(HeroMint.copy(alpha = 0.16f), 0f, 360f, false, topLeft, diameter, style = track)
                    if (shown.value > 0f) drawArc(HeroMint, -90f, shown.value * 360f, false, topLeft, diameter, style = arc)
                }
            },
        )
        if (glyph != null) Box(Modifier.size(34.dp), propagateMinConstraints = true) { glyph() }
    }
}

/**
 * What Rilo says. Real text, so screen readers read it. The tail points at Rilo above the
 * end ([BubbleTail.TopEnd], where the bubble fills the given width and sits at its end) or
 * beside the start ([BubbleTail.Start]). The greeting raises [maxLines], because it must never be cut.
 */
@Composable
fun RiloBubble(
    text: String,
    modifier: Modifier = Modifier,
    onHero: Boolean = true,
    tail: BubbleTail = BubbleTail.TopEnd,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    maxLines: Int = 3,
) {
    val reduce = LocalReduceMotion.current
    val enter = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(220)) }
    val rise = with(LocalDensity.current) { 6.dp.toPx() }
    val shape = remember(tail) { BubbleShape(tail) }
    // Under Rilo the bubble hugs the end of the width it is given, so its tail stays below Rilo however short the line is.
    val placed = if (tail == BubbleTail.TopEnd) modifier.fillMaxWidth().wrapContentWidth(Alignment.End) else modifier
    Row(
        placed
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * rise
            }
            .clip(shape)
            .background(if (onHero) HeroMint.copy(alpha = 0.13f) else MaterialTheme.colorScheme.secondaryContainer)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(
                start = if (tail == BubbleTail.Start) 12.dp + TAIL else 12.dp,
                top = if (tail == BubbleTail.TopEnd) 9.dp + TAIL else 9.dp,
                end = 12.dp,
                bottom = 9.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            text,
            color = if (onHero) HeroInk else MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private class BubbleShape(private val tail: BubbleTail) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { TAIL.toPx() }
        val tip = t / 4
        val rtl = layoutDirection == LayoutDirection.Rtl
        val body = when (tail) {
            BubbleTail.TopEnd -> Rect(0f, t, size.width, size.height)
            BubbleTail.Start -> if (rtl) Rect(0f, 0f, size.width - t, size.height) else Rect(t, 0f, size.width, size.height)
            BubbleTail.None -> Rect(0f, 0f, size.width, size.height)
        }
        val corner = CornerRadius(min(with(density) { 14.dp.toPx() }, min(body.width, body.height) / 2).coerceAtLeast(0f))
        if (tail == BubbleTail.None) return Outline.Rounded(RoundRect(body, corner))
        val pointer = Path()
        if (tail == BubbleTail.TopEnd) {
            val inset = min(with(density) { 40.dp.toPx() }, size.width / 2)
            val x = if (rtl) inset else size.width - inset
            pointer.moveTo(x - t, t + 1f)
            pointer.lineTo(x - tip, tip)
            pointer.quadraticTo(x, 0f, x + tip, tip)
            pointer.lineTo(x + t, t + 1f)
        } else {
            val y = min(with(density) { 22.dp.toPx() }, size.height / 2)
            val edge = if (rtl) size.width - t - 1f else t + 1f
            val out = if (rtl) 1f else -1f
            pointer.moveTo(edge, y - t)
            pointer.lineTo(edge + out * (t + 1f - tip), y - tip)
            pointer.quadraticTo(edge + out * (t + 1f), y, edge + out * (t + 1f - tip), y + tip)
            pointer.lineTo(edge, y + t)
        }
        pointer.close()
        // A union, because the two outlines wind in opposite directions and would otherwise cut a seam.
        return Outline.Generic(Path.combine(PathOperation.Union, Path().apply { addRoundRect(RoundRect(body, corner)) }, pointer))
    }
}

/**
 * What the shell knows about the companion: whether it is shown, the highest celebrated
 * milestone per session, and how to record a celebration that has played.
 */
@Immutable
class CompanionState(
    val enabled: Boolean = true,
    val celebrated: Map<UUID, Long> = emptyMap(),
    val markCelebrated: (sessionId: UUID, seconds: Long) -> Unit = { _, _ -> },
)

val LocalCompanion: ProvidableCompositionLocal<CompanionState> = compositionLocalOf { CompanionState() }

/**
 * One playing or played celebration. [key] goes to [Rilo], [RiloRing] and, unless [quiet], to
 * [ResetHero]. [cue] is the cue that started it.
 */
data class CelebrationRun(val key: Any, val quiet: Boolean, val milestone: Milestone, val cue: CompanionCue? = null)

/**
 * Latches the first [cue] that asks for a celebration: confirms it with a haptic and
 * records it as celebrated at once, so another screen, a rotation or leaving the app
 * midway cannot play it a second time. The run stays available afterwards and is replaced
 * by the next milestone. This also happens while the companion is switched off. A screen
 * that is not in front waits, so one on its way out cannot use up a celebration unseen.
 */
@Composable
fun rememberCelebration(cue: CompanionCue): CelebrationRun? {
    val companion = rememberUpdatedState(LocalCompanion.current)
    val haptics = LocalHapticFeedback.current
    var run by remember { mutableStateOf<CelebrationRun?>(null) }
    val session = cue.sessionId
    val milestone = cue.milestone
    val due = cue.celebration != Celebration.NONE
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val resumed = lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(session, milestone?.durationSeconds, due, resumed) {
        if (!due || session == null || milestone == null) return@LaunchedEffect
        // Read again here: navigating away lowers the state before the next composition sees it.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        val latched = run?.key as? CelebrationStamp
        if (latched != null && latched.sessionId == session && latched.seconds == milestone.durationSeconds) return@LaunchedEffect
        run = CelebrationRun(
            CelebrationStamp(session, milestone.durationSeconds, SystemClock.uptimeMillis()),
            quiet = cue.celebration == Celebration.QUIET,
            milestone = milestone,
            cue = cue,
        )
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        companion.value.markCelebrated(session, milestone.durationSeconds)
    }
    return run
}

/**
 * The cue to show: while [run] plays, the one that started it. Once a milestone is recorded
 * as celebrated the live cue may move on at once, and the proud face and its line should
 * last as long as the celebration does.
 */
@Composable
fun cueWhileCelebrating(run: CelebrationRun?, live: CompanionCue): CompanionCue {
    var over by remember { mutableStateOf<Any?>(null) }
    val key = run?.key
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        val left = if (key is CelebrationStamp) key.startedAt + CELEBRATION_MILLIS + 100L - SystemClock.uptimeMillis() else 0L
        if (left > 0) delay(left)
        over = key
    }
    return run?.cue?.takeIf { key != over } ?: live
}

private data class CelebrationStamp(val sessionId: UUID, val seconds: Long, val startedAt: Long)

/** False for a run that has already played, so a hero scrolled back into view does not repeat it. */
internal fun Any.isFreshCelebration(): Boolean =
    this !is CelebrationStamp || SystemClock.uptimeMillis() - startedAt < CELEBRATION_MILLIS

@Composable
private fun RiloFigure(
    mood: RiloMood,
    modifier: Modifier,
    palette: RiloPalette,
    progress: Float?,
    celebrateKey: Any?,
    quiet: Boolean,
    greet: Boolean = false,
    interactive: Boolean = false,
    grounded: Boolean,
) {
    val reduce = LocalReduceMotion.current
    val shadow = if (palette.face == null) Color.Black.copy(alpha = 0.22f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val target = progress?.let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
    val puppet = remember { RiloPuppet(mood) }
    val ring = remember { Animatable(target ?: 0f) }
    val party = remember { Animatable(0f) }
    val hop = remember { Animatable(1f) }
    val clock = rememberIdleClock(idleMotionAllowed())
    val scope = rememberCoroutineScope()

    LaunchedEffect(mood, reduce) {
        // A fresh animatable per change: retargeting and restarting the blend then land in the same frame.
        if (!puppet.aims(mood)) puppet.retarget(mood, Animatable(if (reduce) 1f else 0f))
        // Also finishes a blend that a change of the motion setting cut short.
        puppet.settle(reduce)
    }
    LaunchedEffect(target, reduce) {
        if (target == null) return@LaunchedEffect
        val change = target - ring.value
        when {
            reduce || abs(change) < RISING_STEP -> ring.snapTo(target)
            change > 0f -> ring.animateTo(target, tween(Motion.Settle, easing = Motion.SettleEasing))
            else -> {
                // Reaching a milestone empties the ring a moment before its celebration arrives; holding
                // the full ring until then lets the celebration start from it. Any other drop just snaps.
                delay(RING_DROP_HOLD_MILLIS)
                ring.snapTo(target)
            }
        }
    }
    LaunchedEffect(celebrateKey, reduce) {
        // A key that changes halfway must not leave the pose stuck between the face and the mark.
        party.snapTo(0f)
        if (celebrateKey == null || reduce || !celebrateKey.isFreshCelebration()) return@LaunchedEffect
        puppet.celebrateFrom = puppet.shownSweep
        puppet.fullCelebration = !quiet
        party.animateTo(CELEBRATION_MILLIS.toFloat(), tween(CELEBRATION_MILLIS.toInt(), easing = LinearEasing))
        party.snapTo(0f)
    }
    LaunchedEffect(Unit) {
        if (greet && !quiet && !reduce) {
            delay(GREETING_DELAY_MILLIS)
            puppet.setHop(lift = 0.06f, tuft = 0.03f, count = 2)
            hop.snapTo(0f)
            hop.animateTo(1f, tween(2 * Motion.Standard, easing = LinearEasing))
        }
    }
    val tap = if (interactive && !quiet && !reduce) {
        Modifier.pointerInput(Unit) {
            detectTapGestures {
                if (!hop.isRunning) scope.launch {
                    puppet.setHop(lift = 0.05f, tuft = 0.02f, count = 1)
                    hop.snapTo(0f)
                    hop.animateTo(1f, tween(260, easing = LinearEasing))
                }
            }
        }
    } else Modifier
    Spacer(
        modifier.defaultMinSize(56.dp, 56.dp).clearAndSetSemantics {}.then(tap).graphicsLayer().drawBehind {
            puppet.draw(
                scope = this,
                palette = palette,
                shadow = if (grounded) shadow else Color.Unspecified,
                ring = if (target == null) -1f else ring.value,
                party = party.value,
                hop = hop.value,
                seconds = clock.longValue / 1e9f,
            )
        },
    )
}

/**
 * Everything Rilo needs between frames, kept out of the snapshot system: the pose being
 * left, the pose aimed for, and reused drawing objects. All geometry is in a unit square
 * with the origin at the top left; angles are clockwise from three o'clock.
 */
private class RiloPuppet(mood: RiloMood) {
    private var aim = mood
    private val from = mood.pose().copyOf()
    private var to = mood.pose()
    private val pose = FloatArray(POSE_SIZE)
    private var blend: Animatable<Float, AnimationVector1D> by mutableStateOf(Animatable(1f))
    private var breathPeriod = mood.breathSeconds()
    private var breathPhase = 0f
    private var lastSeconds = 0f
    private var hopLift = 0f
    private var hopTuft = 0f
    private var hopCount = 1
    private val mouth = Path()
    private val paint = Paint().apply {
        isAntiAlias = true
        strokeCap = StrokeCap.Round
        strokeJoin = StrokeJoin.Round
    }

    /** The ring sweep drawn last, and the sweep a celebration starts from. */
    var shownSweep = BRAND_SWEEP
    var celebrateFrom = BRAND_SWEEP
    var fullCelebration = false

    fun aims(mood: RiloMood) = aim == mood

    fun retarget(mood: RiloMood, next: Animatable<Float, AnimationVector1D>) {
        val t = blend.value
        for (i in 0 until POSE_SIZE) from[i] += (to[i] - from[i]) * t
        aim = mood
        to = mood.pose()
        breathPeriod = mood.breathSeconds()
        blend = next
    }

    /** Runs the blend toward the aimed pose to its end. */
    suspend fun settle(snap: Boolean) {
        val current = blend
        if (snap) current.snapTo(1f)
        else if (current.isRunning || current.value != 1f) current.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 180f))
    }

    fun setHop(lift: Float, tuft: Float, count: Int) {
        hopLift = lift
        hopTuft = tuft
        hopCount = count
    }

    /** [ring] is the progress from 0 to 1, or negative for the brand ring. [party] is the celebration time in milliseconds, 0 when none plays. */
    fun draw(scope: DrawScope, palette: RiloPalette, shadow: Color, ring: Float, party: Float, hop: Float, seconds: Float) {
        val side = min(scope.size.width, scope.size.height)
        if (side <= 0f) return
        val dp = side / scope.density
        val mark = dp < MARK_ONLY_BELOW_DP
        val progressMode = ring >= 0f && !mark
        val time = if (mark) 0f else party
        val celebrating = time > 0f

        val closing = ramp(time, if (fullCelebration) 120f else 0f, 520f)
        val marking = ramp(time, 520f, 900f)
        val settling = ramp(time, 1300f, 1800f)
        val check = if (mark) 1f else if (celebrating) marking - settling else 0f
        val alive = 1f - check

        val t = blend.value
        for (i in 0 until POSE_SIZE) {
            val mood = from[i] + (to[i] - from[i]) * t
            pose[i] = mood + (MarkPose[i] - mood) * check
        }

        breathPhase = (breathPhase + (seconds - lastSeconds).coerceIn(0f, 0.25f) / breathPeriod) % 1f
        lastSeconds = seconds
        val breath = (0.5f - 0.5f * cos(TAU * breathPhase)) * alive

        var lift = 0f
        var squash = 1f
        var tuftLift = pose[TUFT_LIFT]
        if (hop < 1f) {
            val v = (hop * hopCount) % 1f
            val arc = 4f * v * (1f - v)
            lift += hopLift * arc
            tuftLift += hopTuft * arc
            squash *= 1f + 0.035f * sin(TAU * v)
        }
        if (celebrating && fullCelebration) {
            squash *= when {
                time < 120f -> lerp(1f, 0.92f, ramp(time, 0f, 120f))
                time < 260f -> lerp(0.92f, 1.04f, ramp(time, 120f, 260f))
                time < 520f -> lerp(1.04f, 1f, ramp(time, 260f, 520f))
                time < 680f -> 1f - 0.04f * sin(PI.toFloat() * (time - 520f) / 160f)
                else -> 1f
            }
            if (time > 120f && time < 520f) {
                val v = (time - 120f) / 400f
                lift += 0.08f * 4f * v * (1f - v)
            }
        }

        val base = if (progressMode) 360f * ring else BRAND_SWEEP
        val sweep = when {
            !celebrating -> base
            time < 520f -> lerp(celebrateFrom, 360f, closing)
            time < 1300f -> lerp(360f, BRAND_SWEEP, marking)
            else -> lerp(BRAND_SWEEP, base, settling)
        }
        shownSweep = sweep

        scope.drawIntoCanvas { canvas ->
            canvas.save()
            canvas.translate((scope.size.width - side) / 2, (scope.size.height - side) / 2)
            canvas.scale(side, side)

            if (shadow != Color.Unspecified && dp >= SHADOW_FROM_DP) {
                val shrink = (1f - 3.5f * lift).coerceAtLeast(0f)
                paint.fill(shadow, shrink)
                canvas.drawOval(0.5f - 0.17f * shrink, 0.930f - 0.022f, 0.5f + 0.17f * shrink, 0.930f + 0.022f, paint)
            }

            canvas.save()
            canvas.translate(0f, -lift)
            canvas.scale((1f + (1f - squash) * 0.7f) * (1f - 0.010f * breath), squash * (1f + 0.025f * breath), 0.5f, GROUND)

            if (celebrating && fullCelebration && time > 900f && time < 1300f) {
                val grow = (time - 900f) / 400f
                paint.stroke(palette.ring, 0.05f, 0.35f * (1f - grow))
                canvas.drawCircle(Center, RADIUS * (1f + 0.3f * grow), paint)
            }
            if (progressMode && alive > 0.01f) {
                paint.stroke(palette.track, RING_STROKE, alive)
                canvas.drawCircle(Center, RADIUS, paint)
            }
            paint.stroke(palette.ring, RING_STROKE)
            if (sweep >= 359.5f) canvas.drawCircle(Center, RADIUS, paint)
            else if (sweep >= 0.5f) canvas.drawArc(0.5f - RADIUS, 0.5f - RADIUS, 0.5f + RADIUS, 0.5f + RADIUS, BRAND_START, sweep, false, paint)
            val gap = 360f - sweep
            val tuft = TUFT_SWEEP * ((gap - 30f) / 16f).coerceIn(0f, 1f)
            if (tuft >= 0.5f) {
                val sway = 3f * sin(TAU * seconds / 5.3f) * alive
                val middle = BRAND_START - min(gap / 2, TUFT_FROM_START) + pose[TUFT_ANGLE] + sway
                val r = RADIUS + tuftLift
                canvas.drawArc(0.5f - r, 0.5f - r, 0.5f + r, 0.5f + r, middle - tuft / 2, tuft, false, paint)
            }

            val face = palette.face
            if (face != null && !mark) {
                paint.fill(face)
                canvas.drawCircle(Center, FACE_RADIUS, paint)
            }

            canvas.save()
            canvas.rotate(pose[TILT], 0.5f, 0.5f)
            val cheeks = pose[CHEEKS].coerceIn(0f, 1f)
            if (dp >= CHEEKS_FROM_DP && cheeks > 0.01f) {
                paint.fill(palette.cheek, cheeks)
                canvas.drawOval(0.5f - CHEEK_DX - CHEEK_RX, CHEEK_Y - CHEEK_RY, 0.5f - CHEEK_DX + CHEEK_RX, CHEEK_Y + CHEEK_RY, paint)
                canvas.drawOval(0.5f + CHEEK_DX - CHEEK_RX, CHEEK_Y - CHEEK_RY, 0.5f + CHEEK_DX + CHEEK_RX, CHEEK_Y + CHEEK_RY, paint)
            }
            val shape = pose[EYE_SHAPE].coerceIn(-1f, 1f)
            val visible = pose[EYE_ALPHA].coerceIn(0f, 1f)
            val open = (1f - abs(shape)) * visible
            val gazeX = pose[GAZE_X] + 0.012f * drift(seconds) * alive
            val eyeY = EYE_Y + pose[GAZE_Y]
            if (open > 0.01f) {
                // Arc eyes never blink, so the blink fades out as the eyes change shape.
                val lid = lerp(1f, blink(seconds), (1f - abs(shape) * 8f).coerceIn(0f, 1f) * alive)
                val half = max(EYE_MIN, EYE_HEIGHT * pose[EYE_OPEN] * lid) / 2
                val round = min(EYE_WIDTH / 2, half)
                paint.fill(palette.eyes, open)
                val left = 0.5f - EYE_DX + gazeX - EYE_WIDTH / 2
                val right = 0.5f + EYE_DX + gazeX - EYE_WIDTH / 2
                canvas.drawRoundRect(left, eyeY - half, left + EYE_WIDTH, eyeY + half, round, round, paint)
                canvas.drawRoundRect(right, eyeY - half, right + EYE_WIDTH, eyeY + half, round, round, paint)
            }
            val smiling = max(shape, 0f) * visible
            val sleeping = max(-shape, 0f) * visible
            if (smiling > 0.01f) arcEyes(canvas, palette.eyes, smiling, gazeX, eyeY, 200f)
            if (sleeping > 0.01f) arcEyes(canvas, palette.eyes, sleeping, gazeX, eyeY, 20f)

            val k = pose[SHARPNESS]
            mouth.rewind()
            mouth.moveTo(pose[MOUTH], pose[MOUTH + 1])
            mouth.lineTo(lerp(pose[MOUTH + 2], pose[MOUTH], k), lerp(pose[MOUTH + 3], pose[MOUTH + 1], k))
            mouth.quadraticTo(
                pose[MOUTH + 2], pose[MOUTH + 3],
                lerp(pose[MOUTH + 2], pose[MOUTH + 4], k), lerp(pose[MOUTH + 3], pose[MOUTH + 5], k),
            )
            mouth.lineTo(pose[MOUTH + 4], pose[MOUTH + 5])
            paint.stroke(palette.ring, pose[MOUTH_STROKE])
            canvas.drawPath(mouth, paint)

            canvas.restore()
            canvas.restore()
            canvas.restore()
        }
    }

    private fun arcEyes(canvas: Canvas, color: Color, alpha: Float, gazeX: Float, eyeY: Float, start: Float) {
        paint.stroke(color, ARC_EYE_STROKE, alpha)
        val y = eyeY + ARC_EYE_DROP
        val left = 0.5f - EYE_DX + gazeX
        val right = 0.5f + EYE_DX + gazeX
        canvas.drawArc(left - ARC_EYE_RADIUS, y - ARC_EYE_RADIUS, left + ARC_EYE_RADIUS, y + ARC_EYE_RADIUS, start, 140f, false, paint)
        canvas.drawArc(right - ARC_EYE_RADIUS, y - ARC_EYE_RADIUS, right + ARC_EYE_RADIUS, y + ARC_EYE_RADIUS, start, 140f, false, paint)
    }
}

private fun Paint.fill(color: Color, alpha: Float = 1f) {
    style = PaintingStyle.Fill
    this.color = color
    this.alpha = (color.alpha * alpha).coerceIn(0f, 1f)
}

private fun Paint.stroke(color: Color, width: Float, alpha: Float = 1f) {
    style = PaintingStyle.Stroke
    strokeWidth = width
    this.color = color
    this.alpha = (color.alpha * alpha).coerceIn(0f, 1f)
}

private fun lerp(from: Float, to: Float, t: Float) = from + (to - from) * t

/** Smoothstep of [value] between [from] and [to]. */
private fun ramp(value: Float, from: Float, to: Float): Float {
    val x = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Eye openness from 1 to 0.1: a 9.4 s cycle with one blink and one double blink. */
private fun blink(seconds: Float): Float {
    val t = seconds % 9.4f
    return min(blinkAt(t - 3.1f), min(blinkAt(t - 7.2f), blinkAt(t - 7.46f)))
}

private fun blinkAt(since: Float): Float = when {
    since < 0f || since >= 0.22f -> 1f
    since < 0.07f -> 1f - 0.9f * since / 0.07f
    since < 0.11f -> 0.1f
    else -> 0.1f + 0.9f * (since - 0.11f) / 0.11f
}

/** Sideways glance from -1 to 1: a 12 s cycle that looks one way at 5 s and the other at 10 s. */
private fun drift(seconds: Float): Float {
    val t = seconds % 12f
    return glance(t - 5f) - glance(t - 10f)
}

private fun glance(since: Float): Float = when {
    since <= 0f || since >= 1.6f -> 0f
    since < 0.2f -> ramp(since, 0f, 0.2f)
    since < 1.4f -> 1f
    else -> 1f - ramp(since, 1.4f, 1.6f)
}

private fun pose(
    eyeOpen: Float, eyeShape: Float, gazeX: Float, gazeY: Float,
    x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float,
    sharpness: Float, stroke: Float, tuftLift: Float, tuftAngle: Float, tilt: Float, cheeks: Float, eyeAlpha: Float = 1f,
) = floatArrayOf(eyeOpen, eyeShape, gazeX, gazeY, x0, y0, x1, y1, x2, y2, sharpness, stroke, tuftLift, tuftAngle, tilt, cheeks, eyeAlpha)

private const val EYE_OPEN = 0
private const val EYE_SHAPE = 1
private const val GAZE_X = 2
private const val GAZE_Y = 3
private const val MOUTH = 4
private const val SHARPNESS = 10
private const val MOUTH_STROKE = 11
private const val TUFT_LIFT = 12
private const val TUFT_ANGLE = 13
private const val TILT = 14
private const val CHEEKS = 15
private const val EYE_ALPHA = 16
private const val POSE_SIZE = 17

private val CalmPose = pose(1f, 0f, 0f, 0f, 0.44f, 0.585f, 0.50f, 0.630f, 0.56f, 0.585f, 1f, 0.034f, 0f, 0f, 0f, 0.55f)
private val EagerPose = pose(1.12f, 0f, -0.02f, -0.015f, 0.455f, 0.595f, 0.50f, 0.622f, 0.545f, 0.595f, 1f, 0.034f, 0.03f, 0f, -5f, 0.62f)
private val ProudPose = pose(1f, 1f, 0f, 0f, 0.43f, 0.575f, 0.50f, 0.665f, 0.57f, 0.575f, 1f, 0.040f, 0.03f, 0f, 0f, 1f)
private val TenderPose = pose(0.85f, 0f, 0f, 0.01f, 0.45f, 0.59f, 0.50f, 0.622f, 0.55f, 0.59f, 1f, 0.034f, 0f, -4f, 6f, 0.85f)
private val SleepyPose = pose(1f, -1f, 0f, 0f, 0.47f, 0.605f, 0.50f, 0.617f, 0.53f, 0.605f, 1f, 0.030f, 0f, -8f, 0f, 0.42f)

/** The app icon: no eyes, and the mouth drawn as the brand check. A pose of the renderer, not a mood. */
private val MarkPose = pose(1f, 0f, 0f, 0f, 0.387f, 0.500f, 0.463f, 0.577f, 0.622f, 0.415f, 0.08f, 0.083f, 0f, 0f, 0f, 0f, eyeAlpha = 0f)

private fun RiloMood.pose(): FloatArray = when (this) {
    RiloMood.CALM -> CalmPose
    RiloMood.EAGER -> EagerPose
    RiloMood.PROUD -> ProudPose
    RiloMood.TENDER -> TenderPose
    RiloMood.SLEEPY -> SleepyPose
}

private fun RiloMood.breathSeconds(): Float = when (this) {
    RiloMood.TENDER, RiloMood.SLEEPY -> 6.0f
    else -> 4.4f
}

// The brand mark scaled to a ring radius of 0.30, see brand/reset-mark.svg.
private const val RADIUS = 0.30f
private const val RING_STROKE = 0.090f
private const val BRAND_START = 255f
private const val BRAND_SWEEP = 291f
private const val TUFT_SWEEP = 14f
private const val TUFT_FROM_START = 34.5f
private const val GROUND = 0.845f
private const val FACE_RADIUS = 0.258f
private const val EYE_DX = 0.092f
private const val EYE_Y = 0.47f
private const val EYE_WIDTH = 0.058f
private const val EYE_HEIGHT = 0.094f
private const val EYE_MIN = 0.012f
private const val ARC_EYE_RADIUS = 0.040f
private const val ARC_EYE_STROKE = 0.032f
private const val ARC_EYE_DROP = 0.012f
private const val CHEEK_DX = 0.172f
private const val CHEEK_Y = 0.562f
private const val CHEEK_RX = 0.040f
private const val CHEEK_RY = 0.027f
private val Center = Offset(0.5f, 0.5f)

private const val MARK_ONLY_BELOW_DP = 32f
private const val CHEEKS_FROM_DP = 56f
private const val SHADOW_FROM_DP = 72f
private const val PLAIN_RING_SCALE = 92f / 104f
private const val CELEBRATION_MILLIS = 1800L
private const val RING_DROP_HOLD_MILLIS = 150L
private const val GREETING_DELAY_MILLIS = 350L
private const val TAU = (2 * PI).toFloat()
private val TAIL = 8.dp
