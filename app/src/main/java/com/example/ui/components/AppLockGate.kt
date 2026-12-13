package com.example.ui.components

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.util.AppLock
import com.example.util.BiometricPinVault

/**
 * Full-screen lock overlay for a protected route. The caller renders it last in
 * its root Box (with a higher zIndex) so it covers the route's content.
 * [token] is the same id the protected-app picker stores: an immersive app id,
 * "phone", or "webapp:<id>".
 */
@Composable
fun AppLockOverlay(
    token: String?,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val protected = AppLock.isProtected(context, token)
    if (!protected) return

    var unlocked by remember(token) { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, token) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) unlocked = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!unlocked) {
        AppLockScreen(
            title = "App locked",
            subtitle = "Unlock to open this protected app",
            onUnlocked = { unlocked = true },
            onCancel = onCancel ?: {
                (context as? Activity)?.moveTaskToBack(true)
                Unit
            },
            modifier = modifier
                .fillMaxSize()
                .zIndex(20f)
        )
    }
}

@Composable
fun AppLockScreen(
    title: String,
    subtitle: String,
    onUnlocked: () -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var pinDraft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val biometricEnabled = remember { BiometricPinVault.isEnabled(context) }
    var biometricPrompted by remember { mutableStateOf(false) }
    BackHandler { onCancel?.invoke() ?: activity?.moveTaskToBack(true) }

    LaunchedEffect(biometricEnabled, activity) {
        if (!biometricPrompted && biometricEnabled && activity != null) {
            biometricPrompted = true
            BiometricPinVault.authenticate(
                activity = activity,
                onSuccess = {
                    error = null
                    onUnlocked()
                },
                onError = { error = it }
            )
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                AppIcons.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = pinDraft,
                onValueChange = { pinDraft = it; error = null },
                label = { Text("PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    val pin = pinDraft.trim()
                    if (AppLock.verifyPin(context, pin)) {
                        error = null
                        onUnlocked()
                    } else {
                        error = "Incorrect PIN"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Unlock") }
            if (biometricEnabled && activity != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        BiometricPinVault.authenticate(
                            activity = activity,
                            onSuccess = {
                                error = null
                                onUnlocked()
                            },
                            onError = { error = it }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(AppIcons.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use fingerprint")
                }
            }
        }
    }
}
