package io.screenstream.mjpeg

import io.screenstream.analytics.StreamingSessionAnalyticsFactory
import io.screenstream.core.capture.ScreenCaptureAccess
import io.screenstream.core.module.StreamingModule
import io.screenstream.mjpeg.MjpegStreamingModule
import io.screenstream.mjpeg.MjpegStreamingModuleController
import io.screenstream.mjpeg.MjpegStreamingModuleService
import io.screenstream.mjpeg.http.HttpDelivery
import io.screenstream.mjpeg.http.KtorHttpDelivery
import io.screenstream.mjpeg.settings.MjpegSettings
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

val mjpegModule = module {
    single { MjpegStreamingModule() }.bind(StreamingModule::class)
    single { MjpegSettings(androidContext()) }
    factory { KtorHttpDelivery(androidContext()) }.bind(HttpDelivery::class)
    factory { params ->
        MjpegStreamingModuleController(
            params.get<StreamingModule.Controller.ManagerHandle>(0),
            params.get<MjpegStreamingModuleService>(1),
            lazy { get<MjpegSettings>() },
            get<ScreenCaptureAccess>(),
            get<HttpDelivery>(),
            get<StreamingSessionAnalyticsFactory>(),
        )
    }
}
