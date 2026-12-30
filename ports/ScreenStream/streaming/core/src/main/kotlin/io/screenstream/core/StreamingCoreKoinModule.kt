package io.screenstream.core

import io.screenstream.core.capture.ConsentRequestObserver
import io.screenstream.core.capture.ScreenCaptureAccess
import io.screenstream.core.capture.ScreenCaptureAccessImpl
import io.screenstream.core.module.StreamingModule
import io.screenstream.core.module.StreamingModuleNotifications
import io.screenstream.core.settings.StreamingSettingsStore
import io.screenstream.core.StreamingModuleManager
import io.screenstream.core.manager.StreamingModuleManagerImpl
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

val streamingCoreModule = module {
    single(createdAtStart = true) { StreamingSettingsStore(androidContext()) }
    single(createdAtStart = true) { StreamingModuleManagerImpl(getAll<StreamingModule>(), androidContext(), get<StreamingSettingsStore>(), get<StreamingModuleNotifications>()) }.bind(StreamingModuleManager::class)
    single { ScreenCaptureAccessImpl(androidContext(), get<ConsentRequestObserver>()) }.bind(ScreenCaptureAccess::class)
}
