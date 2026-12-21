package io.github.ezn24.droidcar

import android.content.Context
import android.util.Log
import io.github.ezn24.droidcar.util.DebugFileLog
import io.github.ezn24.droidcar.util.LogCounters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Process-wide session log buffer with incremental UI listener delivery and file persistence. */
internal class SessionLogBuffer {
    private val lock = Any()
    private val builder = StringBuilder()
    private val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Volatile
    var listener: ((String) -> Unit)? = null

    @Volatile
    var enabled: Boolean = true

    fun append(
        context: Context?,
        message: String,
    ) {
        val clean = LogCounters.format(if (message.indexOf('\u0000') >= 0) message.replace("\u0000", "␀") else message)
        Log.i("CarPlaySender", clean)
        context?.let { DebugFileLog.append(it, clean) }
        if (!enabled) return
        val line =
            synchronized(lock) {
                val stamped = '[' + timestamp.format(Date()) + "] " + clean + '\n'
                builder.append(stamped)
                if (builder.length > MAX_BUFFER_CHARS) {
                    builder.delete(0, builder.length - KEEP_BUFFER_CHARS)
                }
                stamped
            }
        listener?.invoke(line)
    }

    fun text(): String = synchronized(lock) { builder.toString() }

    fun clear() {
        synchronized(lock) { builder.setLength(0) }
    }

    private companion object {
        const val MAX_BUFFER_CHARS = 40_000
        const val KEEP_BUFFER_CHARS = 20_000
    }
}
