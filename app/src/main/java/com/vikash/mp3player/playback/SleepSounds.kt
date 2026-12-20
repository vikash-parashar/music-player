package com.vikash.mp3player.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.vikash.mp3player.MainActivity
import com.vikash.mp3player.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sleep sounds mixer (Pro): rain, waves, fan and fire, all made on the phone from noise (no audio
 * files, nothing downloaded). Each layer has its own volume; a timer fades everything out. It
 * plays on its own AudioTrack, so it can run under music or alone, and a small foreground service
 * keeps it going with the screen off.
 */
object SleepSounds {
    enum class Layer(val key: String) { Rain("rain"), Waves("waves"), Fan("fan"), Fire("fire") }

    data class State(
        val playing: Boolean = false,
        val volumes: Map<Layer, Float> = mapOf(Layer.Rain to 0.6f, Layer.Waves to 0f, Layer.Fan to 0f, Layer.Fire to 0f),
        val timerMin: Int = 30,
        /** Wall-clock time the sounds stop, 0 when there is no timer. */
        val endsAt: Long = 0,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val TIMERS = listOf(15, 30, 60, 0)
    private const val PREFS = "sleep_sounds"
    private const val RATE = 44100
    private const val FADE_MS = 30_000L

    @Volatile private var thread: Thread? = null

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = _state.value.copy(
            volumes = Layer.entries.associateWith { p.getFloat(it.key, if (it == Layer.Rain) 0.6f else 0f) },
            timerMin = p.getInt("timer", 30),
        )
    }

    fun setVolume(context: Context, layer: Layer, v: Float) {
        _state.value = _state.value.copy(volumes = _state.value.volumes + (layer to v.coerceIn(0f, 1f)))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat(layer.key, v).apply()
    }

    fun setTimer(context: Context, minutes: Int) {
        val s = _state.value
        _state.value = s.copy(timerMin = minutes, endsAt = if (s.playing && minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("timer", minutes).apply()
    }

    fun start(context: Context) {
        val s = _state.value
        _state.value = s.copy(playing = true, endsAt = if (s.timerMin > 0) System.currentTimeMillis() + s.timerMin * 60_000L else 0)
        val intent = Intent(context, SleepSoundService::class.java)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
    }

    fun stop(context: Context) {
        _state.value = _state.value.copy(playing = false, endsAt = 0)
        context.stopService(Intent(context, SleepSoundService::class.java))
    }

    internal fun runLoop(onDone: () -> Unit) {
        if (thread != null) return
        thread = Thread({
            val frames = 2048
            val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(maxOf(minBuf, frames * 4 * 2))
                .build()
            val gen = Generator()
            val buf = ShortArray(frames * 2)
            val gains = FloatArray(4)
            try {
                track.play()
                while (_state.value.playing) {
                    val s = _state.value
                    Layer.entries.forEachIndexed { i, l -> gains[i] = s.volumes[l] ?: 0f }
                    var master = 1f
                    if (s.endsAt > 0) {
                        val left = s.endsAt - System.currentTimeMillis()
                        if (left <= 0) break
                        if (left < FADE_MS) master = left / FADE_MS.toFloat()
                    }
                    gen.fill(buf, frames, gains, master)
                    track.write(buf, 0, buf.size)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { track.stop() }
                track.release()
                thread = null
                _state.value = _state.value.copy(playing = false, endsAt = 0)
                onDone()
            }
        }, "ampli-sleep-sounds").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    /** Noise shapers for the four layers; stereo comes from two slightly different streams. */
    private class Generator {
        private val rnd = Random(System.nanoTime())
        // One-pole filter states per channel.
        private val rainHp = FloatArray(2); private val rainPrev = FloatArray(2)
        private val brownW = FloatArray(2); private val waveLp = FloatArray(2)
        private val fanLp = FloatArray(2); private val fireLp = FloatArray(2)
        private var t = 0.0
        private var drop = 0f; private var dropCh = 0
        private var crackle = 0f
        private val rainA = exp(-2 * PI * 1200 / RATE).toFloat()
        private val waveA = exp(-2 * PI * 500 / RATE).toFloat()
        private val fanA = exp(-2 * PI * 300 / RATE).toFloat()
        private val fireA = exp(-2 * PI * 180 / RATE).toFloat()

        fun fill(out: ShortArray, frames: Int, g: FloatArray, master: Float) {
            for (f in 0 until frames) {
                t += 1.0 / RATE
                // Waves rise and fall about every 9 s; a slower wobble keeps it from sounding looped.
                val swell = (0.55 + 0.45 * sin(2 * PI * t / 9.0) * (0.8 + 0.2 * sin(2 * PI * t / 31.0))).toFloat()
                if (g[0] > 0f && rnd.nextFloat() < 0.0009f) { drop = 0.5f + rnd.nextFloat() * 0.5f; dropCh = rnd.nextInt(2) }
                if (g[3] > 0f && rnd.nextFloat() < 0.0004f) crackle = 0.6f + rnd.nextFloat() * 0.4f
                for (c in 0..1) {
                    val w = rnd.nextFloat() * 2f - 1f
                    // Rain: bright noise (high-passed) plus soft drops.
                    rainHp[c] = rainA * (rainHp[c] + w - rainPrev[c]); rainPrev[c] = w
                    var rain = rainHp[c] * 0.35f
                    if (drop > 0.01f && c == dropCh) rain += (rnd.nextFloat() * 2f - 1f) * drop * 0.5f
                    // Brown noise is the base for waves, fan and fire.
                    brownW[c] = (brownW[c] + w * 0.02f).coerceIn(-1f, 1f) * 0.998f
                    waveLp[c] = waveA * waveLp[c] + (1 - waveA) * w
                    val waves = (waveLp[c] * 2.2f + brownW[c] * 0.6f) * swell
                    fanLp[c] = fanA * fanLp[c] + (1 - fanA) * w
                    val fan = fanLp[c] * 2.6f
                    fireLp[c] = fireA * fireLp[c] + (1 - fireA) * w
                    var fire = fireLp[c] * 2.4f + brownW[c] * 0.4f
                    if (crackle > 0.01f) fire += (rnd.nextFloat() * 2f - 1f) * crackle * 0.7f
                    val mix = (rain * g[0] + waves * g[1] + fan * g[2] + fire * g[3]) * master * 0.7f
                    out[f * 2 + c] = (mix.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                drop *= 0.996f
                crackle *= 0.993f
            }
        }
    }
}

/** Keeps the sleep sounds going with the screen off; stops itself when the sounds end. */
class SleepSoundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.sleep_sounds_title), NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 7, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 8, Intent(this, SleepSoundService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        if (intent?.action == ACTION_STOP) {
            SleepSounds.stop(this)
            return START_NOT_STICKY
        }
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ampli)
            .setContentTitle(getString(R.string.sleep_sounds_title))
            .setContentText(getString(R.string.sleep_sounds_playing))
            .setContentIntent(open)
            .addAction(0, getString(R.string.sleep_sounds_stop), stop)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID, n)
        SleepSounds.runLoop { stopSelf() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (SleepSounds.state.value.playing) SleepSounds.stop(this)
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "sleep_sounds"
        const val ID = 4207
        const val ACTION_STOP = "com.vikash.mp3player.SLEEP_SOUNDS_STOP"
    }
}
