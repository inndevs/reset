package com.schneidermayer.reset.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.schneidermayer.reset.DisplaySettings
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.RecoveryStage
import com.schneidermayer.reset.domain.TrackerProgress
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.progress
import com.schneidermayer.reset.domain.recoveryProgress
import com.schneidermayer.reset.tracker.Glyph
import com.schneidermayer.reset.tracker.TrackerGlyph
import com.schneidermayer.reset.tracker.areaColor
import com.schneidermayer.reset.tracker.areaSymbol
import com.schneidermayer.reset.tracker.categoryLabel
import com.schneidermayer.reset.tracker.compactTrackerDuration
import com.schneidermayer.reset.tracker.milestoneLabel
import com.schneidermayer.reset.tracker.recoveryTitle
import com.schneidermayer.reset.tracker.timeLeft
import com.schneidermayer.reset.tracker.trackerAccent
import com.schneidermayer.reset.ui.HeroMint
import com.schneidermayer.reset.ui.HeroMuted
import com.schneidermayer.reset.ui.HeroSurface
import com.schneidermayer.reset.ui.ResetHero
import com.schneidermayer.reset.ui.appLocale
import com.schneidermayer.reset.ui.compactElapsed
import com.schneidermayer.reset.ui.elapsedLabel
import java.text.NumberFormat
import java.time.Instant
import java.util.Currency
import java.util.UUID
import kotlin.math.abs

@Composable
fun Dashboard(
    records: List<TrackerRecord>,
    now: Instant,
    settings: DisplaySettings,
    onOpen: (UUID) -> Unit,
    onReorder: (List<UUID>) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids = records.map { it.tracker.id }
    var order by remember(ids) { mutableStateOf(ids) }
    val listState = rememberLazyListState()
    val byId = remember(records) { records.associateBy { it.tracker.id } }
    var dragged by remember { mutableStateOf<UUID?>(null) }
    var dragCenter by remember { mutableFloatStateOf(0f) }
    val progressById = records.associate { it.tracker.id to it.progress(now) }
    val reached = records.sumOf { record ->
        record.milestones.count { it.durationSeconds <= progressById.getValue(record.tracker.id).elapsedSeconds }
    }

    val nextUp = records.mapNotNull { record ->
        val progress = progressById.getValue(record.tracker.id)
        progress.nextMilestone?.let { NextUp(record, it, it.durationSeconds - progress.elapsedSeconds, progress.milestoneFraction) }
    }.minByOrNull { it.remainingSeconds }

    fun move(id: UUID, index: Int) {
        if (index !in order.indices || order[index] == id) return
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

    LaunchedEffect(dragged) {
        val id = dragged ?: return@LaunchedEffect
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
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

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary") {
                DashboardSummary(records.size, reached, nextUp, onAdd, onOpen)
            }
            if (records.isNotEmpty()) {
                item(key = "heading") {
                    Text(
                        stringResource(R.string.your_trackers),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 10.dp, bottom = 1.dp).semantics { heading() },
                    )
                }
            }
            itemsIndexed(order, key = { _, id -> id }) { index, id ->
                val record = byId[id] ?: return@itemsIndexed
                val description = stringResource(R.string.reorder_trackers)
                val up = stringResource(R.string.move_up)
                val down = stringResource(R.string.move_down)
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
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                                    if (item != null) {
                                        dragCenter = item.offset + item.size / 2f
                                        dragged = id
                                    }
                                },
                                onDragEnd = {
                                    dragged = null
                                    if (order != ids) onReorder(order)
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
                TrackerCard(
                    record = record,
                    progress = progressById.getValue(id),
                    settings = settings,
                    onOpen = { onOpen(id) },
                    dragHandle = handle,
                    modifier = Modifier
                        .zIndex(if (dragged == id) 1f else 0f)
                        .graphicsLayer {
                            if (dragged == id) {
                                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                                translationY = item?.let { dragCenter - (it.offset + it.size / 2f) } ?: 0f
                                shadowElevation = 8.dp.toPx()
                            }
                        },
                )
            }
        }
    }
}

private data class NextUp(
    val record: TrackerRecord,
    val milestone: Milestone,
    val remainingSeconds: Long,
    val fraction: Float,
)

