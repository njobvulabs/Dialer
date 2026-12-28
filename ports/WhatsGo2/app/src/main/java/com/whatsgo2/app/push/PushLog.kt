package com.whatsgo2.app.push

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val LOG_FILE = "push.log"
private const val LOG_LIMIT_BYTES = 256 * 1024L
private val address = Regex("[\\w.:+-]+@[\\w.]+")

internal object PushLog {
    @Synchronized
    fun write(context: Context, message: String) {
        val line = message.replace(address, "<address>")
        Log.i(PUSH_TAG, line)
        runCatching {
            val file = File(context.getExternalFilesDir(null) ?: return, LOG_FILE)
            if (file.length() > LOG_LIMIT_BYTES) file.delete()
            val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
            file.appendText("$time $line\n")
        }
    }
}
