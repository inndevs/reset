package com.inndevs.reset.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.inndevs.reset.R
import com.inndevs.reset.domain.RecoveryStage
import com.inndevs.reset.domain.RiloMood
import com.inndevs.reset.domain.StatisticsPeriod
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.recoveryStages
import com.inndevs.reset.domain.ribbon
import com.inndevs.reset.domain.statistics
import com.inndevs.reset.tracker.Glyph
import com.inndevs.reset.tracker.TrackerGlyph
import com.inndevs.reset.tracker.areaColor
import com.inndevs.reset.tracker.areaLabel
import com.inndevs.reset.tracker.areaSymbol
import com.inndevs.reset.tracker.compactTrackerDuration
import com.inndevs.reset.tracker.milestoneLabel
import com.inndevs.reset.tracker.recoveryTitle
import com.inndevs.reset.tracker.trackerAccent
import com.inndevs.reset.ui.LocalCompanion
import com.inndevs.reset.ui.PeriodRibbonBar
import com.inndevs.reset.ui.Rilo
import com.inndevs.reset.ui.RiloPalette
import com.inndevs.reset.ui.appLocale
import com.inndevs.reset.ui.bleed
import com.inndevs.reset.ui.compactElapsed
import com.inndevs.reset.ui.elapsedLabel
import com.inndevs.reset.ui.localDate
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.UUID

private val periods = listOf(
    StatisticsPeriod.ALL to R.string.period_all,
    StatisticsPeriod.WEEK to R.string.period_week,
    StatisticsPeriod.MONTH to R.string.period_month,
    StatisticsPeriod.QUARTER to R.string.period_quarter,
    StatisticsPeriod.YEAR to R.string.period_year,
)

private val ScreenGutter = 20.dp

@Composable
fun StatisticsScreen(
    records: List<TrackerRecord>,
    now: Instant,
    onOpen: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    onAdd: (() -> Unit)? = null,
) {
    var period by rememberSaveable { mutableStateOf(StatisticsPeriod.ALL) }
    // Nothing here shows seconds, so the cards follow the minute and any change to the records.
    val minute = remember(records, now.epochSecond / 60) { now }
    val open by rememberUpdatedState(onOpen)
    val add by rememberUpdatedState(onAdd)
    val canAdd = onAdd != null
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 740.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (records.isEmpty()) item {
                EmptyInsight(R.string.stats_empty, if (canAdd) ({ add?.invoke() }) else null)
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
                StatisticsCard(record, minute, period) { open(record.tracker.id) }
            }
        }
    }
}

@Composable
private fun StatisticsCard(record: TrackerRecord, now: Instant, period: StatisticsPeriod, onOpen: () -> Unit) {
    val tracker = record.tracker
    val stats = remember(record, now, period) { record.statistics(now, period) }
    val ribbon = remember(record, now, period) { record.ribbon(now, period) }
    val locale = appLocale()
    val integer = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }
    val decimal = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 } }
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
                    stringResource(R.string.tracker_current_period),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    elapsedLabel(stats.currentSeconds),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            StatRow(R.string.tracker_longest, compactElapsed(stats.longestSeconds), elapsedLabel(stats.longestSeconds))
            StatRow(R.string.tracker_total, compactElapsed(stats.totalSeconds), elapsedLabel(stats.totalSeconds))
            StatRow(R.string.stats_resets, integer.format(stats.resetCount))
            stats.abstinenceFraction?.let { fraction ->
                StatRow(R.string.stats_fraction, percent.format(fraction))
                if (ribbon != null) PeriodRibbonBar(
                    ribbon,
                    color = accent,
                    track = MaterialTheme.colorScheme.surfaceContainerHighest,
                    notch = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            }
            val currencyCode = tracker.currency
            if (currencyCode != null) stats.savedMoney?.let { saved ->
                val formatter = remember(locale, currencyCode) {
                    NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(currencyCode) }
                }
                StatRow(R.string.stats_money, formatter.format(saved))
            }
            stats.savedTime?.let {
                StatRow(R.string.tracker_saved_time, compactTrackerDuration(it.seconds), elapsedLabel(it.seconds))
            }
            stats.avoidedConsumption?.let { amount ->
                val formatted = decimal.format(amount)
                StatRow(R.string.stats_consumption, "$formatted ${tracker.consumptionUnit.orEmpty()}".trim())
            }
        }
    }
}

@Composable
private fun StatRow(label: Int, value: String, spoken: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            modifier = if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private enum class EventType { START, RESTART, MILESTONE, RECOVERY, JOURNAL }

private data class TimelineEvent(
    val key: String,
    val at: Instant,
    val record: TrackerRecord,
    val type: EventType,
    val note: String? = null,
    val milestone: com.inndevs.reset.domain.Milestone? = null,
    val journalId: UUID? = null,
    val stage: RecoveryStage? = null,
)

private fun timeline(records: List<TrackerRecord>, now: Instant): List<TimelineEvent> = buildList {
    for (record in records) {
        val sessions = record.sessions.sortedBy { it.startedAt }
        sessions.forEachIndexed { index, session ->
            if (session.startedAt > now) return@forEachIndexed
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
    LaunchedEffect(records) {
        if (selected.isNotEmpty() && records.none { it.tracker.id.toString() == selected }) selected = ""
    }
    val relevant = remember(records, selected) {
        if (selected.isEmpty()) records else records.filter { it.tracker.id.toString() == selected }
    }
    val open by rememberUpdatedState(onOpen)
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
                LazyRow(
                    Modifier.bleed(ScreenGutter).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = ScreenGutter),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    item { FilterChip(selected.isEmpty(), { selected = "" }, { Text(stringResource(R.string.all_trackers)) }) }
                    items(records, key = { it.tracker.id }) { record ->
                        val id = record.tracker.id.toString()
                        FilterChip(selected == id, { selected = id }, { Text(record.tracker.name) })
                    }
                }
            }
            if (records.isNotEmpty()) item {
                FilledTonalButton(onClick = { showJournal = true }, modifier = Modifier.fillMaxWidth()) {
                    Glyph("journal", Modifier.size(18.dp))
                    Text(stringResource(R.string.add_journal), Modifier.padding(start = 8.dp), textAlign = TextAlign.Center)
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
                        // One line through the centres of the icons (14 dp padding + half of 40 dp) instead of dividers.
                        Column(Modifier.drawBehind {
                            val x = if (rtl) size.width - 34.dp.toPx() else 34.dp.toPx()
                            drawLine(spine, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                        }) {
                            events.forEach { event ->
                                TimelineRow(event, onOpen = { open(event.record.tracker.id) }) { pendingDelete = it.toString() }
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
    // A start and a restart look alike: both are a beginning, in the brand colour.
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
    val context = event.record.tracker.name.let { name ->
        if (stage != null) stringResource(R.string.recovery_stage_label, name, areaLabel(stage.area)) else name
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val symbol = when (event.type) {
            EventType.START -> "start"
            EventType.RESTART -> "restart"
            EventType.MILESTONE -> "milestone"
            EventType.JOURNAL -> "journal"
            EventType.RECOVERY -> areaSymbol(requireNotNull(stage).area)
        }
        Box(
            Modifier.size(40.dp).background(disc, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(symbol, Modifier.size(22.dp), accent) }
        // The icon carries the colour, so the line under the title can stay quiet.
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
