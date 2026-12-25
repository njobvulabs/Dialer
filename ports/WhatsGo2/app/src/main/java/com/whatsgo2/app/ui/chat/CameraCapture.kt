package com.whatsgo2.app.ui.chat

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.media.ExifInterface
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.data.media.ExtraLens
import com.whatsgo2.app.data.media.ZoomPreset
import com.whatsgo2.app.data.media.lensFactor
import com.whatsgo2.app.data.media.swipedZoom
import com.whatsgo2.app.data.media.zoomPresets
import com.whatsgo2.app.data.media.zoomText
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.spatialFast
import kotlinx.coroutines.Job
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow

private const val TAG = "CameraCapture"
private const val CAMERA_PREFS = "camera"
private const val PHOTO_QUALITY_KEY = "photo_quality"
private const val VIDEO_QUALITY_KEY = "video_quality"
private const val FRAME_RATE_KEY = "frame_rate"
private const val DEFAULT_FRAME_RATE = 30
/** The frame rates offered, where the camera can hold them steadily. */
private val FRAME_RATES = listOf(24, 30, 60)

private enum class CaptureMode { PHOTO, VIDEO }

/** [size] is the resolution asked for; null asks for the largest the camera has. */
private enum class PhotoQuality(@StringRes val label: Int, val size: Size?) {
    BEST(R.string.camera_quality_best, null),
    MEDIUM(R.string.camera_quality_medium, Size(2048, 1536)),
    SMALL(R.string.camera_quality_small, Size(1280, 960))
}

private enum class VideoQuality(val label: String, val quality: Quality) {
    UHD("4K", Quality.UHD),
    FHD("1080p", Quality.FHD),
    HD("720p", Quality.HD),
    SD("480p", Quality.SD)
}

private enum class Flash(val mode: Int, @StringRes val label: Int) {
    OFF(ImageCapture.FLASH_MODE_OFF, R.string.camera_flash_off),
    AUTO(ImageCapture.FLASH_MODE_AUTO, R.string.camera_flash_auto),
    ON(ImageCapture.FLASH_MODE_ON, R.string.camera_flash_on)
}

/** The camera as it is currently open. */
private class OpenCamera(
    val camera: Camera,
    val cameraId: String,
    val photo: ImageCapture?,
    val video: VideoCapture<Recorder>?
)

/** The recording under way. Kept outside the UI state because it finishes after a stop. */
private class ActiveRecording {
    var recording: Recording? = null
    var discard = false

    fun stop(discard: Boolean) {
        if (discard) this.discard = true
        recording?.stop()
    }
}

/**
 * A full-screen camera for taking one photo or video to send. [onCaptured] gets the file, which
 * the caller owns from then on.
 */
