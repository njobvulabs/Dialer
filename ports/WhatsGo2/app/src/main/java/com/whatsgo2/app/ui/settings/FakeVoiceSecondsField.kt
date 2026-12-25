package com.whatsgo2.app.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.parseFakeVoiceSeconds
import com.whatsgo2.app.ui.theme.GroupedItem

/** Where the seconds for the custom voice note length are typed, under its toggle. */
@Composable
internal fun FakeVoiceSecondsField(value: String, onValueChange: (String) -> Unit, index: Int, count: Int) {
    val invalid = value.isNotEmpty() && parseFakeVoiceSeconds(value) == null
    GroupedItem(index = index, count = count, role = null) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ui_fake_voice_seconds_label)) },
            singleLine = true,
            isError = invalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            supportingText = {
                Text(
                    if (value.isEmpty() || invalid) stringResource(R.string.ui_fake_voice_seconds_range)
                    else stringResource(R.string.ui_fake_voice_seconds_note)
                )
            },
            shape = MaterialTheme.shapes.large
        )
        Spacer(Modifier.height(2.dp))
    }
}
