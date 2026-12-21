package io.github.ezn24.droidcar.launcher

import android.graphics.RectF
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap

/** Tracks icon bounds in stream coordinates so app open/close animations shrink back to the right icon. */
internal class LaunchOriginTracker {
    @Volatile
    private var pendingOrigin: Triple<String, RectF, Long>? = null

    private val desktopOrigins = ConcurrentHashMap<String, RectF>()

    fun note(
        pkg: String,
        iconRect: RectF?,
        fromDesktop: Boolean,
    ) {
        if (iconRect == null) return
        pendingOrigin = Triple(pkg, RectF(iconRect), SystemClock.uptimeMillis())
        if (fromDesktop) desktopOrigins[pkg] = RectF(iconRect) else desktopOrigins.remove(pkg)
    }

    fun take(pkg: String): RectF? {
        val origin = pendingOrigin?.takeIf { it.first == pkg && SystemClock.uptimeMillis() - it.third < ORIGIN_TTL_MS }
        pendingOrigin = null
        return origin?.second
    }

    fun desktopRect(pkg: String): RectF? = desktopOrigins[pkg]

    fun iconRadiusOf(rect: RectF?): Float = rect?.let { minOf(it.width(), it.height()) * ICON_CORNER_RATIO } ?: 0f

    private companion object {
        const val ORIGIN_TTL_MS = 3_000L
        const val ICON_CORNER_RATIO = 0.22f
    }
}