@Composable
private fun DashboardSummary(active: Int, reached: Int, nextUp: NextUp?, onAdd: () -> Unit, onOpen: (UUID) -> Unit) {
    ResetHero(onClick = nextUp?.let { { onOpen(it.record.tracker.id) } }) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (nextUp != null) {
                        Text(
                            stringResource(R.string.next_up).uppercase(appLocale()),
                            color = HeroMint,
                            style = MaterialTheme.typography.labelMedium,
                            letterSpacing = 1.2.sp,
                        )
                        Text(
                            nextUp.record.tracker.name,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(
                                R.string.recovery_stage_label,
                                milestoneLabel(nextUp.milestone),
                                timeLeft(nextUp.remainingSeconds),
                            ),
                            color = HeroMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(
                            stringResource(if (active == 0) R.string.no_trackers else R.string.dashboard_heading),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            stringResource(if (active == 0) R.string.dashboard_first_steps else R.string.all_milestones_done),
                            color = HeroMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                HeroRing(if (active == 0) 0f else nextUp?.fraction ?: 1f) {
                    if (nextUp != null) {
                        val tracker = nextUp.record.tracker
                        TrackerGlyph(tracker.icon, tracker.category, Modifier.size(34.dp), tint = HeroMint)
                    } else {
                        Image(painterResource(R.drawable.reset_icon), null, Modifier.size(38.dp))
                    }
                }
            }
            if (active == 0) {
                Button(
                    onClick = onAdd,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = HeroMint, contentColor = HeroSurface),
                ) { Text(stringResource(R.string.add_tracker)) }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroPill(pluralStringResource(R.plurals.active_tracker_count, active, active))
                    HeroPill(pluralStringResource(R.plurals.reached_milestone_count, reached, reached))
                }
            }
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

/** Progress toward the milestone that is due first, with that tracker's icon in the middle. */
@Composable
private fun HeroRing(fraction: Float, content: @Composable () -> Unit) {
    val sweep by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700), label = "hero ring")
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(92.dp)) {
            val stroke = 8.dp.toPx()
            val diameter = size.minDimension - stroke
            val offset = Offset(stroke / 2, stroke / 2)
            drawArc(HeroMint.copy(alpha = 0.16f), 0f, 360f, false, offset, Size(diameter, diameter), style = Stroke(stroke))
            if (sweep > 0f) {
                drawArc(
                    HeroMint, -90f, sweep * 360f, false, offset, Size(diameter, diameter),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

@Composable
private fun TrackerCard(
    record: TrackerRecord,
    progress: TrackerProgress,
    settings: DisplaySettings,
    onOpen: () -> Unit,
    modifier: Modifier,
    dragHandle: Modifier?,
) {
    val tracker = record.tracker
    val category = categoryLabel(tracker.category)
    val accent = trackerAccent(tracker.color)
    val locale = appLocale()
    val shape = if (settings.compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large
    val percentage = NumberFormat.getPercentInstance(locale)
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
                    Text(tracker.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            if (settings.compact) {
                Text(
                    compactElapsed(progress.elapsedSeconds, settings.seconds),
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                )
            } else {
                val spokenTime = elapsedLabel(progress.elapsedSeconds, settings.seconds)
                Text(
                    compactElapsed(progress.elapsedSeconds, settings.seconds),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.semantics { contentDescription = spokenTime },
                )
            }
            val fraction by animateFloatAsState(progress.milestoneFraction, tween(600), label = "milestone")
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(10.dp)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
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
                    Text(stringResource(R.string.goal_progress, percentage.format(it)), style = MaterialTheme.typography.labelMedium)
                }
            }
            val stage = recoveryProgress(tracker.category, progress.elapsedSeconds).latest
            val estimates = settings.estimates &&
                (progress.savedMoney != null || progress.savedTime != null || progress.avoidedConsumption != null)
            if (stage != null || estimates) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (stage != null) StageChip(stage)
                    val money = progress.savedMoney
                    val currencyCode = tracker.currency
                    if (estimates && money != null && currencyCode != null) {
                        val currency = NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(currencyCode) }
                        EstimateChip(stringResource(R.string.money_saved_short, currency.format(money)))
                    }
                    if (estimates) progress.savedTime?.let {
                        EstimateChip(stringResource(R.string.time_saved_short, compactTrackerDuration(it.seconds)))
                    }
                    if (estimates) progress.avoidedConsumption?.let { consumption ->
                        val value = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(consumption)
                        EstimateChip(stringResource(R.string.consumption_avoided_short, value, tracker.consumptionUnit.orEmpty()))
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
