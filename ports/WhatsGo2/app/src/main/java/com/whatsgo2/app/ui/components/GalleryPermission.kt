package com.whatsgo2.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.whatsgo2.app.R

/**
 * Runs an action that writes to the gallery. Android 9 and older ask for storage permission
 * first; the action is dropped, with a message, if it is refused.
 */
@Composable
fun rememberGalleryAccess(): ((() -> Unit) -> Unit) {
    val context = LocalContext.current
    val refused = stringResource(R.string.ui_storage_permission_needed)
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) waiting?.invoke()
        else Toast.makeText(context, refused, Toast.LENGTH_SHORT).show()
        waiting = null
    }
    return { action ->
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        ) action()
        else {
            waiting = action
            launcher.launch(permission)
        }
    }
}
