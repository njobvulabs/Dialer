package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.db.AppDatabase
import com.example.data.repository.AppRepository
import com.example.ui.MainViewModel
import com.example.ui.theme.AppCornerRadius
import com.example.util.AppBackupManager
import com.example.util.copyUriToCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupRestoreCard(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel? = null,
    repository: AppRepository? = null,
    onRestored: () -> Unit = {},
    configSet: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentViewModel = rememberUpdatedState(viewModel)
    val currentOnRestored = rememberUpdatedState(onRestored)
    val activeRepository = remember(repository, context) {
        repository ?: AppRepository(AppDatabase.getDatabase(context))
    }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            failed = false
            status = "Exporting backup..."
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        val title = if (configSet != null) "nj_backup_${configSet}_" else "nj_backup_"
                        AppBackupManager.exportTo(context, activeRepository, output)
                    } ?: false
                }.getOrDefault(false)
            }
            busy = false
            failed = !ok
            status = if (ok) "Backup exported." else "Export failed."
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            failed = false
            status = "Restoring backup..."
            val outcome = withContext(Dispatchers.IO) {
                val file = copyUriToCache(context, uri, "backup")
                    ?: return@withContext Pair(null, "Could not read backup file.")
                try {
                    val result = AppBackupManager.importAny(context, file, activeRepository)
                    Pair(result, if (result == null) "Restore failed - invalid backup file." else "")
                } finally {
                    runCatching { file.delete() }
                }
            }
            busy = false
            val imported = outcome.first
            failed = imported == null
            status = imported?.let { describeImport(it) } ?: outcome.second
            if (imported != null) {
                currentViewModel.value?.refreshLauncherBackgroundPrefs()
                currentOnRestored.value()
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AppCornerRadius.md,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Backup & Restore",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Exports a ZIP with app data, launcher wallpapers and slideshow images, launcher settings, and assistant settings. Restores this app's ZIP backups and older JSON backups.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
            )
            if (busy) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(14.dp))
            Row {
                AppPrimaryButton(
                    text = "Export ZIP",
                    icon = AppIcons.FileDownload,
                    enabled = !busy,
                    onClick = {
                        exportLauncher.launch(
                            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/zip"
                                putExtra(
                                    Intent.EXTRA_TITLE,
                                    "nj_backup_${System.currentTimeMillis()}.zip"
                                )
                            }
                        )
                    }
                )
                Spacer(Modifier.width(10.dp))
                AppSecondaryButton(
                    text = "Restore",
                    icon = AppIcons.Restore,
                    enabled = !busy,
                    onClick = {
                        restoreLauncher.launch(
                            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                            }
                        )
                    }
                )
            }
        }
    }
}

private fun describeImport(result: AppBackupManager.ImportResult): String {
    val parts = mutableListOf("${result.notes} notes")
    if (result.bookmarks > 0) parts.add("${result.bookmarks} bookmarks")
    if (result.history > 0) parts.add("${result.history} history entries")
    if (result.contacts > 0) parts.add("${result.contacts} contacts")
    if (result.calendarEvents > 0) parts.add("${result.calendarEvents} events")
    return "Restored ${parts.joinToString(", ")}."
}
