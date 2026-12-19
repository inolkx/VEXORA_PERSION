package com.vexora.app.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A few lines per connect attempt, so the last line before a crash is visible in Settings. */
object TraceLog {
    private const val FILE_NAME = "trace.txt"

    fun reset(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).writeText("") }
    }

    fun log(context: Context, message: String) {
        runCatching {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            File(context.filesDir, FILE_NAME).appendText("$time $message\n")
        }
    }

    fun read(context: Context): String? =
        File(context.filesDir, FILE_NAME).takeIf { it.exists() && it.length() > 0 }?.readText()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
