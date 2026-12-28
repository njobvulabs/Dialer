package com.whatsgo2.app.ui.home

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val TopBarHeight = 56.dp
internal val TopBarTitleSize = 24.sp
internal val TopBarHPadding = 16.dp

@Composable
fun SettingsCategoryTopBar(
    title: String,
    onBack: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.background
) {
    Surface(color = containerColor, tonalElevation = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(TopBarHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(com.whatsgo2.app.R.string.ui_back),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = title,
                fontSize = TopBarTitleSize,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun SimpleDestinationTopBar(
    title: String,
    containerColor: Color = MaterialTheme.colorScheme.background,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(color = containerColor, contentColor = MaterialTheme.colorScheme.onBackground, tonalElevation = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(TopBarHeight)
                .padding(horizontal = TopBarHPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = TopBarTitleSize,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            actions()
        }
    }
}

@Composable
internal fun UpdatesTopBar(
    onComposeClick: () -> Unit,
    onMenuClick: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.background
) {
    var expanded by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Surface(color = containerColor, contentColor = MaterialTheme.colorScheme.onBackground, tonalElevation = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(TopBarHeight)
                .padding(horizontal = TopBarHPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ui_updates),
                fontSize = TopBarTitleSize,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onComposeClick) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_new_status))
            }
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_more_options))
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(com.whatsgo2.app.R.string.ui_settings)) },
                        onClick = { expanded = false; onMenuClick() }
                    )
                }
            }
        }
    }
}
