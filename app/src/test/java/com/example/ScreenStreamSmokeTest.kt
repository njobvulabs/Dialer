package com.example

import android.content.Context
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.MyApplicationTheme
import info.dvkr.screenstream.ScreenStreamBootstrap
import info.dvkr.screenstream.SingleActivity
import info.dvkr.screenstream.ads.AdMob
import info.dvkr.screenstream.settings.AppSettings
import io.screenstream.analytics.StreamingAnalytics
import io.screenstream.analytics.StreamingSessionAnalyticsFactory
import io.screenstream.core.StreamingModuleManager
import io.screenstream.core.module.StreamingModule
import io.screenstream.core.module.StreamingModuleNotifications
import io.screenstream.shared.logging.Logger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext
import org.koin.core.parameter.parametersOf
import kotlin.reflect.KClass
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScreenStreamSmokeTest {

  @Test
  fun bootstrapLoadsKoinDefinitionsAndResolvesBeans() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ScreenStreamBootstrap.ensure(context)

    val koin = GlobalContext.get()
    val modules = koin.getAll<StreamingModule>()
    assertEquals("MJPEG, RTSP and VNC modules should be bound", 3, modules.size)
    assertEquals(3, modules.map { it.id }.distinct().size)

    assertNotNull(koin.get<StreamingModuleManager>())
    assertNotNull(koin.get<AppSettings>())
    assertNotNull(koin.get<StreamingModuleNotifications>())
    assertNotNull(koin.get<StreamingAnalytics>())
    assertNotNull(koin.get<StreamingSessionAnalyticsFactory>())
    assertNotNull(koin.get<AdMob>())
    assertNotNull(koin.get<Logger> { parametersOf("SmokeTest") })

    val notificationsImpl = Class.forName("info.dvkr.screenstream.notification.StreamingModuleNotificationsImpl").kotlin
    val resolvedNotifications = koin.get<Any>(notificationsImpl as KClass<Any>)
    assertTrue(resolvedNotifications is StreamingModuleNotifications)

    val consentObserver = Class.forName("io.screenstream.core.capture.ConsentRequestObserver").kotlin
    assertNotNull(koin.get<Any>(consentObserver as KClass<Any>))

    val appUpdateClass = Class.forName("info.dvkr.screenstream.update.AppUpdate").kotlin
    // AppUpdate requires a SingleActivity parameter; verified in the activity test below.
    assertNotNull(appUpdateClass)
  }

  @Test
  fun koinInjectAndHostComposeWorkWithoutKoinApplicationWrapper() {
    ScreenStreamBootstrap.ensure(ApplicationProvider.getApplicationContext())
    val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    try {
      val activity = controller.get()
      var composed by mutableStateOf(false)
      var injected: AppSettings? = null
      activity.setContent {
        MyApplicationTheme {
          injected = koinInject<AppSettings>()
          Text("Host Compose OK")
          SideEffect { composed = true }
        }
      }
      shadowOf(Looper.getMainLooper()).idle()
      assertTrue("Expected SideEffect to run after composition", composed)
      assertNotNull("Expected koinInject<AppSettings>() to resolve via GlobalContext root scope", injected)
    } finally {
      runCatching { controller.pause().stop().destroy() }
    }
  }

  @Test
  fun singleActivityLaunchesAndComposesContent() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ScreenStreamBootstrap.ensure(context)

    val controller = Robolectric.buildActivity(SingleActivity::class.java).setup()
    try {
      val activity = controller.get()
      assertFalse("SingleActivity should not finish immediately", activity.isFinishing)
      assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)

      val koin = GlobalContext.get()
      assertNotNull(koin.get<Logger> { parametersOf(activity) })
      val appUpdateClass = Class.forName("info.dvkr.screenstream.update.AppUpdate").kotlin
      assertNotNull(koin.get<Any>(appUpdateClass as KClass<Any>, qualifier = null) { parametersOf(activity) })

      val content = activity.findViewById<ViewGroup>(android.R.id.content)
      val deadline = System.currentTimeMillis() + 5000
      while (System.currentTimeMillis() < deadline && content.childCount == 0) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(50)
      }
      repeat(10) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(50)
      }
      assertFalse("SingleActivity finished while loading settings", activity.isFinishing)
      assertTrue("Expected Compose content view in SingleActivity, got ${content.childCount} children", content.childCount > 0)
      assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)
    } finally {
      runCatching { controller.pause().stop().destroy() }
    }
  }
}
