package com.schneidermayer.reset.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.RecoveryStage
import com.schneidermayer.reset.domain.RiloMood
import com.schneidermayer.reset.domain.StatisticsPeriod
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.recoveryStages
import com.schneidermayer.reset.domain.ribbon
import com.schneidermayer.reset.domain.statistics
import com.schneidermayer.reset.tracker.Glyph
import com.schneidermayer.reset.tracker.JournalNoteDialog
import com.schneidermayer.reset.tracker.TrackerGlyph
import com.schneidermayer.reset.tracker.areaColor
import com.schneidermayer.reset.tracker.areaLabel
import com.schneidermayer.reset.tracker.areaSymbol
import com.schneidermayer.reset.tracker.compactTrackerDuration
import com.schneidermayer.reset.tracker.milestoneLabel
import com.schneidermayer.reset.tracker.recoveryTitle
import com.schneidermayer.reset.tracker.trackerAccent
import com.schneidermayer.reset.ui.LocalCompanion
import com.schneidermayer.reset.ui.PeriodRibbonBar
import com.schneidermayer.reset.ui.Rilo
import com.schneidermayer.reset.ui.RiloPalette
import com.schneidermayer.reset.ui.ScreenGutter
import com.schneidermayer.reset.ui.ScreenList
import com.schneidermayer.reset.ui.appLocale
import com.schneidermayer.reset.ui.bleed
import com.schneidermayer.reset.ui.compactElapsed
import com.schneidermayer.reset.ui.consumption
import com.schneidermayer.reset.ui.elapsedLabel
import com.schneidermayer.reset.ui.localDate
import com.schneidermayer.reset.ui.money
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

private val periods = listOf(
    StatisticsPeriod.ALL to R.string.period_all,
    StatisticsPeriod.WEEK to R.string.period_week,
    StatisticsPeriod.MONTH to R.string.period_month,
    StatisticsPeriod.QUARTER to R.string.period_quarter,
    StatisticsPeriod.YEAR to R.string.period_year,
)

/** `now` only changes once a minute, since nothing here shows seconds. */
@Composable
fun StatisticsScreen(
    records: List<TrackerRecord>,
    now: Instant,
    onOpen: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    onAdd: (() -> Unit)? = null,
) {
    var period by rememberSaveable { mutableStateOf(StatisticsPeriod.ALL) }
    ScreenList(modifier) {
        if (records.isEmpty()) item {
            EmptyInsight(R.string.stats_empty, onAdd)
        } else item {
            Row(
                Modifier.bleed(ScreenGutter).fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = ScreenGutter).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                periods.forEach { (option, label) ->
                    FilterChip(period == option, { period = option }, { Text(stringResource(label)) })
                }
            }
        }
        items(records, key = { it.tracker.id }) { record ->
            StatisticsCard(record, now, period) { onOpen(record.tracker.id) }
        }
    }
}

@Composable
private fun StatisticsCard(record: TrackerRecord, now: Instant, period: StatisticsPeriod, onOpen: () -> Unit) {
    val tracker = record.tracker
    val stats = remember(record, now, period) { record.statistics(now, period) }
    val ribbon = remember(record, now, period) { record.ribbon(now, period) }
    val locale = appLocale()
    val accent = trackerAccent(tracker.color)
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(19.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(
                    Modifier.size(42.dp).background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) { TrackerGlyph(tracker.icon, tracker.category, tint = accent) }
                Text(tracker.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            StatRow(R.string.tracker_current_period, compactElapsed(stats.currentSeconds), elapsedLabel(stats.currentSeconds))
            StatRow(R.string.tracker_longest, compactElapsed(stats.longestSeconds), elapsedLabel(stats.longestSeconds))
            StatRow(R.string.tracker_total, compactElapsed(stats.totalSeconds), elapsedLabel(stats.totalSeconds))
            StatRow(R.string.stats_resets, NumberFormat.getIntegerInstance(locale).format(stats.resetCount))
            stats.abstinenceFraction?.let {
                StatRow(R.string.stats_fraction, NumberFormat.getPercentInstance(locale).format(it))
            }
            if (ribbon != null) PeriodRibbonBar(
                ribbon,
                color = accent,
                track = MaterialTheme.colorScheme.surfaceContainerHighest,
                notch = MaterialTheme.colorScheme.surfaceContainerLow,
            )
            val code = tracker.currency
            if (code != null) stats.savedMoney?.let { StatRow(R.string.stats_money, money(it, code)) }
            stats.savedTime?.let {
                StatRow(R.string.tracker_saved_time, compactTrackerDuration(it.seconds), elapsedLabel(it.seconds))
            }
            stats.avoidedConsumption?.let { StatRow(R.string.stats_consumption, consumption(it, tracker.consumptionUnit)) }
        }
    }
}