@Composable
internal fun CameraCapture(onDismiss: () -> Unit, onCaptured: (File) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val prefs = remember(context) { context.getSharedPreferences(CAMERA_PREFS, Context.MODE_PRIVATE) }
    val captured by rememberUpdatedState(onCaptured)
    val dismiss by rememberUpdatedState(onDismiss)

    var mode by rememberSaveable { mutableStateOf(CaptureMode.PHOTO) }
    var front by rememberSaveable { mutableStateOf(false) }
    /** Null for the main camera of the side in use. */
    var lensId by rememberSaveable { mutableStateOf<String?>(null) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var flash by rememberSaveable { mutableStateOf(Flash.OFF) }
    var torch by rememberSaveable { mutableStateOf(false) }
    var photoQuality by remember {
        mutableStateOf(PhotoQuality.entries.find { it.name == prefs.getString(PHOTO_QUALITY_KEY, null) } ?: PhotoQuality.BEST)
    }
    var videoQuality by remember {
        mutableStateOf(VideoQuality.entries.find { it.name == prefs.getString(VIDEO_QUALITY_KEY, null) } ?: VideoQuality.HD)
    }

    var frameRate by remember { mutableIntStateOf(prefs.getInt(FRAME_RATE_KEY, DEFAULT_FRAME_RATE)) }

    var allowed by remember { mutableStateOf(context.has(Manifest.permission.CAMERA)) }
    var micAllowed by remember { mutableStateOf(context.has(Manifest.permission.RECORD_AUDIO)) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micAllowed = it }
    LaunchedEffect(Unit) { if (!allowed) cameraPermission.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(mode, allowed) {
        if (allowed && mode == CaptureMode.VIDEO && !micAllowed) micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    // permissions may have been changed in the system settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = context.has(Manifest.permission.CAMERA)
        micAllowed = context.has(Manifest.permission.RECORD_AUDIO)
    }

    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var open by remember { mutableStateOf<OpenCamera?>(null) }
    var presets by remember { mutableStateOf(emptyList<ZoomPreset>()) }
    var videoQualities by remember { mutableStateOf(emptyList<VideoQuality>()) }
    var frameRates by remember { mutableStateOf(emptyList<Int>()) }
    var canFlip by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var takingPhoto by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordedSeconds by remember { mutableLongStateOf(0L) }
    val active = remember { ActiveRecording() }
    /** Which way the phone is held, so that pictures come out upright with rotation locked. */
    var rotation by remember { mutableIntStateOf(Surface.ROTATION_0) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }

    // turning the screen would restart the activity and lose a recording
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose { if (previous != null) activity.requestedOrientation = previous }
    }
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                rotation = when (orientation) {
                    in 45 until 135 -> Surface.ROTATION_270
                    in 135 until 225 -> Surface.ROTATION_180
                    in 225 until 315 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }
    DisposableEffect(Unit) { onDispose { active.stop(discard = true) } }
    // leaving the app ends the recording and keeps what was filmed
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { active.stop(discard = false) }

    // an incoming call takes the camera, and its screen must not be left underneath this one
    val call by CallManager.state.collectAsStateWithLifecycle()
    val inCall = call != null
    LaunchedEffect(inCall) {
        if (!inCall) return@LaunchedEffect
        if (active.recording != null) active.stop(discard = false)
        else {
            Toast.makeText(context, R.string.camera_during_call, Toast.LENGTH_SHORT).show()
            dismiss()
        }
    }

    LaunchedEffect(allowed, attempt) {
        if (!allowed) return@LaunchedEffect
        try {
            provider = awaitCameraProvider(context)
            failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "camera provider failed", e)
            failed = true
        }
    }

    val photoKey = photoQuality.takeIf { mode == CaptureMode.PHOTO }
    val videoKey = videoQuality.takeIf { mode == CaptureMode.VIDEO }
    val frameRateKey = frameRate.takeIf { mode == CaptureMode.VIDEO }
    DisposableEffect(provider, owner, mode, front, lensId, photoKey, videoKey, frameRateKey, attempt, inCall) {
        val cameras = provider
        var bound = emptyArray<UseCase>()
        if (cameras != null && !inCall) runCatching {
            val side = if (front) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            val all = cameras.availableCameraInfos
            canFlip = all.map { it.lensFacing }.distinct().size > 1
            val facing = all.filter { it.lensFacing == side }
            // a phone with a camera on one side only
            if (facing.isEmpty() && all.isNotEmpty()) {
                front = !front
                return@runCatching
            }
            val main = facing.first()
            val info = facing.find { cameraId(it) == lensId } ?: main
            val id = cameraId(info)
            val mainZoom = main.zoomState.value
            presets = zoomPresets(
                cameraId(main), mainZoom?.minZoomRatio ?: 1f, mainZoom?.maxZoomRatio ?: 1f,
                facing.drop(1).mapNotNull { other ->
                    val base = magnification(main) ?: return@mapNotNull null
                    magnification(other)?.let { ExtraLens(cameraId(other), it / base) }
                }
            )
            val shape = if (mode == CaptureMode.PHOTO) AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                else AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).build())
                .build().also { it.surfaceProvider = previewView.surfaceProvider }
            var photo: ImageCapture? = null
            var video: VideoCapture<Recorder>? = null
            if (mode == CaptureMode.PHOTO) {
                val size = photoQuality.size?.let {
                    ResolutionStrategy(it, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                } ?: ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
                photo = ImageCapture.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setAspectRatioStrategy(shape).setResolutionStrategy(size).build()
                    )
                    .setJpegQuality(if (photoQuality == PhotoQuality.SMALL) 80 else 95)
                    .build()
            } else {
                val supported = Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
                videoQualities = VideoQuality.entries.filter { it.quality in supported }
                val wanted = videoQuality.quality
                val ranges = info.supportedFrameRateRanges
                frameRates = FRAME_RATES.filter { Range(it, it) in ranges }
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(wanted, FallbackStrategy.lowerQualityOrHigherThan(wanted)))
                    .build()
                video = VideoCapture.Builder(recorder).apply {
                    // otherwise the camera picks, and may drop frames in low light
                    shownFrameRate(frameRate, frameRates)?.let { setTargetFrameRate(Range(it, it)) }
                }.build()
            }
            val capture: UseCase = checkNotNull(photo ?: video)
            val selector = CameraSelector.Builder()
                .addCameraFilter { infos -> infos.filter { cameraId(it) == id } }
                .build()
            val camera = cameras.bindToLifecycle(owner, selector, preview, capture)
            bound = arrayOf(preview, capture)
            open = OpenCamera(camera, id, photo, video)
            failed = false
        }.onFailure {
            Log.w(TAG, "camera bind failed", it)
            failed = true
        }
        onDispose {
            open = null
            // only these: a call may be using the camera provider too
            if (bound.isNotEmpty()) cameras?.unbind(*bound)
        }
    }

    // zoom and light carry over to a camera that has just been opened
    LaunchedEffect(open) {
        val camera = open?.camera ?: return@LaunchedEffect
        // collected, so that a moving zoom does not recompose the whole screen
        snapshotFlow { zoom }.collect {
            val range = camera.cameraInfo.zoomState.value ?: return@collect
            camera.cameraControl.setZoomRatio(it.coerceIn(range.minZoomRatio, range.maxZoomRatio))
        }
    }

    /** The glide towards a tapped zoom step; a finger on the zoom takes over from it. */
    var zoomGlide by remember { mutableStateOf<Job?>(null) }

    fun stopZoomGlide() {
        zoomGlide?.cancel()
        zoomGlide = null
    }

    fun glideZoom(target: Float) {
        stopZoomGlide()
        zoomGlide = scope.launch {
            // eased on a logarithmic scale, where equal steps look equally large
            animate(ln(zoom), ln(target), animationSpec = ZoomGlide) { value, _ -> zoom = exp(value) }
            zoom = target
        }
    }

    fun zoomBy(camera: Camera, doublings: Float) {
        val range = camera.cameraInfo.zoomState.value ?: return
        stopZoomGlide()
        zoom = swipedZoom(zoom, doublings, range.minZoomRatio, range.maxZoomRatio)
    }
    LaunchedEffect(open, torch) {
        val camera = open?.takeIf { it.video != null }?.camera ?: return@LaunchedEffect
        if (camera.cameraInfo.hasFlashUnit()) camera.cameraControl.enableTorch(torch)
    }

    fun takePhoto(capture: ImageCapture) {
        takingPhoto = true
        val file = captureFile(context, ".jpg")
        capture.targetRotation = rotation
        capture.flashMode = flash.mode
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(), mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    // the camera was closed while the photo was being saved
                    if (!scope.isActive) {
                        file.delete()
                        return
                    }
                    scope.launch {
                        var handedOver = false
                        try {
                            withContext(Dispatchers.IO) { turnUpright(file) }
                            captured(file)
                            handedOver = true
                        } finally {
                            if (!handedOver) file.delete()
                            takingPhoto = false
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.w(TAG, "photo failed", exception)
                    file.delete()
                    takingPhoto = false
                    Toast.makeText(context, R.string.camera_photo_failed, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    @SuppressLint("MissingPermission") // sound is only asked for once the microphone is allowed
    fun startRecording(capture: VideoCapture<Recorder>) {
        val file = captureFile(context, ".mp4")
        capture.targetRotation = rotation
        active.discard = false
        recordedSeconds = 0
        try {
            val pending = capture.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
            if (context.has(Manifest.permission.RECORD_AUDIO)) pending.withAudioEnabled()
            active.recording = pending.start(mainExecutor) { event ->
                if (event is VideoRecordEvent.Status) {
                    recordedSeconds = event.recordingStats.recordedDurationNanos / 1_000_000_000
                }
                if (event !is VideoRecordEvent.Finalize) return@start
                active.recording = null
                recording = false
                // a recording cut short, by a full disk for one, still leaves a video that plays
                val usable = file.length() > 0 && event.error in KEPT_RECORDING_ENDS
                when {
                    active.discard -> file.delete()
                    usable -> captured(file)
                    else -> {
                        Log.w(TAG, "recording failed: ${event.error}", event.cause)
                        file.delete()
                        Toast.makeText(context, R.string.camera_video_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            recording = true
        } catch (e: Exception) {
            Log.w(TAG, "recording did not start", e)
            file.delete()
            Toast.makeText(context, R.string.camera_video_failed, Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false
        )
    ) {
        // a viewfinder stays black in both themes, so the picture is judged as it will look
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val sideBySide = maxWidth > maxHeight
                val current = open
                val hasFlash = current?.camera?.cameraInfo?.hasFlashUnit() == true

                val topBar: @Composable () -> Unit = {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CameraButton(Icons.Filled.Close, stringResource(R.string.ui_close), onClick = onDismiss)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (recording) RecordingTime(recordedSeconds)
                        }
                        if (allowed && !recording) {
                            if (mode == CaptureMode.PHOTO) QualityMenu(
                                title = stringResource(R.string.camera_photo_quality),
                                options = PhotoQuality.entries.map { stringResource(it.label) },
                                selected = photoQuality.ordinal,
                                onSelect = {
                                    photoQuality = PhotoQuality.entries[it]
                                    prefs.edit().putString(PHOTO_QUALITY_KEY, photoQuality.name).apply()
                                }
                            ) else if (videoQualities.isNotEmpty()) {
                                // the saved choice may be more than this camera can record
                                val shown = videoQualities.find { it.ordinal >= videoQuality.ordinal } ?: videoQualities.last()
                                QualityMenu(
                                    title = stringResource(R.string.camera_video_quality),
                                    options = videoQualities.map { it.label },
                                    selected = videoQualities.indexOf(shown),
                                    onSelect = {
                                        videoQuality = videoQualities[it]
                                        prefs.edit().putString(VIDEO_QUALITY_KEY, videoQuality.name).apply()
                                    }
                                )
                            }
                        }
                        val shownRate = shownFrameRate(frameRate, frameRates)
                        if (allowed && !recording && mode == CaptureMode.VIDEO && shownRate != null && frameRates.size > 1) {
                            QualityMenu(
                                title = stringResource(R.string.camera_frame_rate),
                                options = frameRates.map { stringResource(R.string.camera_fps, it) },
                                selected = frameRates.indexOf(shownRate),
                                onSelect = {
                                    frameRate = frameRates[it]
                                    prefs.edit().putInt(FRAME_RATE_KEY, frameRate).apply()
                                }
                            )
                        }
                        if (hasFlash) {
                            if (mode == CaptureMode.PHOTO) CameraButton(
                                when (flash) {
                                    Flash.OFF -> Icons.Filled.FlashOff
                                    Flash.AUTO -> Icons.Filled.FlashAuto
                                    Flash.ON -> Icons.Filled.FlashOn
                                },
                                stringResource(flash.label),
                                onClick = { flash = Flash.entries[(flash.ordinal + 1) % Flash.entries.size] }
                            ) else CameraButton(
                                if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                stringResource(if (torch) R.string.camera_light_on else R.string.camera_light_off),
                                onClick = { torch = !torch }
                            )
                        }
                    }
                }

                val viewfinder: @Composable (Modifier) -> Unit = { modifier ->
                    Box(modifier, contentAlignment = Alignment.Center) {
                        when {
                            !allowed -> CameraMessage(
                                stringResource(R.string.camera_permission),
                                stringResource(R.string.camera_allow),
                                { cameraPermission.launch(Manifest.permission.CAMERA) },
                                // once refused for good, only the settings can allow it
                                secondary = stringResource(R.string.camera_open_settings) to { openAppSettings(context) }
                            )
                            failed -> CameraMessage(
                                stringResource(R.string.camera_unavailable),
                                stringResource(R.string.camera_retry),
                                { failed = false; lensId = null; attempt++ }
                            )
                            else -> {
                                AndroidView(
                                    factory = {
                                        // it comes back after an error message, still held by its old parent
                                        (previewView.parent as? ViewGroup)?.removeView(previewView)
                                        previewView
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                                // pinch zooms and a tap focuses; the zoom ruler does the former without a pinch
                                Box(
                                    Modifier.fillMaxSize()
                                        .pointerInput(current) {
                                            val camera = current?.camera ?: return@pointerInput
                                            detectTransformGestures { _, _, change, _ ->
                                                // a one-finger drag reports no change
                                                if (change != 1f) zoomBy(camera, log2(change))
                                            }
                                        }
                                        .pointerInput(current) {
                                            val camera = current?.camera ?: return@pointerInput
                                            detectTapGestures { at ->
                                                val point = previewView.meteringPointFactory.createPoint(at.x, at.y)
                                                camera.cameraControl.startFocusAndMetering(
                                                    FocusMeteringAction.Builder(point).build()
                                                )
                                            }
                                        }
                                )
                                if (current == null) CircularProgressIndicator(color = Color.White)
                            }
                        }
                    }
                }

                val zoomControls: @Composable () -> Unit = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (allowed && !failed && mode == CaptureMode.VIDEO && !micAllowed && !recording) TextButton(
                            onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                            colors = ButtonDefaults.textButtonColors(containerColor = CameraScrim, contentColor = Color.White)
                        ) { Text(stringResource(R.string.camera_no_sound)) }
                        val range = current?.camera?.cameraInfo?.zoomState?.value
                        if (current != null && range != null && !failed) {
                            val openId = current.cameraId
                            val scale = lensFactor(presets, openId)
                            ZoomRuler(
                                factor = { zoom * scale },
                                minFactor = range.minZoomRatio * scale,
                                maxFactor = range.maxZoomRatio * scale,
                                // another camera cannot be opened during a recording
                                stops = if (recording) presets.filter { it.cameraId == openId } else presets,
                                onSwipe = { zoomBy(current.camera, it) },
                                onPick = { glideZoom((it / scale).coerceIn(range.minZoomRatio, range.maxZoomRatio)) },
                                onSelect = { preset ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (preset.cameraId == openId) glideZoom(preset.zoomRatio)
                                    else {
                                        // another camera has to be opened, at its own zoom
                                        stopZoomGlide()
                                        lensId = preset.cameraId
                                        zoom = preset.zoomRatio
                                    }
                                }
                            )
                        }
                    }
                }

                val modes: @Composable (Modifier) -> Unit = { modifier ->
                    // kept in place while recording, so the shutter does not move under the finger
                    Box(modifier.heightIn(min = 48.dp)) {
                        if (!recording) ConnectedChoiceRow(
                            options = listOf(
                                ChoiceOption(stringResource(R.string.ui_photo), Icons.Filled.PhotoCamera),
                                ChoiceOption(stringResource(R.string.ui_video), Icons.Filled.Videocam)
                            ),
                            selectedIndex = mode.ordinal,
                            onSelect = { if (!takingPhoto) mode = CaptureMode.entries[it] }
                        )
                    }
                }

                val shutter: @Composable () -> Unit = {
                    Shutter(
                        video = mode == CaptureMode.VIDEO,
                        recording = recording,
                        busy = takingPhoto,
                        enabled = allowed && current != null && !takingPhoto
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (recording) active.stop(discard = false)
                        else current?.photo?.let(::takePhoto) ?: current?.video?.let(::startRecording)
                    }
                }

                val flip: @Composable () -> Unit = {
                    if (canFlip && !recording) CameraButton(
                        Icons.Filled.FlipCameraAndroid, stringResource(R.string.ui_switch_camera),
                        size = 56, enabled = !takingPhoto,
                        onClick = {
                            front = !front
                            stopZoomGlide()
                            lensId = null
                            zoom = 1f
                        }
                    ) else Spacer(Modifier.size(56.dp))
                }

                if (sideBySide) Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        topBar()
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            viewfinder(Modifier.fillMaxSize())
                            zoomControls()
                        }
                    }
                    Column(
                        Modifier.width(240.dp).fillMaxHeight().padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                    ) {
                        flip()
                        shutter()
                        modes(Modifier.fillMaxWidth())
                    }
                } else {
                    // The picture has the whole screen and the controls lie over it: a tall video then
                    // fills the width, with nothing cut off its sides.
                    viewfinder(Modifier.fillMaxSize())
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        topBar()
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.align(Alignment.CenterHorizontally)) { zoomControls() }
                        Column(Modifier.fillMaxWidth().background(ControlsShade)) {
                            modes(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 320.dp).padding(horizontal = 24.dp, vertical = 8.dp))
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Spacer(Modifier.size(56.dp))
                                shutter()
                                flip()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A swipe this long along the zoom ruler doubles or halves the zoom. */
private val ZOOM_DOUBLING_DISTANCE = 80.dp

/** No bounce: a picture that overshoots its zoom looks like a mistake. */
private val ZoomGlide = spring<Float>(dampingRatio = 1f, stiffness = 200f, visibilityThreshold = 0.001f)

/** Behind white controls drawn over the viewfinder. */
private val CameraScrim = Color.Black.copy(alpha = 0.5f)

/** Darkens the picture towards the shutter, so the controls on it stay visible. */
private val ControlsShade = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))

private val KEPT_RECORDING_ENDS = setOf(
    VideoRecordEvent.Finalize.ERROR_NONE,
    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
    VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED
)

@Composable
private fun CameraButton(
    icon: ImageVector,
    label: String,
    size: Int = 48,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White
        )
    ) { Icon(icon, label) }
}

@Composable
private fun QualityMenu(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val current = options.getOrElse(selected) { "" }
        Button(
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$title: $current" },
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White
            )
        ) { Text(current) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            Text(
                title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
            )
            options.forEachIndexed { i, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = { expanded = false; onSelect(i) },
                    modifier = Modifier.semantics { this.selected = i == selected },
                    trailingIcon = { if (i == selected) Icon(Icons.Filled.Check, null) }
                )
            }
        }
    }
}

