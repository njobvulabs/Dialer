package com.example.ui.screens.vault

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.landscapeContentWidth
import com.example.ui.components.AppIcons
import com.example.util.AppLock
import com.example.util.BiometricPinVault
import com.example.util.RecycleBin
import com.example.util.StorageHelper
import com.example.util.VaultCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class VaultEntry(val file: File, val name: String, val size: Long)

private fun clearVaultOpenCache(context: Context) {
    runCatching {
        File(context.cacheDir, "vault_open").listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }
}

/**
 * Locked vault of authenticated, at-rest encrypted files. Uses the shared app
 * PIN (see AppLock) so one PIN unlocks Notes + this File Vault. Files are
 * AES-256-GCM encrypted and stored in app-private storage; names and content
 * are unrecoverable without the PIN.
 */
@Composable
fun VaultScreen(onOpenMedia: (File, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pinDraft by remember { mutableStateOf("") }
    var setupMode by remember { mutableStateOf(!AppLock.isPinSet(context)) }
    var error by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<VaultEntry?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var changeOld by remember { mutableStateOf("") }
    var changeNew by remember { mutableStateOf("") }
    var changeConfirm by remember { mutableStateOf("") }
    var changeError by remember { mutableStateOf<String?>(null) }
    var biometricEnabled by remember { mutableStateOf(BiometricPinVault.isEnabled(context)) }
    var biometricPrompted by remember { mutableStateOf(false) }
    var showBiometricPinDialog by remember { mutableStateOf(false) }
    var biometricPinDraft by remember { mutableStateOf("") }
    var biometricPinError by remember { mutableStateOf<String?>(null) }
    var biometricBusy by remember { mutableStateOf(false) }
    val biometricActivity = context as? Activity
    val biometricSupported = biometricActivity != null && BiometricPinVault.isSupported(context)

    fun loadEntries() {
        if (!unlocked) return
        loading = true
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                clearVaultOpenCache(context)
                val dir = VaultCipher.vaultDir(context)
                dir.listFiles()?.filter { it.isFile && it.name.endsWith(".vault") }?.mapNotNull { f ->
                    val name = runCatching { VaultCipher.peekName(context, pin, f) }.getOrNull() ?: f.name.removeSuffix(".vault")
                    VaultEntry(f, name, f.length())
                }?.sortedBy { it.name.lowercase() } ?: emptyList()
            }
            entries = list
            loading = false
        }
    }

    val addLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri>? ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        loading = true
        scope.launch {
            var ok = 0
            var moved = 0
            var failed = 0
            for (uri in uris) {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = queryDisplayName(context, uri) ?: "file_${System.currentTimeMillis()}"
                        val tmp = File(context.cacheDir, "vault_add_${System.currentTimeMillis()}_$name")
                        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { output -> input.copyTo(output) }
                            true
                        } ?: false
                        if (!copied) {
                            tmp.delete()
                            return@runCatching "copy_failed"
                        }
                        val vaulted = VaultCipher.vaultFile(context, pin, tmp)
                        if (!vaulted) {
                            tmp.delete()
                            return@runCatching "vault_failed"
                        }
                        val sourceDeleted = deleteSourceUri(context, uri)
                        if (sourceDeleted) "moved" else "vaulted_only"
                    }.getOrDefault("failed")
                }
                when (result) {
                    "moved" -> {
                        ok++
                        moved++
                    }
                    "vaulted_only" -> ok++
                    else -> failed++
                }
            }
            loading = false
            loadEntries()
            val msg = when {
                ok == 0 -> "Could not move files to Vault"
                moved == ok && failed == 0 -> "Moved $ok file(s) to Vault"
                failed == 0 -> "Encrypted $ok file(s) to Vault"
                else -> "Vaulted $ok file(s), $failed failed"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun unlock(pinStr: String) {
        if (setupMode) {
            if (pinStr.length < 4) { error = "PIN must be at least 4 characters"; return }
            AppLock.setPin(context, pinStr)
            pin = pinStr
            setupMode = false
            unlocked = true
            loadEntries()
        } else {
            if (!AppLock.verifyPin(context, pinStr)) {
                error = "Incorrect PIN"
                return
            }
            pin = pinStr
            unlocked = true
            loadEntries()
        }
    }

    fun changePin() {
        if (!AppLock.verifyPin(context, changeOld.trim())) {
            changeError = "Current PIN is incorrect"
            return
        }
        if (changeNew.trim().length < 4) {
            changeError = "New PIN must be at least 4 characters"
            return
        }
        if (changeNew.trim() != changeConfirm.trim()) {
            changeError = "New PINs do not match"
            return
        }
        val next = changeNew.trim()
        AppLock.setPin(context, next)
        biometricEnabled = false
        pin = next
        changeOld = ""
        changeNew = ""
        changeConfirm = ""
        changeError = null
        showSettings = false
        Toast.makeText(context, "Vault PIN updated", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(unlocked, setupMode, biometricEnabled, biometricActivity) {
        if (unlocked) {
            biometricPrompted = false
        } else if (!setupMode && !biometricPrompted && biometricEnabled && biometricActivity != null) {
            biometricPrompted = true
            BiometricPinVault.authenticate(
                activity = biometricActivity,
                onSuccess = { unlockedPin ->
                    error = null
                    pinDraft = unlockedPin
                    unlock(unlockedPin)
                },
                onError = { error = it }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!unlocked) {
            Column(
                modifier = Modifier
                    .fillMaxSize().landscapeContentWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(AppIcons.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                Spacer(Modifier.height(14.dp))
                Text(
                    if (setupMode) "Set a Vault PIN" else "Unlock Vault",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "The same PIN protects your private notes and this encrypted Vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { pinDraft = it; error = null },
                    label = { Text("PIN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(16.dp))
                Button(onClick = { unlock(pinDraft.trim()) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (setupMode) "Create PIN" else "Unlock")
                }
                if (!setupMode && biometricEnabled && biometricActivity != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            BiometricPinVault.authenticate(
                                activity = biometricActivity,
                                onSuccess = { unlockedPin ->
                                    error = null
                                    pinDraft = unlockedPin
                                    unlock(unlockedPin)
                                },
                                onError = { error = it }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(AppIcons.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with fingerprint")
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Encrypted Vault (${entries.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Files are moved into private encrypted storage",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        changeOld = ""; changeNew = ""; changeConfirm = ""; changeError = null; showSettings = true
                    }) {
                        Icon(AppIcons.Settings, contentDescription = "Vault settings")
                    }
                    IconButton(onClick = {
                        clearVaultOpenCache(context)
                        unlocked = false
                        pinDraft = ""
                        pin = ""
                        entries = emptyList()
                    }) {
                        Icon(AppIcons.Lock, contentDescription = "Lock vault")
                    }
                }
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (entries.isEmpty() && !loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Vault is empty — use + to add files", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(entries, key = { it.file.absolutePath }) { entry ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(AppIcons.Lock, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            formatSize(entry.size),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            val res = withContext(Dispatchers.IO) {
                                                val dir = File(context.cacheDir, "vault_open").apply { mkdirs() }
                                                VaultCipher.decryptToFile(context, pin, entry.file, dir)
                                            }
                                            if (res != null) {
                                                onOpenMedia(res.second, StorageHelper.getMimeType(res.second))
                                            } else {
                                                Toast.makeText(context, "Open failed (wrong PIN?)", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }) {
                                        Icon(AppIcons.Visibility, contentDescription = "Open")
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            val res = withContext(Dispatchers.IO) {
                                                val dir = File(context.getExternalFilesDir(null), "Vault_Extracted").apply { mkdirs() }
                                                VaultCipher.decryptToFile(context, pin, entry.file, dir)
                                            }
                                            if (res != null) {
                                                Toast.makeText(context, "Extracted to app folder (see File Manager)", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Extract failed (wrong PIN?)", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }) {
                                        Icon(AppIcons.Output, contentDescription = "Extract")
                                    }
                                    IconButton(onClick = { pendingDelete = entry }) {
                                        Icon(AppIcons.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                if (entries.isNotEmpty()) {
                    Text(
                        "Opened files are temporarily decrypted in the cache; extracted copies go to app-private storage.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            FloatingActionButton(
                onClick = { addLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(AppIcons.Add, contentDescription = "Add files")
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Vault settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Change PIN", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = changeOld, onValueChange = { changeOld = it; changeError = null }, label = { Text("Current PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(value = changeNew, onValueChange = { changeNew = it; changeError = null }, label = { Text("New PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(value = changeConfirm, onValueChange = { changeConfirm = it; changeError = null }, label = { Text("Confirm new PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    changeError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
                    HorizontalDivider()
                    Text("• Add files moves them into the encrypted Vault (original removed when possible).", style = MaterialTheme.typography.bodySmall)
                    Text("• Open decrypts to a temporary cache file for the appropriate app/player.", style = MaterialTheme.typography.bodySmall)
                    Text("• Extract decrypts a copy to app-private storage.", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text("Fingerprint unlock", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (biometricSupported) {
                            "Wrap the Vault PIN behind your fingerprint. Your PIN is still required if biometrics fail."
                        } else {
                            "Fingerprint unlock is unavailable on this device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (biometricSupported && AppLock.isPinSet(context)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Use fingerprint", modifier = Modifier.weight(1f))
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = { want ->
                                    if (want) {
                                        biometricPinDraft = ""
                                        biometricPinError = null
                                        showBiometricPinDialog = true
                                    } else {
                                        BiometricPinVault.clear(context)
                                        biometricEnabled = false
                                        Toast.makeText(context, "Fingerprint unlock disabled", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { changePin() }) { Text("Save PIN") } },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Close") } }
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete \"${entry.name}\"?") },
            text = { Text("The encrypted file will be moved to the Recycle Bin.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val trashed = withContext(Dispatchers.IO) {
                            RecycleBin.trash(context, entry.file) != null
                        }
                        pendingDelete = null
                        if (trashed) {
                            Toast.makeText(context, "Moved to Recycle Bin", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Could not move to Recycle Bin", Toast.LENGTH_LONG).show()
                        }
                        loadEntries()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showBiometricPinDialog) {
        AlertDialog(
            onDismissRequest = { if (!biometricBusy) showBiometricPinDialog = false },
            title = { Text("Enable fingerprint unlock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter your current app-lock PIN. It will be encrypted behind your fingerprint and shared with the Vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = biometricPinDraft,
                        onValueChange = { biometricPinDraft = it; biometricPinError = null },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    biometricPinError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !biometricBusy,
                    onClick = {
                        val enteredPin = biometricPinDraft.trim()
                        when {
                            enteredPin.isBlank() -> biometricPinError = "Enter your current PIN"
                            !AppLock.verifyPin(context, enteredPin) -> biometricPinError = "Incorrect PIN"
                            biometricActivity == null -> biometricPinError = "Fingerprint unlock needs an activity"
                            else -> {
                                biometricBusy = true
                                biometricPinError = null
                                BiometricPinVault.enable(biometricActivity, enteredPin) { success, message ->
                                    biometricBusy = false
                                    if (success) {
                                        biometricEnabled = true
                                        showBiometricPinDialog = false
                                        Toast.makeText(context, "Fingerprint unlock enabled", Toast.LENGTH_SHORT).show()
                                    } else {
                                        biometricPinError = message ?: "Could not enable fingerprint unlock"
                                    }
                                }
                            }
                        }
                    }
                ) { Text(if (biometricBusy) "Checking…" else "Enable") }
            },
            dismissButton = {
                TextButton(
                    enabled = !biometricBusy,
                    onClick = { showBiometricPinDialog = false }
                ) { Text("Cancel") }
            }
        )
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
    }
}.getOrNull()

private fun deleteSourceUri(context: Context, uri: Uri): Boolean {
    val resolver = context.contentResolver
    val docDeleted = runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
    if (docDeleted) return true
    return runCatching { resolver.delete(uri, null, null) > 0 }.getOrDefault(false)
}

private fun formatSize(bytes: Long): String = com.example.ui.components.formatFileSize(bytes)
