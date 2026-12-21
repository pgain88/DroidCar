package io.github.ezn24.droidcar.aa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Surface
import kotlin.math.roundToInt

/**
 * Experimental secondary display renderer for Android Auto instrument-cluster video sinks
 * (displayType != 0). Draws a clean, high-contrast gauge-cluster frame onto the encoder Surface
 * at ~15 fps using live read-only telemetry from [ClusterProbe].
 */
class ClusterVideoMirror(
    private val width: Int,
    private val height: Int,
    private val useMetric: Boolean,
    private val log: (String) -> Unit,
    private val fps: Int = 15,
) {
    @Volatile
    private var running = false
    private var worker: Thread? = null

    fun start(
        surface: Surface,
        onFrameDrawn: (Long) -> Unit,
    ) {
        stop()
        running = true
        val frameIntervalMs = (1000L / fps.coerceIn(5, 30))
        ClusterProbe.update {
            it.copy(
                clusterMirrorActive = true,
                clusterResolution = "${width}x$height@$fps",
            )
        }
        worker =
            Thread({
                var count = 0L
                val bmp = Bitmap.createBitmap(width.coerceAtLeast(320), height.coerceAtLeast(180), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                try {
                    while (running) {
                        val started = android.os.SystemClock.elapsedRealtime()
                        val snap = ClusterProbe.state.value
                        drawClusterFrame(canvas, bmp.width, bmp.height, snap, useMetric)
                        val dst =
                            runCatching { surface.lockCanvas(null) }.getOrNull()
                        if (dst != null) {
                            try {
                                dst.drawBitmap(bmp, null, RectF(0f, 0f, dst.width.toFloat(), dst.height.toFloat()), null)
                            } finally {
                                runCatching { surface.unlockCanvasAndPost(dst) }
                            }
                            count++
                            if (count == 1L || count % 15L == 0L) {
                                ClusterProbe.update { it.copy(clusterFramesSent = count) }
                                onFrameDrawn(count)
                            }
                        }
                        val spent = android.os.SystemClock.elapsedRealtime() - started
                        val sleep = (frameIntervalMs - spent).coerceAtLeast(4L)
                        Thread.sleep(sleep)
                    }
                } catch (_: InterruptedException) {
                    // Normal shutdown
                } catch (e: Exception) {
                    log("AA: cluster mirror stopped (${e.message})")
                } finally {
                    bmp.recycle()
                    ClusterProbe.update { it.copy(clusterMirrorActive = false) }
                }
            }, "aa-cluster-mirror").apply {
                isDaemon = true
                start()
            }
    }

    fun stop() {
        running = false
        worker?.interrupt()
        worker = null
        ClusterProbe.update { it.copy(clusterMirrorActive = false) }
    }

    companion object {
        /** Renders a live cluster snapshot into a Bitmap (reused for phone-side preview). */
        fun renderClusterBitmap(
            snapshot: ClusterProbe.Snapshot,
            width: Int = 800,
            height: Int = 320,
            useMetric: Boolean = false,
        ): Bitmap {
            val bmp = Bitmap.createBitmap(width.coerceAtLeast(240), height.coerceAtLeast(120), Bitmap.Config.ARGB_8888)
            drawClusterFrame(Canvas(bmp), bmp.width, bmp.height, snapshot, useMetric)
            return bmp
        }

        private fun compassLabel(deg: Double?): String {
            if (deg == null) return "—"
            val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val idx = (((deg % 360.0) + 360.0) % 360.0 / 45.0).roundToInt() % 8
            return "${dirs[idx]} ${deg.roundToInt()}°"
        }

        private fun drawClusterFrame(
            canvas: Canvas,
            w: Int,
            h: Int,
            snap: ClusterProbe.Snapshot,
            useMetric: Boolean,
        ) {
            val bg = Paint()
            bg.shader =
                LinearGradient(
                    0f,
                    0f,
                    w.toFloat(),
                    h.toFloat(),
                    Color.rgb(9, 13, 22),
                    Color.rgb(18, 25, 42),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

            val pad = h * 0.08f
            val accent = if (snap.lowFuel || snap.openDoors.isNotEmpty() || snap.hazardsOn) Color.rgb(255, 112, 67) else Color.rgb(64, 196, 255)
            val cardPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 28, 38, 58)
                }
            val borderPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (h * 0.008f).coerceAtLeast(1.5f)
                    color = Color.argb(90, 120, 170, 255)
                }
            val labelPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(160, 178, 204)
                    textSize = h * 0.075f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
            val valuePaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = h * 0.34f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
            val subPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    textSize = h * 0.09f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }

            // Left speed card
            val speedCard = RectF(pad, pad, w * 0.38f, h - pad)
            canvas.drawRoundRect(speedCard, h * 0.09f, h * 0.09f, cardPaint)
            canvas.drawRoundRect(speedCard, h * 0.09f, h * 0.09f, borderPaint)

            val speedVal = if (useMetric) snap.speedKmh else snap.speedMph
            val speedStr = speedVal?.roundToInt()?.toString() ?: "--"
            val unitStr = if (useMetric) "KM/H" else "MPH"
            canvas.drawText(unitStr, speedCard.left + pad * 0.8f, speedCard.top + h * 0.14f, labelPaint)
            canvas.drawText(speedStr, speedCard.left + pad * 0.7f, speedCard.centerY() + h * 0.13f, valuePaint)
            val gearStr = snap.gear?.take(1) ?: if (snap.parkingBrakeEngaged == true) "P" else "—"
            canvas.drawText("GEAR $gearStr", speedCard.left + pad * 0.8f, speedCard.bottom - pad * 0.55f, subPaint)

            // Center card: RPM bar + Fuel + Temp + Compass
            val midCard = RectF(w * 0.41f, pad, w * 0.74f, h - pad)
            canvas.drawRoundRect(midCard, h * 0.09f, h * 0.09f, cardPaint)
            canvas.drawRoundRect(midCard, h * 0.09f, h * 0.09f, borderPaint)

            val midX = midCard.left + pad * 0.75f
            val rpm = snap.rpm ?: 0
            val rpmFrac = (rpm / 6500f).coerceIn(0f, 1f)
            canvas.drawText("RPM ${if (snap.rpm != null) rpm else "—"}", midX, midCard.top + h * 0.16f, labelPaint)
            val rpmTrack = RectF(midX, midCard.top + h * 0.21f, midCard.right - pad * 0.75f, midCard.top + h * 0.29f)
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 60, 74, 98) }
            canvas.drawRoundRect(rpmTrack, h * 0.04f, h * 0.04f, trackPaint)
            if (rpmFrac > 0f) {
                val rpmFill = RectF(rpmTrack.left, rpmTrack.top, rpmTrack.left + rpmTrack.width() * rpmFrac, rpmTrack.bottom)
                val fillPaint =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (rpmFrac > 0.82f) Color.rgb(255, 82, 82) else Color.rgb(64, 196, 255)
                    }
                canvas.drawRoundRect(rpmFill, h * 0.04f, h * 0.04f, fillPaint)
            }

            // Fuel bar
            val fuelPct = snap.fuelPercent
            val rangeStr =
                snap.rangeKm?.let {
                    if (useMetric) "$it km" else "${(it * 0.621371).roundToInt()} mi"
                } ?: "—"
            canvas.drawText("FUEL ${fuelPct?.let { "$it%" } ?: "—"} · $rangeStr", midX, midCard.top + h * 0.48f, labelPaint)
            val fuelTrack = RectF(midX, midCard.top + h * 0.53f, midCard.right - pad * 0.75f, midCard.top + h * 0.60f)
            canvas.drawRoundRect(fuelTrack, h * 0.035f, h * 0.035f, trackPaint)
            if (fuelPct != null) {
                val fFrac = (fuelPct / 100f).coerceIn(0f, 1f)
                val fFill = RectF(fuelTrack.left, fuelTrack.top, fuelTrack.left + fuelTrack.width() * fFrac, fuelTrack.bottom)
                val fPaint =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (snap.lowFuel || fuelPct <= 15) Color.rgb(255, 112, 67) else Color.rgb(102, 187, 106)
                    }
                canvas.drawRoundRect(fFill, h * 0.035f, h * 0.035f, fPaint)
            }

            val tempStr =
                snap.outsideTempC?.let {
                    if (useMetric) "${it.roundToInt()}°C" else "${(it * 9.0 / 5.0 + 32.0).roundToInt()}°F"
                } ?: "—"
            canvas.drawText("$tempStr · ${compassLabel(snap.compassDeg)}", midX, midCard.bottom - pad * 0.55f, subPaint)

            // Right card: TPMS / Alerts / Nav status
            val rightCard = RectF(w * 0.77f, pad, w - pad, h - pad)
            canvas.drawRoundRect(rightCard, h * 0.09f, h * 0.09f, cardPaint)
            canvas.drawRoundRect(rightCard, h * 0.09f, h * 0.09f, borderPaint)
            val rx = rightCard.left + pad * 0.6f
            canvas.drawText("STATUS", rx, rightCard.top + h * 0.16f, labelPaint)

            val smallPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = h * 0.08f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
            if (snap.openDoors.isNotEmpty()) {
                smallPaint.color = Color.rgb(255, 138, 101)
                canvas.drawText("OPEN:", rx, rightCard.top + h * 0.34f, smallPaint)
                canvas.drawText(snap.openDoors.joinToString(", ").take(12), rx, rightCard.top + h * 0.45f, smallPaint)
            } else if (snap.hazardsOn) {
                smallPaint.color = Color.rgb(255, 202, 40)
                canvas.drawText("HAZARDS ON", rx, rightCard.top + h * 0.38f, smallPaint)
            } else {
                smallPaint.color = Color.rgb(129, 199, 132)
                canvas.drawText(if (snap.aaConnected) "ALL CLEAR" else "STANDBY", rx, rightCard.top + h * 0.36f, smallPaint)
            }

            if (snap.tirePressuresPsi.size >= 4) {
                val tp = snap.tirePressuresPsi.map { it.roundToInt() }
                labelPaint.textSize = h * 0.072f
                canvas.drawText("TPMS PSI", rx, rightCard.top + h * 0.62f, labelPaint)
                canvas.drawText("${tp[0]}   ${tp[1]}", rx, rightCard.top + h * 0.74f, smallPaint.apply { color = Color.WHITE })
                canvas.drawText("${tp[2]}   ${tp[3]}", rx, rightCard.top + h * 0.85f, smallPaint.apply { color = Color.WHITE })
            } else {
                val navLabel = if (snap.navStatusActive) "NAV ACTIVE" else "CLUSTER LIVE"
                canvas.drawText(navLabel, rx, rightCard.bottom - pad * 0.55f, subPaint)
            }
        }
    }
}