/**
 * A ruler of zoom values sliding under a fixed mark. Swiping towards the smaller values zooms in,
 * as the ruler follows the finger; [onSwipe] gets the distance in doublings. A tap on a labelled
 * step selects it, and a tap elsewhere goes to that value.
 */
@Composable
private fun ZoomRuler(
    factor: () -> Float,
    minFactor: Float,
    maxFactor: Float,
    stops: List<ZoomPreset>,
    onSwipe: (Float) -> Unit,
    onPick: (Float) -> Unit,
    onSelect: (ZoomPreset) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val doubling = with(density) { ZOOM_DOUBLING_DISTANCE.toPx() }
    // values grow to the right, or to the left in a mirrored layout
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val swipe by rememberUpdatedState(onSwipe)
    val pick by rememberUpdatedState(onPick)
    val select by rememberUpdatedState(onSelect)
    val shownFactor by rememberUpdatedState(factor)
    val drag = rememberDraggableState { pixels -> swipe(-direction * pixels / doubling) }

    // the steps, and the far end of the range unless a step is already labelled near it
    val labelled = stops.map { it.factor to it } +
        listOfNotNull((maxFactor to null).takeIf { stops.none { abs(log2(maxFactor / it.factor)) < 0.35f } })
    val marks by rememberUpdatedState(labelled)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = Color.White)
    val labels = labelled.map { (at, _) ->
        at to measurer.measure(stringResource(R.string.camera_zoom_value, zoomText(at)), labelStyle)
    }
    val name = stringResource(R.string.camera_zoom)
    val actions = stops.map { preset ->
        preset to stringResource(R.string.camera_zoom_description, zoomText(preset.factor))
    }
    val value = stringResource(R.string.camera_zoom_description, zoomText(factor()))

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = CircleShape, color = accent, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Text(
                stringResource(R.string.camera_zoom_value, zoomText(factor())),
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clearAndSetSemantics { },
                style = MaterialTheme.typography.labelLarge
            )
        }
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 16.dp).height(56.dp)
                .clip(CircleShape).background(CameraScrim)
                .draggable(drag, Orientation.Horizontal)
                .pointerInput(direction) {
                    detectTapGestures { at ->
                        val now = shownFactor()
                        fun x(value: Float) = size.width / 2f + direction * log2(value / now) * doubling
                        val near = marks.minByOrNull { abs(x(it.first) - at.x) }
                            ?.takeIf { abs(x(it.first) - at.x) <= 24.dp.toPx() }
                        val preset = near?.second
                        if (preset != null) select(preset)
                        else pick(near?.first ?: (now * 2f.pow(direction * (at.x - size.width / 2f) / doubling)))
                    }
                }
                .semantics {
                    contentDescription = name
                    stateDescription = value
                    // on the same even scale as the ruler
                    progressBarRangeInfo = ProgressBarRangeInfo(log2(factor()), log2(minFactor)..log2(maxFactor))
                    setProgress { pick(2f.pow(it)); true }
                    customActions = actions.map { (preset, label) ->
                        CustomAccessibilityAction(label) { select(preset); true }
                    }
                }
        ) {
            val now = factor()
            val middle = size.width / 2f
            fun x(value: Float) = middle + direction * log2(value / now) * doubling
            // fades towards both ends
            fun fade(at: Float) = (1f - ((at - middle) / middle).pow(2)).coerceIn(0f, 1f)
            fun line(at: Float, length: Float, width: Float, color: Color) = drawLine(
                color, Offset(at, 8.dp.toPx()), Offset(at, 8.dp.toPx() + length), width, StrokeCap.Round
            )
            var step = log2(minFactor)
            val end = log2(maxFactor)
            while (step <= end + 0.001f) {
                val at = x(2f.pow(step))
                if (at in 0f..size.width) {
                    line(at, 12.dp.toPx(), 1.dp.toPx(), Color.White.copy(alpha = 0.6f * fade(at)))
                }
                step += 0.1f
            }
            labels.forEach { (stop, text) ->
                val at = x(stop)
                if (at !in 0f..size.width) return@forEach
                line(at, 18.dp.toPx(), 2.dp.toPx(), Color.White.copy(alpha = fade(at)))
                drawText(text, topLeft = Offset(at - text.size.width / 2f, 32.dp.toPx()), alpha = fade(at))
            }
            line(middle, 22.dp.toPx(), 3.dp.toPx(), accent)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** A ring around a disc. For video the disc is red, and squares off while recording. */
@Composable
private fun Shutter(video: Boolean, recording: Boolean, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        when {
            recording -> R.string.camera_stop_recording
            video -> R.string.camera_start_recording
            else -> R.string.camera_take_photo
        }
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spatialFast(), label = "shutter press")
    val side by animateDpAsState(if (recording) 32.dp else 62.dp, spatialFast(), label = "shutter size")
    val corner by animateDpAsState(if (recording) 8.dp else 31.dp, spatialFast(), label = "shutter corner")
    val fill by animateColorAsState(
        if (video) MaterialTheme.colorScheme.error else Color.White, effectsDefault(), label = "shutter colour"
    )
    Box(
        Modifier.size(80.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled || busy) 1f else 0.4f }
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (busy) CircularProgressIndicator(color = Color.White)
        else Box(
            Modifier.size(side.coerceAtLeast(0.dp))
                .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(fill)
        )
    }
}

