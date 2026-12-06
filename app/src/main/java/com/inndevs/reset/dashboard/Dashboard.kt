package com.inndevs.reset.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.inndevs.reset.DisplaySettings
import com.inndevs.reset.R
import com.inndevs.reset.domain.Category
import com.inndevs.reset.domain.Celebration
import com.inndevs.reset.domain.CompanionCue
import com.inndevs.reset.domain.CueKind
import com.inndevs.reset.domain.Milestone
import com.inndevs.reset.domain.RecoveryStage
import com.inndevs.reset.domain.RiloMood
import com.inndevs.reset.domain.TrackerProgress
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.companionCue
import com.inndevs.reset.domain.dashboardCue
import com.inndevs.reset.domain.progress
import com.inndevs.reset.domain.recoveryProgress
import com.inndevs.reset.tracker.Glyph
import com.inndevs.reset.tracker.TrackerGlyph
import com.inndevs.reset.tracker.areaColor
import com.inndevs.reset.tracker.areaSymbol
import com.inndevs.reset.tracker.categoryIcon
import com.inndevs.reset.tracker.categoryLabel
import com.inndevs.reset.tracker.compactTrackerDuration
import com.inndevs.reset.tracker.companionText
import com.inndevs.reset.tracker.milestoneLabel
import com.inndevs.reset.tracker.recoveryTitle
import com.inndevs.reset.tracker.timeLeft
import com.inndevs.reset.tracker.trackerAccent
import com.inndevs.reset.tracker.trackerPalette
import com.inndevs.reset.ui.BubbleTail
import com.inndevs.reset.ui.HeroMint
import com.inndevs.reset.ui.HeroMuted
import com.inndevs.reset.ui.HeroScene
import com.inndevs.reset.ui.LocalCompanion
import com.inndevs.reset.ui.ResetHero
import com.inndevs.reset.ui.ResetProgressBar
import com.inndevs.reset.ui.Rilo
import com.inndevs.reset.ui.RiloBubble
import com.inndevs.reset.ui.RiloRing
import com.inndevs.reset.ui.appLocale
import com.inndevs.reset.ui.compactElapsed
import com.inndevs.reset.ui.cueWhileCelebrating
import com.inndevs.reset.ui.elapsedLabel
import com.inndevs.reset.ui.rememberCelebration
import java.text.NumberFormat
import java.time.Instant
import java.util.Currency
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.launch

/**
 * [now] may tick every second. The screen below follows it only when something it shows can
 * change, so an idle dashboard recomposes once a minute.
 */
@Composable
fun Dashboard(
    records: List<TrackerRecord>,
    now: Instant,
    settings: DisplaySettings,
    onOpen: (UUID) -> Unit,
    onReorder: (List<UUID>) -> Unit,
    onAddCategory: (Category) -> Unit,
    modifier: Modifier = Modifier,
    onFabExpanded: (Boolean) -> Unit = {},
    celebrate: Boolean = true,
) {
    // The same instance while the content is equal, so the body below can be skipped.
    val held = remember(records) { records }
    val pulse = remember(held) { Pulse(held) }
    val second = now.epochSecond
    val live = settings.seconds || pulse.near(second)
    val clock = remember(held, live, if (live) second else pulse.minutes(second)) { now }
    DashboardBody(
        held, clock, settings,
        rememberLatest(onOpen), rememberLatest(onReorder), rememberLatest(onAddCategory), rememberLatest(onFabExpanded),
        modifier, celebrate,
    )
}

@Composable
private fun <T> rememberLatest(callback: (T) -> Unit): (T) -> Unit {
    val latest by rememberUpdatedState(callback)
    return remember { { latest(it) } }
}

/**
 * When the dashboard has to look at the clock again: at each tracker's own minute, and every
 * second during the minute before a milestone or a scheduled start.
 */
private class Pulse(records: List<TrackerRecord>) {
    private val starts = records.mapNotNull { it.activeSession?.startedAt?.epochSecond }.toLongArray()
    private val edges = records.flatMap { record ->
        val start = record.activeSession?.startedAt?.epochSecond ?: return@flatMap emptyList()
        record.milestones.map { start + it.durationSeconds } + start
    }.toLongArray()

    fun near(second: Long): Boolean {
        for (edge in edges) if (edge - second in 0L..60L) return true
        return false
    }

    fun minutes(second: Long): Long {
        var sum = 0L
        for (start in starts) sum += Math.floorDiv(second - start, 60L)
        return sum
    }
}

