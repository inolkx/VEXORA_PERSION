package com.vexora.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun bytesText(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble().coerceAtLeast(0.0)
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return if (index == 0) "${value.toLong()} B" else String.format(Locale.US, "%.2f %s", value, units[index])
}

fun dateText(epochSeconds: Long): String =
    SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(epochSeconds * 1000))

fun timeText(millis: Long): String =
    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(millis))
