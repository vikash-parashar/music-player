package com.vikash.mp3player.playback

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

/**
 * Ampli Pro sound: a true 10-band equaliser (Android 9+, built on DynamicsProcessing so it does
 * not depend on how many bands the phone's own equaliser has), bass boost and 3D surround
 * (Virtualizer). A limiter stops loud boosts from clipping. Effects only run while Pro is
 * unlocked (bought, or the 24-hour trial).
 */
object ProSound {
    /** Centre frequencies of the 10 bands, in Hz. */
    val FREQUENCIES = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    const val MAX_DB = 12f
    const val MAX_STRENGTH = 1000
    const val MAX_BOOST_DB = 10f
    /** Above this volume boost Ampli shows a short hearing-safety note. */
    const val LOUD_DB = 6f

    /** Ampli Boost post-EQ bands: top edge of each band in Hz (sub bass, punch, body, presence, air). */
    private val BOOST_CUTOFFS = floatArrayOf(60f, 150f, 1500f, 5000f, 20000f)

    /** Named curves, gains in dB for each of the 10 bands. */
    enum class Preset(val gains: FloatArray) {
        Flat(FloatArray(10)),
        Bass(floatArrayOf(7f, 6f, 5f, 3f, 1f, 0f, 0f, 0f, 0f, 0f)),
        Vocal(floatArrayOf(-2f, -2f, -1f, 1f, 3f, 4f, 4f, 2f, 0f, -1f)),
        Bollywood(floatArrayOf(4f, 3f, 2f, 0f, -1f, 1f, 3f, 3f, 2f, 1f)),
        Rock(floatArrayOf(5f, 4f, 2f, -1f, -2f, -1f, 2f, 4f, 5f, 5f)),
        Classical(floatArrayOf(3f, 2f, 1f, 0f, 0f, 0f, -1f, -1f, 1f, 3f)),
    }

    data class State(
        /** False below Android 9 or when the phone refuses the effect. */
        val eqAvailable: Boolean = false,
        val bassAvailable: Boolean = false,
        val surroundAvailable: Boolean = false,
        val unlocked: Boolean = false,
        val eqEnabled: Boolean = false,
        val gains: List<Float> = List(10) { 0f },
        val bass: Int = 0,
        val surround: Int = 0,
        /** Name of the headphone curve in use (AutoEq), or null for a preset or hand-set curve. */
        val headphone: String? = null,
        /** Ampli Boost: one-tap louder, punchier sound. Balanced is free; other modes and sliders are Pro. */
        val boostOn: Boolean = false,
        val boostMode: BoostMode = BoostMode.Balanced,
        val boost: BoostLevels = BoostMode.Balanced.levels,
    ) {
        /** The boost really runs: switched on, the phone supports it, and the mode is free or Pro is unlocked. */
        val boostActive: Boolean get() = boostOn && eqAvailable && (unlocked || boostMode.free)
    }

    /** Volume in dB (0..MAX_BOOST_DB); the other three are 0..1. */
    data class BoostLevels(val volumeDb: Float, val bass: Float, val vocal: Float, val detail: Float)

    enum class BoostMode(val levels: BoostLevels, val free: Boolean = false) {
        Balanced(BoostLevels(4f, 0.4f, 0.3f, 0.3f)), // one plan (Dec 2026): every Boost mode is Pro
        BassMax(BoostLevels(5f, 1f, 0.2f, 0.3f)),
        Vocal(BoostLevels(4f, 0.2f, 1f, 0.4f)),
        Live(BoostLevels(4f, 0.6f, 0.5f, 0.7f)),
        Night(BoostLevels(2f, 0.3f, 0.7f, 0.1f)),
        Custom(BoostLevels(4f, 0.5f, 0.5f, 0.5f)),
    }

