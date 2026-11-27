package com.schneidermayer.reset.tracker

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.schneidermayer.reset.R
import com.schneidermayer.reset.ui.appLocale
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackerDateTimeField(
    label: String,
    instant: Instant,
    onChange: (Instant) -> Unit,
    min: Instant? = null,
    max: Instant? = null,
) {
    var selectingDate by rememberSaveable { mutableStateOf(false) }
    var selectingTime by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val local = instant.atZone(zone)
    val date = local.toLocalDate()
    val locale = appLocale()
    val context = LocalContext.current
    val dateText = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val timeText = DateFormat.getTimeFormat(context).format(Date.from(instant))
    val dateDescription = stringResource(R.string.tracker_choose_date, label)
    val timeDescription = stringResource(R.string.tracker_choose_time, label)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { selectingDate = true },
                modifier = Modifier.semantics { contentDescription = "$dateDescription, $dateText" },
            ) {
                Text(dateText)
            }
            OutlinedButton(
                onClick = { selectingTime = true },
                modifier = Modifier.semantics { contentDescription = "$timeDescription, $timeText" },
            ) {
                Text(timeText)
            }
        }
    }
    if (selectingDate) {
        val minDate = min?.atZone(zone)?.toLocalDate()
        val maxDate = max?.atZone(zone)?.toLocalDate()
        val earliestYear = minOf(minDate?.year ?: 1900, date.year)
        val latestYear = maxOf(maxDate?.year ?: 2100, date.year)
        val selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val value = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                return (minDate == null || !value.isBefore(minDate)) &&
                    (maxDate == null || !value.isAfter(maxDate))
            }

            override fun isSelectableYear(year: Int): Boolean =
                (minDate == null || year >= minDate.year) && (maxDate == null || year <= maxDate.year)
        }
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = earliestYear..latestYear,
            selectableDates = selectableDates,
        )
        DatePickerDialog(
            onDismissRequest = { selectingDate = false },
            confirmButton = {
                TextButton(
                    enabled = picker.selectedDateMillis?.let(selectableDates::isSelectableDate) == true,
                    onClick = {
                        picker.selectedDateMillis?.let { millis ->
                            val selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            val selected = selectedDate.atTime(local.toLocalTime())
                            onChange(ZonedDateTime.ofLocal(selected, zone, local.offset).toInstant())
                        }
                        selectingDate = false
                    },
                ) { Text(stringResource(R.string.tracker_dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { selectingDate = false }) {
                    Text(stringResource(R.string.tracker_editor_cancel))
                }
            },
        ) {
            DatePicker(state = picker)
        }
    }
    if (selectingTime) {
        val picker = rememberTimePickerState(
            initialHour = local.hour,
            initialMinute = local.minute,
            is24Hour = DateFormat.is24HourFormat(context),
        )
        Dialog(onDismissRequest = { selectingTime = false }) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(timeDescription, style = MaterialTheme.typography.titleSmall)
                    TimePicker(state = picker)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { selectingTime = false }) {
                            Text(stringResource(R.string.tracker_editor_cancel))
                        }
                        TextButton(onClick = {
                            val selected = date.atTime(picker.hour, picker.minute)
                            if (picker.hour != local.hour || picker.minute != local.minute) {
                                onChange(ZonedDateTime.ofLocal(selected, zone, local.offset).toInstant())
                            }
                            selectingTime = false
                        }) {
                            Text(stringResource(R.string.tracker_dialog_ok))
                        }
                    }
                }
            }
        }
    }
}
