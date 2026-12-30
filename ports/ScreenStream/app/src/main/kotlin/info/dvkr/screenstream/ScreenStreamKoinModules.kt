package info.dvkr.screenstream

import io.screenstream.analytics.StreamingAnalytics
import io.screenstream.analytics.StreamingSessionAnalyticsFactory
import io.screenstream.core.capture.ConsentRequestObserver
import io.screenstream.core.module.StreamingModuleNotifications
import info.dvkr.screenstream.analytics.AppStreamingAnalytics
import info.dvkr.screenstream.analytics.AppStreamingSessionAnalyticsFactory
import info.dvkr.screenstream.ads.AdMob
import info.dvkr.screenstream.logging.AppLogger
import info.dvkr.screenstream.logging.KermitLogging
import info.dvkr.screenstream.notification.StreamingModuleNotificationsImpl
import info.dvkr.screenstream.settings.AppSettings
import info.dvkr.screenstream.update.AppUpdate
import io.screenstream.shared.logging.Logger
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

val screenStreamAppModule = module {
    single { StreamingModuleNotificationsImpl(androidContext()) }.bind(StreamingModuleNotifications::class)
    single(createdAtStart = true) { AppStreamingSessionAnalyticsFactory(get<StreamingAnalytics>()) }.binds(arrayOf(StreamingSessionAnalyticsFactory::class, ConsentRequestObserver::class))
    single(createdAtStart = true) { AppSettings(androidContext()) }
    single { KermitLogging(androidContext()) }
    factory { params -> AppLogger(params.get<Any>(0), get<KermitLogging>()) }.bind(Logger::class)
    single { AppStreamingAnalytics() }.bind(StreamingAnalytics::class)
    single { AdMob() }
    factory { params -> AppUpdate(params.get<SingleActivity>(0)) }
}
