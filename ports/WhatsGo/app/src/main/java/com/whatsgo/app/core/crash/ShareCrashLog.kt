package com.whatsgo.app.core.crash

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.whatsgo.app.R
import java.io.File

/** Opens the share sheet with a copy of the crash log; the person chooses where it goes. */
fun shareCrashLog(context: Context) {
    runCatching {
        val copy = File(context.cacheDir, "share/whatsgo-crash-log.txt").apply { parentFile?.mkdirs() }
        CrashLog.file(context).copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.whatsgo.fileprovider", copy)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.share_crash_log)))
    }.onFailure { Log.w("CrashLog", "could not share the log", it) }
}