private data class NextUp(
    val record: TrackerRecord,
    val milestone: Milestone,
    val remainingSeconds: Long,
    val fraction: Float,
)

/** Everything the dashboard derives from the records at one moment. */
private class Board(records: List<TrackerRecord>, now: Instant, celebrated: Map<UUID, Long>) {
    val byId = records.associateBy { it.tracker.id }
    val progress = records.associate { it.tracker.id to it.progress(now) }
    val reached = records.sumOf { record ->
        val elapsed = progress.getValue(record.tracker.id).elapsedSeconds
        record.milestones.count { it.durationSeconds <= elapsed }
    }
    val nextUp = records.mapNotNull { record ->
        val own = progress.getValue(record.tracker.id)
        own.nextMilestone?.let { NextUp(record, it, own.remainingSeconds(it.durationSeconds), own.milestoneFraction) }
    }.minByOrNull { it.remainingSeconds }
    val cue = dashboardCue(records, now, celebrated = celebrated)

    /** Trackers with a milestone that has not been celebrated yet. */
    val pending = records.mapNotNullTo(HashSet<UUID>()) { record ->
        val session = record.activeSession ?: return@mapNotNullTo null
        val own = record.companionCue(now, celebratedSeconds = celebrated[session.id] ?: 0)
        record.tracker.id.takeIf { own.celebration != Celebration.NONE }
    }
    val seed = (nextUp?.record ?: records.firstOrNull())?.tracker?.id.hashCode()
}

/** In steps of 1/400, so a fraction that creeps every second moves a ring or bar only when that can show. */
private fun Float.stepped(): Float =
    if (isNaN() || this <= 0f || this >= 1f) this else (ceil(this * 400f) / 400f).coerceAtMost(0.9975f)

