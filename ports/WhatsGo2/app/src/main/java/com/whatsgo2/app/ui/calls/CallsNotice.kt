package com.whatsgo2.app.ui.calls

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.whatsgo2.app.core.CALLS_ENABLED_KEY
import com.whatsgo2.app.data.SettingsRepository
import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.R

/** Shown after calls are turned on: they also switch the login to a browser, which has a cost. */
@Composable
fun CallsNoticeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Call, contentDescription = null) },
        title = { Text(stringResource(R.string.calls_notice_title)) },
        text = { Text(stringResource(R.string.calls_notice_body)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.calls_notice_ok)) } }
    )
}

/** Shown when Connect as a browser is turned on by itself. */
@Composable
fun BrowserLoginNoticeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.browser_notice_title)) },
        text = { Text(stringResource(R.string.browser_notice_body)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.calls_notice_ok)) } }
    )
}

/** Whether calls are allowed, kept up to date; off until the user turns them on. */
@Composable
fun rememberCallsEnabled(): State<Boolean> {
    val context = LocalContext.current
    val repo = remember { SettingsRepository(context.applicationContext) }
    return repo.observeBoolean(CALLS_ENABLED_KEY, false).collectAsState(initial = false)
}

/** A small pill marking calls as experimental. */
@Composable
fun ExperimentalBadge(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.small, color = cs.tertiaryContainer, contentColor = cs.onTertiaryContainer, modifier = modifier) {
        Text(
            stringResource(R.string.calls_experimental),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
