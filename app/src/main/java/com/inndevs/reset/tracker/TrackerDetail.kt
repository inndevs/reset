package com.inndevs.reset.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inndevs.reset.R
import com.inndevs.reset.domain.AbstinenceSession
import com.inndevs.reset.domain.Category
import com.inndevs.reset.domain.Celebration
import com.inndevs.reset.domain.CueKind
import com.inndevs.reset.domain.RiloMood
import com.inndevs.reset.domain.SECONDS_PER_DAY
import com.inndevs.reset.domain.Tracker
import com.inndevs.reset.domain.TrackerProgress
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.TrackerStatistics
import com.inndevs.reset.domain.companionCue
import com.inndevs.reset.domain.progress
import com.inndevs.reset.domain.recoveryStages
import com.inndevs.reset.domain.statistics
import com.inndevs.reset.ui.HeroInk
import com.inndevs.reset.ui.HeroMint
import com.inndevs.reset.ui.HeroMuted
import com.inndevs.reset.ui.HeroScene
import com.inndevs.reset.ui.LocalCompanion
import com.inndevs.reset.ui.ResetHero
import com.inndevs.reset.ui.ResetProgressBar
import com.inndevs.reset.ui.Rilo
import com.inndevs.reset.ui.BubbleTail
import com.inndevs.reset.ui.RiloBubble
import com.inndevs.reset.ui.RiloPalette
import com.inndevs.reset.ui.RollingDigits
import com.inndevs.reset.ui.appLocale
import com.inndevs.reset.ui.cueWhileCelebrating
import com.inndevs.reset.ui.detailLight
import com.inndevs.reset.ui.elapsedLabel
import com.inndevs.reset.ui.rememberCelebration
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Currency

private val GlassShape = RoundedCornerShape(14.dp)
private val GlassEdge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent))

/** What the hero header holds besides the name: the 46 dp glyph, the 56 dp Rilo and a 12 dp gap after each. */
private val HeaderFixedWidth = 126.dp

/** The cues Rilo speaks on a tracker's own screen. At night and on steady days it only keeps watch. */
private val SpokenCues = CueKind.RESTART_FRESH.ordinal..CueKind.SCHEDULED.ordinal

/**
 * [onJournal] saves a journal entry for this tracker; without it the screen offers none.
 * The celebration of a reached milestone plays here once and is recorded through the
 * companion state of the shell.
 */
