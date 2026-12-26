package com.schneidermayer.reset.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.schneidermayer.reset.R
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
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
fun money(amount: BigDecimal, code: String): String =
    NumberFormat.getCurrencyInstance(appLocale()).apply { currency = Currency.getInstance(code) }.format(amount)

/** An amount of use, with one decimal at most. */
@Composable
fun amount(value: Double): String = NumberFormat.getNumberInstance(appLocale()).apply { maximumFractionDigits = 1 }.format(value)

@Composable
fun consumption(value: Double, unit: String?): String = listOfNotNull(amount(value), unit?.takeIf { it.isNotBlank() }).joinToString(" ")

@Composable
fun localDate(time: Instant): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    .withLocale(appLocale())
    .withZone(ZoneId.systemDefault())
    .format(time)
