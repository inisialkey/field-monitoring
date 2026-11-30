package com.inisialkey.fieldmonitoring.report.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.inisialkey.fieldmonitoring.R
import com.inisialkey.fieldmonitoring.core.ui.components.FieldError

@Composable
internal fun FormTextField(
    state: TextFieldState,
    label: String,
    maxLength: Int,
    focusRequester: FocusRequester,
    error: String? = null,
    supporting: String? = null,
    placeholder: String? = null,
    showCounter: Boolean = false,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        state = state,
        labelPosition = TextFieldLabelPosition.Above(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        isError = error != null,
        supportingText = if (error != null || supporting != null || showCounter) {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (error != null) {
                            FieldError(error)
                        } else if (supporting != null) {
                            Text(supporting)
                        }
                    }
                    if (showCounter) Text(stringResource(R.string.char_counter, state.text.length, maxLength))
                }
            }
        } else {
            null
        },
        inputTransformation = InputTransformation.maxLength(maxLength),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = 4),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .semantics { if (error != null) error(error) },
    )
}
