package com.whatsgo2.app.core.call

import android.Manifest
import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CallService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private data class NotifKey(
        val stage: CallStage?, val muted: Boolean, val voicemail: Boolean, val recording: Boolean, val name: String?,
        val since: Long, val reconnecting: Boolean, val avatar: String?, val camera: Boolean
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CallNotifications.ensureChannels(this)
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WhatsGo2:CallService")
            .apply { setReferenceCounted(false); acquire(4 * 60 * 60 * 1000L) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action != null && intent.getStringExtra(CallNotifications.EXTRA_CALL_ID) != CallManager.state.value?.callId) {
            return START_NOT_STICKY
        }
        when (action) {
            CallNotifications.ACTION_END -> CallManager.hangup()
            CallNotifications.ACTION_MUTE -> CallManager.toggleMute()
            CallNotifications.ACTION_TAKE_OVER -> CallManager.takeOver()
            CallNotifications.ACTION_ANSWER -> CallManager.accept()
            CallNotifications.ACTION_DECLINE -> CallManager.reject()
        }
        val s = CallManager.state.value
        if (!promote(CallNotifications.build(this, s ?: placeholder()), s?.localVideoOn == true)) {
            CallManager.hangup()
            shutDown()
            return START_NOT_STICKY
        }
        if (s == null || s.isTerminal) { shutDown(); return START_NOT_STICKY }

        if (observeJob == null) {
            observeJob = scope.launch {
                CallManager.state
                    .map { st ->
                        NotifKey(st?.stage, st?.muted == true, st?.voicemail == true, st?.recording == true, st?.displayName, st?.activeSinceWall ?: 0L,
                            st?.reconnecting == true, st?.avatarPath, st?.localVideoOn == true)
                    }
                    .distinctUntilChanged()
                    .collect {
                        val st = CallManager.state.value
                        if (st == null || st.isTerminal) shutDown()
                        else if (!promote(CallNotifications.build(this@CallService, st), st.localVideoOn)) {
                            CallManager.hangup()
                            shutDown()
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    private fun placeholder() = CallUiState(
        callId = null, peerJid = "", displayName = "WhatsGo2", avatarPath = null,
        direction = CallDirection.OUTGOING, isVideo = false, stage = CallStage.CONNECTING
    )

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun promote(n: Notification, camera: Boolean): Boolean {
        val full = if (Build.VERSION.SDK_INT >= 29) {
            var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            if (granted(Manifest.permission.RECORD_AUDIO)) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            // camera type exists from API 30 and needs the CAMERA permission
            if (camera && Build.VERSION.SDK_INT >= 30 && granted(Manifest.permission.CAMERA))
                t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            t
        } else 0
        val phoneOnly = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0
        try {
            ServiceCompat.startForeground(this, CallNotifications.NOTIFICATION_ID, n, full)
            return true
        } catch (e: Exception) {
            return runCatching {
                ServiceCompat.startForeground(this, CallNotifications.NOTIFICATION_ID, n, phoneOnly)
            }.isSuccess
        }
    }

    private fun shutDown() {
        observeJob?.cancel(); observeJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        scope.cancel()
        super.onDestroy()
    }
}
