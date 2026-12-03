package com.schneidermayer.reset.tracker

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.RecoveryArea
import com.schneidermayer.reset.domain.RecoveryStage
import com.schneidermayer.reset.domain.TrackerProgress
import com.schneidermayer.reset.domain.recoveryProgress
import com.schneidermayer.reset.ui.localDate
import java.time.Instant

internal enum class RailState { REACHED, NEXT, UPCOMING }

private val railMarker = 32.dp
private const val COLLAPSED_ROWS = 3

/** A card that holds one vertical timeline. */
@Composable
internal fun RailCard(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 12.dp).animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    summary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
            content()
        }
    }
}

/** One step on a timeline: a marker, the line to the next step, and the step's content. */
@Composable
internal fun RailRow(
    state: RailState,
    accent: Color,
    last: Boolean,
    symbol: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val line = if (state == RailState.REACHED) accent.copy(alpha = 0.4f) else scheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().drawBehind {
            if (!last) {
                val inset = railMarker.toPx() / 2
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - inset else inset
                drawLine(line, Offset(x, railMarker.toPx() + 3.dp.toPx()), Offset(x, size.height - 3.dp.toPx()), 2.dp.toPx())
            }
        },
    ) {
        // Colour marks what is reached or due next. Later steps stay quiet until their turn.
        val marker = Modifier.size(railMarker)
        when (state) {
            RailState.REACHED -> Box(marker.background(accent.copy(alpha = 0.15f), CircleShape), Alignment.Center) {
                if (symbol != null) Glyph(symbol, Modifier.size(19.dp), accent)
                else Icon(Icons.Default.Check, null, Modifier.size(17.dp), tint = accent)
            }
            RailState.NEXT -> Box(
                marker.background(accent.copy(alpha = 0.07f), CircleShape).border(1.5.dp, accent, CircleShape),
                Alignment.Center,
            ) {
                if (symbol != null) Glyph(symbol, Modifier.size(19.dp), accent)
                else Box(Modifier.size(9.dp).background(accent, CircleShape))
            }
            RailState.UPCOMING -> Box(marker.background(scheme.surfaceContainerHigh, CircleShape), Alignment.Center) {
                if (symbol != null) Glyph(symbol, Modifier.size(19.dp), scheme.outline)
                else Box(Modifier.size(7.dp).background(scheme.outline, CircleShape))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 6.dp, bottom = if (last) 0.dp else 18.dp), content = content)
    }
}

