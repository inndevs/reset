package com.schneidermayer.reset.tracker

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.RecoveryArea
import com.schneidermayer.reset.domain.SECONDS_PER_DAY
import com.schneidermayer.reset.ui.appLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val trackerPalette = listOf(
    "#087A68", "#3269BA", "#7655A9", "#B0503A",
    "#A16618", "#984C77", "#566C35", "#455976",
)

internal const val SECONDS_PER_MINUTE = 60L
internal const val SECONDS_PER_HOUR = 3600L
private const val SECONDS_PER_YEAR = 365 * SECONDS_PER_DAY
private const val SECONDS_PER_MONTH = 30 * SECONDS_PER_DAY
private const val SECONDS_PER_WEEK = 7 * SECONDS_PER_DAY

@StringRes
internal fun categoryResource(category: Category): Int = when (category) {
    Category.NICOTINE -> R.string.tracker_cat_nicotine
    Category.ALCOHOL -> R.string.tracker_cat_alcohol
    Category.CANNABIS -> R.string.tracker_cat_cannabis
    Category.CAFFEINE -> R.string.tracker_cat_caffeine
    Category.SUGAR -> R.string.tracker_cat_sugar
    Category.SOCIAL_MEDIA -> R.string.tracker_cat_social
    Category.GAMBLING -> R.string.tracker_cat_gambling
    Category.CUSTOM -> R.string.tracker_cat_custom
}

@Composable
fun categoryLabel(category: Category): String = stringResource(categoryResource(category))

fun trackerColor(value: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrElse { Color(0xFF087A68) }

@Composable
fun trackerAccent(value: String): Color {
    val accent = trackerColor(value)
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.2f
    val contrastColor = if (dark) Color.White else Color.Black
    var accessible = accent
    repeat(12) {
        val lighter = maxOf(accessible.luminance(), surface.luminance())
        val darker = minOf(accessible.luminance(), surface.luminance())
        if ((lighter + 0.05f) / (darker + 0.05f) >= 4.5f) return accessible
        accessible = lerp(accessible, contrastColor, 0.18f)
    }
    return accessible
}

@Composable
fun milestoneLabel(milestone: Milestone): String =
    milestone.title.ifBlank { milestoneDuration(milestone.durationSeconds) }

@Composable
internal fun milestoneDuration(seconds: Long): String {
    val (quantity, resource) = when {
        seconds % SECONDS_PER_YEAR == 0L -> seconds / SECONDS_PER_YEAR to R.plurals.tracker_years
        seconds % SECONDS_PER_DAY == 0L -> seconds / SECONDS_PER_DAY to R.plurals.tracker_days
        seconds % SECONDS_PER_HOUR == 0L -> seconds / SECONDS_PER_HOUR to R.plurals.tracker_hours
        seconds % SECONDS_PER_MINUTE == 0L -> seconds / SECONDS_PER_MINUTE to R.plurals.tracker_minutes
        else -> seconds to R.plurals.tracker_seconds
    }
    return pluralStringResource(resource, quantity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), quantity)
}

/** Time after stopping, in the largest unit that divides it evenly. */
@Composable
internal fun stageTime(seconds: Long): String {
    val (quantity, resource) = stageTimeParts(seconds)
    return pluralStringResource(resource, quantity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), quantity)
}

/** The count and plural resource behind [stageTime], for callers outside composition such as widgets. */
internal fun stageTimeParts(seconds: Long): Pair<Long, Int> = when {
    seconds % SECONDS_PER_YEAR == 0L -> seconds / SECONDS_PER_YEAR to R.plurals.tracker_years
    seconds % SECONDS_PER_MONTH == 0L -> seconds / SECONDS_PER_MONTH to R.plurals.recovery_months
    seconds % SECONDS_PER_WEEK == 0L -> seconds / SECONDS_PER_WEEK to R.plurals.recovery_weeks
    seconds % SECONDS_PER_DAY == 0L -> seconds / SECONDS_PER_DAY to R.plurals.tracker_days
    seconds % SECONDS_PER_HOUR == 0L -> seconds / SECONDS_PER_HOUR to R.plurals.tracker_hours
    seconds % SECONDS_PER_MINUTE == 0L -> seconds / SECONDS_PER_MINUTE to R.plurals.tracker_minutes
    else -> seconds to R.plurals.tracker_seconds
}

@Composable
internal fun timeLeft(seconds: Long): String =
    stringResource(R.string.time_left, compactTrackerDuration(seconds.coerceAtLeast(0)))

@Composable
internal fun areaLabel(area: RecoveryArea): String = stringResource(
    when (area) {
        RecoveryArea.BODY -> R.string.recovery_area_body
        RecoveryArea.BRAIN -> R.string.recovery_area_brain
        RecoveryArea.MIND -> R.string.recovery_area_mind
    },
)

@Composable
internal fun areaColor(area: RecoveryArea): Color = trackerAccent(
    when (area) {
        RecoveryArea.BODY -> "#B0503A"
        RecoveryArea.BRAIN -> "#7655A9"
        RecoveryArea.MIND -> "#3269BA"
    },
)

@Composable
fun compactTrackerDuration(seconds: Long): String {
    val days = seconds / SECONDS_PER_DAY
    val hours = seconds / SECONDS_PER_HOUR % 24
    val minutes = seconds / SECONDS_PER_MINUTE % 60
    return when {
        days > 0 -> stringResource(R.string.tracker_days_hours, days, hours)
        hours > 0 -> stringResource(R.string.tracker_hours_mins, hours, minutes)
        minutes > 0 -> stringResource(R.string.tracker_mins, minutes)
        else -> pluralStringResource(R.plurals.tracker_seconds, seconds.toInt(), seconds)
    }
}

@Composable
internal fun formattedTrackerDate(value: Instant): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(appLocale())
    .format(value.atZone(ZoneId.systemDefault()))

@Composable
internal fun AlcoholWithdrawalNotice() {
    val uriHandler = LocalUriHandler.current
    val source = stringResource(R.string.tracker_withdrawal_source_url)
    Box(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Column {
            Text(stringResource(R.string.tracker_withdrawal_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.tracker_withdrawal_body),
                modifier = Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { runCatching { uriHandler.openUri(source) } }) {
                Text(stringResource(R.string.tracker_withdrawal_source))
            }
        }
    }
}
