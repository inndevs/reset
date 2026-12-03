package com.schneidermayer.reset.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.schneidermayer.reset.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun appLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

@Composable
fun elapsedLabel(totalSeconds: Long, showSeconds: Boolean = false): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    val days = seconds / 86_400
    val hours = seconds % 86_400 / 3_600
    val minutes = seconds % 3_600 / 60
    return buildList {
        if (days > 0) add(pluralStringResource(R.plurals.time_days, days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), days))
        if (hours > 0 || days > 0) add(pluralStringResource(R.plurals.time_hours, hours.toInt(), hours))
        add(pluralStringResource(R.plurals.time_minutes, minutes.toInt(), minutes))
        if (showSeconds) add(pluralStringResource(R.plurals.time_seconds, (seconds % 60).toInt(), seconds % 60))
    }.joinToString(" ")
}

@Composable
fun compactElapsed(totalSeconds: Long, showSeconds: Boolean = false): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    val days = seconds / 86_400
    val hours = seconds % 86_400 / 3_600
    val minutes = seconds % 3_600 / 60
    val base = if (days > 0) stringResource(R.string.elapsed_compact, days, hours, minutes)
    else stringResource(R.string.elapsed_compact_hours, hours, minutes)
    return if (showSeconds) stringResource(R.string.elapsed_with_seconds, base, seconds % 60) else base
}

@Composable
fun localDate(time: Instant): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    .withLocale(appLocale())
    .withZone(ZoneId.systemDefault())
    .format(time)
