package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.hardware.display.DisplayManager
import android.hardware.display.DisplayManager.DisplayListener
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.screens.sandbox.SandboxActions
import com.example.ui.screens.sandbox.SandboxPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class SandboxExitOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var displayManager: DisplayManager? = null
    private val displayListener = object : DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            runCatching { recomputeClampAndReposition() }
        }
    }

    private var targetPackage: String? = null
    private var targetLabel: String = ""
    private var targetUserId: Int = 0
    private var exiting = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Sandbox exit button",
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
        displayManager?.registerDisplayListener(displayListener, null)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_EXIT -> {
                exitCurrentApp()
                return START_NOT_STICKY
            }
            ACTION_HIDE -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE)
                val user = intent.getIntExtra(EXTRA_USER_ID, -1)
                val matches = targetPackage != null && (pkg == null || (pkg == targetPackage && user == targetUserId))
                if (matches) hideAndStop() else stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: run {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!SandboxPrefs.exitOverlayEnabled(this) || !canDraw(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                targetPackage = pkg
                targetLabel = intent.getStringExtra(EXTRA_LABEL)?.takeUnless { it.isBlank() } ?: pkg
                targetUserId = intent.getIntExtra(EXTRA_USER_ID, 0)
                exiting = false
                startForegroundCompat(buildNotification())
                showOverlay()
                return START_NOT_STICKY
            }
        }
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        displayManager?.unregisterDisplayListener(displayListener)
        removeOverlay()
        scope.cancel()
        super.onDestroy()
    }

    private fun showOverlay() {
        val wm = windowManager ?: return
        if (overlayView != null) {
            recomputeClampAndReposition()
            return
        }
        val size = dp(48)
        val bubble = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6202124"))
            }
            elevation = dp(8).toFloat()
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_sandbox_exit)
            setColorFilter(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        bubble.addView(
            icon,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        val real = android.util.DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(real)
        val halfOverhang = size / 2
        val minX = -halfOverhang
        val maxX = (real.widthPixels - size + halfOverhang).coerceAtLeast(minX)
        val maxY = (real.heightPixels - size).coerceAtLeast(0)
        val defaultX = (real.widthPixels - size - dp(16)).coerceIn(minX, maxX)
        val savedX = SandboxPrefs.exitOverlayX(this)
        val savedY = SandboxPrefs.exitOverlayY(this)
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (if (savedX != Int.MIN_VALUE) savedX else defaultX).coerceIn(minX, maxX)
            y = (if (savedY != Int.MIN_VALUE) savedY else statusBarHeight() + dp(16)).coerceIn(0, maxY)
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var downTime = 0L
        var moved = false
        val touchSlop = dp(8)
        val snapMargin = dp(24)

        bubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    downTime = System.currentTimeMillis()
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!moved && (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        params.x = (startX + dx).coerceIn(minX, maxX)
                        params.y = (startY + dy).coerceIn(0, maxY)
                        runCatching { wm.updateViewLayout(bubble, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved && elapsed < 600) {
                        exitCurrentApp()
                    } else {
                        when {
                            params.x <= minX + snapMargin -> params.x = minX
                            params.x >= maxX - snapMargin -> params.x = maxX
                        }
                        params.y = params.y.coerceIn(0, maxY)
                        runCatching { wm.updateViewLayout(bubble, params) }
                        SandboxPrefs.setExitOverlayPosition(this, params.x, params.y)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }

        overlayView = bubble
        layoutParams = params
        runCatching { wm.addView(bubble, params) }.onFailure {
            overlayView = null
            layoutParams = null
            hideAndStop()
        }
        recomputeClampAndReposition()
    }

    private fun recomputeClampAndReposition() {
        val wm = windowManager ?: return
        val bubble = overlayView ?: return
        val params = layoutParams ?: return
        val real = android.util.DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(real)
        val size = params.width
        val halfOverhang = size / 2
        val minX = -halfOverhang
        val maxX = (real.widthPixels - size + halfOverhang).coerceAtLeast(minX)
        val maxY = (real.heightPixels - size).coerceAtLeast(0)
        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(0, maxY)
        runCatching { wm.updateViewLayout(bubble, params) }
        SandboxPrefs.setExitOverlayPosition(this, params.x, params.y)
    }

    private fun removeOverlay() {
        val view = overlayView ?: return
        overlayView = null
        layoutParams = null
        runCatching { windowManager?.removeView(view) }
    }

    private fun exitCurrentApp() {
        if (exiting) return
        val pkg = targetPackage ?: run {
            hideAndStop()
            return
        }
        exiting = true
        val label = targetLabel
        val userId = targetUserId
        scope.launch {
            val result = runCatching { SandboxActions.stop(pkg, label, userId) }
            val message = result.getOrNull()?.message
                ?: "Could not stop ${label.ifBlank { pkg }}"
            Toast.makeText(this@SandboxExitOverlayService, message, Toast.LENGTH_SHORT).show()
            hideAndStop()
        }
    }

    private fun hideAndStop() {
        removeOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NOTIF_ID)
        }
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val exit = PendingIntent.getService(
            this,
            1,
            Intent(this, SandboxExitOverlayService::class.java).setAction(ACTION_EXIT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Sandbox running")
            .setContentText(targetLabel.ifBlank { targetPackage.orEmpty() })
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(R.drawable.ic_sandbox_exit, "Exit", exit)
            .build()
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "sandbox_exit"
        private const val NOTIF_ID = 4311
        private const val ACTION_START = "com.example.sandbox.exit.START"
        private const val ACTION_EXIT = "com.example.sandbox.exit.EXIT"
        private const val ACTION_HIDE = "com.example.sandbox.exit.HIDE"
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_USER_ID = "user_id"

        private val warnedPermission = AtomicBoolean(false)

        fun canDraw(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

        fun isEnabled(context: Context): Boolean =
            SandboxPrefs.exitOverlayEnabled(context)

        fun onAppLaunched(context: Context, packageName: String, label: String, userId: Int) {
            if (!SandboxPrefs.exitOverlayEnabled(context)) return
            if (!canDraw(context)) {
                if (warnedPermission.compareAndSet(false, true)) {
                    Handler(Looper.getMainLooper()).post {
                        runCatching {
                            Toast.makeText(
                                context.applicationContext,
                                "Allow display over other apps to use the floating exit button.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
                return
            }
            val intent = Intent(context, SandboxExitOverlayService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_USER_ID, userId)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun onAppStopped(context: Context, packageName: String, userId: Int) {
            val intent = Intent(context, SandboxExitOverlayService::class.java)
                .setAction(ACTION_HIDE)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_USER_ID, userId)
            runCatching { context.startService(intent) }
        }

        fun hide(context: Context) {
            val intent = Intent(context, SandboxExitOverlayService::class.java)
                .setAction(ACTION_HIDE)
            runCatching { context.startService(intent) }
        }

        fun requestOverlayPermission(context: Context) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}
