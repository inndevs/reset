package com.schneidermayer.reset.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.schneidermayer.reset.DisplaySettings
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.TrackerProgress
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.progress
import com.schneidermayer.reset.tracker.TrackerGlyph
import com.schneidermayer.reset.tracker.categoryLabel
import com.schneidermayer.reset.tracker.milestoneLabel
import com.schneidermayer.reset.tracker.trackerColor
import com.schneidermayer.reset.ui.HeroMint
import com.schneidermayer.reset.ui.HeroMuted
import com.schneidermayer.reset.ui.HeroSurface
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
    modifier: Modifier = Modifier,
) {
    val ids = records.map { it.tracker.id }
    var order by remember(ids) { mutableStateOf(ids) }
    val listState = rememberLazyListState()
    val byId = remember(records) { records.associateBy { it.tracker.id } }
    var dragged by remember { mutableStateOf<UUID?>(null) }
    var dragCenter by remember { mutableFloatStateOf(0f) }
    val reached = records.sumOf { record ->
        val elapsed = record.progress(now).elapsedSeconds
        record.milestones.count { it.durationSeconds <= elapsed }
    }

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
                DashboardSummary(
                    records.size,
                    reached,
                    records.take(3).map { it.progress(now).milestoneFraction },
                )
            }
            if (records.isNotEmpty()) {
                item(key = "heading") {
                    Text(
                        stringResource(R.string.your_trackers),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 10.dp, bottom = 1.dp).semantics { heading() },
                    )
                }
            } else {
                item(key = "empty") { EmptyDashboard() }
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
                    progress = record.progress(now),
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

@Composable
private fun DashboardSummary(active: Int, reached: Int, fractions: List<Float>) {
    Surface(color = HeroSurface, contentColor = Color.White, shape = RoundedCornerShape(28.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 23.dp, vertical = 25.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    stringResource(R.string.dashboard_heading),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                )
                Text(
                    if (active == 0) stringResource(R.string.dashboard_first_steps)
                    else pluralStringResource(R.plurals.active_tracker_count, active, active),
                    color = HeroMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (active > 0) {
                    Text(
                        pluralStringResource(R.plurals.reached_milestone_count, reached, reached),
                        color = HeroMint,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            ProgressRings(fractions)
        }
    }
}

@Composable
private fun ProgressRings(fractions: List<Float>) {
    Canvas(Modifier.size(71.dp)) {
        val stroke = 5.dp.toPx()
        repeat(3) { ring ->
            val inset = stroke / 2 + ring * 9.dp.toPx()
            val diameter = size.width - 2 * inset
            val bounds = Size(diameter, diameter)
            val offset = Offset(inset, inset)
            drawArc(Color(0xFF3C514B), -90f, 360f, false, offset, bounds, style = Stroke(stroke))
            val sweep = (fractions.getOrNull(ring) ?: 0f) * 360f
            if (sweep > 0f) {
                drawArc(HeroMint.copy(alpha = 1f - ring * 0.19f), -90f, sweep, false, offset, bounds,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun EmptyDashboard() {
    Column(
        modifier = Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            .padding(23.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.no_trackers), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.no_trackers_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TrackerCard(
    record: TrackerRecord,
    progress: TrackerProgress,
    settings: DisplaySettings,
    onOpen: () -> Unit,
    dragHandle: Modifier?,
    modifier: Modifier,
) {
    val tracker = record.tracker
    val accent = trackerColor(tracker.color)
    val locale = appLocale()
    val shape = RoundedCornerShape(if (settings.compact) 18.dp else 24.dp)
    val percentage = NumberFormat.getPercentInstance(locale)
    val gap = if (settings.compact) 7.dp else 13.dp
    Surface(
        onClick = onOpen,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 17.dp, vertical = if (settings.compact) 11.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(
                    Modifier.size(45.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackerGlyph(tracker.icon, tracker.category, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurface)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(tracker.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(categoryLabel(tracker.category), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            LinearProgressIndicator(
                progress = { progress.milestoneFraction },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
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
            if (settings.estimates && (progress.savedMoney != null || progress.avoidedConsumption != null)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val money = progress.savedMoney
                    val currencyCode = tracker.currency
                    if (money != null && currencyCode != null) {
                        val currency = NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(currencyCode) }
                        Text(stringResource(R.string.money_saved_short, currency.format(money)), style = MaterialTheme.typography.labelMedium)
                    }
                    progress.avoidedConsumption?.let { consumption ->
                        val value = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(consumption)
                        Text(stringResource(R.string.consumption_avoided_short, value, tracker.consumptionUnit.orEmpty()), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
