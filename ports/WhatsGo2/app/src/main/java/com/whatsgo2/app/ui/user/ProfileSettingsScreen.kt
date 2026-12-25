package com.whatsgo2.app.ui.user

import androidx.compose.runtime.saveable.rememberSaveable

import com.whatsgo2.app.ui.components.LocalPhotoViewer
import com.whatsgo2.app.ui.chat.ViewerAction
import com.whatsgo2.app.ui.chat.AttachmentLibrary
import com.whatsgo2.app.ui.chat.AttachmentLibrarySheet
import com.whatsgo2.app.ui.chat.LibraryMediaKind
import androidx.compose.material.icons.filled.CameraAlt

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.di.appViewModel

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.user.components.*
import com.whatsgo2.app.ui.components.PersonPhotoContent
import com.whatsgo2.app.ui.components.PhotoViewerDialog
import com.whatsgo2.app.ui.components.ProfilePhotoEditor
import com.whatsgo2.app.ui.components.ProfilePhotoMethod
import com.whatsgo2.app.core.copyUriToCacheFile
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ProfileSettingsScreen(
    @Suppress("UNUSED_PARAMETER") onBack: () -> Unit, // back is handled by the hosting overlay
    viewModel: ProfileViewModel = appViewModel()
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val savingAvatar by viewModel.isSavingAvatar.collectAsStateWithLifecycle()
    // saved, so the dialog stays open when the phone is turned
    var editingField by rememberSaveable { mutableStateOf<String?>(null) }
    var showPhoto by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    // the picked photo, in the one editor that crops it square or freely
    var editPath by rememberSaveable { mutableStateOf<String?>(null) }
    val photoSettings = remember { com.whatsgo2.app.data.SettingsRepository(context.applicationContext) }
    var method by remember { mutableStateOf(ProfilePhotoMethod.SQUARE) }
    LaunchedEffect(Unit) {
        // the way you cropped last time is where the editor starts
        if (photoSettings.getBoolean(PHOTO_METHOD_FREE_KEY)) method = ProfilePhotoMethod.FREE
    }
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()

    // the picked photo is copied first, then cropped; nothing changes until you confirm the crop
    fun useUri(uri: android.net.Uri) {
        scope.launch {
            val path = withContext(Dispatchers.IO) { copyUriToCacheFile(context, uri, "jpg") }
            if (path != null) editPath = path
            else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_use_that_photo), Toast.LENGTH_SHORT).show()
        }
    }
    // the system picker stays one tap away, as in the chat's gallery
    val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) useUri(uri)
    }
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    val pickPhoto = { showLibrary = true }

    if (showLibrary) AttachmentLibrarySheet(
        library = AttachmentLibrary.GALLERY,
        kinds = setOf(LibraryMediaKind.PHOTO),
        selectionLimit = 1,
        onDismiss = { showLibrary = false },
        onOpenSystemPicker = {
            showLibrary = false
            systemPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onConfirm = { uris ->
            showLibrary = false
            uris.firstOrNull()?.let(::useUri)
        }
    )

    when (editingField) {
        "name" -> ProfileEditDialog(
            title = stringResource(R.string.ui_your_name), currentValue = profile.name,
            hint = stringResource(R.string.ui_enter_your_name), maxLength = 30,
            onSave = { viewModel.updateName(it) },
            onDismiss = { editingField = null }
        )
        "about" -> ProfileEditDialog(
            title = stringResource(R.string.ui_about), currentValue = profile.about,
            hint = stringResource(R.string.ui_tell_us_about_yourself), maxLength = 140,
            onSave = { viewModel.updateAbout(it) },
            onDismiss = { editingField = null }
        )
    }

    if (showPhoto && !profile.avatarUri.isNullOrBlank()) {
        val avatar = profile.avatarUri!!
        val localPath = remember(avatar) {
            android.net.Uri.parse(avatar).takeIf { it.scheme == "file" || it.scheme == null }?.path
        }
        if (localPath != null) {
            // a photo you just picked: the JPEG is already in app storage
            LocalPhotoViewer(
                path = localPath,
                title = profile.name.ifBlank { null },
                onDismiss = { showPhoto = false },
                actions = listOf(
                    ViewerAction(Icons.Filled.CameraAlt, stringResource(R.string.ui_change)) { showPhoto = false; pickPhoto() }
                )
            )
        } else {
            // the photo from your account is a server URL: download it like any contact's photo
            val ownJid = viewModel.ownJid
            PhotoViewerDialog(onDismiss = { showPhoto = false }) {
                PersonPhotoContent(ownJid, profile.name, null, onDismiss = { showPhoto = false })
            }
        }
    }

    editPath?.let { path ->
        fun close() {
            File(path).delete()
            editPath = null
        }
        ProfilePhotoEditor(
            sourcePath = path,
            confirmLabel = stringResource(R.string.ui_set_profile_photo),
            initialMethod = method,
            onMethodChange = {
                method = it
                scope.launch { photoSettings.setBoolean(PHOTO_METHOD_FREE_KEY, it == ProfilePhotoMethod.FREE) }
            },
            // a free crop keeps its own shape; a square one is the 640 pixel square as before
            onDone = { file, chosen ->
                viewModel.updateAvatar(file, wholePhoto = chosen == ProfilePhotoMethod.FREE)
                close()
            },
            onDismiss = ::close
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(16.dp))

        ProfileHero(
            avatarUri = profile.avatarUri,
            name = profile.name,
            subtitle = profile.phone,
            busy = savingAvatar,
            onAvatarClick = { if (profile.avatarUri.isNullOrBlank()) pickPhoto() else showPhoto = true },
            onChangePhotoClick = { pickPhoto() }
        )

        Spacer(Modifier.height(16.dp))
        // name and about belong together: one grouped list, rows 2dp apart
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ProfileFieldItem(
                icon = Icons.Filled.Person, label = stringResource(R.string.ui_name), value = profile.name,
                onEditClick = { editingField = "name" }, index = 0, count = 2
            )
            ProfileFieldItem(
                icon = Icons.Filled.Info, label = stringResource(R.string.ui_about),
                // a placeholder only for display: it is never what the dialog starts from or saves
                value = profile.about.ifBlank { stringResource(R.string.ui_hey_there_i_m_using_whatsgo) },
                onEditClick = { editingField = "about" }, index = 1, count = 2, maxLines = 6,
                iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }

        Spacer(Modifier.height(16.dp))
        ProfileFieldItem(
            icon = Icons.Filled.AlternateEmail, label = stringResource(R.string.ui_username),
            value = if (profile.username.isBlank()) stringResource(R.string.ui_no_username) else "@${profile.username}",
            onEditClick = {}, index = 0, count = 1, editable = false,
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            stringResource(R.string.ui_username_set_in_whatsapp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).align(Alignment.Start)
        )

        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.ui_profile_changes_are_saved_on_this),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp).align(Alignment.Start)
        )
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/** Set once the profile photo editor was last used in its free, not square, method. */
private const val PHOTO_METHOD_FREE_KEY = "profile_photo_free"
