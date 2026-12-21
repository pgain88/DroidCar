package io.github.ezn24.droidcar.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import java.util.concurrent.atomic.AtomicInteger

/**
 * Live hardware, memory, thread, battery, and thermal monitoring for diagnostics,
 * OOM warning detection, and thermal FPS throttling.
 */
object HardwareMonitor {
    private val peakThreads = AtomicInteger(0)

    @Volatile
    var lastMemoryWarning: String = "None"
        private set

    data class Snapshot(
        val jvmUsedMb: Long,
        val jvmMaxMb: Long,
        val nativeUsedMb: Long,
        val sysAvailMb: Long,
        val sysTotalMb: Long,
        val lowMemory: Boolean,
        val activeThreads: Int,
        val peakThreads: Int,
        val cpuCores: Int,
        val batteryPercent: Int,
        val batteryTempC: Float,
        val thermalLabel: String,
        val thermalStatus: Int,
        val lastMemoryWarning: String,
    ) {
        val jvmPercent: Int
            get() = if (jvmMaxMb > 0) ((jvmUsedMb * 100L) / jvmMaxMb).toInt().coerceIn(0, 100) else 0

        val recommendedMaxFps: Int
            get() =
                when (thermalStatus) {
                    PowerManager.THERMAL_STATUS_CRITICAL,
                    PowerManager.THERMAL_STATUS_EMERGENCY,
                    PowerManager.THERMAL_STATUS_SHUTDOWN,
                    -> 24
                    PowerManager.THERMAL_STATUS_SEVERE -> 30
                    PowerManager.THERMAL_STATUS_MODERATE -> 45
                    else -> 60
                }

        fun toSummaryLine(): String =
            "JVM=${jvmUsedMb}/${jvmMaxMb}MB (${jvmPercent}%) Native=${nativeUsedMb}MB " +
                "SysRAM=${sysAvailMb}/${sysTotalMb}MB lowMem=$lowMemory " +
                "Threads=$activeThreads (peak=$peakThreads) Cores=$cpuCores " +
                "Bat=${batteryPercent}% ${"%.1f".format(batteryTempC)}C Thermal=$thermalLabel"
    }

    fun recordTrimMemory(
        context: Context,
        level: Int,
    ) {
        val label =
            when {
                level >= 80 -> "COMPLETE ($level)"
                level >= 60 -> "MODERATE ($level)"
                level >= 40 -> "BACKGROUND ($level)"
                level >= 20 -> "UI_HIDDEN ($level)"
                level >= 15 -> "RUNNING_CRITICAL ($level)"
                level >= 10 -> "RUNNING_LOW ($level)"
                else -> "LEVEL_$level"
            }
        lastMemoryWarning = label
        if (level >= 10 && level != 20) {
            ErrorShield.recordMessage("Memory", "System memory pressure: $label", showDialog = false)
            runCatching { DebugFileLog.append(context, "HW: trimMemory $label (${snapshot(context).toSummaryLine()})") }
        }
    }

    fun recordLowMemory(context: Context) {
        lastMemoryWarning = "LOW_MEMORY (OOM risk)"
        val snap = snapshot(context)
        ErrorShield.recordMessage("OOM-Watch", "Low system memory: ${snap.toSummaryLine()}", showDialog = false)
        runCatching { DebugFileLog.append(context, "HW: onLowMemory ${snap.toSummaryLine()}") }
    }

    fun snapshot(context: Context): Snapshot {
        val rt = Runtime.getRuntime()
        val jvmUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val jvmMaxMb = rt.maxMemory() / (1024L * 1024L)
        val nativeUsedMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        if (am != null) am.getMemoryInfo(mi)
        val sysAvailMb = mi.availMem / (1024L * 1024L)
        val sysTotalMb = mi.totalMem / (1024L * 1024L)

        val threads = Thread.activeCount()
        var peak = peakThreads.get()
        while (threads > peak && !peakThreads.compareAndSet(peak, threads)) {
            peak = peakThreads.get()
        }
        val finalPeak = maxOf(threads, peakThreads.get())

        val batteryIntent =
            runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = tempTenths / 10f

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalStatus =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
                runCatching { pm.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
            } else {
                PowerManager.THERMAL_STATUS_NONE
            }
        val thermalLabel =
            when (thermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Unknown"
            }

        return Snapshot(
            jvmUsedMb = jvmUsedMb,
            jvmMaxMb = jvmMaxMb,
            nativeUsedMb = nativeUsedMb,
            sysAvailMb = sysAvailMb,
            sysTotalMb = sysTotalMb,
            lowMemory = mi.lowMemory,
            activeThreads = threads,
            peakThreads = finalPeak,
            cpuCores = rt.availableProcessors(),
            batteryPercent = batteryPct,
            batteryTempC = batteryTempC,
            thermalLabel = thermalLabel,
            thermalStatus = thermalStatus,
            lastMemoryWarning = lastMemoryWarning,
        )
    }
}
