package com.whatsgo2.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Result of an off-main-thread file check. */
sealed interface FileCheck {
    data object Checking : FileCheck
    data object Missing : FileCheck
    data class Present(val path: String) : FileCheck
}

/** Checks [path] on IO, never during composition. Starts as [FileCheck.Checking]. */
@Composable
fun rememberFileCheck(path: String?): FileCheck {
    val check by produceState<FileCheck>(initialValue = if (path.isNullOrBlank()) FileCheck.Missing else FileCheck.Checking, path) {
        value = if (path.isNullOrBlank()) FileCheck.Missing else withContext(Dispatchers.IO) {
            val f = File(path)
            if (f.isFile && f.length() > 0L) FileCheck.Present(f.absolutePath) else FileCheck.Missing
        }
    }
    return check
}

/** [path] when that file exists and is non-empty, else null (also null while the check runs). */
@Composable
fun rememberExistingPath(path: String?): String? = (rememberFileCheck(path) as? FileCheck.Present)?.path