@Composable
private fun DashboardBody(
    records: List<TrackerRecord>,
    now: Instant,
    settings: DisplaySettings,
    onOpen: (UUID) -> Unit,
    onReorder: (List<UUID>) -> Unit,
    onAddCategory: (Category) -> Unit,
    onFabExpanded: (Boolean) -> Unit,
    modifier: Modifier,
    celebrate: Boolean,
) {
    val celebrated = LocalCompanion.current.celebrated
    val board = remember(records, now, celebrated) { Board(records, now, celebrated) }
    val ids = remember(records) { records.map { it.tracker.id } }
    var order by remember(ids) { mutableStateOf(ids) }
    val listState = rememberLazyListState()
    var dragged by remember { mutableStateOf<UUID?>(null) }
    var dropping by remember { mutableStateOf<UUID?>(null) }
    var dragCenter by remember { mutableFloatStateOf(0f) }
    val settle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val fontScale = LocalDensity.current.fontScale
    val cardShape = if (settings.compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large
    val description = stringResource(R.string.reorder_trackers)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)

    val fabExpanded by remember(listState) {
        derivedStateOf { !listState.canScrollBackward || listState.lastScrolledBackward }
    }
    LaunchedEffect(fabExpanded) { onFabExpanded(fabExpanded) }

    fun move(id: UUID, index: Int) {
        if (index !in order.indices || order[index] == id) return
        // The list would otherwise follow the key of its first visible card: when that card moves, the content
        // jumps and the next card slides under the finger. Pinned to the position, it stays where it is.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        order = order.toMutableList().apply { remove(id); add(index, id) }
    }

    fun alignDrag(id: UUID) {
        if (id !in order) return
        val destination = listState.layoutInfo.visibleItemsInfo
            .filter { it.key in order }
            .minByOrNull { abs(it.offset + it.size / 2f - dragCenter) }
        val index = order.indexOf(destination?.key as? UUID)
        if (index >= 0) move(id, index)
    }

    /** How far the finger has carried a card from the slot the list gives it. */
    fun carried(id: UUID): Float = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
        ?.let { dragCenter - (it.offset + it.size / 2f) } ?: 0f

    LaunchedEffect(dragged) {
        val id = dragged ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val info = listState.layoutInfo
            val edge = 110f
            val top = info.visibleItemsInfo.firstOrNull()?.takeIf { it.index == 0 }?.let { it.offset + it.size }
            val scrollStart = maxOf(info.viewportStartOffset.toFloat(), top?.toFloat() ?: 0f)
            val delta = when {
                dragCenter < scrollStart + edge && listState.canScrollBackward -> -12f
                dragCenter > info.viewportEndOffset - edge && listState.canScrollForward -> 12f
                else -> 0f
            }
            if (delta != 0f) {
                listState.dispatchRawDelta(delta)
                alignDrag(id)
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // Large text or a narrow screen: the hero and the first-run tiles give each text the full width.
        val stacked = fontScale > 1.3f || minOf(maxWidth, ContentWidth) / fontScale < 340.dp
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = ContentWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (records.isEmpty()) {
                item(key = "summary") { FirstRunHero(board.cue, stacked) }
                item(key = "categories") { CategoryGrid(if (stacked) 1 else 2, onAddCategory) }
                item(key = "private") { PrivateNote() }
            } else {
                item(key = "summary") { DashboardSummary(board, settings.compact, stacked, celebrate, onOpen) }
                item(key = "heading") {
                    Text(
                        stringResource(R.string.your_trackers),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 10.dp, bottom = 1.dp).semantics { heading() },
                    )
                }
            }
            itemsIndexed(order, key = { _, id -> id }) { index, id ->
                val record = board.byId[id] ?: return@itemsIndexed
                // A card that leaves the list while it is carried, or a list that changes under it, ends the drag.
                DisposableEffect(id, ids) {
                    onDispose {
                        if (dragged == id) {
                            dragged = null
                            order = ids
                        }
                    }
                }
                val handle = if (order.size > 1) {
                    Modifier
                        .semantics {
                            contentDescription = description
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(up) {
                                    move(id, index - 1)
                                    onReorder(order)
                                    true
                                })
                                if (index < order.lastIndex) add(CustomAccessibilityAction(down) {
                                    move(id, index + 1)
                                    onReorder(order)
                                    true
                                })
                            }
                        }
                        .pointerInput(id, ids) {
                            // The handle is a target of its own, so a drag that starts on it reorders instead of scrolling.
                            detectDragGestures(
                                onDragStart = {
                                    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                                    if (item != null) {
                                        dragCenter = item.offset + item.size / 2f
                                        dropping = null
                                        dragged = id
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDragEnd = {
                                    if (dragged == id) {
                                        if (order != ids) onReorder(order)
                                        val rest = carried(id)
                                        scope.launch {
                                            // The card glides from where it was let go into its slot.
                                            settle.snapTo(rest)
                                            dropping = id
                                            dragged = null
                                            settle.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                            dropping = null
                                        }
                                    }
                                },
                                onDragCancel = {
                                    dragged = null
                                    order = ids
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    if (dragged == id) {
                                        dragCenter += amount.y
                                        alignDrag(id)
                                    }
                                },
                            )
                        }
                } else null
                val lift by animateFloatAsState(if (dragged == id) 1f else 0f, label = "lift")
                TrackerCard(
                    record = record,
                    progress = board.progress.getValue(id),
                    settings = settings,
                    pending = id in board.pending,
                    onOpen = { onOpen(id) },
                    dragHandle = handle,
                    // Only the cards that make room slide; the carried one follows the finger.
                    modifier = (if (dragged == id || dropping == id) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer {
                            translationY = when (id) {
                                dragged -> carried(id)
                                dropping -> settle.value
                                else -> 0f
                            }
                            scaleX = 1f + 0.02f * lift
                            scaleY = scaleX
                            shadowElevation = 8.dp.toPx() * lift
                            shape = cardShape
                        },
                )
            }
        }
    }
}

