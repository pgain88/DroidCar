package io.github.ezn24.droidcar.shizuku

import android.view.KeyEvent
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Watches hardware volume key presses via `getevent -ql` inside the Shizuku shell process
 * so the user can wake the phone from under the dim cover.
 */
internal class ShellWakeKeyWatcher(
    private val fileLog: (String) -> Unit,
) {
    private val lock = Any()
    private var process: Process? = null
    private val keys = LinkedBlockingQueue<Int>()

    @Volatile
    private var hookAdded = false

    fun awaitKey(timeoutMs: Int): Int {
        if (!ensureReader()) return -1
        return keys.poll(timeoutMs.toLong(), TimeUnit.MILLISECONDS) ?: 0
    }

    fun stop() {
        val current =
            synchronized(lock) {
                process.also { process = null }
            } ?: return
        runCatching { current.destroy() }
        keys.clear()
        fileLog("WAKEKEY: reader stopped")
    }

    private fun ensureReader(): Boolean {
        synchronized(lock) {
            if (process?.isAlive == true) return true
            val started =
                runCatching { ProcessBuilder("getevent", "-ql").redirectErrorStream(true).start() }
                    .onFailure { fileLog("WAKEKEY: getevent failed to start: $it") }
                    .getOrNull() ?: return false
            process = started
            keys.clear()
            if (!hookAdded) {
                hookAdded = true
                Runtime.getRuntime().addShutdownHook(Thread { runCatching { process?.destroy() } })
            }
            Thread({
                runCatching {
                    started.inputStream.bufferedReader().forEachLine { line ->
                        wakeKeyCodeOf(line)?.let { keys.offer(it) }
                    }
                }
            }, "wake-key-reader").apply { isDaemon = true }.start()
            fileLog("WAKEKEY: reader started")
            return true
        }
    }

    internal fun wakeKeyCodeOf(line: String): Int? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 4 || parts[1] != "EV_KEY" || parts[3] != "DOWN") return null
        return when (parts[2]) {
            "KEY_VOLUMEUP" -> KeyEvent.KEYCODE_VOLUME_UP
            "KEY_VOLUMEDOWN" -> KeyEvent.KEYCODE_VOLUME_DOWN
            else -> null
        }
    }
}