@Composable
private fun StatRow(label: Int, value: String, spoken: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(label),
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            value,
            if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private enum class EventType(val symbol: String) {
    START("start"), RESTART("restart"), MILESTONE("milestone"), RECOVERY(""), JOURNAL("journal")
}

private data class TimelineEvent(
    val key: String,
    val at: Instant,
    val record: TrackerRecord,
    val type: EventType,
    val note: String? = null,
    val milestone: Milestone? = null,
    val journalId: UUID? = null,
    val stage: RecoveryStage? = null,
)

private fun timeline(records: List<TrackerRecord>, now: Instant): List<TimelineEvent> = buildList {
    for (record in records) {
        val sessions = record.sessions.sortedBy { it.startedAt }
        sessions.forEachIndexed { index, session ->
            if (session.startedAt > now) return@forEachIndexed
            val start = session.startedAt
            add(TimelineEvent(
                "session/${session.id}", start, record,
                if (index == 0) EventType.START else EventType.RESTART, sessions.getOrNull(index - 1)?.note,
            ))
            val elapsed = Duration.between(start, minOf(session.endedAt ?: now, now)).seconds
            record.milestones.filter { it.durationSeconds <= elapsed }.forEach {
                add(TimelineEvent(
                    "milestone/${session.id}/${it.id}", start.plusSeconds(it.durationSeconds),
                    record, EventType.MILESTONE, milestone = it,
                ))
            }
            recoveryStages(record.tracker.category).filter { it.afterSeconds <= elapsed }.forEach {
                add(TimelineEvent(
                    "recovery/${session.id}/${it.name}", start.plusSeconds(it.afterSeconds),
                    record, EventType.RECOVERY, stage = it,
                ))
            }
        }
        record.journalEntries.forEach {
            add(TimelineEvent("journal/${it.id}", it.createdAt, record, EventType.JOURNAL, it.content, journalId = it.id))
        }
    }
}.sortedWith(compareByDescending<TimelineEvent> { it.at }.thenBy { it.key })

/** `now` only changes once a minute, so the list is not rebuilt every second. */
@Composable
fun TimelineScreen(
    records: List<TrackerRecord>,
    now: Instant,
    onOpen: (UUID) -> Unit,
    onAddJournal: (UUID, String) -> Unit,
    onDeleteJournal: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf<UUID?>(null) }
    var showJournal by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by rememberSaveable { mutableStateOf<UUID?>(null) }
    // A filter on a tracker that has since gone away falls back to all trackers.
    val filter = selected?.takeIf { id -> records.any { it.tracker.id == id } }
    val relevant = remember(records, filter) {
        if (filter == null) records else records.filter { it.tracker.id == filter }
    }
    val zone = ZoneId.systemDefault()
    val days = remember(relevant, now, zone) {
        timeline(relevant, now).groupBy { it.at.atZone(zone).toLocalDate() }.toList()
    }
    ScreenList(modifier) {
        if (records.isNotEmpty()) {
            item {
                LazyRow(
                    Modifier.bleed(ScreenGutter).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = ScreenGutter),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    item { FilterChip(filter == null, { selected = null }, { Text(stringResource(R.string.all_trackers)) }) }
                    items(records, key = { it.tracker.id }) { record ->
                        val id = record.tracker.id
                        FilterChip(filter == id, { selected = id }, { Text(record.tracker.name) })
                    }
                }
            }
            item {
                FilledTonalButton(onClick = { showJournal = true }, modifier = Modifier.fillMaxWidth()) {
                    Glyph("journal", Modifier.size(18.dp))
                    Text(stringResource(R.string.add_journal), Modifier.padding(start = 8.dp))
                }
            }
        }
        if (days.isEmpty()) item { EmptyInsight(R.string.timeline_empty) }
        items(days, key = { it.first.toEpochDay() }) { (_, events) ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    localDate(events.first().at),
                    Modifier.padding(start = 4.dp, top = 5.dp).semantics { heading() },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    val spine = MaterialTheme.colorScheme.outlineVariant
                    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    // One line through the icon centres (14 dp padding + half of 40 dp) instead of dividers.
                    Column(Modifier.drawBehind {
                        val x = if (rtl) size.width - 34.dp.toPx() else 34.dp.toPx()
                        drawLine(spine, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                    }) {
                        events.forEach { event ->
                            TimelineRow(event, onOpen = { onOpen(event.record.tracker.id) }) { pendingDelete = it }
                        }
                    }
                }
            }
        }
    }
    if (showJournal && records.isNotEmpty()) {
        var target by rememberSaveable { mutableStateOf(filter ?: records.first().tracker.id) }
        JournalNoteDialog(
            onDismiss = { showJournal = false },
            header = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(records, key = { it.tracker.id }) { record ->
                        val id = record.tracker.id
                        FilterChip(target == id, { target = id }, { Text(record.tracker.name) })
                    }
                }
            },
        ) { note ->
            showJournal = false
            onAddJournal(target, note)
        }
    }
    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_journal)) },
            confirmButton = {
                TextButton(onClick = { pendingDelete = null; onDeleteJournal(id) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun TimelineRow(event: TimelineEvent, onOpen: () -> Unit, onDelete: (UUID) -> Unit) {
    val stage = event.stage
    // Starts and restarts are both beginnings, so both use the brand colour rather than a warning.
    val beginning = event.type == EventType.START || event.type == EventType.RESTART
    val accent = when {
        beginning -> MaterialTheme.colorScheme.primary
        stage != null -> areaColor(stage.area)
        else -> trackerAccent(event.record.tracker.color)
    }
    // Opaque, so the spine does not show through.
    val disc = if (beginning) MaterialTheme.colorScheme.primaryContainer
    else accent.copy(alpha = 0.13f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)
    val title = when (event.type) {
        EventType.START -> stringResource(R.string.event_start)
        EventType.RESTART -> stringResource(R.string.event_restart)
        EventType.JOURNAL -> stringResource(R.string.journal_entry)
        EventType.MILESTONE -> stringResource(R.string.event_milestone, milestoneLabel(requireNotNull(event.milestone)))
        EventType.RECOVERY -> stringResource(recoveryTitle(requireNotNull(stage)))
    }
    val name = event.record.tracker.name
    val context = if (stage != null) stringResource(R.string.recovery_stage_label, name, areaLabel(stage.area)) else name
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).background(disc, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(stage?.let { areaSymbol(it.area) } ?: event.type.symbol, tint = accent)
        }
        Column(Modifier.weight(1f).padding(top = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(context, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            event.note?.takeIf(String::isNotBlank)?.let {
                Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            }
            event.journalId?.let { id ->
                TextButton(onClick = { onDelete(id) }, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.delete_journal))
                }
            }
        }
    }
}

@Composable
private fun EmptyInsight(label: Int, onAdd: (() -> Unit)? = null) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(21.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (LocalCompanion.current.enabled) Rilo(RiloMood.CALM, Modifier.size(72.dp), RiloPalette.surface())
            Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (onAdd != null) FilledTonalButton(onClick = onAdd) { Text(stringResource(R.string.add_tracker)) }
        }
    }
}
