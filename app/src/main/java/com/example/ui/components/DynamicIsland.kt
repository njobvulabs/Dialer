package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.example.ui.theme.AppCornerRadius
import com.example.service.AudioEngine

/**
 * Dynamic Island MVP - Music only.
 * Shows a pill-shaped overlay at the top center when music is playing.
 * Uses the existing FloatingTopBar pattern for consistency.
 *
 * State flow:
 * - visibility: [show] (user pref, via caller) AND [AudioEngine.playing]
 * - content: [trackName] (caller-provided current track title, falls back to "Now Playing")
 *
 * User configurable via Settings > Dynamic Island
 */
@Composable
fun DynamicIsland(
    show: Boolean,
    trackName: String?,
    onToggle: () -> Unit
) {
    val playing by AudioEngine.playing
    val isVisible = show && playing
    if (!isVisible) return

    val islandHeight = 40.dp

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        FloatingTopBar(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .height(islandHeight),
            shape = AppCornerRadius.pill,
            useGlass = true,
            glassTint = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = trackName ?: "Now Playing",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    softWrap = false
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = AppIcons.PlayArrow,
                        contentDescription = null
                    )
                }
                IconButton(onClick = {}) {
                    Icon(
                        imageVector = AppIcons.KeyboardArrowDown,
                        contentDescription = null
                    )
                }
            }
        }
    }
}
