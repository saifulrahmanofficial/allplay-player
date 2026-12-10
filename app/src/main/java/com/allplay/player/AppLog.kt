package com.allplay.player

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small in-app log: keeps the newest lines in memory and mirrors them to a file. */
object AppLog {
    private const val MAX_LINES = 400
    private val lines = ArrayList<String>()
    private var logFile: File? = null
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        if (logFile == null) {
            logFile = File(context.filesDir, "allplay.log")
        }
    }

    @Synchronized
    fun log(tag: String, message: String) {
        val line = "${fmt.format(Date())} [$tag] $message"
        lines.add(line)
        while (lines.size > MAX_LINES) lines.removeAt(0)
        try {
            logFile?.appendText(line + "\n")
        } catch (t: Throwable) {
            // Logging must never crash the app.
        }
    }

    @Synchronized
    fun text(): String = if (lines.isEmpty()) "(log is empty)" else lines.joinToString("\n")

    @Synchronized
    fun clear() {
        lines.clear()
        try {
            logFile?.writeText("")
        } catch (t: Throwable) {
            // ignore
        }
    }
}
