package info.dvkr.screenstream.rtsp

import io.screenstream.analytics.StreamingSessionAnalyticsFactory
import io.screenstream.core.capture.ScreenCaptureAccess
import io.screenstream.core.module.StreamingModule
import io.screenstream.core.module.StreamingModuleNotifications
import info.dvkr.screenstream.rtsp.RtspModuleService
import info.dvkr.screenstream.rtsp.RtspStreamingModule
import info.dvkr.screenstream.rtsp.internal.RtspStreamingService
import info.dvkr.screenstream.rtsp.internal.rtsp.server.NetworkHelper
import info.dvkr.screenstream.rtsp.settings.RtspSettings
import info.dvkr.screenstream.rtsp.settings.RtspSettingsImpl
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

val rtspModule = module {
    single { RtspStreamingModule() }.bind(StreamingModule::class)
    single { RtspSettingsImpl(androidContext()) }.bind(RtspSettings::class)
    single { NetworkHelper(androidContext()) }
    factory { params ->
        RtspStreamingService(
            params.get<StreamingModule.Controller.ManagerHandle>(0),
            params.get<RtspModuleService>(1),
            get<ScreenCaptureAccess>(),
            get<StreamingModuleNotifications>(),
            lazy { get<RtspSettings>() },
            get<NetworkHelper>(),
            get<StreamingSessionAnalyticsFactory>(),
        )
    }
}
