package io.github.ezn24.droidcar.audio

import android.content.Context
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Built-in real-time 16-bit stereo PCM audio enhancement suite applied before encoding
 * so every CarPlay and Android Auto head unit receives consistent studio-grade processing:
 *  - 10-band ISO graphic EQ (31 Hz to 16 kHz, -12 dB .. +12 dB)
 *  - Bass Boost (low-shelf @ 85 Hz)
 *  - Vocal Boost / Presence (peaking @ 2.4 kHz)
 *  - Amplifier / Preamp Gain (-6 dB .. +12 dB) with soft-knee tanh limiter
 *  - Surround Sound / Stereo Width (Mid/Side expansion + gentle cabin ambience crossfeed)
 *  - Balance (L/R) & Front/Rear Soundstage Depth tonal tilt
 */
object AudioEnhancer {
    val BAND_FREQS_HZ = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val BAND_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    const val EQ_MIN_DB = -12f
    const val EQ_MAX_DB = 12f
    const val PREAMP_MIN_DB = -6f
    const val PREAMP_MAX_DB = 12f

    enum class Preset(
        val id: String,
        val label: String,
        val bands: FloatArray,
        val bassBoost: Int,
        val vocalBoost: Int,
        val surround: Int,
        val preampDb: Float,
        val faderDepth: Int = 0,
    ) {
        FLAT("flat", "Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0, 0, 0, 0f),
        BASS_HEAD("bass_head", "Bass Head", floatArrayOf(7f, 6.5f, 5f, 2.5f, 0f, -0.5f, 0f, 1f, 2f, 2.5f), 70, 10, 20, 1.5f),
        VOCAL("vocal", "Vocal Clarity", floatArrayOf(-2f, -1.5f, 0f, 1f, 2.5f, 4.5f, 5.5f, 3.5f, 1.5f, 0f), 10, 80, 15, 1.0f),
        SURROUND("surround", "Surround", floatArrayOf(3f, 2.5f, 1f, -0.5f, 0f, 1f, 2f, 3.5f, 4.5f, 4f), 35, 30, 85, 1.5f),
        TRUCK_CABIN("truck", "Truck Cabin", floatArrayOf(5f, 4.5f, 2f, -1f, 0f, 2f, 3.5f, 3f, 2.5f, 2f), 50, 45, 45, 2.5f),
        ROCK("rock", "Rock", floatArrayOf(5f, 4f, 2.5f, -1f, -1.5f, 0.5f, 2.5f, 4f, 4.5f, 4f), 40, 25, 35, 1.0f),
        PODCAST("podcast", "Podcast", floatArrayOf(-4f, -3f, -1f, 1f, 3f, 4.5f, 4f, 2f, -1f, -2f), 0, 90, 0, 2.0f),
        CUSTOM("custom", "Custom", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0, 0, 0, 0f),
        ;

        companion object {
            fun fromId(id: String?): Preset = entries.firstOrNull { it.id == id } ?: FLAT
        }
    }

    data class Settings(
        val enabled: Boolean = false,
        val presetId: String = Preset.FLAT.id,
        val eqDb: List<Float> = List(BAND_FREQS_HZ.size) { 0f },
        val bassBoost: Int = 0, // 0..100
        val vocalBoost: Int = 0, // 0..100
        val preampDb: Float = 0f, // -6..+12 dB
        val surround: Int = 0, // 0..100
        val balance: Int = 0, // -100 (L) .. +100 (R)
        val faderDepth: Int = 0, // -100 (Rear warm) .. +100 (Front bright)
    )

    private const val PREFS = "audio_enhancer"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PRESET = "preset"
    private const val KEY_BASS = "bass"
    private const val KEY_VOCAL = "vocal"
    private const val KEY_PREAMP = "preamp_db"
    private const val KEY_SURROUND = "surround"
    private const val KEY_BALANCE = "balance"
    private const val KEY_FADER = "fader_depth"

    @Volatile
    var sampleRate: Int = 48_000
        set(value) {
            val sr = value.coerceIn(16_000, 96_000)
            if (field != sr) {
                field = sr
                rebuildFilters()
            }
        }

    @Volatile
    private var current = Settings()

    @Volatile
    private var activeChain: FilterChain? = null

    // Lightweight delay line for subtle surround ambience (max ~12ms @ 48kHz)
    private const val AMBIENCE_BUF_SIZE = 1024
    private val delayL = FloatArray(AMBIENCE_BUF_SIZE)
    private val delayR = FloatArray(AMBIENCE_BUF_SIZE)
    private var delayIdx = 0

    fun settings(): Settings = current

    fun isEnabled(): Boolean = current.enabled

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val bands =
            List(BAND_FREQS_HZ.size) { i ->
                p.getFloat("eq_$i", 0f).coerceIn(EQ_MIN_DB, EQ_MAX_DB)
            }
        current =
            Settings(
                enabled = p.getBoolean(KEY_ENABLED, false),
                presetId = p.getString(KEY_PRESET, Preset.FLAT.id) ?: Preset.FLAT.id,
                eqDb = bands,
                bassBoost = p.getInt(KEY_BASS, 0).coerceIn(0, 100),
                vocalBoost = p.getInt(KEY_VOCAL, 0).coerceIn(0, 100),
                preampDb = p.getFloat(KEY_PREAMP, 0f).coerceIn(PREAMP_MIN_DB, PREAMP_MAX_DB),
                surround = p.getInt(KEY_SURROUND, 0).coerceIn(0, 100),
                balance = p.getInt(KEY_BALANCE, 0).coerceIn(-100, 100),
                faderDepth = p.getInt(KEY_FADER, 0).coerceIn(-100, 100),
            )
        rebuildFilters()
    }