@Composable
private fun RailToggle(expanded: Boolean, onToggle: () -> Unit) {
    TextButton(
        onClick = onToggle,
        modifier = Modifier.padding(top = 6.dp).offset(x = (-12).dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Text(stringResource(if (expanded) R.string.show_less else R.string.show_all))
    }
}

/** Keeps the latest reached step, the next one, and the one after it. */
private fun <T> List<T>.aroundNext(reached: Int): List<T> {
    if (size <= COLLAPSED_ROWS) return this
    val from = (reached - 1).coerceIn(0, size - COLLAPSED_ROWS)
    return subList(from, from + COLLAPSED_ROWS)
}

@Composable
private fun RailProgress(fraction: Float, accent: Color) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(5.dp).clip(RoundedCornerShape(5.dp)),
        color = accent,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
internal fun MilestoneCard(
    milestones: List<Milestone>,
    progress: TrackerProgress,
    startedAt: Instant?,
    accent: Color,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val reached = milestones.count { it.durationSeconds <= progress.elapsedSeconds }
    val visible = if (expanded) milestones else milestones.aroundNext(reached)
    RailCard(
        title = stringResource(R.string.tracker_milestones),
        summary = stringResource(R.string.reached_of_total, reached, milestones.size),
    ) {
        if (milestones.isEmpty()) {
            Text(
                stringResource(R.string.tracker_milestone_none),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        visible.forEachIndexed { index, milestone ->
            val state = when {
                milestone.durationSeconds <= progress.elapsedSeconds -> RailState.REACHED
                milestone.id == progress.nextMilestone?.id -> RailState.NEXT
                else -> RailState.UPCOMING
            }
            val date = startedAt?.let { runCatching { it.plusSeconds(milestone.durationSeconds) }.getOrNull() }
            RailRow(state, accent, last = index == visible.lastIndex) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        milestoneLabel(milestone),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (state == RailState.UPCOMING) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        when {
                            state == RailState.NEXT -> timeLeft(milestone.durationSeconds - progress.elapsedSeconds)
                            date != null -> localDate(date)
                            else -> stringResource(R.string.tracker_milestone_upcoming)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state == RailState.NEXT) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state == RailState.NEXT) RailProgress(progress.milestoneFraction, accent)
            }
        }
        if (milestones.size > COLLAPSED_ROWS) RailToggle(expanded) { expanded = !expanded }
    }
}

/** What published research describes for body, brain and mind at each point after stopping. */
@Composable
internal fun RecoveryCard(category: Category, elapsedSeconds: Long) {
    val progress = recoveryProgress(category, elapsedSeconds)
    if (progress.stages.isEmpty()) return
    var filter by rememberSaveable(category) { mutableStateOf<RecoveryArea?>(null) }
    var expanded by rememberSaveable(category) { mutableStateOf(false) }
    val areas = remember(category) { RecoveryArea.entries.filter { area -> progress.stages.any { it.area == area } } }
    val stages = filter?.let { area -> progress.stages.filter { it.area == area } } ?: progress.stages
    val reached = stages.count { it.afterSeconds <= elapsedSeconds }
    val visible = if (expanded) stages else stages.aroundNext(reached)
    RailCard(
        title = stringResource(R.string.recovery_title),
        summary = stringResource(R.string.reached_of_total, reached, stages.size),
    ) {
        if (areas.size > 1) {
            Row(
                Modifier.padding(bottom = 12.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                FilterChip(filter == null, { filter = null }, { Text(stringResource(R.string.recovery_all)) })
                areas.forEach { area ->
                    FilterChip(
                        selected = filter == area,
                        onClick = { filter = area },
                        label = { Text(areaLabel(area)) },
                        leadingIcon = { Glyph(areaSymbol(area), Modifier.size(16.dp), areaColor(area)) },
                    )
                }
            }
        }
        visible.forEachIndexed { index, stage ->
            val state = when {
                stage.afterSeconds <= elapsedSeconds -> RailState.REACHED
                index == 0 || visible[index - 1].afterSeconds <= elapsedSeconds -> RailState.NEXT
                else -> RailState.UPCOMING
            }
            StageRow(stage, state, elapsedSeconds, stages.getOrNull(reached - 1), last = index == visible.lastIndex)
        }
        if (stages.size > COLLAPSED_ROWS) RailToggle(expanded) { expanded = !expanded }
        Text(
            stringResource(R.string.recovery_disclaimer),
            Modifier.padding(top = 6.dp, bottom = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun StageRow(stage: RecoveryStage, state: RailState, elapsedSeconds: Long, previous: RecoveryStage?, last: Boolean) {
    val color = areaColor(stage.area)
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    RailRow(state, color, last, areaSymbol(stage.area)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.recovery_stage_label, stageTime(stage.afterSeconds), areaLabel(stage.area)),
                Modifier.weight(1f),
                color = if (state == RailState.UPCOMING) scheme.onSurfaceVariant else color,
                style = MaterialTheme.typography.labelMedium,
            )
            if (state == RailState.NEXT) {
                Text(
                    timeLeft(stage.afterSeconds - elapsedSeconds),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Text(
            stringResource(recoveryTitle(stage)),
            Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.titleSmall,
            color = if (state == RailState.UPCOMING) scheme.onSurfaceVariant else scheme.onSurface,
        )
        Text(
            stringResource(recoveryText(stage)),
            Modifier.padding(top = 3.dp),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        // The citation stays one tap away without competing with the finding itself.
        Text(
            stringResource(R.string.recovery_source, stage.source.label),
            Modifier.clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) { runCatching { uriHandler.openUri(stage.source.url) } }
                .padding(vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
            color = scheme.outline,
        )
        if (state == RailState.NEXT) {
            val from = previous?.afterSeconds ?: 0L
            val fraction = (elapsedSeconds - from).toFloat() / (stage.afterSeconds - from).coerceAtLeast(1)
            RailProgress(fraction, color)
        }
    }
}