@Composable
fun TrackerDetail(
    details: TrackerRecord,
    now: Instant,
    onEdit: () -> Unit,
    onReset: (Instant, String?) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showSeconds: Boolean = true,
    onJournal: ((String) -> Unit)? = null,
) {
    val tracker = details.tracker
    val active = details.activeSession
    val archived = tracker.archivedAt != null
    val accent = trackerAccent(tracker.color)
    // Only the timer and the hero bars follow the second. Everything else reads the calm clock.
    val progress = details.progress(now)
    val calmNow = rememberCalmNow(details, progress, now)
    val calm = remember(details, calmNow) { details.progress(calmNow) }
    val statistics = remember(details, calmNow) { details.statistics(calmNow) }
    // A period that has not begun cannot be restarted. Its start is changed in the editor.
    val canRestart = active != null && calm.startDelaySeconds <= 0
    var restartOpen by rememberSaveable(tracker.id.toString()) { mutableStateOf(false) }
    var journalOpen by rememberSaveable(tracker.id.toString()) { mutableStateOf(false) }
    var archiveOpen by rememberSaveable(tracker.id.toString()) { mutableStateOf(false) }
    var deleteOpen by rememberSaveable(tracker.id.toString()) { mutableStateOf(false) }

    val milestones = remember(details.milestones) { details.milestones.sortedBy { it.durationSeconds } }
    val history = remember(details.sessions) {
        details.sessions.filter { it.endedAt != null }.sortedByDescending { it.startedAt }
    }
    val pastLongest = remember(history) {
        history.maxOfOrNull { Duration.between(it.startedAt, it.endedAt).seconds.coerceAtLeast(0) } ?: 0L
    }
    val notes = remember(details.journalEntries) { details.journalEntries.sortedByDescending { it.createdAt } }

    val companion = LocalCompanion.current
    val celebrated = active?.let { companion.celebrated[it.id] } ?: 0L
    val cue = remember(details, calmNow, celebrated) {
        // An archived tracker is at rest: it keeps its mood but celebrates nothing.
        details.companionCue(calmNow, celebratedSeconds = celebrated).let { if (archived) it.copy(celebration = Celebration.NONE) else it }
    }
    // A celebration is only used up where it can be seen: on the hero, or as the bloom of its row on the rail.
    // Scrolled past both, it waits for the way back up or for the dashboard.
    val listState = rememberLazyListState()
    val heroVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == "counter" } } }
    val railVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == "milestones" } } }
    val showable = heroVisible || cue.celebration == Celebration.FULL && railVisible
    val run = rememberCelebration(if (showable) cue else cue.copy(celebration = Celebration.NONE))
    val shown = cueWhileCelebrating(run, cue)
    val line = companionText(shown).takeIf { companion.enabled && !archived && shown.kind.ordinal in SpokenCues }
    val fontScale = LocalDensity.current.fontScale
    val scene = HeroScene(
        light = if (archived) 0.3f else detailLight(calm.elapsedSeconds, calm.milestoneFraction),
        seed = tracker.id.hashCode(),
        horizon = 0.84f,
        glowFromEnd = 56.dp,
        live = !archived,
    )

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
            state = listState,
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "counter") {
                ResetHero(scene = scene, burstKey = run?.takeUnless { it.quiet }?.key) {
                    BoxWithConstraints(Modifier.padding(20.dp)) {
                        // Beside the name Rilo takes 68 dp from it. Where that would leave a long name too little
                        // room, on a narrow screen or with larger text, Rilo moves down beside the start date.
                        val riloBesideName = fontScale < 1.15f && maxWidth - HeaderFixedWidth >= 200.dp
                        val rilo: @Composable () -> Unit = {
                            Rilo(shown.mood, Modifier.size(56.dp), celebrateKey = run?.key, quiet = run?.quiet == true)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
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
                                        // A word too long for a line breaks at a syllable, never between two letters.
                                        // Simple breaking hyphenates only then; balanced lines would also split words that fit.
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            hyphens = Hyphens.Auto,
                                            lineBreak = LineBreak.Simple,
                                        ),
                                    )
                                    Text(
                                        stringResource(
                                            if (archived) R.string.tracker_archived_tracker else R.string.tracker_current_period,
                                        ),
                                        color = HeroMuted,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                if (companion.enabled && riloBesideName) rilo()
                            }
                            TrackerTimer(
                                if (showSeconds) progress.elapsedSeconds else progress.elapsedSeconds / SECONDS_PER_MINUTE * SECONDS_PER_MINUTE,
                                showSeconds,
                            )
                            val started: (@Composable () -> Unit)? = active?.let {
                                {
                                    Text(
                                        stringResource(
                                            if (calm.startDelaySeconds > 0) R.string.tracker_starts_at else R.string.tracker_started_at,
                                            formattedTrackerDate(it.startedAt),
                                        ),
                                        color = HeroMuted,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            if (companion.enabled && !riloBesideName) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.weight(1f)) { started?.invoke() }
                                    rilo()
                                }
                            } else started?.invoke()
                            if (line != null) {
                                // A milestone reached while the screen is open is announced; the other lines wait to be read.
                                // No tail: Rilo may sit in the header, above the timer, so a pointer here would aim at the timer tiles.
                                RiloBubble(
                                    line,
                                    if (shown.kind == CueKind.REACHED) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                                    tail = BubbleTail.None,
                                )
                            }
                            ProgressSummary(progress, tracker.targetAt, hasMilestones = milestones.isNotEmpty())
                        }
                    }
                }
            }
            if (tracker.category == Category.ALCOHOL) {
                item(key = "withdrawal") { AlcoholWithdrawalNotice() }
            }
            if (canRestart || onJournal != null) {
                item(key = "quick") {
                    QuickActions(
                        onJournal = if (onJournal != null) { { journalOpen = true } } else null,
                        onRestart = if (canRestart) { { restartOpen = true } } else null,
                    )
                }
            }
            if (active != null && recoveryStages(tracker.category).isNotEmpty()) {
                item(key = "recovery") { RecoveryCard(tracker.category, calm) }
            }
            item(key = "milestones") {
                val bloom = run?.takeUnless { it.quiet }
                MilestoneCard(milestones, calm, active?.startedAt, accent, celebrate = bloom?.milestone, celebrateKey = bloom?.key, pulse = !archived)
            }
            item(key = "records") {
                Records(
                    tracker, statistics, accent,
                    // The running period is the longest one, and there is an earlier one to compare it with.
                    longestNow = active != null && pastLongest > 0 && statistics.currentSeconds > pastLongest,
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
                        Text(stringResource(if (archived) R.string.tracker_restore else R.string.tracker_archive))
                    }
                    TextButton(onClick = { deleteOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.tracker_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (restartOpen && active != null && canRestart) {
        RestartPeriodDialog(
            currentStart = active.startedAt,
            currentSeconds = statistics.currentSeconds,
            totalSeconds = statistics.totalSeconds,
            pastLongestSeconds = pastLongest,
            onDismiss = { restartOpen = false },
            onReset = { timestamp, note ->
                restartOpen = false
                onReset(timestamp, note)
            },
        )
    }
    if (journalOpen && onJournal != null) {
        JournalNoteDialog(
            onDismiss = { journalOpen = false },
            onSave = { note ->
                journalOpen = false
                onJournal(note)
            },
        )
    }
    if (archiveOpen) {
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
    if (deleteOpen) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            title = { Text(stringResource(R.string.tracker_delete)) },
            text = { Text(stringResource(R.string.tracker_delete_help)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteOpen = false
                    onDelete()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteOpen = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/**
 * [now] for everything except the timer. It moves only when a label that counts minutes can
 * change: as a minute of the period completes and one second later, when the time left to a
 * step drops a minute. It follows every second during the first two minutes and the last two
 * before a milestone or recovery stage, where labels count seconds, and lands exactly on
 * each step. So the cards below the hero and the companion skip the per-second tick.
 */
@Composable
private fun rememberCalmNow(details: TrackerRecord, progress: TrackerProgress, now: Instant): Instant {
    val steps = remember(details.milestones, details.tracker.category) {
        (details.milestones.map { it.durationSeconds } + recoveryStages(details.tracker.category).map { it.afterSeconds }).sorted()
    }
    // Negative before a scheduled start.
    val sinceStart = progress.elapsedSeconds - progress.startDelaySeconds
    val next = steps.firstOrNull { it > progress.elapsedSeconds }
    val counting = sinceStart in 0 until 2 * SECONDS_PER_MINUTE || next != null && next - sinceStart < 2 * SECONDS_PER_MINUTE
    return remember(
        details,
        if (counting) sinceStart else Long.MIN_VALUE,
        Math.floorDiv(sinceStart, SECONDS_PER_MINUTE),
        Math.floorDiv(sinceStart - 1, SECONDS_PER_MINUTE),
    ) {
        // Right after a restart the ticking clock is a moment behind the new start, which must not read as a scheduled one.
        val start = details.activeSession?.startedAt
        if (start != null && start > now && Duration.between(now, start).seconds < 2) start else now
    }
}

/** A duration in full words. Screen readers spell out the units of the compact form letter by letter. */
@Composable
private fun spokenDuration(seconds: Long): String =
    if (seconds < SECONDS_PER_MINUTE) compactTrackerDuration(seconds) else elapsedLabel(seconds)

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
    // After a restart the digits change in place. Nothing rolls backward.
    val last = remember { longArrayOf(elapsedSeconds) }
    val rising = elapsedSeconds >= last[0]
    SideEffect { last[0] = elapsedSeconds }
    val day = CounterValue(digits.format(days), stringResource(R.string.tracker_day_digit))
    val hour = CounterValue(digits.format(hours), stringResource(R.string.tracker_hour_digit))
    val minute = CounterValue(digits.format(minutes), stringResource(R.string.tracker_minute_digit))
    val second = CounterValue(digits.format(seconds), stringResource(R.string.tracker_second_digit), rolls = false)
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
                                .background(HeroInk.copy(alpha = 0.07f), GlassShape)
                                .border(1.dp, GlassEdge, GlassShape)
                                .padding(horizontal = 3.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val style = TextStyle(
                                fontSize = if (value.digits.length > 4 || fontScale > 1.42f) 32.sp else 39.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                letterSpacing = (-1).sp,
                            )
                            if (value.rolls) RollingDigits(value.digits, style, roll = rising)
                            else Text(value.digits, style = style, maxLines = 1)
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

private data class CounterValue(val digits: String, val label: String, val rolls: Boolean = true)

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
            annotation = stringResource(
                R.string.recovery_stage_label,
                milestoneLabel(milestone),
                timeLeft(progress.remainingSeconds(milestone.durationSeconds)),
            ),
            fraction = progress.milestoneFraction,
            glow = true,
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
private fun ProgressLine(label: String, annotation: String, fraction: Float, glow: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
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
        ResetProgressBar(fraction, HeroMint, HeroMint.copy(alpha = 0.17f), glow = glow)
    }
}

/** Writing a note and starting over, side by side and equally calm. They stack when the font is large. */
@Composable
private fun QuickActions(onJournal: (() -> Unit)?, onRestart: (() -> Unit)?) {
    if (LocalDensity.current.fontScale >= 1.3f) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onJournal != null) QuickAction(R.string.add_journal, onJournal, Modifier.fillMaxWidth())
            if (onRestart != null) QuickAction(R.string.tracker_restart, onRestart, Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onJournal != null) QuickAction(R.string.add_journal, onJournal, Modifier.weight(1f).fillMaxHeight())
            if (onRestart != null) QuickAction(R.string.tracker_restart, onRestart, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun QuickAction(label: Int, onClick: () -> Unit, modifier: Modifier) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) { Text(stringResource(label), textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Simple)) }
}

@Composable
private fun Records(tracker: Tracker, statistics: TrackerStatistics, accent: Color, longestNow: Boolean) {
    val locale = appLocale()
    val currencyCode = tracker.currency
    val money = remember(locale, currencyCode) {
        currencyCode?.let { code -> NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(code) } }
    }
    val number = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 } }
    val tiles = buildList {
        add(
            RecordTile(
                stringResource(R.string.tracker_longest), compactTrackerDuration(statistics.longestSeconds),
                spokenDuration(statistics.longestSeconds), highlight = longestNow,
            ),
        )
        add(
            RecordTile(
                stringResource(R.string.tracker_total), compactTrackerDuration(statistics.totalSeconds),
                spokenDuration(statistics.totalSeconds),
            ),
        )
        val cost = statistics.savedMoney
        if (cost != null && money != null) add(RecordTile(stringResource(R.string.tracker_saved), money.format(cost)))
        statistics.savedTime?.let {
            add(RecordTile(stringResource(R.string.tracker_saved_time), compactTrackerDuration(it.seconds), spokenDuration(it.seconds)))
        }
        val avoided = statistics.avoidedConsumption
        if (avoided != null && tracker.consumptionUnit != null) {
            add(RecordTile(stringResource(R.string.tracker_avoided), number.format(avoided) + " " + tracker.consumptionUnit))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.tracker_records))
        tiles.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { StatTile(it, accent, Modifier.weight(1f).fillMaxHeight()) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private class RecordTile(val label: String, val value: String, val spoken: String? = null, val highlight: Boolean = false)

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

/** Value and label are read as one. A highlighted tile carries the tracker's accent as its edge. */
@Composable
private fun StatTile(tile: RecordTile, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (tile.highlight) BorderStroke(1.5.dp, accent) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tile.value,
                Modifier.spoken(tile.spoken),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            )
            Text(tile.label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun Modifier.spoken(text: String?): Modifier = if (text == null) this else semantics { contentDescription = text }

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
            Text(compactTrackerDuration(duration), Modifier.spoken(spokenDuration(duration)), style = MaterialTheme.typography.titleMedium)
            SoftText(stringResource(R.string.tracker_history_range, formattedTrackerDate(session.startedAt), formattedTrackerDate(end)))
            session.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun SoftText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Asked before a typed note is dropped by a tap outside its dialog or the back gesture. */
@Composable
private fun DiscardDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.discard_title)) },
        confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.discard_confirm)) } },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.discard_keep)) } },
    )
}

