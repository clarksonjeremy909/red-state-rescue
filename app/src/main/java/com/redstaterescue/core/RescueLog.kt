package com.redstaterescue.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel { INFO, OK, WARN, ERR }

data class LogLine(val level: LogLevel, val text: String, val ts: Long = System.currentTimeMillis())

/** Shared, observable operation log shown in the UI's log pane. */
class RescueLog {
    private val _lines = MutableStateFlow<List<LogLine>>(emptyList())
    val lines: StateFlow<List<LogLine>> = _lines

    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    private fun add(level: LogLevel, text: String) {
        _lines.value = _lines.value + LogLine(level, text)
    }

    fun i(text: String) = add(LogLevel.INFO, text)
    fun ok(text: String) = add(LogLevel.OK, text)
    fun w(text: String) = add(LogLevel.WARN, text)
    fun e(text: String) = add(LogLevel.ERR, text)

    fun clear() { _lines.value = emptyList() }

    fun render(line: LogLine): String = "${fmt.format(Date(line.ts))}  ${line.text}"
}
