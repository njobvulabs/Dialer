package com.whatsgo2.app.ui.call

import com.whatsgo2.app.R

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialFast
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal fun formatDuration(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
internal fun rememberElapsedSeconds(sinceElapsed: Long): Int {
    var seconds by remember(sinceElapsed) {
        mutableIntStateOf(if (sinceElapsed > 0) ((SystemClock.elapsedRealtime() - sinceElapsed) / 1000).toInt() else 0)
    }
    LaunchedEffect(sinceElapsed) {
        if (sinceElapsed <= 0) { seconds = 0; return@LaunchedEffect }
        while (true) {
            val elapsed = SystemClock.elapsedRealtime() - sinceElapsed
            seconds = (elapsed / 1000).toInt()
            delay(1000 - elapsed % 1000)
        }
    }
    return seconds
}

@Composable
internal fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

internal class ScallopShape(private val lobes: Int, private val amplitude: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val base = min(size.width, size.height) / 2f / (1f + amplitude)
        val steps = 240
        for (i in 0..steps) {
            val a = 2.0 * PI * i / steps
            val r = base * (1f + amplitude * cos(lobes * a).toFloat())
            val x = cx + r * cos(a).toFloat()
            val y = cy + r * sin(a).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
internal fun DigitRollText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            key(text.length - index) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(spatialFast()) { it / 2 } + fadeIn(effectsFast())) togetherWith
                                (slideOutVertically(spatialFast()) { -it / 2 } + fadeOut(effectsFast()))
                    },
                    label = "digit"
                ) { c ->
                    Text(c.toString(), style = style.copy(fontFeatureSettings = "tnum"), color = color)
                }
            }
        }
    }
}

@Composable
internal fun CallControlButton(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String = label
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when { pressed -> 12.dp; checked -> 32.dp; else -> 20.dp },
        animationSpec = spatialFast(), label = "ctl-corner"
    )
    val container by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        effectsDefault(), label = "ctl-bg"
    )
    val content by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        effectsDefault(), label = "ctl-fg"
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(corner))
                .background(container)
                .toggleable(
                    value = checked, enabled = enabled, role = Role.Switch,
                    interactionSource = src, indication = LocalIndication.current,
                    onValueChange = { onClick() }
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = content) }
        Text(
            label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
        )
    }
}

@Composable
internal fun CallPillButton(
    label: String,
    icon: ImageVector,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 72.dp
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (pressed) 22.dp else height / 2, spatialFast(), label = "pill-corner"
    )
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(container)
            .clickable(interactionSource = src, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = content)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = content)
    }
}

internal fun callPermissions(video: Boolean = false): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (video) add(Manifest.permission.CAMERA)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
}.toTypedArray()

private class PendingCall(val jid: String, val name: String, val avatar: String?, val video: Boolean)

@Composable
fun rememberCallStarter(): (jid: String, name: String, avatarPath: String?, isVideo: Boolean) -> Unit {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    var pending by remember { mutableStateOf<PendingCall?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val p = pending
        pending = null
        if (result[Manifest.permission.RECORD_AUDIO] == true && p != null) {
            CallManager.startOutgoing(context, p.jid, p.name, p.avatar, p.video)
        } else {
            Toast.makeText(context, resources.getString(R.string.ui_microphone_permission_is_needed_to_make), Toast.LENGTH_SHORT).show()
        }
    }
    return remember {
        { jid, name, avatar, video ->
            val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            if (micOk) CallManager.startOutgoing(context, jid, name, avatar, video)
            else { pending = PendingCall(jid, name, avatar, video); launcher.launch(callPermissions(video)) }
        }
    }
}