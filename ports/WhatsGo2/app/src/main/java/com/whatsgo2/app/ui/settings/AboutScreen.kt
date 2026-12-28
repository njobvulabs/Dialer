package com.whatsgo2.app.ui.settings

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.update.Updater
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.settings.components.TonalIcon
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.spatialSlow
import kotlinx.coroutines.launch

@Composable
internal fun AboutContent() {
    var showLicense by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        val context = LocalContext.current
        Hero(remember { Updater.currentVersion(context) })

        Spacer(Modifier.height(16.dp))
        GroupedItem(onClick = { showLicense = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(Icons.Filled.Gavel)
                Spacer(Modifier.width(14.dp))
                RowText(
                    stringResource(R.string.about_license),
                    stringResource(R.string.about_license_body),
                    Modifier.weight(1f)
                )
                Chevron()
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.about_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
    }

    if (showLicense) LicenseSheet { showLicense = false }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(version: String) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val turn = remember { Animatable(0f) }
    var target by remember { mutableFloatStateOf(0f) }
    val appName = stringResource(R.string.ui_whatsgo)
    val versionText = stringResource(R.string.about_version, version)
    val copyLabel = stringResource(R.string.about_copy_version)
    val copied = stringResource(R.string.about_version_copied)

    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = cs.primaryContainer
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val cookie = MaterialShapes.Cookie9Sided.toShape()
            Box(
                Modifier
                    .size(120.dp)
                    .clearAndSetSemantics {}
                    .clickable(interactionSource = null, indication = null) {
                        if (!reduced) {
                            target += 120f
                            scope.launch { turn.animateTo(target, spatialSlow()) }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = turn.value }
                        .background(cs.primary, cookie)
                )
                Image(
                    painterResource(R.drawable.ic_whatsgo_launcher_foreground),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(cs.onPrimary),
                    modifier = Modifier.requiredSize(160.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                appName,
                style = MaterialTheme.typography.headlineLargeEmphasized,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(appName, version)))
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.semantics { contentDescription = "$versionText. $copyLabel" },
                shape = CircleShape,
                color = cs.surface,
                contentColor = cs.onSurface
            ) {
                Text(
                    versionText,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun RowText(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Chevron() {
    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LicenseSheet(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val paragraphs = remember {
        resources.openRawResource(R.raw.license).bufferedReader().use { it.readText() }.trim().split("\n\n")
    }
    AppBottomSheet(onDismiss = onDismiss) {
        LazyColumn(
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.about_license),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.about_copyright), style = MaterialTheme.typography.labelLarge)
            }
            items(paragraphs) {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
