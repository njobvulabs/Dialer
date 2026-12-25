package com.whatsgo2.app.core.call

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CallAudioRouter(private val context: Context) {
    private val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _routes = MutableStateFlow<List<AudioRoute>>(emptyList())
    val routes: StateFlow<List<AudioRoute>> = _routes.asStateFlow()
    private val _selected = MutableStateFlow<AudioRoute?>(null)
    val selected: StateFlow<AudioRoute?> = _selected.asStateFlow()

    private var started = false
    private var userPicked = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    fun start(preferSpeaker: Boolean = false) {
        if (started) return
        started = true
        userPicked = false
        am.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        _routes.value = buildRoutes()
        val list = _routes.value
        val initial = list.firstOrNull { it.type == AudioRouteType.BLUETOOTH }
            ?: list.firstOrNull { it.type == AudioRouteType.WIRED }
            ?: (if (preferSpeaker) list.firstOrNull { it.type == AudioRouteType.SPEAKER } else null)
            ?: list.firstOrNull { it.type == AudioRouteType.EARPIECE }
            ?: list.firstOrNull()
        initial?.let { apply(it); _selected.value = it }
    }

    fun select(route: AudioRoute) {
        userPicked = true
        apply(route)
        _selected.value = route
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { am.unregisterAudioDeviceCallback(deviceCallback) }
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching { am.clearCommunicationDevice() }
        } else {
            @Suppress("DEPRECATION") run {
                runCatching { am.stopBluetoothSco() }
                am.isBluetoothScoOn = false
                am.isSpeakerphoneOn = false
            }
        }
        _routes.value = emptyList()
        _selected.value = null
    }

    private fun refresh() {
        if (!started) return
        val list = buildRoutes()
        val previous = _routes.value
        _routes.value = list
        val current = _selected.value
        val stillThere = current != null && list.any { it.type == current.type && it.deviceId == current.deviceId }
        val newBluetooth = list.firstOrNull { b ->
            b.type == AudioRouteType.BLUETOOTH &&
                    previous.none { it.type == b.type && it.deviceId == b.deviceId }
        }
        val next = when {
            newBluetooth != null && !userPicked -> newBluetooth
            stillThere -> return
            else -> list.firstOrNull { it.type == AudioRouteType.BLUETOOTH }
                ?: list.firstOrNull { it.type == AudioRouteType.WIRED }
                ?: list.firstOrNull { it.type == AudioRouteType.EARPIECE }
                ?: list.firstOrNull()
        }
        if (next != null) { apply(next); _selected.value = next }
    }

    private fun apply(route: AudioRoute) {
        if (Build.VERSION.SDK_INT >= 31) {
            val device = am.availableCommunicationDevices.firstOrNull { it.id == route.deviceId }
            if (device != null) am.setCommunicationDevice(device)
        } else {
            @Suppress("DEPRECATION") run {
                when (route.type) {
                    AudioRouteType.SPEAKER -> {
                        runCatching { am.stopBluetoothSco() }
                        am.isBluetoothScoOn = false
                        am.isSpeakerphoneOn = true
                    }
                    AudioRouteType.BLUETOOTH -> {
                        am.isSpeakerphoneOn = false
                        runCatching { am.startBluetoothSco() }
                        am.isBluetoothScoOn = true
                    }
                    AudioRouteType.EARPIECE, AudioRouteType.WIRED -> {
                        runCatching { am.stopBluetoothSco() }
                        am.isBluetoothScoOn = false
                        am.isSpeakerphoneOn = false
                    }
                }
            }
        }
    }

    private fun buildRoutes(): List<AudioRoute> {
        val out = mutableListOf<AudioRoute>()
        if (Build.VERSION.SDK_INT >= 31) {
            for (d in am.availableCommunicationDevices) toRoute(d)?.let(out::add)
        } else {
            out += AudioRoute(AudioRouteType.EARPIECE, LEGACY_EARPIECE, "Phone")
            out += AudioRoute(AudioRouteType.SPEAKER, LEGACY_SPEAKER, "Speaker")
            for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                when (d.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO ->
                        out += AudioRoute(AudioRouteType.BLUETOOTH, d.id, d.name())
                    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET ->
                        out += AudioRoute(AudioRouteType.WIRED, d.id, "Headset")
                }
            }
        }
        // one earpiece + one speaker at most, keep every distinct bluetooth device
        return out.distinctBy { if (it.type == AudioRouteType.BLUETOOTH) "bt${it.deviceId}" else it.type.name }
            .sortedBy { it.type.ordinal }
    }

    private fun toRoute(d: AudioDeviceInfo): AudioRoute? = when (d.type) {
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioRoute(AudioRouteType.EARPIECE, d.id, "Phone")
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioRoute(AudioRouteType.SPEAKER, d.id, "Speaker")
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID ->
            AudioRoute(AudioRouteType.BLUETOOTH, d.id, d.name())
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET ->
            AudioRoute(AudioRouteType.WIRED, d.id, "Headset")
        else -> null
    }

    private fun AudioDeviceInfo.name(): String =
        productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"

    private companion object {
        const val LEGACY_EARPIECE = -1
        const val LEGACY_SPEAKER = -2
    }
}