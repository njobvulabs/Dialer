package com.whatsgo2.app.ui.login

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.call.ScallopShape
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast

internal enum class QrState { IDLE, LOADING, READY, EXPIRED, FAILED }

/** The square card that holds the QR code, or says why there isn't one. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrPanel(state: QrState, payload: String?) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainerLow,
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f)
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = { fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast()) },
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                label = "qr-state"
            ) { shown ->
                when (shown) {
                    QrState.IDLE -> QrMessage(Icons.Filled.QrCode2, R.string.link_qr_idle)
                    QrState.LOADING -> Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LoadingIndicator(Modifier.size(72.dp))
                        Text(stringResource(R.string.link_qr_loading), style = MaterialTheme.typography.bodyLarge)
                    }
                    QrState.READY -> if (payload != null) QrImage(payload)
                    QrState.EXPIRED -> QrMessage(Icons.Filled.Refresh, R.string.ui_code_expired)
                    QrState.FAILED -> QrMessage(Icons.Filled.WifiOff, R.string.link_qr_failed)
                }
            }
        }
    }
}

@Composable
private fun QrMessage(icon: ImageVector, text: Int) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier.size(96.dp).clip(ScallopShape(9, 0.08f)).background(cs.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(44.dp), tint = cs.onPrimaryContainer) }
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun QrImage(payload: String) {
    // black on white in every theme: scanners read it most reliably that way
    val bitmap = remember(payload) {
        val size = 512
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) {
            if (matrix.get(it % size, it / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Box(Modifier.fillMaxSize().padding(16.dp).clip(MaterialTheme.shapes.large).background(Color.White)) {
        Image(
            bitmap, stringResource(R.string.link_qr_description),
            Modifier.fillMaxSize().padding(4.dp), filterQuality = FilterQuality.None
        )
    }
}
