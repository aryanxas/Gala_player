package com.example.diagnostics

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagLevel(val tag: String) {
    INFO("I"),
    WARN("W"),
    ERROR("E")
}

data class DiagnosticEntry(
    val id: Long,
    val timestampMs: Long,
    val level: DiagLevel,
    val source: String,
    val code: String?,
    val message: String
) {
    fun formattedTime(): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        return sdf.format(Date(timestampMs))
    }
}

/**
 * Lightweight in-memory ring buffer capturing real app errors, HTTP/SoundCloud codes,
 * and Drive OAuth/API failures so issues are never swallowed silently.
 */
object AppDiagnostics {
    private const val MAX_ENTRIES = 80
    private val lock = Any()
    private val buffer = ArrayDeque<DiagnosticEntry>(MAX_ENTRIES)
    private var nextId = 1L

    private val _entries = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticEntry>> = _entries.asStateFlow()

    fun info(source: String, message: String, code: String? = null) {
        record(DiagLevel.INFO, source, code, message)
        Log.i("Gala/$source", if (code != null) "[$code] $message" else message)
    }

    fun warn(source: String, message: String, code: String? = null) {
        record(DiagLevel.WARN, source, code, message)
        Log.w("Gala/$source", if (code != null) "[$code] $message" else message)
    }

    fun error(source: String, message: String, code: String? = null, throwable: Throwable? = null) {
        val detail = if (throwable?.message != null && !message.contains(throwable.message!!)) {
            "$message (${throwable.javaClass.simpleName}: ${throwable.message})"
        } else {
            message
        }
        record(DiagLevel.ERROR, source, code, detail)
        Log.e("Gala/$source", if (code != null) "[$code] $detail" else detail, throwable)
    }

    private fun record(level: DiagLevel, source: String, code: String?, message: String) {
        val snapshot = synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
            buffer.addLast(
                DiagnosticEntry(
                    id = nextId++,
                    timestampMs = System.currentTimeMillis(),
                    level = level,
                    source = source,
                    code = code,
                    message = message
                )
            )
            buffer.toList().asReversed()
        }
        _entries.value = snapshot
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
        _entries.value = emptyList()
    }

    fun exportAsText(): String {
        val list = _entries.value
        if (list.isEmpty()) return "No diagnostic entries recorded."
        return list.joinToString("\n") { e ->
            val codePart = if (!e.code.isNullOrBlank()) " [${e.code}]" else ""
            "${e.formattedTime()} ${e.level.tag}/${e.source}$codePart: ${e.message}"
        }
    }
}