@Composable
private fun JournalNoteDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    var discardOpen by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = { if (note.isBlank()) onDismiss() else discardOpen = true },
        title = { Text(stringResource(R.string.add_journal)) },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(4000) },
                label = { Text(stringResource(R.string.note)) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                minLines = 3,
                maxLines = 6,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(note.trim()) }, enabled = note.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (discardOpen) DiscardDialog(onDiscard = onDismiss, onKeep = { discardOpen = false })
}

/**
 * Starting over, said kindly: what the period was and what stays is shown before anything
 * is asked. The three durations are those the history will hold after the chosen new start.
 */
@Composable
private fun RestartPeriodDialog(
    currentStart: Instant,
    currentSeconds: Long,
    totalSeconds: Long,
    pastLongestSeconds: Long,
    onDismiss: () -> Unit,
    onReset: (Instant, String?) -> Unit,
) {
    var useNow by rememberSaveable { mutableStateOf(true) }
    var customTime by rememberSaveable { mutableStateOf(Instant.now().toEpochMilli()) }
    var note by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    var discardOpen by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.tracker_restart)
    val period = if (useNow) currentSeconds
    else Duration.between(currentStart, Instant.ofEpochMilli(customTime)).seconds.coerceIn(0, currentSeconds.coerceAtLeast(0))
    val showRilo = LocalCompanion.current.enabled
    AlertDialog(
        onDismissRequest = { if (note.isBlank()) onDismiss() else discardOpen = true },
        icon = if (showRilo) { { Rilo(RiloMood.TENDER, Modifier.size(56.dp), RiloPalette.surface()) } } else null,
        title = { Text(title, textAlign = TextAlign.Center) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.restart_kind),
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.restart_kept_title),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (period > 0) KeptRow(stringResource(R.string.restart_this_period), period)
                        KeptRow(stringResource(R.string.tracker_total), totalSeconds - (currentSeconds - period).coerceAtLeast(0))
                        KeptRow(stringResource(R.string.tracker_longest), maxOf(pastLongestSeconds, period))
                    }
                }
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
    if (discardOpen) DiscardDialog(onDiscard = onDismiss, onKeep = { discardOpen = false })
}

@Composable
private fun KeptRow(label: String, seconds: Long) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(
            compactTrackerDuration(seconds),
            Modifier.spoken(spokenDuration(seconds)),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}
