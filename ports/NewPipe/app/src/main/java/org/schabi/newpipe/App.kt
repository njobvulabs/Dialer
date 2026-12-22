package org.schabi.newpipe

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.preference.PreferenceManager
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.util.DebugLogger
import com.jakewharton.processphoenix.ProcessPhoenix
import io.reactivex.rxjava3.exceptions.CompositeException
import io.reactivex.rxjava3.exceptions.MissingBackpressureException
import io.reactivex.rxjava3.exceptions.OnErrorNotImplementedException
import io.reactivex.rxjava3.exceptions.UndeliverableException
import io.reactivex.rxjava3.functions.Consumer
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import org.acra.ACRA.init
import org.acra.ACRA.isACRASenderServiceProcess
import org.acra.config.CoreConfigurationBuilder
import org.schabi.newpipe.error.ReCaptchaActivity
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.schabi.newpipe.ktx.hasAssignableCause
import org.schabi.newpipe.settings.NewPipeSettings
import org.schabi.newpipe.util.BridgeStateSaverInitializer
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.util.StateSaver
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.util.image.PreferredImageQuality
import org.schabi.newpipe.util.potoken.PoTokenProviderImpl

open class App :
    Application(),
    SingletonImageLoader.Factory {
    var isFirstRun = false
        private set
    var notificationsRequested = false
        private set

    fun setNotificationsRequested() {
        notificationsRequested = true
    }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        if (!embeddedMode) initACRA()
    }

    override fun onCreate() {
        super.onCreate()
        initApp(this)
    }

    fun initEmbedded(host: Application) {
        embeddedMode = true
        instance = this
        appContext = host.applicationContext
        initApp(host)
    }

    private fun initApp(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        appContext = app
        instance = this

        if (!embeddedMode && ProcessPhoenix.isPhoenixProcess(app)) {
            Log.i(TAG, "This is a phoenix process! Aborting initialization of App[onCreate]")
            return
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        val lastUsedPrefVersion = prefs.getInt(app.getString(R.string.last_used_preferences_version), -1)
        isFirstRun = lastUsedPrefVersion == -1

        NewPipeSettings.initSettings(app)
        NewPipe.init(
            getDownloader(),
            Localization.getPreferredLocalization(app),
            Localization.getPreferredContentCountry(app)
        )
        runCatching { Localization.initPrettyTime(Localization.resolvePrettyTime()) }
            .onFailure { Log.w(TAG, "PrettyTime init failed", it) }

        BridgeStateSaverInitializer.init(hostApp ?: (app as? Application ?: this))
        StateSaver.init(app)
        initNotificationChannels(app)

        ServiceHelper.initServices(app)

        ImageStrategy.setPreferredImageQuality(
            PreferredImageQuality.fromPreferenceKey(
                app,
                prefs.getString(
                    app.getString(R.string.image_quality_key),
                    app.getString(R.string.image_quality_default)
                )
            )
        )

        configureRxJavaErrorHandler()
        YoutubeStreamExtractor.setPoTokenProvider(PoTokenProviderImpl)
    }

    override fun newImageLoader(context: Context): ImageLoader = ImageLoader
        .Builder(appContext ?: this)
        .logger(if (BuildConfig.DEBUG) DebugLogger() else null)
        .allowRgb565((appContext ?: this).getSystemService<ActivityManager>()!!.isLowRamDevice)
        .crossfade(true)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = DownloaderImpl.getInstance().client))
        }.build()

    protected open fun getDownloader(): Downloader {
        val downloader = DownloaderImpl.init(null)
        setCookiesToDownloader(downloader)
        return downloader
    }

    protected fun setCookiesToDownloader(downloader: DownloaderImpl) {
        val ctx = appContext ?: this
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val key = ctx.getString(R.string.recaptcha_cookies_key)
        downloader.setCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY, prefs.getString(key, null))
        downloader.updateYoutubeRestrictedModeCookies(ctx)
    }

    private fun configureRxJavaErrorHandler() {
        RxJavaPlugins.setErrorHandler(object : Consumer<Throwable> {
            override fun accept(throwable: Throwable) {
                Log.e(TAG, "RxJavaPlugins.ErrorHandler called with -> : throwable = [${throwable.javaClass.getName()}]")
                val actualThrowable = (throwable as? UndeliverableException)?.cause ?: throwable
                val errors = (actualThrowable as? CompositeException)?.exceptions ?: listOf(actualThrowable)
                for (error in errors) {
                    if (isThrowableIgnored(error)) return
                    if (isThrowableCritical(error)) {
                        reportException(error)
                        return
                    }
                }
                if (isDisposedRxExceptionsReported()) reportException(actualThrowable)
                else Log.e(TAG, "RxJavaPlugin: Undeliverable Exception received: ", actualThrowable)
            }

            fun isThrowableIgnored(throwable: Throwable): Boolean {
                return throwable.hasAssignableCause(
                    IOException::class.java,
                    SocketException::class.java,
                    InterruptedException::class.java,
                    InterruptedIOException::class.java
                )
            }

            fun isThrowableCritical(throwable: Throwable): Boolean {
                return throwable.hasAssignableCause(
                    NullPointerException::class.java,
                    IllegalArgumentException::class.java,
                    OnErrorNotImplementedException::class.java,
                    MissingBackpressureException::class.java,
                    IllegalStateException::class.java
                )
            }

            fun reportException(throwable: Throwable) {
                if (embeddedMode) {
                    Log.e(TAG, "Unreported embedded NewPipe throwable", throwable)
                    return
                }
                Thread.currentThread().uncaughtExceptionHandler?.uncaughtException(Thread.currentThread(), throwable)
            }
        })
    }

    protected fun initACRA() {
        if (embeddedMode || isACRASenderServiceProcess()) return
        val acraConfig = CoreConfigurationBuilder().withBuildConfigClass(BuildConfig::class.java)
        init(this, acraConfig)
    }

    private fun initNotificationChannels(context: Context = appContext ?: this) {
        val mainChannel = NotificationChannelCompat.Builder(
            context.getString(R.string.notification_channel_id),
            NotificationManagerCompat.IMPORTANCE_LOW
        ).setName(context.getString(R.string.notification_channel_name))
            .setDescription(context.getString(R.string.notification_channel_description))
            .build()
        val appUpdateChannel = NotificationChannelCompat.Builder(
            context.getString(R.string.app_update_notification_channel_id),
            NotificationManagerCompat.IMPORTANCE_LOW
        ).setName(context.getString(R.string.app_update_notification_channel_name))
            .setDescription(context.getString(R.string.app_update_notification_channel_description))
            .build()
        val hashChannel = NotificationChannelCompat.Builder(
            context.getString(R.string.hash_channel_id),
            NotificationManagerCompat.IMPORTANCE_HIGH
        ).setName(context.getString(R.string.hash_channel_name))
            .setDescription(context.getString(R.string.hash_channel_description))
            .build()
        val errorReportChannel = NotificationChannelCompat.Builder(
            context.getString(R.string.error_report_channel_id),
            NotificationManagerCompat.IMPORTANCE_LOW
        ).setName(context.getString(R.string.error_report_channel_name))
            .setDescription(context.getString(R.string.error_report_channel_description))
            .build()
        val newStreamChannel = NotificationChannelCompat.Builder(
            context.getString(R.string.streams_notification_channel_id),
            NotificationManagerCompat.IMPORTANCE_DEFAULT
        ).setName(context.getString(R.string.streams_notification_channel_name))
            .setDescription(context.getString(R.string.streams_notification_channel_description))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(
            listOf(mainChannel, appUpdateChannel, hashChannel, errorReportChannel, newStreamChannel)
        )
    }

    protected open fun isDisposedRxExceptionsReported(): Boolean = false

    companion object {
        const val PACKAGE_NAME: String = BuildConfig.APPLICATION_ID
        private val TAG = App::class.java.toString()
        @Volatile private var initialized = false
        @Volatile private var embeddedMode = false
        @Volatile private var appContext: Context? = null
        @Volatile private var hostApp: Application? = null

        @JvmStatic
        lateinit var instance: App
            private set

        @JvmStatic
        fun getApp(): App = instance

        @JvmStatic
        fun getAppContext(): Context = appContext ?: instance.applicationContext

        @JvmStatic
        @Synchronized
        fun ensureEmbedded(host: Application) {
            if (initialized) return
            embeddedMode = true
            hostApp = host
            val app = if (::instance.isInitialized) instance else App().also { instance = it }
            appContext = host.applicationContext
            runCatching {
                val attach = android.content.ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", android.content.Context::class.java)
                attach.isAccessible = true
                attach.invoke(app, host.applicationContext)
            }
            app.initApp(host)
        }
    }
}
