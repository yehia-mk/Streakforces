package com.streakforces.app.ui.components

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.streakforces.app.R
import com.streakforces.app.ui.theme.LocalDarkTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * A date button and a time button side by side; each opens a picker. Dates outside
 * [minDate]..[maxDate] can't be picked. The caller checks the exact time (e.g. not in the future).
 */
@Composable
fun DateTimeField(
    value: LocalDateTime,
    today: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    minDate: LocalDate? = null,
    maxDate: LocalDate = today,
) {
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val dateText = formatShortDate(
        value.toLocalDate(),
        today,
        stringResource(R.string.nav_today),
        stringResource(R.string.day_yesterday),
    )
    val timeText = formatTime(value.toLocalTime(), is24Hour)
    val dateLabel = stringResource(R.string.pick_date, dateText)
    val timeLabel = stringResource(R.string.pick_time, timeText)

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { showDate = true },
            modifier = Modifier
                .weight(1.4f)
                .semantics { contentDescription = dateLabel },
        ) {
            Icon(Icons.Filled.DateRange, contentDescription = null)
            Text(dateText, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            onClick = { showTime = true },
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = timeLabel },
        ) {
            Text(timeText, maxLines = 1)
        }
    }

    if (showDate) {
        DatePickerPopup(
            initial = value.toLocalDate(),
            minDate = minDate,
            maxDate = maxDate,
            onDismiss = { showDate = false },
            onPicked = {
                showDate = false
                onDateChange(it)
            },
        )
    }
    if (showTime) {
        TimePickerPopup(
            initial = value.toLocalTime(),
            is24Hour = is24Hour,
            onDismiss = { showTime = false },
            onPicked = {
                showTime = false
                onTimeChange(it)
            },
        )
    }
}

@Composable
private fun DatePickerPopup(
    initial: LocalDate,
    minDate: LocalDate?,
    maxDate: LocalDate,
    onDismiss: () -> Unit,
    onPicked: (LocalDate) -> Unit,
) {
    // The Material date picker works in UTC milliseconds at midnight of each date.
    val selectable = remember(minDate, maxDate) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = LocalDate.ofEpochDay(Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY))
                return date <= maxDate && (minDate == null || date >= minDate)
            }

            override fun isSelectableYear(year: Int): Boolean =
                year <= maxDate.year && (minDate == null || year >= minDate.year)
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toEpochDay() * MILLIS_PER_DAY,
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPicked(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) }
                        ?: onDismiss()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state, showModeToggle = false)
    }
}

/** Android's own time picker dialog, shown while this is in the composition. */
@Composable
private fun TimePickerPopup(
    initial: LocalTime,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onPicked: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalDarkTheme.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(Unit) {
        val dialog = TimePickerDialog(
            context,
            if (dark) R.style.TimePickerDark else R.style.TimePickerLight,
            { _, hour, minute -> currentOnPicked(LocalTime.of(hour, minute)) },
            initial.hour,
            initial.minute,
            is24Hour,
        )
        dialog.setOnDismissListener { currentOnDismiss() }
        dialog.show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
