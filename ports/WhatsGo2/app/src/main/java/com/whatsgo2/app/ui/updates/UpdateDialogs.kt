package com.whatsgo2.app.ui.updates

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun UpdateDialogs(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val s = state) {
        UpdateState.Idle -> Unit

        UpdateState.Checking -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(com.whatsgo2.app.R.string.ui_checking_for_updates)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(com.whatsgo2.app.R.string.ui_please_wait))
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(viewModel::dismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_cancel)) } }
        )

        is UpdateState.UpToDate -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(com.whatsgo2.app.R.string.ui_you_re_up_to_date)) },
            text = { Text(stringResource(R.string.ui_whatsgo_x_is_the_latest_version, s.version)) },
            confirmButton = { TextButton(viewModel::dismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_ok)) } }
        )

        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(com.whatsgo2.app.R.string.ui_update)) },
            text = { Text(s.message) },
            confirmButton = { TextButton(viewModel::dismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_ok)) } }
        )

        is UpdateState.Available -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(com.whatsgo2.app.R.string.ui_update_available)) },
            text = {
                Column {
                    val mb = s.info.sizeBytes / (1024f * 1024f)
                    Text(
                        buildString {
                            append(stringResource(R.string.ui_version_x, s.info.version))
                            if (s.info.sizeBytes > 0) append("  •  ${"%.1f".format(mb)} MB")
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.ui_what_s_new), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        s.info.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = { Button(viewModel::update) { Text(stringResource(com.whatsgo2.app.R.string.ui_update)) } },
            dismissButton = { TextButton(viewModel::dismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_cancel)) } }
        )

        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = viewModel::hide,
            title = { Text(stringResource(com.whatsgo2.app.R.string.ui_downloading_update)) },
            text = {
                Column {
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.ui_you_can_close_this_the_download),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(viewModel::hide) { Text(stringResource(com.whatsgo2.app.R.string.ui_hide)) } },
            dismissButton = { TextButton(viewModel::cancelDownload) { Text(stringResource(com.whatsgo2.app.R.string.ui_cancel_download)) } }
        )

        is UpdateState.Ready -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(com.whatsgo2.app.R.string.ui_update_ready)) },
            text = { Text(stringResource(R.string.ui_whatsgo_x_has_been_downloaded, s.version)) },
            confirmButton = { Button(viewModel::install) { Text(stringResource(com.whatsgo2.app.R.string.ui_install)) } },
            dismissButton = { TextButton(viewModel::dismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_later)) } }
        )
    }
}