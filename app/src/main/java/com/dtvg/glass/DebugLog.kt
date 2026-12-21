package com.dtvg.glass

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import java.util.concurrent.Executors

/** Writes a small log file into public Download/DSH-Go so crashes can be inspected without adb. */
object DebugLog {
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "dtv-log").apply { isDaemon = true } }
    private val appRef = java.util.concurrent.atomic.AtomicReference<Context?>()

    fun appendSync(ctx: Context, msg: String) {
        // Crash path: write inline, the async executor would be killed
        // with the process before the file ever landed.
        runCatching {
            val c = ctx.applicationContext
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "dtv_crash_${System.currentTimeMillis()}.txt")
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/DSH-Go")
            }
            val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            c.contentResolver.openOutputStream(uri)?.use { it.write(msg.toByteArray()) }
        }
    }

    fun append(ctx: Context, msg: String) {
        if (appRef.get() == null) appRef.set(ctx.applicationContext)
        executor.execute {
            runCatching {
                val c = appRef.get() ?: ctx.applicationContext
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "dtv_log_${System.currentTimeMillis()}.txt")
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/DSH-Go")
                }
                val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@execute
                c.contentResolver.openOutputStream(uri)?.use { it.write(msg.toByteArray()) }
            }
        }
    }
}
