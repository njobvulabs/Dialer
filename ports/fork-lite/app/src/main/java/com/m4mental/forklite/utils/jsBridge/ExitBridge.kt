package com.m4mental.forklite.utils.jsBridge

import android.webkit.JavascriptInterface

class ExitBridge(
    private val onExitRequested: () -> Unit
) {
    @JavascriptInterface
    fun onExit() {
        onExitRequested()
    }
}
