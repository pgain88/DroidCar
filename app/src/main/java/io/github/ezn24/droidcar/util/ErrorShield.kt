package io.github.ezn24.droidcar.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Anti-crash error shield: captures uncaught exceptions and recoverable failures, persists details
 * to the private developer log, and surfaces a readable in-app error dialog instead of crashing.
 */
object ErrorShield {
    private const val MAX_ENTRIES = 30
    private val nextId = AtomicLong(1L)

    data class CapturedError(
        val id: Long,
        val timestampMs: Long,
        val source: String,
        val summary: String,
        val stackTrace: String,
        val fatal: Boolean,
    ) {
        val formattedTime: String
            get() = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMs))

        fun toReportText(): String =
            "[$formattedTime] ${if (fatal) "UNCAUGHT" else "ERROR"} ($source)\n" +
                "$summary\n" +
                stackTrace
    }

    private val _history = MutableStateFlow<List<CapturedError>>(emptyList())
    val history: StateFlow<List<CapturedError>> = _history.asStateFlow()

    private val _activeError = MutableStateFlow<CapturedError?>(null)
    val activeError: StateFlow<CapturedError?> = _activeError.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun attach(context: Context) {
        appContext = context.applicationContext
    }

    /** Captures [throwable] safely without terminating the process, optionally presenting the error dialog. */
    fun capture(
        source: String,
        throwable: Throwable,
        fatal: Boolean = false,
        showDialog: Boolean = true,
    ): CapturedError {
        val summary =
            "${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}"
        val stack = Log.getStackTraceString(throwable).ifBlank { throwable.stackTraceToString() }.take(4000)
        val entry =
            CapturedError(
                id = nextId.getAndIncrement(),
                timestampMs = System.currentTimeMillis(),
                source = source,
                summary = summary,
                stackTrace = stack,
                fatal = fatal,
            )
        val updated = (listOf(entry) + _history.value).take(MAX_ENTRIES)
        _history.value = updated
        if (showDialog) _activeError.value = entry
        appContext?.let { ctx ->
            runCatching {
                DebugFileLog.append(ctx, "ERROR-SHIELD: ${entry.toReportText()}")
                DebugFileLog.flushPending()
            }
            if (fatal) {
                runCatching {
                    val snapshot = HardwareMonitor.snapshot(ctx)
                    val details =
                        buildString {
                            appendLine(entry.toReportText())
                            appendLine()
                            appendLine("--- Hardware Snapshot ---")
                            appendLine(snapshot.toSummaryLine())
                        }
                    IssueReport.writeTempReport(
                        ctx,
                        IssueReport.Kind.BUG,
                        IssueReport.Fields(
                            protocol = "CarPlay/AA",
                            car = "Runtime Error Shield",
                            logText = details,
                        ),
                    )
                }
            }
        }
        return entry
    }

    /** Convenience wrapper for guarded UI/background actions that should display an error instead of crashing. */
    inline fun <T> runGuarded(
        source: String,
        showDialog: Boolean = true,
        block: () -> T,
    ): T? =
        try {
            block()
        } catch (error: Throwable) {
            capture(source, error, fatal = false, showDialog = showDialog)
            null
        }

    fun recordMessage(
        source: String,
        message: String,
        showDialog: Boolean = false,
    ) {
        val entry =
            CapturedError(
                id = nextId.getAndIncrement(),
                timestampMs = System.currentTimeMillis(),
                source = source,
                summary = message,
                stackTrace = "",
                fatal = false,
            )
        _history.value = (listOf(entry) + _history.value).take(MAX_ENTRIES)
        if (showDialog) _activeError.value = entry
        appContext?.let { ctx ->
            runCatching { DebugFileLog.append(ctx, "ERROR-SHIELD: [$source] $message") }
        }
    }

    fun dismissActive() {
        _activeError.value = null
    }

    fun clearHistory() {
        _history.value = emptyList()
        _activeError.value = null
    }
}
