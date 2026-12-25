package com.m4mental.forklite.ui.screens

import android.content.Intent
import android.view.View
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt
import com.multiplatform.webview.web.LoadingState
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberSaveableWebViewState
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.m4mental.forklite.R
import com.m4mental.forklite.ui.components.NetworkErrorDialog
import com.m4mental.forklite.ui.components.settings.SettingsDialog
import com.m4mental.forklite.ui.viewmodel.MainViewModel
import com.m4mental.forklite.ui.viewmodel.SettingsViewModel
import com.m4mental.forklite.utils.DESKTOP_USER_AGENT
import com.m4mental.forklite.utils.ExternalRequestInterceptor
import com.m4mental.forklite.utils.fileChooserWebViewParams
import com.m4mental.forklite.utils.jsBridge.ClipboardBridge
import com.m4mental.forklite.utils.jsBridge.DownloadBridge
import com.m4mental.forklite.utils.jsBridge.ExitBridge
import com.m4mental.forklite.utils.jsBridge.NobookSettings
import com.m4mental.forklite.utils.jsBridge.ThemeChange
import com.m4mental.forklite.utils.rememberAutoDesktop
import com.m4mental.forklite.utils.rememberImeHeight
import kotlinx.coroutines.delay

@Composable
fun NobookWebView(
    url: String,
    settingsVM: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val resources = LocalResources.current

    val state = rememberSaveableWebViewState(url)
    val navigator = rememberWebViewNavigator(
        requestInterceptor = ExternalRequestInterceptor { externalUrl ->
            val intent = Intent(Intent.ACTION_VIEW, externalUrl.toUri())
            runCatching {
                context.startActivity(intent)
            }.onFailure {
                Toast.makeText(
                    context,
                    resources.getString(R.string.not_supported),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    )

    LaunchedEffect(navigator) {
        val bundle = state.viewState
        if (bundle == null) {
            navigator.loadUrl(url)
        }
    }

    // allow exiting while scrolling to top.
    var exitScroll by remember { mutableStateOf(false) }
    BackHandler {
        if (exitScroll) {
            activity?.finish()
        } else {
            navigator.evaluateJavaScript("backHandlerNB();") {
                val backHandled = it.removeSurrounding("\"")
                when (backHandled) {
                    "false" -> {
                        if (navigator.canGoBack) {
                            navigator.navigateBack()
                        } else {
                            activity?.finish()
                        }
                    }
                    "exit" -> activity?.finish()
                    "scrolling" -> exitScroll = true
                }
            }
        }
    }

    LaunchedEffect(exitScroll) {
        if (exitScroll) {
            delay(800)
            exitScroll = false
        }
    }

    val isDesktop by settingsVM.desktopLayout.collectAsState()
    val isAutoRevert by settingsVM.isRevertDesktop.collectAsState()
    val isAutoDesktop = rememberAutoDesktop()

    LaunchedEffect(Unit) {
        if (isAutoDesktop && !isDesktop) {
            settingsVM.setRevertDesktop(true)
            settingsVM.setDesktopLayout(true)
        }
        else if (!isAutoDesktop && isAutoRevert) {
            settingsVM.setRevertDesktop(false)
            settingsVM.setDesktopLayout(false)
        }
    }

    var isLoading by rememberSaveable { mutableStateOf(true) }
    val isError = state.errorsForCurrentRequest.lastOrNull()?.isFromMainFrame == true
    val density = LocalDensity.current
    var exitBubbleX by remember { mutableFloatStateOf(with(density) { 16.dp.toPx() }) }
    var exitBubbleY by remember { mutableFloatStateOf(with(density) { 120.dp.toPx() }) }

    val viewModel: MainViewModel = viewModel {
        MainViewModel(
            resources = resources,
            settings = settingsVM
        )
    }

    val rawThemeColor by viewModel.themeColor
    val isAmoled by settingsVM.amoledBlack.collectAsState()
    val themeColor = if (isAmoled) Color.Black else rawThemeColor

    // Manual handling to fix visual & padding bug on settings dialog.
    var isImmersiveMode by rememberSaveable { mutableStateOf(settingsVM.immersiveMode.value) }

    fun setWindow(immersive: Boolean) {
        val window = activity?.window ?: return
        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)

        if (immersive) {
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
            windowInsetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            val isLight = ColorUtils.calculateLuminance(themeColor.toArgb()) > 0.5
            windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
            windowInsetsController.isAppearanceLightStatusBars = isLight
            windowInsetsController.isAppearanceLightNavigationBars = isLight
        }
        isImmersiveMode = immersive
    }

    LaunchedEffect(isImmersiveMode, themeColor.value, isAmoled) {
        setWindow(isImmersiveMode)
    }

    val userScripts by viewModel.scripts
    val loadingState = state.loadingState
    val exitButtonScript = remember {
        """
        (() => {
          const EXIT_BUTTON_ID = 'custom-exit-btn';
          const BUTTON_ID = 'custom-settings-btn';
          if (document.getElementById(EXIT_BUTTON_ID)) return;
          const getFillColor = () => {
            const color = document.querySelector('meta[name="theme-color"]')?.content?.toLowerCase();
            return color === '#ffffff' ? '#242526' : '#d0d0d0';
          };
          const createExitButton = () => {
            const desktopTarget = document.querySelector('.x6s0dn4.x78zum5.x1s65kcs.x1n2onr6.x1ja2u2z');
            const btn = document.createElement('button');
            btn.id = EXIT_BUTTON_ID;
            btn.setAttribute('style', 'position:' + (desktopTarget ? 'block' : 'fixed') + ';top:8px;right:56px;background:transparent;border:none;border-radius:50%;cursor:pointer;display:flex;align-items:center;justify-content:center;z-index:9999;pointer-events:auto;');
            btn.innerHTML = '<svg width="28" height="28" fill="' + getFillColor() + '" viewBox="0 0 24 24"><path d="M10.09 15.59 11.5 17l5-5-5-5-1.41 1.41L12.67 11H3v2h9.67l-2.58 2.59zM19 3H5a2 2 0 0 0-2 2v4h2V5h14v14H5v-4H3v4a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2z"/></svg>';
            btn.onclick = () => ExitBridge?.onExit?.();
            return btn;
          };
          const place = () => {
            if (document.getElementById(EXIT_BUTTON_ID)) return;
            const settings = document.getElementById(BUTTON_ID);
            const desktopTarget = document.querySelector('.x6s0dn4.x78zum5.x1s65kcs.x1n2onr6.x1ja2u2z');
            const exitBtn = createExitButton();
            if (settings && settings.parentNode) {
              settings.parentNode.insertBefore(exitBtn, settings.nextSibling);
              return;
            }
            if (desktopTarget) desktopTarget.insertBefore(exitBtn, desktopTarget.firstChild);
            else document.body.appendChild(exitBtn);
          };
          place();
          if (!window.__njForkliteExitObserver) {
            window.__njForkliteExitObserver = new MutationObserver(() => place());
            window.__njForkliteExitObserver.observe(document.body, { childList: true, subtree: true });
          }
        })();
        """.trimIndent()
    }

    LaunchedEffect(loadingState, userScripts) {
        when (loadingState) {
            is LoadingState.Loading -> {
                if (loadingState.progress >= 0.35f) {
                    userScripts?.let { scripts ->
                        navigator.evaluateJavaScript(scripts) {}
                        navigator.evaluateJavaScript(exitButtonScript) {}
                    }
                    isLoading = false
                }
            }
            is LoadingState.Finished -> {
                userScripts?.let { scripts ->
                    navigator.evaluateJavaScript(scripts) {}
                    navigator.evaluateJavaScript(exitButtonScript) {}
                }
                isLoading = false
            }
            else -> {}
        }
    }

    // Safety fast-dismiss: Never show splash logo for more than 1000ms on startup
    LaunchedEffect(Unit) {
        delay(1000)
        userScripts?.let { scripts ->
            navigator.evaluateJavaScript(scripts) {}
            navigator.evaluateJavaScript(exitButtonScript) {}
        }
        isLoading = false
    }

    if (isError && isLoading) {
        NetworkErrorDialog { activity?.finish() }
        return
    }

    var settingsToggle by rememberSaveable { mutableStateOf(false) }
    if (settingsToggle) {
        setWindow(false)
        SettingsDialog(
            themeColor = themeColor,
            onDismiss = {
                setWindow(settingsVM.immersiveMode.value)
                settingsToggle = false
            },
            onReload = {
                isLoading = true
                viewModel.setThemeColor(Color.Transparent)
                setWindow(settingsVM.immersiveMode.value)
                viewModel.refresh(
                    resources = resources,
                    settings = settingsVM
                )
                navigator.reload()
            }
        )
    }

    if (isLoading) {
        SplashLoading(
            if (loadingState is LoadingState.Loading) {
                loadingState.progress
            } else {
                0.8F
            }
        )
    }


    LaunchedEffect(isDesktop) {
        val userAgent = if (isDesktop) DESKTOP_USER_AGENT else ""
        state.nativeWebView.settings.userAgentString = userAgent
    }

    // needed to consume extra padding when keyboard is open
    val barsInsets = WindowInsets.systemBars.asPaddingValues()
    val imeHeight = rememberImeHeight()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(themeColor)
            .then(
                if (isImmersiveMode) {
                    Modifier.padding(bottom = imeHeight)
                } else {
                    Modifier.padding(
                        top = barsInsets.calculateTopPadding(),
                        bottom = maxOf(barsInsets.calculateBottomPadding(), imeHeight)
                    )
                }
            )
    ) {
        WebView(
            modifier = Modifier.fillMaxSize(),
            state = state,
            navigator = navigator,
            platformWebViewParams = fileChooserWebViewParams(),
            captureBackPresses = false,
            onCreated = { webView ->

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)

            state.webSettings.apply {
                isJavaScriptEnabled = true

                androidWebSettings.apply {
                    domStorageEnabled = true
                    hideDefaultVideoPoster = true
                    mediaPlaybackRequiresUserGesture = false
                }
            }

            webView.apply {
                addJavascriptInterface(
                    NobookSettings { settingsToggle = true },
                    "SettingsBridge"
                )
                addJavascriptInterface(
                    ExitBridge {
                        webView.post { activity?.finish() }
                    },
                    "ExitBridge"
                )
                addJavascriptInterface(
                    ThemeChange { 
                        val color = Color(it)
                        val isAmoledActive = settingsVM.amoledBlack.value
                        if (isAmoledActive) {
                            viewModel.setThemeColor(Color.Black)
                        } else {
                            viewModel.setThemeColor(color)
                        }
                    },
                    "ThemeBridge"
                )
                addJavascriptInterface(
                    DownloadBridge(context),
                    "DownloadBridge"
                )
                addJavascriptInterface(
                    ClipboardBridge(context),
                    "ClipboardBridge"
                )

                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(0xFF000000.toInt())

                overScrollMode = View.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    databaseEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    loadsImagesAutomatically = true
                    setOffscreenPreRaster(true)
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                }
            }
        }
    )

        Surface(
            modifier = Modifier
                .offset { IntOffset(exitBubbleX.roundToInt(), exitBubbleY.roundToInt()) }
                .size(48.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        exitBubbleX += dragAmount.x
                        exitBubbleY += dragAmount.y
                    }
                },
            onClick = { activity?.finish() },
            shape = CircleShape,
            color = Color(0xE6202124),
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "Exit Fork Lite",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}