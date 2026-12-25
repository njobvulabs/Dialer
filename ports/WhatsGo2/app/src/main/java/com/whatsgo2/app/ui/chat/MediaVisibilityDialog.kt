package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.MEDIA_VISIBILITY_OFF
import com.whatsgo2.app.core.MEDIA_VISIBILITY_ON

/** Chooses whether one chat's photos and videos are saved to the gallery. */
@Composable
internal fun MediaVisibilityDialog(
    /** What the setting for all chats says, shown beside "Default". */
    visibleForAll: Boolean,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val byDefault = stringResource(if (visibleForAll) R.string.ui_yes else R.string.ui_no)
    val options = listOf(
        "" to stringResource(R.string.ui_media_visibility_default, byDefault),
        MEDIA_VISIBILITY_ON to stringResource(R.string.ui_yes),
        MEDIA_VISIBILITY_OFF to stringResource(R.string.ui_no)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_media_visibility)) },
        text = {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.ui_media_visibility_chat_body),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                options.forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = value == selected, role = Role.RadioButton) { onSelect(value) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}
