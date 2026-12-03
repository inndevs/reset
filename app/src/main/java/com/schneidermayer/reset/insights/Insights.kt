package com.schneidermayer.reset.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.RecoveryStage
import com.schneidermayer.reset.domain.StatisticsPeriod
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.recoveryStages
import com.schneidermayer.reset.domain.statistics
import com.schneidermayer.reset.tracker.Glyph
import com.schneidermayer.reset.tracker.TrackerGlyph
import com.schneidermayer.reset.tracker.areaColor
import com.schneidermayer.reset.tracker.areaLabel
import com.schneidermayer.reset.tracker.areaSymbol
import com.schneidermayer.reset.tracker.compactTrackerDuration
import com.schneidermayer.reset.tracker.milestoneLabel
import com.schneidermayer.reset.tracker.recoveryTitle
import com.schneidermayer.reset.tracker.trackerAccent
import com.schneidermayer.reset.ui.appLocale
import com.schneidermayer.reset.ui.compactElapsed
import com.schneidermayer.reset.ui.elapsedLabel
import com.schneidermayer.reset.ui.localDate
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.UUID

private val periods = listOf(
    StatisticsPeriod.WEEK to R.string.period_week,
    StatisticsPeriod.MONTH to R.string.period_month,
    StatisticsPeriod.QUARTER to R.string.period_quarter,
    StatisticsPeriod.YEAR to R.string.period_year,
    StatisticsPeriod.ALL to R.string.period_all,
)

@Composable
fun StatisticsScreen(
    records: List<TrackerRecord>,
    now: Instant,
    onOpen: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    var period by rememberSaveable { mutableStateOf(StatisticsPeriod.ALL) }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 740.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    periods.forEach { (option, label) ->
                        FilterChip(period == option, { period = option }, { Text(stringResource(label)) })
                    }
                }
            }
            if (records.isEmpty()) item { EmptyInsight(R.string.stats_empty) }
            items(records, key = { it.tracker.id }) { record ->
                StatisticsCard(record, now, period) { onOpen(record.tracker.id) }
            }
        }
    }
}

@Composable
private fun StatisticsCard(record: TrackerRecord, now: Instant, period: StatisticsPeriod, onOpen: () -> Unit) {
    val tracker = record.tracker
    val stats = record.statistics(now, period)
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
                ) {
                    TrackerGlyph(tracker.icon, tracker.category, tint = accent)
                }
                Text(tracker.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(R.string.stats_current),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    elapsedLabel(stats.currentSeconds),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            StatRow(R.string.stats_longest, compactElapsed(stats.longestSeconds))
            StatRow(R.string.stats_total, compactElapsed(stats.totalSeconds))
            StatRow(R.string.stats_resets, NumberFormat.getIntegerInstance(locale).format(stats.resetCount))
            stats.abstinenceFraction?.let { fraction ->
                StatRow(R.string.stats_fraction, NumberFormat.getPercentInstance(locale).format(fraction))
                LinearProgressIndicator(
                    progress = { fraction.toFloat() },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
            val currencyCode = tracker.currency
            if (currencyCode != null) stats.savedMoney?.let { saved ->
                val formatter = NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(currencyCode) }
                StatRow(R.string.stats_money, formatter.format(saved))
            }
            stats.savedTime?.let {
                StatRow(R.string.tracker_saved_time, compactTrackerDuration(it.seconds))
            }
            stats.avoidedConsumption?.let { amount ->
                val formatted = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(amount)
                StatRow(R.string.stats_consumption, "$formatted ${tracker.consumptionUnit.orEmpty()}".trim())
            }
        }
    }
}

@Composable
private fun StatRow(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}

private enum class EventType { START, RESTART, MILESTONE, RECOVERY, JOURNAL }

private data class TimelineEvent(
    val key: String,
    val at: Instant,
    val record: TrackerRecord,
    val type: EventType,
    val note: String? = null,
    val milestone: com.schneidermayer.reset.domain.Milestone? = null,
    val journalId: UUID? = null,
    val stage: RecoveryStage? = null,
)

