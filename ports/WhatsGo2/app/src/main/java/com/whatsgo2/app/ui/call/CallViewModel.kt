package com.whatsgo2.app.ui.call

import androidx.lifecycle.ViewModel
import com.whatsgo2.app.core.call.AudioRoute
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.core.call.CallMessage
import kotlinx.coroutines.flow.SharedFlow

/** Screen-facing call state and actions; the manager owns the active call across screen lifecycles. */
class CallViewModel : ViewModel() {
    val state = CallManager.state
    val messages: SharedFlow<CallMessage> = CallManager.messages

    fun minimizeOrDismiss() = CallManager.minimizeOrDismiss()
    fun dismiss() = CallManager.dismiss()
    fun accept() = CallManager.accept()
    fun reject() = CallManager.reject()
    fun hangup() = CallManager.hangup()
    fun toggleMute() = CallManager.toggleMute()
    fun takeOver() = CallManager.takeOver()
    fun toggleRecording() = CallManager.toggleRecording()
    fun selectRoute(route: AudioRoute) = CallManager.selectRoute(route)
    fun toggleCamera() = CallManager.toggleCamera()
    fun switchCamera() = CallManager.switchCamera()
    fun acceptVideoUpgrade() = CallManager.acceptVideoUpgrade()
    fun declineVideoUpgrade() = CallManager.declineVideoUpgrade()
    fun sendReaction(emoji: String) = CallManager.sendReaction(emoji)
    fun addParticipants(jids: List<String>) = CallManager.addParticipants(jids)
    fun callAgain() = CallManager.callAgain()
    fun onMicPermissionResult(granted: Boolean) = CallManager.onMicPermissionResult(granted)
    fun onCameraPermissionResult(granted: Boolean) = CallManager.onCameraPermissionResult(granted)
}