@Composable
private fun RecordingTime(seconds: Long) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError
    ) {
        Text(
            DateUtils.formatElapsedTime(seconds),
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun CameraMessage(
    text: String,
    action: String,
    onAction: () -> Unit,
    secondary: Pair<String, () -> Unit>? = null
) {
    Column(
        Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = onAction) { Text(action) }
        secondary?.let { (label, onClick) ->
            TextButton(onClick, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text(label) }
        }
    }
}

/** The frame rate in use: the chosen one if this camera has it. Null leaves it to the camera. */
private fun shownFrameRate(chosen: Int, offered: List<Int>): Int? =
    chosen.takeIf { it in offered } ?: DEFAULT_FRAME_RATE.takeIf { it in offered }

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun cameraId(info: CameraInfo): String = Camera2CameraInfo.from(info).cameraId

/** How much a lens magnifies, comparable between cameras; null if the camera does not say. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun magnification(info: CameraInfo): Float? {
    val camera = Camera2CameraInfo.from(info)
    val focal = camera.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
    val sensor = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
    if (focal == null || sensor == null || sensor.width <= 0f) return null
    return focal / sensor.width
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context.applicationContext)
        future.addListener(
            { continuation.resumeWith(runCatching { future.get() }) },
            ContextCompat.getMainExecutor(context)
        )
    }

private fun captureFile(context: Context, suffix: String): File {
    val directory = File(context.cacheDir, "share").apply { mkdirs() }
    return File(directory, "camera_${System.currentTimeMillis()}$suffix")
}

/**
 * Cameras often store a photo sideways with a note to turn it. Turns the picture itself, so that
 * its preview and every recipient show it upright. Keeps the file as it was if that fails.
 */
private fun turnUpright(file: File) {
    val turned = File(file.path + ".upright")
    try {
        val degrees = when (ExifInterface(file.path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
        )) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return
        }
        val source = BitmapFactory.decodeFile(file.path) ?: return
        val upright = android.graphics.Bitmap.createBitmap(
            source, 0, 0, source.width, source.height, Matrix().apply { setRotate(degrees) }, true
        )
        if (upright !== source) source.recycle()
        val written = turned.outputStream().use { upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
        upright.recycle()
        if (written) turned.renameTo(file)
    } catch (e: Exception) {
        Log.w(TAG, "could not turn the photo", e)
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "photo too large to turn", e)
    } finally {
        turned.delete()
    }
}

private fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? =
    this as? Activity ?: (this as? ContextWrapper)?.baseContext?.findActivity()

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}