@Composable
private fun DashboardSummary(board: Board, compact: Boolean, stacked: Boolean, celebrate: Boolean, onOpen: (UUID) -> Unit) {
    val companion = LocalCompanion.current
    val nextUp = board.nextUp
    val run = rememberCelebration(if (celebrate) board.cue else board.cue.copy(celebration = Celebration.NONE))
    val cue = cueWhileCelebrating(run, board.cue)
    val ringSize = if (stacked) 80.dp else 104.dp
    val fraction = nextUp?.fraction?.stepped()
    val reached = board.reached.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.reached_milestone_count, it, it) }
    val glyph: (@Composable () -> Unit)? = when {
        nextUp != null -> {
            { TrackerGlyph(nextUp.record.tracker.icon, nextUp.record.tracker.category, tint = HeroMint) }
        }
        !companion.enabled -> {
            { Image(painterResource(R.drawable.reset_icon), null) }
        }
        else -> null
    }
    val ring: @Composable () -> Unit = {
        RiloRing(fraction, cue.mood, size = ringSize, celebrateKey = run?.key, quiet = run?.quiet == true, glyph = glyph)
    }
    ResetHero(
        onClick = nextUp?.let { { onOpen(it.record.tracker.id) } },
        scene = HeroScene(
            light = fraction?.let { 0.12f + 0.88f * it } ?: 1f,
            seed = board.seed,
            glowFromEnd = HeroPadding + ringSize / 2,
        ),
        burstKey = run?.takeUnless { it.quiet }?.key,
    ) {
        Column(Modifier.padding(HeroPadding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (stacked) {
                // Large text gets the full width; the ring moves below it.
                HeroText(nextUp, lines = 3)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.weight(1f)) { if (reached != null) HeroPill(reached) }
                    ring()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HeroText(nextUp, lines = 2)
                        if (reached != null) HeroPill(reached)
                    }
                    ring()
                }
            }
            val line = if (compact || !companion.enabled) null else companionText(cue)
            if (line != null) key(cue.kind, cue.trackerId) {
                // A line about another tracker than the one in the headline shows whose it is and leads there.
                // The night and steady lines are about no tracker in particular, so they carry no glyph.
                val other = cue.trackerId
                    ?.takeIf { cue.kind < CueKind.NIGHT && it != nextUp?.record?.tracker?.id }
                    ?.let(board.byId::get)?.tracker
                if (other == null) RiloBubble(line)
                else {
                    // Spoken with the tracker's name in front: the glyph alone says nothing to a screen reader.
                    val spoken = other.name + ". " + (companionText(cue, spoken = true) ?: line)
                    RiloBubble(
                        line,
                        Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken },
                        onClick = { onOpen(other.id) },
                        leading = { TrackerGlyph(other.icon, other.category, Modifier.size(14.dp), HeroMint) },
                    )
                }
            }
        }
    }
}