private fun timeline(records: List<TrackerRecord>, now: Instant): List<TimelineEvent> = buildList {
    for (record in records) {
        val sessions = record.sessions.sortedBy { it.startedAt }
        sessions.forEachIndexed { index, session ->
            add(TimelineEvent(
                "session/${session.id}", session.startedAt, record,
                if (index == 0) EventType.START else EventType.RESTART, sessions.getOrNull(index - 1)?.note,
            ))
            val end = minOf(session.endedAt ?: now, now)
            val elapsed = java.time.Duration.between(session.startedAt, end).seconds
            record.milestones.filter { it.durationSeconds <= elapsed }.forEach { milestone ->
                add(TimelineEvent(
                    "milestone/${session.id}/${milestone.id}", session.startedAt.plusSeconds(milestone.durationSeconds),
                    record, EventType.MILESTONE, milestone = milestone,
                ))
            }
            recoveryStages(record.tracker.category).filter { it.afterSeconds <= elapsed }.forEach { stage ->
                add(TimelineEvent(
                    "recovery/${session.id}/${stage.name}", session.startedAt.plusSeconds(stage.afterSeconds),
                    record, EventType.RECOVERY, stage = stage,
                ))
            }
        }
        record.journalEntries.forEach {
            add(TimelineEvent("journal/${it.id}", it.createdAt, record, EventType.JOURNAL, it.content, journalId = it.id))
        }
    }
}.sortedWith(compareByDescending<TimelineEvent> { it.at }.thenBy { it.key })

@Composable
fun TimelineScreen(
    records: List<TrackerRecord>,
    now: Instant,
    onOpen: (UUID) -> Unit,
    onAddJournal: (UUID, String) -> Unit,
    onDeleteJournal: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf("") }
    var showJournal by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by rememberSaveable { mutableStateOf("") }
    val relevant = remember(records, selected) {
        if (selected.isEmpty()) records else records.filter { it.tracker.id.toString() == selected }
    }
    val zone = ZoneId.systemDefault()
    // Events appear when a milestone is reached; a minute of delay keeps the list from rebuilding every second.
    val days = remember(relevant, now.epochSecond / 60, zone) {
        timeline(relevant, now).groupBy { it.at.atZone(zone).toLocalDate() }.toList()
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 740.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            if (records.isNotEmpty()) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item { FilterChip(selected.isEmpty(), { selected = "" }, { Text(stringResource(R.string.all_trackers)) }) }
                    items(records, key = { it.tracker.id }) { record ->
                        val id = record.tracker.id.toString()
                        FilterChip(selected == id, { selected = id }, { Text(record.tracker.name) })
                    }
                }
                TextButton(onClick = { showJournal = true }) { Text(stringResource(R.string.add_journal)) }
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
                        Column {
                            events.forEachIndexed { index, event ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        Modifier.padding(start = 64.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                                TimelineRow(event, onOpen = { onOpen(event.record.tracker.id) }) { pendingDelete = it.toString() }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showJournal && records.isNotEmpty()) {
        JournalDialog(records, relevant.firstOrNull()?.tracker?.id, { showJournal = false }) { id, note ->
            showJournal = false
            onAddJournal(id, note)
        }
    }
    if (pendingDelete.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDelete = "" },
            title = { Text(stringResource(R.string.delete_journal)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteJournal(UUID.fromString(pendingDelete))
                    pendingDelete = ""
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = "" }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun TimelineRow(event: TimelineEvent, onOpen: () -> Unit, onDelete: (UUID) -> Unit) {
    val stage = event.stage
    val accent = if (stage != null) areaColor(stage.area) else trackerAccent(event.record.tracker.color)
    val title = when (event.type) {
        EventType.START -> stringResource(R.string.event_start)
        EventType.RESTART -> stringResource(R.string.event_restart)
        EventType.JOURNAL -> stringResource(R.string.journal_entry)
        EventType.MILESTONE -> stringResource(R.string.event_milestone, milestoneLabel(requireNotNull(event.milestone)))
        EventType.RECOVERY -> stringResource(recoveryTitle(requireNotNull(stage)))
    }
    val context = event.record.tracker.name.let { name ->
        if (stage != null) stringResource(R.string.recovery_stage_label, name, areaLabel(stage.area)) else name
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(38.dp).background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            if (stage != null) {
                Glyph(areaSymbol(stage.area), Modifier.size(20.dp), accent)
            } else {
                val icon = when (event.type) {
                    EventType.RESTART -> Icons.Default.Refresh
                    EventType.MILESTONE -> Icons.Default.Check
                    EventType.JOURNAL -> Icons.Default.Edit
                    else -> Icons.Default.DateRange
                }
                Icon(icon, null, Modifier.size(20.dp), tint = accent)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(context, color = accent, style = MaterialTheme.typography.labelMedium)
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
private fun JournalDialog(
    records: List<TrackerRecord>,
    initial: UUID?,
    onDismiss: () -> Unit,
    onSave: (UUID, String) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf((initial ?: records.first().tracker.id).toString()) }
    var note by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_journal)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(records, key = { it.tracker.id }) { record ->
                        val id = record.tracker.id.toString()
                        FilterChip(selected == id, { selected = id }, { Text(record.tracker.name) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 4000) note = it },
                    label = { Text(stringResource(R.string.note)) },
                    minLines = 3,
                    maxLines = 5,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(UUID.fromString(selected), note.trim()) }, enabled = note.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun EmptyInsight(label: Int) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(stringResource(label), Modifier.fillMaxWidth().padding(21.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
