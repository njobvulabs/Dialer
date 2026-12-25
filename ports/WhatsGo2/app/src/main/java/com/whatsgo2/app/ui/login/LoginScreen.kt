package com.whatsgo2.app.ui.login

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.HistorySyncService
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.di.appViewModel
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.setup.GroupedRow
import com.whatsgo2.app.ui.setup.SetupPage
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import kotlinx.coroutines.delay
import java.text.NumberFormat

enum class LoginMethod {
    QR_CODE, PAIRING_CODE
}

/** The last setup step: linking by QR code or by pairing code, laid out like the steps before it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit = {},
    /** Returns to the first-run setup; null when linking isn't part of it. */
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduced = rememberReducedMotion()
    val loginViewModel: LoginViewModel = appViewModel()
    LaunchedEffect(Unit) {
        runCatching { HistorySyncService.start(context) }
    }
    val event by loginViewModel.events.collectAsStateWithLifecycle(initialValue = LoginEvent.Idle)
    val authState by loginViewModel.authState.collectAsStateWithLifecycle()
    LaunchedEffect(authState) {
        if (authState is LoginEvent.Connected) onLoginSuccess()
    }

    // all saved, because resizing into a floating window rebuilds the screen
    var method by rememberSaveable { mutableStateOf(LoginMethod.QR_CODE) }
    var qrState by rememberSaveable { mutableStateOf(QrState.IDLE) }
    var qrPayload by rememberSaveable { mutableStateOf<String?>(null) }
    var countryCode by rememberSaveable { mutableStateOf("+91") }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf<String?>(null) }
    var connecting by rememberSaveable { mutableStateOf(false) }
    var copied by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    /** Stops whatever linking is under way and clears what it showed. */
    fun reset() {
        loginViewModel.cancelLogin()
        HistorySyncService.setPairingCode(null)
        qrState = QrState.IDLE
        qrPayload = null
        code = null
        connecting = false
        copied = false
        error = null
    }

    LaunchedEffect(event) {
        when (val current = event) {
            // a new QR code replaces the one on show every few seconds
            is LoginEvent.QrReady -> if (qrState == QrState.LOADING || qrState == QrState.READY) {
                qrPayload = current.payload
                qrState = QrState.READY
            }
            is LoginEvent.PairingReady -> if (connecting) {
                code = current.code
                connecting = false
                HistorySyncService.setPairingCode(current.code)
            }
            is LoginEvent.Error -> {
                Log.e("LoginScreen", "login error: ${current.message}")
                if (connecting) {
                    connecting = false
                    error = friendlyPairingError(context, current.message)
                }
                val timedOut = current.message == "qr_timeout" || current.message.startsWith("E_QR_TIMEOUT")
                if (timedOut && (qrState == QrState.LOADING || qrState == QrState.READY)) qrState = QrState.EXPIRED
                else if (qrState == QrState.LOADING) qrState = QrState.FAILED
            }
            else -> Unit
        }
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }

    val shownCode = code.takeIf { method == LoginMethod.PAIRING_CODE }
    // Back leaves the code first, then linking
    val back: (() -> Unit)? = when {
        shownCode != null -> ({ reset() })
        onBack != null -> ({ reset(); onBack() })
        else -> null
    }
    BackHandler(enabled = back != null) { back?.invoke() }

    // none while a QR code is on show: scanning it is the only thing left to do
    val action: Int? = when {
        shownCode != null -> if (copied) R.string.ui_copied else R.string.link_copy_code
        method == LoginMethod.PAIRING_CODE -> if (connecting) R.string.ui_connecting else R.string.link_get_code
        qrState == QrState.IDLE || qrState == QrState.LOADING -> R.string.link_show_qr
        qrState == QrState.READY -> null
        else -> R.string.link_try_again
    }
    val actionEnabled = when {
        shownCode != null -> true
        method == LoginMethod.PAIRING_CODE -> phone.length >= 7 && !connecting
        else -> qrState != QrState.LOADING
    }

    // Notifications keep linking and history sync alive in the background, so ask before starting.
    // Asked once; a choice to go on without them is respected until the phone is linked.
    var notifDecided by rememberSaveable { mutableStateOf(false) }
    var showNotifAsk by rememberSaveable { mutableStateOf(false) }
    var showNotifWarn by rememberSaveable { mutableStateOf(false) }
    var notifAsked by rememberSaveable { mutableStateOf(false) }

    fun notificationsOff() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

    fun link() {
        when {
            shownCode != null -> {
                copyCode(context, shownCode)
                copied = true
            }
            method == LoginMethod.PAIRING_CODE -> {
                error = null
                connecting = true
                loginViewModel.beginPairingLogin(countryCode.removePrefix("+") + phone)
            }
            else -> {
                qrPayload = null
                qrState = QrState.LOADING
                loginViewModel.beginQrLogin()
            }
        }
    }

    fun act() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // copying a code needs no notifications
        if (shownCode == null && !notifDecided && notificationsOff()) showNotifAsk = true else link()
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        showNotifAsk = false
        if (granted) {
            notifDecided = true
            showNotifWarn = false
            link()
        } else {
            showNotifWarn = true
        }
    }
    fun openNotificationSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    fun allowNotifications() {
        var host: Context = context
        while (host is ContextWrapper && host !is Activity) host = host.baseContext
        // the system's dialog is gone for good after two refusals; then settings is the only way
        val canAsk = !notifAsked || ((host as? Activity)?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
        } ?: true)
        showNotifAsk = false
        if (canAsk) {
            notifAsked = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showNotifWarn = false
            openNotificationSettings()
        }
    }
    fun goOnWithout() {
        notifDecided = true
        showNotifAsk = false
        showNotifWarn = false
        link()
    }

    if (showNotifAsk) NotificationDialog(
        title = R.string.login_notif_title,
        body = R.string.login_notif_body,
        onAllow = ::allowNotifications,
        onDeny = { showNotifAsk = false; showNotifWarn = true }
    )
    if (showNotifWarn) NotificationDialog(
        title = R.string.login_notif_warn_title,
        body = R.string.login_notif_warn_body,
        onAllow = ::allowNotifications,
        onDeny = ::goOnWithout
    )

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        SetupPage(
            icon = Icons.Filled.Link,
            title = R.string.setup_link_phone,
            body = R.string.link_body,
            onBack = back,
            nextLabel = null,
            onNext = {}
        ) {
            ConnectedChoiceRow(
                options = listOf(
                    ChoiceOption(stringResource(R.string.login_qr_code), Icons.Filled.QrCodeScanner),
                    ChoiceOption(stringResource(R.string.login_pairing_code), Icons.Filled.Smartphone)
                ),
                selectedIndex = method.ordinal,
                onSelect = {
                    val chosen = LoginMethod.entries[it]
                    if (chosen != method) {
                        reset()
                        method = chosen
                    }
                }
            )
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                targetState = method,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    if (reduced) fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast())
                    else (slideInHorizontally(spatialDefault()) { if (forward) it / 4 else -it / 4 } +
                        fadeIn(effectsDefault())) togetherWith
                        (slideOutHorizontally(spatialDefault()) { if (forward) -it / 4 else it / 4 } +
                            fadeOut(effectsFast()))
                },
                label = "link-method"
            ) { shown ->
                when (shown) {
                    LoginMethod.QR_CODE -> QrPanel(qrState, qrPayload)
                    LoginMethod.PAIRING_CODE -> PairingPanel(
                        code = code,
                        countryCode = countryCode,
                        onCountryCode = { countryCode = it },
                        phone = phone,
                        onPhone = { phone = it; error = null },
                        enabled = !connecting,
                        error = error
                    )
                }
            }
            // right under what it acts on, and above the keyboard while the number is typed
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = ::act,
                    enabled = actionEnabled,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Icon(
                        when {
                            shownCode != null -> if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy
                            method == LoginMethod.PAIRING_CODE -> Icons.Filled.Smartphone
                            else -> Icons.Filled.QrCode2
                        },
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(action), style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(24.dp))
            Steps(
                listOf(
                    R.string.link_step_open,
                    R.string.link_step_devices,
                    if (method == LoginMethod.QR_CODE) R.string.link_step_scan else R.string.link_step_phone
                )
            )
        }
    }
}

