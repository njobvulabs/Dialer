package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.db.EditHistoryEntity
import com.whatsgo2.app.core.nameMentions
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.theme.Corner

/** What an edited message says now, and what it said before, newest first. */
@Composable
internal fun EditHistorySheet(current: String, earlier: List<EditHistoryEntity>?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AppBottomSheet(onDismiss) {
        Text(
            stringResource(R.string.ui_edit_history), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Version(stringResource(R.string.ui_edit_history_current), current, highlighted = true) }
            items(earlier.orEmpty(), key = { it.id }) {
                Version(
                    stringResource(R.string.ui_edit_history_replaced, TimeFormatter.dateTime(context, it.replacedAt)),
                    it.text
                )
            }
            // null while still being read
            if (earlier?.isEmpty() == true) item {
                Text(
                    stringResource(R.string.ui_edit_history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun Version(label: String, text: String, highlighted: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(Corner.Large),
        color = if (highlighted) cs.primaryContainer else cs.surfaceContainerHigh
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            SelectionContainer {
                Text(
                    nameMentions(text, LocalMentionNames.current).ifEmpty { stringResource(R.string.ui_edit_history_no_text) },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}