    private const val PREFS = "pro_sound"
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var appContext: Context? = null
    private var dynamics: Any? = null // DynamicsProcessing, typed loosely so older phones never load the class
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    fun attach(context: Context, audioSessionId: Int) {
        release()
        val app = context.applicationContext
        appContext = app
        val p = prefs(app)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) dynamics = runCatching { createDynamics(audioSessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, audioSessionId).takeIf { it.strengthSupported } }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId).takeIf { it.strengthSupported } }.getOrNull()
        _state.value = _state.value.copy(
            eqAvailable = dynamics != null,
            bassAvailable = bassBoost != null,
            surroundAvailable = virtualizer != null,
            eqEnabled = p.getBoolean("eq_enabled", false),
            gains = List(10) { p.getFloat("gain_$it", 0f) },
            bass = p.getInt("bass", 0),
            surround = p.getInt("surround", 0),
            headphone = p.getString("headphone", null),
            boostOn = p.getBoolean("boost_on", false),
            boostMode = BoostMode.entries.firstOrNull { it.name == p.getString("boost_mode", null) } ?: BoostMode.Balanced,
            boost = BoostLevels(
                p.getFloat("boost_vol", BoostMode.Balanced.levels.volumeDb),
                p.getFloat("boost_bass", BoostMode.Balanced.levels.bass),
                p.getFloat("boost_vocal", BoostMode.Balanced.levels.vocal),
                p.getFloat("boost_detail", BoostMode.Balanced.levels.detail),
            ),
        )
        apply()
    }

    /** Called whenever Pro access changes (purchase, refund, trial start or end). */
    fun setUnlocked(unlocked: Boolean) {
        if (_state.value.unlocked == unlocked) return
        _state.value = _state.value.copy(unlocked = unlocked)
        apply()
    }

    fun setEqEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("eq_enabled", enabled).apply()
        _state.value = _state.value.copy(eqEnabled = enabled)
        apply()
    }

    fun setGain(context: Context, band: Int, db: Float) {
        val value = db.coerceIn(-MAX_DB, MAX_DB)
        prefs(context).edit().putFloat("gain_$band", value).remove("headphone").apply()
        _state.value = _state.value.copy(gains = _state.value.gains.toMutableList().also { it[band] = value }, headphone = null)
        apply()
    }

    fun usePreset(context: Context, preset: Preset) = useCurve(context, preset.gains, null)

    /** Applies a headphone correction curve (AutoEq) and turns the equaliser on. */
    fun useHeadphone(context: Context, name: String, gains: FloatArray) {
        useCurve(context, gains, name)
        if (!_state.value.eqEnabled) setEqEnabled(context, true)
    }

    private fun useCurve(context: Context, gains: FloatArray, headphone: String?) {
        val values = List(10) { (gains.getOrNull(it) ?: 0f).coerceIn(-MAX_DB, MAX_DB) }
        val edit = prefs(context).edit()
        values.forEachIndexed { i, g -> edit.putFloat("gain_$i", g) }
        if (headphone == null) edit.remove("headphone") else edit.putString("headphone", headphone)
        edit.apply()
        _state.value = _state.value.copy(gains = values, headphone = headphone)
        apply()
    }

    fun setBass(context: Context, strength: Int) {
        val value = strength.coerceIn(0, MAX_STRENGTH)
        prefs(context).edit().putInt("bass", value).apply()
        _state.value = _state.value.copy(bass = value)
        apply()
    }

    fun setSurround(context: Context, strength: Int) {
        val value = strength.coerceIn(0, MAX_STRENGTH)
        prefs(context).edit().putInt("surround", value).apply()
        _state.value = _state.value.copy(surround = value)
        apply()
    }

    fun setBoostOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("boost_on", on).apply()
        _state.value = _state.value.copy(boostOn = on)
        apply()
    }

    /** Picks a ready-made mode; its levels replace the sliders. Custom keeps the current sliders. */
    fun setBoostMode(context: Context, mode: BoostMode) {
        val levels = if (mode == BoostMode.Custom) _state.value.boost else mode.levels
        saveBoost(context, mode, levels)
    }

    /** Moving any slider switches to Custom (a Pro mode). */
    fun setBoostLevels(context: Context, levels: BoostLevels) {
        val clean = BoostLevels(
            levels.volumeDb.coerceIn(0f, MAX_BOOST_DB), levels.bass.coerceIn(0f, 1f),
            levels.vocal.coerceIn(0f, 1f), levels.detail.coerceIn(0f, 1f),
        )
        saveBoost(context, BoostMode.Custom, clean)
    }

    private fun saveBoost(context: Context, mode: BoostMode, levels: BoostLevels) {
        prefs(context).edit()
            .putString("boost_mode", mode.name)
            .putFloat("boost_vol", levels.volumeDb).putFloat("boost_bass", levels.bass)
            .putFloat("boost_vocal", levels.vocal).putFloat("boost_detail", levels.detail)
            .apply()
        _state.value = _state.value.copy(boostMode = mode, boost = levels, boostOn = true)
        prefs(context).edit().putBoolean("boost_on", true).apply()
        apply()
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching { (dynamics as? DynamicsProcessing)?.release() }
        dynamics = null
        runCatching { bassBoost?.release() }
        bassBoost = null
        runCatching { virtualizer?.release() }
        virtualizer = null
        EqualizerController.setSuspended(false)
    }

    private fun apply() {
        val s = _state.value
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) applyDynamics(s)
        EqualizerController.setSuspended(s.unlocked && s.eqEnabled && dynamics != null)
        runCatching {
            bassBoost?.let {
                it.setStrength(s.bass.toShort())
                it.setEnabled(s.unlocked && s.bass > 0)
            }
        }
        runCatching {
            virtualizer?.let {
                it.setStrength(s.surround.toShort())
                it.setEnabled(s.unlocked && s.surround > 0)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDynamics(sessionId: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            /* channelCount = */ 2,
            /* preEqInUse = */ true, /* preEqBandCount = */ FREQUENCIES.size,
            /* mbcInUse = */ false, /* mbcBandCount = */ 0,
            /* postEqInUse = */ true, /* postEqBandCount = */ BOOST_CUTOFFS.size,
            /* limiterInUse = */ true,
        ).build()
        return DynamicsProcessing(0, sessionId, config).also { dp ->
            // Gentle limiter just under 0 dBFS so boosted bands don't distort.
            dp.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f))
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applyDynamics(s: State) {
        val dp = dynamics as? DynamicsProcessing ?: return
        runCatching {
            val eqOn = s.unlocked && s.eqEnabled
            FREQUENCIES.forEachIndexed { i, centre ->
                // Each band reaches up to halfway (geometrically) to the next centre.
                val cutoff = if (i == FREQUENCIES.lastIndex) 20000f else sqrt(centre.toFloat() * FREQUENCIES[i + 1])
                dp.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, cutoff, if (eqOn) s.gains[i] else 0f))
            }
            val b = if (s.boostActive) s.boost else BoostLevels(0f, 0f, 0f, 0f)
            // Deep bass lifts the sub and punch bands, vocal clarity the presence band (with a
            // little dip in the boomy body), instrument detail the air band.
            val boostGains = floatArrayOf(b.bass * 9f, b.bass * 5f, -b.vocal * 1.5f, b.vocal * 6f, b.detail * 6f)
            BOOST_CUTOFFS.forEachIndexed { i, cutoff ->
                dp.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, cutoff, boostGains[i]))
            }
            dp.setInputGainAllChannelsTo(b.volumeDb)
            dp.setEnabled(eqOn || s.boostActive)
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