/** The countdown to the milestone that is due first leads; without one the hero rests. */
@Composable
private fun HeroText(nextUp: NextUp?, lines: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (nextUp != null) {
            val remaining = nextUp.remainingSeconds.coerceAtLeast(0)
            val spoken = stringResource(R.string.time_left, elapsedLabel(remaining, showSeconds = remaining < 60))
            Text(
                stringResource(R.string.next_up).uppercase(appLocale()),
                color = HeroMint,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.2.sp,
            )
            Text(
                timeLeft(remaining),
                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.semantics {
                    heading()
                    contentDescription = spoken
                },
                // The one number the hero is there for shrinks before it loses its minutes.
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 32.sp, stepSize = 2.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.recovery_stage_label, milestoneLabel(nextUp.milestone), nextUp.record.tracker.name),
                color = HeroMuted,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                stringResource(R.string.dashboard_heading),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.all_milestones_done), color = HeroMuted, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun HeroPill(label: String) {
    Text(
        label,
        modifier = Modifier.background(HeroMint.copy(alpha = 0.13f), MaterialTheme.shapes.small)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        color = HeroMint,
        style = MaterialTheme.typography.labelLarge,
    )
}

/** Before the first tracker: Rilo says hello and the question leads into the category tiles below. */
@Composable
private fun FirstRunHero(cue: CompanionCue, stacked: Boolean) {
    val enabled = LocalCompanion.current.enabled
    val hello = companionText(cue)
    val title: @Composable () -> Unit = {
        Text(
            stringResource(R.string.first_run_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
    }
    ResetHero(scene = HeroScene(light = 0.12f, seed = 0, horizon = 0.72f)) {
        Column(Modifier.padding(HeroPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                !enabled -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        title()
                        Text(stringResource(R.string.dashboard_first_steps), color = HeroMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                    RiloRing(0f, RiloMood.CALM, size = if (stacked) 80.dp else 104.dp) {
                        Image(painterResource(R.drawable.reset_icon), null)
                    }
                }
                stacked -> {
                    Rilo(RiloMood.CALM, Modifier.align(Alignment.End).size(80.dp), greet = true, interactive = true)
                    if (hello != null) RiloBubble(hello, maxLines = Int.MAX_VALUE)
                    title()
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Rilo(RiloMood.CALM, Modifier.size(96.dp), greet = true, interactive = true)
                        if (hello != null) RiloBubble(hello, Modifier.weight(1f, fill = false), tail = BubbleTail.Start, maxLines = Int.MAX_VALUE)
                    }
                    title()
                }
            }
        }
    }
}

@Composable
private fun CategoryGrid(columns: Int, onAddCategory: (Category) -> Unit) {
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Category.entries.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { category ->
                    CategoryTile(category, { onAddCategory(category) }, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(category: Category, onClick: () -> Unit, modifier: Modifier) {
    val accent = trackerAccent(trackerPalette[category.ordinal])
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(36.dp).background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(categoryIcon(category), Modifier.size(20.dp), accent)
            }
            Text(
                categoryLabel(category),
                // Never cut: the row grows with its longest name. A word is split only when it is too long for a line.
                style = MaterialTheme.typography.titleSmall.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Simple),
            )
        }
    }
}

@Composable
private fun PrivateNote() {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Text(
            stringResource(R.string.first_run_private),
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // Start-aligned: a line that wraps takes the full width, and centred text would then drift away from the lock.
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun TrackerCard(
    record: TrackerRecord,
    progress: TrackerProgress,
    settings: DisplaySettings,
    pending: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier,
    dragHandle: Modifier?,
) {
    val tracker = record.tracker
    val category = categoryLabel(tracker.category)
    val accent = trackerAccent(tracker.color)
    val locale = appLocale()
    val shape = if (settings.compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large
    val gap = if (settings.compact) 7.dp else 13.dp
    Surface(
        onClick = onOpen,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 17.dp, vertical = if (settings.compact) 11.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(
                    Modifier.size(44.dp).background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackerGlyph(tracker.icon, tracker.category, tint = accent)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            tracker.name,
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // A milestone is waiting to be celebrated inside.
                        if (pending) Box(Modifier.size(8.dp).background(accent, CircleShape))
                    }
                    if (tracker.name != category) {
                        Text(category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (dragHandle != null) {
                    Box(dragHandle.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Menu, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
            val spokenTime = elapsedLabel(progress.elapsedSeconds, settings.seconds)
            Text(
                compactElapsed(progress.elapsedSeconds, settings.seconds),
                style = (if (settings.compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
                    .copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.semantics { contentDescription = spokenTime },
            )
            ResetProgressBar(progress.milestoneFraction.stepped(), accent, MaterialTheme.colorScheme.surfaceContainerHighest)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val next = progress.nextMilestone
                Text(
                    if (next == null) stringResource(R.string.all_milestones_done)
                    else stringResource(R.string.next_milestone_short, milestoneLabel(next)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                progress.targetFraction?.let {
                    val percentage = remember(locale) { NumberFormat.getPercentInstance(locale) }
                    Text(stringResource(R.string.goal_progress, percentage.format(it)), style = MaterialTheme.typography.labelMedium)
                }
            }
            val stage = remember(tracker.category, progress.elapsedSeconds) {
                recoveryProgress(tracker.category, progress.elapsedSeconds).latest
            }
            val estimates = settings.estimates &&
                (progress.savedMoney != null || progress.savedTime != null || progress.avoidedConsumption != null)
            if (stage != null || estimates) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (stage != null) StageChip(stage)
                    val money = progress.savedMoney
                    val currencyCode = tracker.currency
                    if (estimates && money != null && currencyCode != null) {
                        val currency = remember(locale, currencyCode) {
                            NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(currencyCode) }
                        }
                        EstimateChip(stringResource(R.string.money_saved_short, currency.format(money)))
                    }
                    if (estimates) progress.savedTime?.let {
                        EstimateChip(stringResource(R.string.time_saved_short, compactTrackerDuration(it.seconds)))
                    }
                    if (estimates) progress.avoidedConsumption?.let { consumption ->
                        val number = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 } }
                        EstimateChip(stringResource(R.string.consumption_avoided_short, number.format(consumption), tracker.consumptionUnit.orEmpty()))
                    }
                }
            }
        }
    }
}

/** The latest body, brain or mind stage this tracker has reached. */
@Composable
private fun StageChip(stage: RecoveryStage) {
    val color = areaColor(stage.area)
    Row(
        Modifier.background(color.copy(alpha = 0.12f), MaterialTheme.shapes.small).padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(areaSymbol(stage.area), Modifier.size(14.dp), color)
        Text(stringResource(recoveryTitle(stage)), style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun EstimateChip(label: String) {
    Text(
        label,
        modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

private val HeroPadding: Dp = 22.dp
private val ContentWidth: Dp = 780.dp