    fun update(
        context: Context,
        next: Settings,
    ) {
        val clamped =
            next.copy(
                eqDb = next.eqDb.take(BAND_FREQS_HZ.size).let { list ->
                    List(BAND_FREQS_HZ.size) { i -> (list.getOrElse(i) { 0f }).coerceIn(EQ_MIN_DB, EQ_MAX_DB) }
                },
                bassBoost = next.bassBoost.coerceIn(0, 100),
                vocalBoost = next.vocalBoost.coerceIn(0, 100),
                preampDb = next.preampDb.coerceIn(PREAMP_MIN_DB, PREAMP_MAX_DB),
                surround = next.surround.coerceIn(0, 100),
                balance = next.balance.coerceIn(-100, 100),
                faderDepth = next.faderDepth.coerceIn(-100, 100),
            )
        current = clamped
        val edit =
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, clamped.enabled)
                .putString(KEY_PRESET, clamped.presetId)
                .putInt(KEY_BASS, clamped.bassBoost)
                .putInt(KEY_VOCAL, clamped.vocalBoost)
                .putFloat(KEY_PREAMP, clamped.preampDb)
                .putInt(KEY_SURROUND, clamped.surround)
                .putInt(KEY_BALANCE, clamped.balance)
                .putInt(KEY_FADER, clamped.faderDepth)
        clamped.eqDb.forEachIndexed { i, db -> edit.putFloat("eq_$i", db) }
        edit.apply()
        rebuildFilters()
    }

    fun applyPreset(
        context: Context,
        preset: Preset,
    ) {
        update(
            context,
            current.copy(
                enabled = true,
                presetId = preset.id,
                eqDb = preset.bands.toList(),
                bassBoost = preset.bassBoost,
                vocalBoost = preset.vocalBoost,
                surround = preset.surround,
                preampDb = preset.preampDb,
                faderDepth = preset.faderDepth,
            ),
        )
    }

    fun resetFlat(context: Context) {
        update(context, Settings(enabled = current.enabled, presetId = Preset.FLAT.id))
    }

    /**
     * In-place stereo s16 PCM enhancement. Zero-cost passthrough when disabled.
     * Safe to invoke from the real-time capture thread.
     */
    fun process(
        pcm: ByteArray,
        offset: Int,
        length: Int,
        bigEndian: Boolean = false,
    ) {
        val cfg = current
        if (!cfg.enabled) return
        val chain = activeChain ?: return
        val frames = length / 4
        if (frames <= 0) return

        val preamp = 10.0.pow(cfg.preampDb / 20.0).toFloat()
        val bal = cfg.balance / 100f
        val gainL = preamp * (if (bal > 0f) 1f - bal * 0.85f else 1f)
        val gainR = preamp * (if (bal < 0f) 1f + bal * 0.85f else 1f)
        val width = 1f + (cfg.surround / 100f) * 0.75f
        val ambienceMix = (cfg.surround / 100f) * 0.14f
        val delaySamples = (sampleRate * 0.009f).toInt().coerceIn(64, AMBIENCE_BUF_SIZE - 2)
        val useLimiter = cfg.preampDb > 0.5f || cfg.bassBoost > 25 || cfg.vocalBoost > 35 || cfg.eqDb.any { it > 2f }

        var pos = offset
        val filters = chain.filters
        val filterCount = filters.size
        var idx = delayIdx
        for (f in 0 until frames) {
            val lLo = if (bigEndian) pos + 1 else pos
            val lHi = if (bigEndian) pos else pos + 1
            val rLo = if (bigEndian) pos + 3 else pos + 2
            val rHi = if (bigEndian) pos + 2 else pos + 3

            var l = (((pcm[lHi].toInt() shl 8) or (pcm[lLo].toInt() and 0xFF)).toShort().toFloat()) / 32768f
            var r = (((pcm[rHi].toInt() shl 8) or (pcm[rLo].toInt() and 0xFF)).toShort().toFloat()) / 32768f

            // Run biquad EQ + bass shelf + vocal presence + fader depth tilt
            for (k in 0 until filterCount) {
                val bq = filters[k]
                l = bq.processL(l)
                r = bq.processR(r)
            }

            // Mid/Side surround widening + subtle crossfeed ambience
            if (ambienceMix > 0.001f) {
                val mid = 0.5f * (l + r)
                val side = 0.5f * (l - r) * width
                val readIdx = (idx - delaySamples + AMBIENCE_BUF_SIZE) and (AMBIENCE_BUF_SIZE - 1)
                val ambL = delayR[readIdx] * ambienceMix
                val ambR = delayL[readIdx] * ambienceMix
                delayL[idx] = l
                delayR[idx] = r
                idx = (idx + 1) and (AMBIENCE_BUF_SIZE - 1)
                l = mid + side + ambL
                r = mid - side - ambR
            }

            // Amplifier preamp & L/R balance
            l *= gainL
            r *= gainR

            // Soft-knee limiter to prevent harsh digital clipping under bass/amp boost
            if (useLimiter) {
                l = if (l > 0.72f || l < -0.72f) tanh(l * 1.15f) else l
                r = if (r > 0.72f || r < -0.72f) tanh(r * 1.15f) else r
            } else {
                l = l.coerceIn(-1f, 1f)
                r = r.coerceIn(-1f, 1f)
            }

            val outL = (l * 32767f).toInt().coerceIn(-32768, 32767)
            val outR = (r * 32767f).toInt().coerceIn(-32768, 32767)
            pcm[lLo] = outL.toByte()
            pcm[lHi] = (outL shr 8).toByte()
            pcm[rLo] = outR.toByte()
            pcm[rHi] = (outR shr 8).toByte()
            pos += 4
        }
        delayIdx = idx
    }

    /** Returns combined approximate EQ gain (dB) at a given frequency index for the live curve preview. */
    fun curveDbAt(
        cfg: Settings,
        bandIndex: Int,
    ): Float {
        val base = cfg.eqDb.getOrElse(bandIndex) { 0f }
        val freq = BAND_FREQS_HZ[bandIndex]
        val bassAdd =
            when {
                freq <= 62f -> cfg.bassBoost * 0.10f
                freq <= 125f -> cfg.bassBoost * 0.06f
                freq <= 250f -> cfg.bassBoost * 0.015f
                else -> 0f
            }
        val vocalAdd =
            when {
                freq in 1000f..1000f -> cfg.vocalBoost * 0.025f
                freq in 2000f..4000f -> cfg.vocalBoost * 0.065f
                freq == 8000f -> cfg.vocalBoost * 0.015f
                else -> 0f
            }
        val faderTilt =
            when {
                freq >= 4000f -> cfg.faderDepth * 0.04f
                freq <= 125f -> -cfg.faderDepth * 0.02f
                else -> 0f
            }
        return (base + bassAdd + vocalAdd + faderTilt).coerceIn(-16f, 18f)
    }

    private fun rebuildFilters() {
        val cfg = current
        val sr = sampleRate.toDouble()
        val list = ArrayList<Biquad>(14)
        // 10-band ISO peaking EQ
        BAND_FREQS_HZ.forEachIndexed { i, freq ->
            val db = cfg.eqDb.getOrElse(i) { 0f }
            if (kotlin.math.abs(db) > 0.1f) {
                list += Biquad.peaking(sr, freq.toDouble(), q = 1.4, gainDb = db.toDouble())
            }
        }
        // Bass boost low-shelf at 85 Hz
        if (cfg.bassBoost > 0) {
            list += Biquad.lowShelf(sr, 85.0, q = 0.707, gainDb = cfg.bassBoost * 0.10)
        }
        // Vocal boost peaking at 2.4 kHz
        if (cfg.vocalBoost > 0) {
            list += Biquad.peaking(sr, 2400.0, q = 1.15, gainDb = cfg.vocalBoost * 0.07)
        }
        // Front/rear soundstage tonal depth tilt (high-shelf)
        if (cfg.faderDepth != 0) {
            list += Biquad.highShelf(sr, 3800.0, q = 0.707, gainDb = cfg.faderDepth * 0.045)
        }
        activeChain = FilterChain(list.toTypedArray())
    }

    private class FilterChain(
        val filters: Array<Biquad>,
    )

    private class Biquad(
        private val b0: Float,
        private val b1: Float,
        private val b2: Float,
        private val a1: Float,
        private val a2: Float,
    ) {
        private var z1L = 0f
        private var z2L = 0f
        private var z1R = 0f
        private var z2R = 0f

        fun processL(x: Float): Float {
            val y = b0 * x + z1L
            z1L = b1 * x - a1 * y + z2L
            z2L = b2 * x - a2 * y
            return y
        }

        fun processR(x: Float): Float {
            val y = b0 * x + z1R
            z1R = b1 * x - a1 * y + z2R
            z2R = b2 * x - a2 * y
            return y
        }

        companion object {
            fun peaking(
                sr: Double,
                freq: Double,
                q: Double,
                gainDb: Double,
            ): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * (freq.coerceIn(20.0, sr * 0.45) / sr)
                val alpha = sin(w0) / (2.0 * q)
                val cs = cos(w0)
                val a0 = 1.0 + alpha / a
                return Biquad(
                    ((1.0 + alpha * a) / a0).toFloat(),
                    ((-2.0 * cs) / a0).toFloat(),
                    ((1.0 - alpha * a) / a0).toFloat(),
                    ((-2.0 * cs) / a0).toFloat(),
                    ((1.0 - alpha / a) / a0).toFloat(),
                )
            }

            fun lowShelf(
                sr: Double,
                freq: Double,
                q: Double,
                gainDb: Double,
            ): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * (freq.coerceIn(20.0, sr * 0.45) / sr)
                val cs = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) + (a - 1.0) * cs + twoSqrtAAlpha
                return Biquad(
                    ((a * ((a + 1.0) - (a - 1.0) * cs + twoSqrtAAlpha)) / a0).toFloat(),
                    ((2.0 * a * ((a - 1.0) - (a + 1.0) * cs)) / a0).toFloat(),
                    ((a * ((a + 1.0) - (a - 1.0) * cs - twoSqrtAAlpha)) / a0).toFloat(),
                    ((-2.0 * ((a - 1.0) + (a + 1.0) * cs)) / a0).toFloat(),
                    (((a + 1.0) + (a - 1.0) * cs - twoSqrtAAlpha) / a0).toFloat(),
                )
            }

            fun highShelf(
                sr: Double,
                freq: Double,
                q: Double,
                gainDb: Double,
            ): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * (freq.coerceIn(20.0, sr * 0.45) / sr)
                val cs = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) - (a - 1.0) * cs + twoSqrtAAlpha
                return Biquad(
                    ((a * ((a + 1.0) + (a - 1.0) * cs + twoSqrtAAlpha)) / a0).toFloat(),
                    ((-2.0 * a * ((a - 1.0) + (a + 1.0) * cs)) / a0).toFloat(),
                    ((a * ((a + 1.0) + (a - 1.0) * cs - twoSqrtAAlpha)) / a0).toFloat(),
                    ((2.0 * ((a - 1.0) - (a + 1.0) * cs)) / a0).toFloat(),
                    (((a + 1.0) - (a - 1.0) * cs - twoSqrtAAlpha) / a0).toFloat(),
                )
            }
        }
    }
}
