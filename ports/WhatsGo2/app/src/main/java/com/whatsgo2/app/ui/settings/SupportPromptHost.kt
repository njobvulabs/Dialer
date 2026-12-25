package com.whatsgo2.app.ui.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.di.appViewModel
import kotlinx.coroutines.delay

private const val PROMPT_DELAY_MS = 45_000L

/**
 * The occasional "support the developer" dialog, plus the support screen it opens.
 * [calm] is true while the user is on the home screen with nothing else open, so the dialog never
 * lands on top of a chat, a call, an update or a sync. It appears after [PROMPT_DELAY_MS] of calm.
 */
@Composable
fun SupportPromptHost(calm: Boolean, viewModel: SupportPromptViewModel = appViewModel()) {
    val visible by viewModel.visible.collectAsStateWithLifecycle()
    var showSupport by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(calm) {
        if (calm) {
            delay(PROMPT_DELAY_MS)
            viewModel.maybeShow()
        }
    }

    if (visible) {
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            icon = { Icon(Icons.Filled.Favorite, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.about_support)) },
            text = {
                Text(
                    stringResource(
                        if (viewModel.afterUpdate) R.string.support_prompt_updated else R.string.support_prompt_body
                    )
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.supportOpened(); showSupport = true }) {
                    Text(stringResource(R.string.support_prompt_action))
                }
            },
            dismissButton = { TextButton(viewModel::dismiss) { Text(stringResource(R.string.support_prompt_later)) } }
        )
    }
    if (showSupport) SupportSheet { showSupport = false }
}
