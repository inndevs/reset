package com.schneidermayer.reset.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.AbstinenceSession
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.SECONDS_PER_DAY
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.TrackerProgress
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.progress
import com.schneidermayer.reset.domain.statistics
import com.schneidermayer.reset.ui.HeroMint
import com.schneidermayer.reset.ui.HeroMuted
import com.schneidermayer.reset.ui.ResetHero
import com.schneidermayer.reset.ui.appLocale
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Currency

@Composable
fun TrackerDetail(
    details: TrackerRecord,
    now: Instant,
    onEdit: () -> Unit,
    onReset: (Instant, String?) -> Unit,
    onArchive: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showSeconds: Boolean = true,
) {
    val tracker = details.tracker
    val active = details.activeSession
    val accent = trackerAccent(tracker.color)
    val progress = details.progress(now)
    val statistics = details.statistics(now)
    val locale = appLocale()
    var restartOpen by rememberSaveable(tracker.id.toString()) { mutableStateOf(false) }
    var archiveOpen by rememberSaveable(tracker.id.toString()) { mutableStateOf(false) }

    val milestones = remember(details.milestones) { details.milestones.sortedBy { it.durationSeconds } }
    val history = remember(details.sessions) {
        details.sessions.filter { it.endedAt != null }.sortedByDescending { it.startedAt }
    }
    val notes = remember(details.journalEntries) { details.journalEntries.sortedByDescending { it.createdAt } }

    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TrackerScreenBar(
            onBack = onBack,
            title = categoryLabel(tracker.category).takeUnless { it == tracker.name },
        ) {
            TextButton(onClick = onEdit, modifier = Modifier.padding(end = 8.dp)) {
                Text(stringResource(R.string.tracker_detail_edit))
            }
        }
        LazyColumn(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "counter") {
                ResetHero {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(46.dp)
                                    .background(HeroMint.copy(alpha = 0.14f), MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center,
                            ) { TrackerGlyph(tracker.icon, tracker.category, tint = HeroMint) }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tracker.name,
                                    modifier = Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(
                                    stringResource(
                                        if (tracker.archivedAt == null) R.string.tracker_current_period
                                        else R.string.tracker_archived_tracker,
                                    ),
                                    color = HeroMuted,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        TrackerTimer(progress.elapsedSeconds, showSeconds)
                        active?.let {
                            Text(
                                stringResource(R.string.tracker_started_at, formattedTrackerDate(it.startedAt)),
                                color = HeroMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        ProgressSummary(progress, tracker.targetAt, hasMilestones = milestones.isNotEmpty())
                        if (active != null) {
                            OutlinedButton(
                                onClick = { restartOpen = true },
                                border = BorderStroke(1.dp, HeroMint.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HeroMint),
                            ) {
                                Text(stringResource(R.string.tracker_restart))
                            }
                        }
                    }
                }
            }
            if (tracker.category == Category.ALCOHOL) {
                item(key = "withdrawal") { AlcoholWithdrawalNotice() }
            }
            item(key = "records") {
                ItemGroup(stringResource(R.string.tracker_records)) {
                    StatLine(stringResource(R.string.tracker_longest), compactTrackerDuration(statistics.longestSeconds))
                    StatLine(stringResource(R.string.tracker_total), compactTrackerDuration(statistics.totalSeconds))
                    val cost = statistics.savedMoney
                    val currencyCode = tracker.currency
                    if (cost != null && currencyCode != null) {
                        val amount = NumberFormat.getCurrencyInstance(locale).apply {
                            currency = Currency.getInstance(currencyCode)
                        }.format(cost)
                        StatLine(stringResource(R.string.tracker_saved), amount)
                    }
                    statistics.savedTime?.let {
                        StatLine(stringResource(R.string.tracker_saved_time), compactTrackerDuration(it.seconds))
                    }
                    val avoided = statistics.avoidedConsumption
                    if (avoided != null && tracker.consumptionUnit != null) {
                        val amount = NumberFormat.getNumberInstance(locale).apply {
                            maximumFractionDigits = 1
                        }.format(avoided)
                        StatLine(stringResource(R.string.tracker_avoided), amount + " " + tracker.consumptionUnit)
                    }
                }
            }
            item(key = "milestone_heading") {
                SectionLabel(stringResource(R.string.tracker_milestones))
            }
            if (milestones.isEmpty()) {
                item(key = "no_milestones") { SoftText(stringResource(R.string.tracker_milestone_none)) }
            }
            items(milestones, key = { "milestone-" + it.id }) { milestone ->
                val reached = progress.elapsedSeconds >= milestone.durationSeconds
                MilestoneTimelineEntry(
                    milestone = milestone,
                    reached = reached,
                    target = progress.nextMilestone?.id == milestone.id,
                    expectedAt = active?.let { runCatching { it.startedAt.plusSeconds(milestone.durationSeconds) }.getOrNull() },
                    accent = accent,
                )
            }
            item(key = "history_heading") {
                SectionLabel(stringResource(R.string.tracker_history))
            }
            if (history.isEmpty()) {
                item(key = "no_history") { SoftText(stringResource(R.string.tracker_history_empty)) }
            }
            items(history, key = { "session-" + it.id }) { session -> HistoryEntry(session) }
            if (notes.isNotEmpty()) {
                item(key = "notes_heading") { SectionLabel(stringResource(R.string.tracker_notes)) }
                items(notes, key = { "note-" + it.id }) { entry ->
                    ItemGroup(formattedTrackerDate(entry.createdAt)) {
                        Text(entry.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item(key = "actions") {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { archiveOpen = true },
                    ) {
                        Text(stringResource(if (tracker.archivedAt == null) R.string.tracker_archive else R.string.tracker_restore))
                    }
                }
            }
        }
    }
    if (restartOpen && active != null) {
        RestartPeriodDialog(
            currentStart = active.startedAt,
            onDismiss = { restartOpen = false },
            onReset = { timestamp, note ->
                restartOpen = false
                onReset(timestamp, note)
            },
        )
    }
    if (archiveOpen) {
        val archived = tracker.archivedAt != null
        val title = stringResource(if (archived) R.string.tracker_restore else R.string.tracker_archive)
        AlertDialog(
            onDismissRequest = { archiveOpen = false },
            title = { Text(title) },
            text = { Text(stringResource(if (archived) R.string.tracker_restore_help else R.string.tracker_archive_help)) },
            confirmButton = {
                TextButton(onClick = {
                    archiveOpen = false
                    onArchive()
                }) { Text(title) }
            },
            dismissButton = {
                TextButton(onClick = { archiveOpen = false }) { Text(stringResource(R.string.tracker_editor_cancel)) }
            },
        )
    }
}

@Composable
private fun TrackerTimer(elapsedSeconds: Long, showSeconds: Boolean) {
    val days = elapsedSeconds / SECONDS_PER_DAY
    val hours = elapsedSeconds / SECONDS_PER_HOUR % 24
    val minutes = elapsedSeconds / SECONDS_PER_MINUTE % 60
    val seconds = elapsedSeconds % 60
    val dayLabel = pluralStringResource(R.plurals.tracker_days, days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), days)
    val hourLabel = pluralStringResource(R.plurals.tracker_hours, hours.toInt(), hours)
    val minuteLabel = pluralStringResource(R.plurals.tracker_minutes, minutes.toInt(), minutes)
    val secondLabel = pluralStringResource(R.plurals.tracker_seconds, seconds.toInt(), seconds)
    val accessibilityText = if (showSeconds) {
        stringResource(R.string.tracker_timer_accessible, dayLabel, hourLabel, minuteLabel, secondLabel)
    } else {
        stringResource(R.string.tracker_timer_accessible_mins, dayLabel, hourLabel, minuteLabel)
    }
    val locale = appLocale()
    val digits = remember(locale) {
        NumberFormat.getIntegerInstance(locale).apply {
            isGroupingUsed = false
            minimumIntegerDigits = 2
        }
    }
    val day = CounterValue(digits.format(days), stringResource(R.string.tracker_day_digit))
    val hour = CounterValue(digits.format(hours), stringResource(R.string.tracker_hour_digit))
    val minute = CounterValue(digits.format(minutes), stringResource(R.string.tracker_minute_digit))
    val second = CounterValue(digits.format(seconds), stringResource(R.string.tracker_second_digit))
    val values = if (showSeconds) listOf(day, hour, minute, second) else listOf(day, hour, minute)
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = accessibilityText }) {
        val fontScale = LocalDensity.current.fontScale
        val minSingleRowWidth = (if (days >= 100) 308.dp else 252.dp) * fontScale
        val rows = if (maxWidth < minSingleRowWidth || days >= 1000) values.chunked(2) else listOf(values)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowValues ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowValues.forEach { value ->
                        Column(
                            Modifier.weight(1f)
                                .background(HeroMuted.copy(alpha = 0.10f), MaterialTheme.shapes.small)
                                .padding(horizontal = 3.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                value.digits,
                                style = TextStyle(
                                    fontSize = if (value.digits.length > 4 || fontScale > 1.42f) 32.sp else 39.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = (-1).sp,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                value.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = HeroMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class CounterValue(val digits: String, val label: String)

@Composable
private fun ProgressSummary(
    progress: TrackerProgress,
    targetAt: Instant?,
    hasMilestones: Boolean,
) {
    val locale = appLocale()
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }
    val milestone = progress.nextMilestone
    if (milestone != null) {
        ProgressLine(
            label = stringResource(R.string.tracker_next_milestone),
            annotation = milestoneLabel(milestone),
            fraction = progress.milestoneFraction,
        )
    } else if (hasMilestones) {
        ProgressLine(
            label = stringResource(R.string.tracker_all_milestones),
            annotation = percent.format(1),
            fraction = 1f,
        )
    }
    val targetFraction = progress.targetFraction
    if (targetAt != null && targetFraction != null) {
        ProgressLine(
            label = stringResource(R.string.tracker_goal_progress),
            annotation = percent.format(targetFraction),
            fraction = targetFraction,
        )
        Text(
            if (targetFraction >= 1f) stringResource(R.string.tracker_goal_reached)
            else stringResource(R.string.tracker_goal_date, formattedTrackerDate(targetAt)),
            color = HeroMuted,
            style = MaterialTheme.typography.bodySmall,
        )
    } else if (targetAt != null) {
        Text(stringResource(R.string.tracker_goal_before_start), color = HeroMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProgressLine(label: String, annotation: String, fraction: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                Modifier.weight(1f),
                color = HeroMuted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                annotation,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = HeroMint,
                textAlign = TextAlign.End,
            )
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = HeroMint,
            trackColor = HeroMint.copy(alpha = 0.17f),
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun ItemGroup(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionLabel(title)
            content()
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun MilestoneTimelineEntry(
    milestone: Milestone,
    reached: Boolean,
    target: Boolean,
    expectedAt: Instant?,
    accent: Color,
) {
    var expanded by rememberSaveable(milestone.id.toString()) { mutableStateOf(false) }
    Surface(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        color = if (target) accent.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            Modifier.heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(30.dp).background(
                    if (reached || target) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (reached) {
                    Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = accent)
                } else {
                    val dotColor = if (target) accent else MaterialTheme.colorScheme.outline
                    Box(Modifier.size(6.dp).background(dotColor, CircleShape))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(milestoneLabel(milestone), style = MaterialTheme.typography.titleSmall)
                if (expanded && expectedAt != null) {
                    val label = if (reached) R.string.tracker_milestone_reached_at else R.string.tracker_milestone_due_at
                    SoftText(stringResource(label, formattedTrackerDate(expectedAt)))
                } else {
                    val label = when {
                        reached -> R.string.tracker_milestone_reached
                        target -> R.string.tracker_next_milestone
                        else -> R.string.tracker_milestone_upcoming
                    }
                    SoftText(stringResource(label))
                }
            }
            if (expectedAt != null) {
                Text(
                    if (expanded) "−" else "+",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun HistoryEntry(session: AbstinenceSession) {
    val end = session.endedAt ?: return
    val duration = Duration.between(session.startedAt, end).seconds.coerceAtLeast(0)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(compactTrackerDuration(duration), style = MaterialTheme.typography.titleMedium)
            SoftText(stringResource(R.string.tracker_history_range, formattedTrackerDate(session.startedAt), formattedTrackerDate(end)))
            session.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun SoftText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RestartPeriodDialog(
    currentStart: Instant,
    onDismiss: () -> Unit,
    onReset: (Instant, String?) -> Unit,
) {
    var useNow by rememberSaveable { mutableStateOf(true) }
    var customTime by rememberSaveable { mutableStateOf(Instant.now().toEpochMilli()) }
    var note by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.tracker_restart)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.tracker_restart_help))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val toggleLabel = stringResource(R.string.tracker_restart_now)
                    Text(toggleLabel, Modifier.weight(1f))
                    Switch(
                        checked = useNow,
                        onCheckedChange = { useNow = it },
                        modifier = Modifier.semantics { contentDescription = toggleLabel },
                    )
                }
                if (!useNow) {
                    TrackerDateTimeField(
                        label = stringResource(R.string.tracker_restart_timestamp),
                        instant = Instant.ofEpochMilli(customTime),
                        onChange = { customTime = it.toEpochMilli() },
                        min = currentStart,
                        max = Instant.now(),
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(2000) },
                    label = { Text(stringResource(R.string.tracker_restart_note)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
                if (error) {
                    Text(
                        stringResource(if (useNow) R.string.tracker_restart_wait else R.string.tracker_restart_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val now = Instant.now()
                val timestamp = if (useNow) now else Instant.ofEpochMilli(customTime)
                error = timestamp <= currentStart || timestamp > now
                if (!error) onReset(timestamp, note.trim().takeIf { it.isNotEmpty() })
            }) { Text(title) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.tracker_editor_cancel)) }
        },
    )
}
