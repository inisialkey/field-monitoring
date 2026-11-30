package com.inisialkey.fieldmonitoring.report.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.inisialkey.fieldmonitoring.R
import com.inisialkey.fieldmonitoring.core.ui.formatDate
import com.inisialkey.fieldmonitoring.core.ui.formatTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun IncidentTimeField(incidentAt: Instant, offsetMinutes: Int, onChange: (Instant) -> Unit) {
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    val local = incidentAt.atOffset(ZoneOffset.ofTotalSeconds(offsetMinutes * 60))
    val pickDate = stringResource(R.string.pick_date)
    val pickTime = stringResource(R.string.pick_time)
    val date = formatDate(incidentAt, offsetMinutes)
    val time = formatTime(incidentAt, offsetMinutes)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { showDate = true },
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "$pickDate, $date" },
        ) {
            Icon(painterResource(R.drawable.ic_calendar_today), contentDescription = null)
            Text(date, modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            onClick = { showTime = true },
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "$pickTime, $time" },
        ) {
            Icon(painterResource(R.drawable.ic_schedule), contentDescription = null)
            Text(time, modifier = Modifier.padding(start = 8.dp))
        }
    }

    if (showDate) {
        val datePicker = rememberDatePickerState(
            initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = PastDates,
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePicker.selectedDateMillis?.let { millis ->
                            onChange(local.with(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()).toInstant())
                        }
                        showDate = false
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = datePicker)
        }
    }

    if (showTime) {
        val timePicker = rememberTimePickerState(initialHour = local.hour, initialMinute = local.minute, is24Hour = true)
        TimePickerDialog(
            onDismissRequest = { showTime = false },
            title = { Text(pickTime) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChange(local.withHour(timePicker.hour).withMinute(timePicker.minute).withSecond(0).withNano(0).toInstant())
                        showTime = false
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            TimeInput(state = timePicker)
        }
    }
}

private object PastDates : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        utcTimeMillis <= LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    override fun isSelectableYear(year: Int): Boolean = year <= LocalDate.now().year
}
