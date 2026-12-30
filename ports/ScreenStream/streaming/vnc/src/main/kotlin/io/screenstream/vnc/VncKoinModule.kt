package io.screenstream.vnc

import io.screenstream.core.capture.ScreenCaptureAccess
import io.screenstream.core.module.StreamingModule
import io.screenstream.vnc.VncStreamingModule
import io.screenstream.vnc.VncStreamingModuleController
import io.screenstream.vnc.VncStreamingModuleService
import io.screenstream.vnc.settings.VncSettings
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

val vncModule = module {
    single { VncStreamingModule() }.bind(StreamingModule::class)
    single { VncSettings(androidContext()) }
    factory { params ->
        VncStreamingModuleController(
            params.get<StreamingModule.Controller.ManagerHandle>(0),
            params.get<VncStreamingModuleService>(1),
            lazy { get<VncSettings>() },
            get<ScreenCaptureAccess>(),
        )
    }
}
