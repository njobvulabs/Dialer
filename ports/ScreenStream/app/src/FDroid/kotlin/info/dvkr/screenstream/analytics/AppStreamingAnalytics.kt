package info.dvkr.screenstream.analytics

import io.screenstream.analytics.StreamingAnalytics
import io.screenstream.analytics.StreamingAnalyticsEvent


public class AppStreamingAnalytics : StreamingAnalytics {
    override fun logEvent(event: StreamingAnalyticsEvent): Unit = Unit
}
