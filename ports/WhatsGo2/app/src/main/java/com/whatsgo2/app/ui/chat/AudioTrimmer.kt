package com.whatsgo2.app.ui.chat

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.generateWaveform

internal const val MIN_TRIM_MS = 1_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioTrimmer(
    path: String,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    positionMs: Long,
    onChange: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val bars by produceState<ByteArray?>(null, path) { value = generateWaveform(path) }
    val total = durationMs.coerceAtLeast(MIN_TRIM_MS * 2).toFloat()
    val minGap = MIN_TRIM_MS.coerceAtMost(durationMs / 2).toFloat()

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Box(Modifier.fillMaxWidth().height(88.dp)) {
                val inside = scheme.primary
                val outside = scheme.onSurfaceVariant.copy(alpha = 0.32f)
                val playhead = scheme.tertiary
                Canvas(Modifier.fillMaxWidth().height(88.dp).padding(horizontal = 10.dp)) {
                    val data = bars
                    val count = data?.size ?: 48
                    val slot = size.width / count
                    val barWidth = slot * 0.56f
                    val from = startMs / total
                    val to = endMs / total
                    for (i in 0 until count) {
                        val level = (data?.get(i)?.toInt() ?: 12).coerceIn(4, 100) / 100f
                        val h = (size.height * level).coerceAtLeast(6.dp.toPx())
                        val x = i * slot + (slot - barWidth) / 2
                        val centre = (i + 0.5f) / count
                        drawRoundRect(
                            color = if (centre in from..to) inside else outside,
                            topLeft = Offset(x, (size.height - h) / 2),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(barWidth / 2)
                        )
                    }
                    if (positionMs in startMs..endMs) {
                        val px = positionMs / total * size.width
                        drawRoundRect(
                            color = playhead,
                            topLeft = Offset(px - 1.5.dp.toPx(), 0f),
                            size = Size(3.dp.toPx(), size.height),
                            cornerRadius = CornerRadius(1.5.dp.toPx())
                        )
                    }
                }
                RangeSlider(
                    value = (startMs / total)..(endMs / total),
                    onValueChange = { range: ClosedFloatingPointRange<Float> ->
                        var s = (range.start * total).toLong()
                        var e = (range.endInclusive * total).toLong()
                        if (e - s < minGap) {
                            if (s != startMs) s = (e - minGap).toLong().coerceAtLeast(0L)
                            else e = (s + minGap).toLong().coerceAtMost(total.toLong())
                        }
                        onChange(s, e)
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                        thumbColor = scheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth().height(88.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(clock(startMs), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.audio_trim_length, clock(endMs - startMs)),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary
                )
                Text(clock(endMs), style = MaterialTheme.typography.labelLarge)
            }
            if (startMs > 0L || endMs < durationMs) {
                TextButton(onClick = { onChange(0L, durationMs) }) {
                    Text(stringResource(R.string.audio_trim_reset))
                }
            }
        }
    }
}

private fun clock(ms: Long): String = DateUtils.formatElapsedTime((ms.coerceAtLeast(0L) + 500) / 1000)
