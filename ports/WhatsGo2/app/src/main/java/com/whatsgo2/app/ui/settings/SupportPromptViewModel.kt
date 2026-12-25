package com.whatsgo2.app.ui.settings

import android.app.Application
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import com.whatsgo2.app.core.support.SupportPromptPolicy
import com.whatsgo2.app.core.support.SupportPromptState
import com.whatsgo2.app.core.support.SupportPromptStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TimeZone

/** Decides whether the support dialog shows this session. See [SupportPromptPolicy] for the rules. */
class SupportPromptViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SupportPromptStore(app)
    private var state: SupportPromptState
    private val installDay: Long
    private var askedThisSession = false

    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    /** True when the dialog is shown because the user just updated. */
    var afterUpdate = false
        private set

    init {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        installDay = epochDay(info.firstInstallTime)
        state = SupportPromptPolicy.recordLaunch(store.load(), today(), PackageInfoCompat.getLongVersionCode(info))
        store.save(state)
    }

    /** Called once the user has been on the home screen for a while with nothing else open. */
    fun maybeShow() {
        if (askedThisSession || !AboutInfo.supportConfigured) return
        if (!SupportPromptPolicy.shouldShow(state, today(), installDay)) return
        askedThisSession = true
        afterUpdate = state.updatePending
        state = SupportPromptPolicy.onShown(state, today()).also(store::save)
        _visible.value = true
    }

    fun dismiss() {
        state = SupportPromptPolicy.onDismissed(state, today()).also(store::save)
        _visible.value = false
    }

    fun supportOpened() {
        state = SupportPromptPolicy.onSupportOpened(state, today()).also(store::save)
        _visible.value = false
    }

    private fun today() = epochDay(System.currentTimeMillis())

    /** Days since 1970 in the user's time zone. java.time needs API 26 and the app supports 24. */
    private fun epochDay(millis: Long) =
        Math.floorDiv(millis + TimeZone.getDefault().getOffset(millis), 86_400_000L)
}
