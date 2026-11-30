package com.streakforces.app.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.streakforces.app.R
import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.ui.components.DateTimeField
import java.time.LocalDate

/** "I slipped": when it happened (defaults to now) and an optional note about the trigger. */
@Composable
fun SlipDialog(
    draft: SlipDraft,
    today: LocalDate,
    actions: TodayActions,
) {
    AlertDialog(
        onDismissRequest = actions.onSlipCancel,
        title = { Text(stringResource(R.string.slip_title, draft.habitName)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.slip_body),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                Text(
                    text = stringResource(R.string.slip_when),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                DateTimeField(
                    value = draft.at,
                    today = today,
                    minDate = draft.minDate,
                    onDateChange = actions.onSlipDate,
                    onTimeChange = actions.onSlipTime,
                )
                draft.problem?.let { problem ->
                    Text(
                        text = stringResource(
                            when (problem) {
                                TimeProblem.IN_FUTURE -> R.string.time_in_future
                                TimeProblem.BEFORE_START -> R.string.slip_before_start
                                // Only "clean since" checks can report this one.
                                TimeProblem.AFTER_SLIP -> R.string.clean_since_after_slip
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                OutlinedTextField(
                    value = draft.note,
                    onValueChange = actions.onSlipNote,
                    label = { Text(stringResource(R.string.slip_note)) },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = actions.onSlipSave, enabled = draft.canSave) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = actions.onSlipCancel) { Text(stringResource(R.string.cancel)) }
        },
    )
}
