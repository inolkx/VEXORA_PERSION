package com.vexora.app.data

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/** The sing-box core writes its own log to this file (set in the config). */
object CoreLog {
    private const val FILE_NAME = "singbox.log"

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun read(context: Context): String? =
        file(context).takeIf { it.exists() && it.length() > 0 }?.readText()?.takeLast(4000)

    /** The last part of the log (about 150 KB), so a long log does not slow the screen down. */
    fun tail(context: Context, maxBytes: Int = 150_000): String = runCatching {
        val f = file(context)
        if (!f.exists() || f.length() == 0L) return@runCatching ""
        RandomAccessFile(f, "r").use { raf ->
            val size = raf.length()
            val start = (size - maxBytes).coerceAtLeast(0L)
            raf.seek(start)
            val bytes = ByteArray((size - start).toInt())
            raf.readFully(bytes)
            String(bytes, Charsets.UTF_8).let { if (start > 0) it.substringAfter('\n', it) else it }
        }
    }.getOrDefault("")

    /** Starts a fresh file when the log has grown too large. */
    fun trim(context: Context) {
        runCatching { file(context).takeIf { it.length() > 1_500_000L }?.delete() }
    }

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
