package com.vexora.app.data

import android.content.Context
import java.io.File

/** The sing-box core writes its own log to this file (set in the config). */
object CoreLog {
    private const val FILE_NAME = "singbox.log"

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun read(context: Context): String? =
        file(context).takeIf { it.exists() && it.length() > 0 }?.readText()?.takeLast(4000)

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
