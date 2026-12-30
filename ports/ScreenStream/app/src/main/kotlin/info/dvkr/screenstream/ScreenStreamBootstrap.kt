package info.dvkr.screenstream

import android.content.Context
import io.screenstream.core.streamingCoreModule
import io.screenstream.mjpeg.mjpegModule
import info.dvkr.screenstream.rtsp.rtspModule
import io.screenstream.vnc.vncModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import java.util.concurrent.atomic.AtomicBoolean

object ScreenStreamBootstrap {
    private val started = AtomicBoolean(false)

    fun ensure(context: Context) {
        if (!started.compareAndSet(false, true)) return
        try {
            if (GlobalContext.getOrNull() == null) {
                startKoin {
                    androidContext(context.applicationContext)
                }
            }
            loadKoinModules(
                listOf(
                    screenStreamAppModule,
                    streamingCoreModule,
                    mjpegModule,
                    rtspModule,
                    vncModule,
                )
            )
        } catch (t: Throwable) {
            started.set(false)
            throw t
        }
    }
}