/** What to do on the phone, as numbered rows. */
@Composable
private fun Steps(steps: List<Int>) {
    val cs = MaterialTheme.colorScheme
    steps.forEachIndexed { index, step ->
        GroupedRow(index, steps.size) {
            ListItem(
                headlineContent = { Text(stringResource(step), style = MaterialTheme.typography.bodyLarge) },
                leadingContent = {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            NumberFormat.getIntegerInstance().format(index + 1),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSecondaryContainer
                        )
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
    }
}

private fun friendlyPairingError(context: Context, raw: String): String {
    val msg = raw.lowercase()
    return context.getString(
        when {
            "429" in msg || "rate-overlimit" in msg || "rate limit" in msg ->
                R.string.ui_too_many_attempts_whatsapp_temporarily_blocke
            "timeout" in msg || "timed out" in msg -> R.string.ui_request_timed_out_check_your_internet
            "network" in msg || "connect" in msg || "dial" in msg || "no such host" in msg ->
                R.string.ui_can_t_reach_whatsapp_check_your
            "phone" in msg || "invalid" in msg || "400" in msg -> R.string.ui_whatsapp_rejected_this_number_check_country
            else -> R.string.ui_couldn_t_generate_a_pairing_code
        }
    )
}

private fun copyCode(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Pairing code", code))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, context.getString(R.string.ui_code_copied), Toast.LENGTH_SHORT).show()
    }
}

/** Asks whether notifications may be shown, with Allow and Deny. */
@Composable
private fun NotificationDialog(title: Int, body: Int, onAllow: () -> Unit, onDeny: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDeny,
        icon = { Icon(Icons.Filled.Notifications, contentDescription = null) },
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onAllow) { Text(stringResource(R.string.login_notif_allow)) } },
        dismissButton = { TextButton(onClick = onDeny) { Text(stringResource(R.string.login_notif_deny)) } }
    )
}
