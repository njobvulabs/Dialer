package com.example.ui.components

import androidx.compose.foundation.layout.*;
import androidx.compose.material3.*;
import androidx.compose.runtime.*;
import androidx.compose.ui.Alignment;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.text.*;
import androidx.compose.ui.unit.*;
import com.example.ui.components.FloatingTopBar;
import com.example.ui.theme.AppCornerRadius;
import com.example.service.AudioEngine;

/**
 * Dynamic Island MVP - Music only.
 * Shows a pill-shaped overlay at the top center when music is playing.
 * Uses the existing FloatingTopBar pattern for consistency.
 *
 * State flow:
 * - isPlaying: AudioEngine.playing (boolean)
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

    // Show when user enables and music is playing
    val isVisible by remember {
        if (show && playing) mutableStateOf(true)
        else mutableStateOf(false)
    }

    // MVP: fixed 40dp height
    val islandHeight = 40.dp

    FloatingTopBar(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(islandHeight),
        shape = AppCornerRadius.pill,
        useGlass = true,
        glassTint = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = trackName ?: "Now Playing",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                softWrap = false
            )

            Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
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