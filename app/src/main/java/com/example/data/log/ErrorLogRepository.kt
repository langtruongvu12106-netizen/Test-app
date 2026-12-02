package com.example.data.log

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ErrorLogEntry(
    val timestampMs: Long,
    val level: String,
    val tag: String,
    val message: String
)

@Singleton
class ErrorLogRepository @Inject constructor() {

    private val lock = Any()
    private val buffer = ArrayDeque<ErrorLogEntry>(MAX_ENTRIES)
    private val _logs = MutableStateFlow<List<ErrorLogEntry>>(emptyList())
    val logs: StateFlow<List<ErrorLogEntry>> = _logs.asStateFlow()

    fun info(tag: String, message: String) {
        append("INFO", tag, message)
    }

    fun warn(tag: String, message: String) {
        append("WARN", tag, message)
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val full = if (throwable != null) {
            "$message | ${throwable::class.java.simpleName}: ${throwable.localizedMessage}"
        } else {
            message
        }
        append("ERROR", tag, full)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _logs.value = emptyList()
        }
    }

    fun exportToShareableUri(context: Context): Uri {
        val logsDir = File(context.cacheDir, "logs").apply { mkdirs() }
        val file = File(logsDir, "screentrans_diagnostics.txt")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

        val entries = synchronized(lock) { buffer.toList() }
        val content = buildString {
            appendLine("=== ScreenTrans Diagnostic Log ===")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
            appendLine("Generated: ${fmt.format(Date())}")
            appendLine("Entries: ${entries.size}")
            appendLine("----------------------------------")
            if (entries.isEmpty()) {
                appendLine("(No warnings or errors recorded in this session)")
            } else {
                entries.forEach { entry ->
                    appendLine("[${fmt.format(Date(entry.timestampMs))}] [${entry.level}] [${entry.tag}] ${entry.message}")
                }
            }
        }
        file.writeText(content)
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun append(level: String, tag: String, message: String) {
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(
                ErrorLogEntry(
                    timestampMs = System.currentTimeMillis(),
                    level = level,
                    tag = tag,
                    message = message
                )
            )
            _logs.value = buffer.toList().asReversed()
        }
    }

    companion object {
        private const val MAX_ENTRIES = 200
    }
}
