package com.whatsgo2.app.ui.settings

import com.whatsgo2.app.core.crash.shareCrashLog
import com.whatsgo2.app.core.crash.CrashLog
import androidx.compose.material.icons.filled.BugReport
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.whatsgo2.app.R
import com.whatsgo2.app.core.update.Updater
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.settings.components.TonalIcon
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import com.whatsgo2.app.ui.theme.spatialSlow
import java.text.NumberFormat
import kotlinx.coroutines.launch

/** A project link button. [note] marks one that isn't available yet. */
private class Link(
    val label: String,
    val description: String,
    val icon: ImageVector,
    val url: String,
    val note: String? = null
)

private class PersonLink(@StringRes val title: Int, val subtitle: String?, val icon: ImageVector, val url: String)

private class SupportAction(
    val icon: ImageVector,
    @StringRes val title: Int,
    val subtitle: String,
    val onClick: () -> Unit
)

/** Opens a web link, and tells the user when nothing on the phone can open it. */
@Composable
internal fun rememberLinkOpener(): (String) -> Unit {
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.about_no_browser)
    return { url ->
        // A new task, so the other app stays in front instead of living inside WhatsGo2's task.
        fun view(uri: Uri) = try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
        val web = Uri.parse(url)
        // t.me links go straight to Telegram; the browser is only for phones without it.
        val telegram = web.takeIf { it.host == "t.me" }?.pathSegments?.singleOrNull()
            ?.let { Uri.parse("tg://resolve?domain=${Uri.encode(it)}") }
        if ((telegram == null || !view(telegram)) && !view(web)) {
            Toast.makeText(context, noBrowser, Toast.LENGTH_SHORT).show()
        }
    }
}

/** About: app identity hero, project links, sponsor, people and licence. */
@Composable
internal fun AboutContent() {
    val open = rememberLinkOpener()
    // The count is a bonus: offline or on an API error the button just reads "Star".
    val stars by produceState<Int?>(null) {
        if (AboutInfo.STAR_URL.isNotBlank()) value = Updater.fetchStarCount(AboutInfo.STAR_API_URL)
    }
    var showSupport by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    var openLogin by rememberSaveable { mutableStateOf<String?>(null) }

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

        LinkRow(stars, open)

        if (AboutInfo.UPI_ID.isNotBlank() || AboutInfo.SPONSOR_URL.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { showSupport = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.about_support))
            }
        }

        Spacer(Modifier.height(24.dp))
        SettingsSectionLabel(stringResource(R.string.about_creator), Modifier.semantics { heading() })
        PersonRow(AboutInfo.creator, lead = true, onClick = { openLogin = AboutInfo.creator.github })

        Spacer(Modifier.height(16.dp))
        SettingsSectionLabel(stringResource(R.string.about_collaborators), Modifier.semantics { heading() })
        val others = AboutInfo.collaborators
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            others.forEachIndexed { i, person ->
                PersonRow(person, index = i, count = others.size, onClick = { openLogin = person.github })
            }
        }

        if (remember { CrashLog.file(context).exists() }) {
            Spacer(Modifier.height(16.dp))
            GroupedItem(onClick = { shareCrashLog(context) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TonalIcon(Icons.Filled.BugReport)
                    Spacer(Modifier.width(14.dp))
                    RowText(
                        stringResource(R.string.share_crash_log),
                        stringResource(R.string.share_crash_log_body),
                        Modifier.weight(1f)
                    )
                }
            }
        }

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
    if (showSupport) SupportSheet { showSupport = false }
    (listOf(AboutInfo.creator) + AboutInfo.collaborators).firstOrNull { it.github == openLogin }?.let {
        PersonSheet(it, open) { openLogin = null }
    }
}

/** The screen's one expressive moment: the app icon on a cookie shape that spins when tapped. */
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
                    // Decoration only, so screen readers skip it.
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
                // The launcher foreground keeps wide safe-zone margins, so it is drawn oversized.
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
                        // Android 13+ shows its own copy confirmation.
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

/** Website, Telegram and GitHub stars as one connected button group instead of three rows. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LinkRow(stars: Int?, open: (String) -> Unit) {
    val starCount = stars?.let {
        pluralStringResource(R.plurals.about_stars, it, NumberFormat.getIntegerInstance().format(it))
    }
    val context = LocalContext.current
    val website = stringResource(R.string.about_website)
    val soon = stringResource(R.string.about_coming_soon)
    val websiteSoon = stringResource(R.string.about_website_soon)
    val websiteReady = AboutInfo.WEBSITE_URL.isNotBlank()
    val links = listOf(
        Link(
            website, if (websiteReady) website else websiteSoon,
            Icons.Filled.Language, AboutInfo.WEBSITE_URL,
            note = soon.takeUnless { websiteReady }
        ),
        Link(
            stringResource(R.string.about_telegram), stringResource(R.string.about_telegram),
            Icons.AutoMirrored.Filled.Send, AboutInfo.SUPPORT_CHAT_URL
        ),
        Link(
            starCount ?: stringResource(R.string.about_star),
            starCount?.let { stringResource(R.string.about_star_on_github, it) }
                ?: stringResource(R.string.about_star_on_github_no_count),
            Icons.Filled.Star, AboutInfo.STAR_URL
        )
    ).filter { it.url.isNotBlank() || it.note != null }
    if (links.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    val full = 28.dp
    val tight = 6.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        links.forEachIndexed { i, link ->
            FilledTonalButton(
                onClick = {
                    if (link.note == null) open(link.url)
                    else Toast.makeText(context, link.description, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 88.dp)
                    .semantics { contentDescription = link.description },
                shapes = ButtonDefaults.shapes(
                    shape = RoundedCornerShape(
                        topStart = if (i == 0) full else tight, bottomStart = if (i == 0) full else tight,
                        topEnd = if (i == links.lastIndex) full else tight,
                        bottomEnd = if (i == links.lastIndex) full else tight
                    ),
                    pressedShape = RoundedCornerShape(20.dp)
                ),
                contentPadding = PaddingValues(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(link.icon, null, Modifier.size(24.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(link.label, maxLines = 1)
                    link.note?.let { Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(person: Contributor, onClick: () -> Unit, lead: Boolean = false, index: Int = 0, count: Int = 1) {
    GroupedItem(index = index, count = count, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(person, lead, 48.dp)
            Spacer(Modifier.width(14.dp))
            RowText(person.name, stringResource(person.role), Modifier.weight(1f))
            Icon(Icons.Filled.KeyboardArrowUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** GitHub photo in the person's shape. The initial shows while loading and when offline. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Avatar(person: Contributor, lead: Boolean, size: Dp) {
    val cs = MaterialTheme.colorScheme
    val shape = (if (lead) MaterialShapes.Sunny else MaterialShapes.Clover4Leaf).toShape()
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(if (lead) cs.tertiaryContainer else cs.secondaryContainer)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        Text(
            person.name.take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = if (lead) cs.onTertiaryContainer else cs.onSecondaryContainer
        )
        AsyncImage(
            model = person.avatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Menu that slides up from the bottom with a person's profile and links. */
@Composable
private fun PersonSheet(person: Contributor, open: (String) -> Unit, onDismiss: () -> Unit) {
    val bio by produceState<String?>(null, person.github) { value = Updater.fetchBio(person.github) }
    val links = listOf(
        PersonLink(R.string.about_github, "@${person.github}", Icons.Filled.Code, person.githubUrl),
        PersonLink(R.string.about_instagram, null, Icons.Filled.PhotoCamera, person.instagram),
        PersonLink(R.string.about_telegram, null, Icons.AutoMirrored.Filled.Send, person.telegram),
        PersonLink(R.string.about_linkedin, null, Icons.Filled.Work, person.linkedin)
    ).filter { it.url.isNotBlank() }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Avatar(person, lead = person == AboutInfo.creator, size = 96.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                person.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(person.role),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            bio?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                links.forEachIndexed { i, link ->
                    GroupedItem(index = i, count = links.size, onClick = { open(link.url) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalIcon(link.icon)
                            Spacer(Modifier.width(14.dp))
                            val title = stringResource(link.title)
                            if (link.subtitle == null) {
                                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            } else RowText(title, link.subtitle, Modifier.weight(1f))
                            Chevron()
                        }
                    }
                }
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

/** The licence ships in the app, so it opens offline. */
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

/** Ways to support the project. Money goes straight to the developer; the app only opens or copies. */
@Composable
internal fun SupportSheet(onDismiss: () -> Unit) {
    val open = rememberLinkOpener()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val noUpiApp = stringResource(R.string.about_no_upi_app)
    val copied = stringResource(R.string.about_upi_copied)
    val actions = buildList {
        if (AboutInfo.UPI_ID.isNotBlank()) {
            add(SupportAction(Icons.Filled.Payments, R.string.about_upi_pay, stringResource(R.string.about_upi_pay_body)) {
                val uri = Uri.parse("upi://pay?pa=adithyanr@kotakbank&pn=ADITHYAN%20R")
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, noUpiApp, Toast.LENGTH_SHORT).show()
                }
            })
            add(SupportAction(Icons.Filled.ContentCopy, R.string.about_upi_copy, AboutInfo.UPI_ID) {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("UPI ID", AboutInfo.UPI_ID)))
                    // Android 13+ shows its own copy confirmation.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }
                }
            })
        }
        if (AboutInfo.SPONSOR_URL.isNotBlank()) {
            add(SupportAction(Icons.Filled.Favorite, R.string.about_sponsor, stringResource(R.string.about_sponsor_body)) {
                open(AboutInfo.SPONSOR_URL)
            })
        }
    }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                stringResource(R.string.about_support),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 8.dp, bottom = 14.dp).semantics { heading() }
            )
            actions.forEachIndexed { i, action ->
                GroupedItem(index = i, count = actions.size, onClick = action.onClick) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TonalIcon(action.icon)
                        Spacer(Modifier.width(14.dp))
                        RowText(stringResource(action.title), action.subtitle, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
