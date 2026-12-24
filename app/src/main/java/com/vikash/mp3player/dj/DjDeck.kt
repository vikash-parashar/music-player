package com.vikash.mp3player.dj

import android.content.Context
import android.media.audiofx.Equalizer
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.vikash.mp3player.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/** What the screen shows for one deck. */
data class DeckState(
    val song: Song? = null,
    val playing: Boolean = false,
    /** Tempo change in percent, -10..+10. */
    val tempo: Float = 0f,
    /** Channel fader 0..1. */
    val volume: Float = 0.85f,
    /** EQ in dB, -12..+12 each. */
    val hi: Float = 0f,
    val mid: Float = 0f,
    val low: Float = 0f,
    /** Hot cue points in ms (index 0..3), null = not set. */
    val cues: List<Long?> = listOf(null, null, null, null),
    val bpm: Float = 0f,
    /** SYNC on: tempo and beats follow the other deck. */
    val sync: Boolean = false,
)

/**
 * One DJ deck: its own ExoPlayer, its own 3-band EQ (Android's Equalizer on the player's audio
 * session) and a level meter fed by a tee on the decoded audio (no microphone permission needed).
 * Audio focus is off for every deck, so decks never pause each other; the engine takes focus once.
 */
@OptIn(UnstableApi::class)
class DjDeck(context: Context, val id: Char) {

    private val meter = LevelSink()

    /** Gain the speakers get right now (fader² × crossfader); read by the recorder off the main thread. */
    @Volatile private var gainNow = 0f
    @Volatile private var eqNow = Triple(0f, 0f, 0f)

    /** Feeds the mix recorder with this deck's audio after the tempo change. */
    val tap = MixRecorder.Tap(gain = { gainNow }, eqDb = { eqNow })

    val player: ExoPlayer = ExoPlayer.Builder(context, object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setAudioProcessorChain(DeckChain(TeeAudioProcessor(meter), TeeAudioProcessor(tap)))
                .build()
    })
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        .setHandleAudioBecomingNoisy(false)
        .build()

    private val _state = MutableStateFlow(DeckState())
    val state: StateFlow<DeckState> = _state.asStateFlow()

    /** Gain from the crossfader (1 for Deck C, which sits outside it). */
    var xfGain: Float = 1f
        set(value) { field = value; applyVolume() }

    private var eq: Equalizer? = null
    private var bandCentres: IntArray = IntArray(0)

    /** Latest level 0..1 for the meter. */
    val level: Float get() = meter.level

    var waveform: Waveform? = null
        private set

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                tap.playing = isPlaying
                _state.value = _state.value.copy(playing = isPlaying)
            }
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) tap.clear()
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) = attachEq(audioSessionId)
        })
        player.repeatMode = Player.REPEAT_MODE_OFF
        attachEq(player.audioSessionId)
        applyVolume()
    }

    private fun attachEq(session: Int) {
        runCatching { eq?.release() }
        eq = null
        if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return
        eq = runCatching { Equalizer(0, session).apply { enabled = true } }.getOrNull()
        eq?.let { e -> bandCentres = IntArray(e.numberOfBands.toInt()) { e.getCenterFreq(it.toShort()) / 1000 } }
        applyEq()
    }

    private fun applyEq() {
        val s = _state.value
        eqNow = Triple(s.hi, s.mid, s.low)
        val e = eq ?: return
        val range = runCatching { e.bandLevelRange }.getOrNull() ?: return
        bandCentres.forEachIndexed { i, hz ->
            val db = when {
                hz < 300 -> s.low
                hz < 2500 -> s.mid
                else -> s.hi
            }
            val mb = (db * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt())
            runCatching { e.setBandLevel(i.toShort(), mb.toShort()) }
        }
    }

    private fun applyVolume() {
        val v = _state.value.volume
        // Squared fader feels natural to the ear; the crossfader gain is equal-power already.
        player.volume = (v * v * xfGain).coerceIn(0f, 1f)
        gainNow = player.volume
    }

    fun load(song: Song, wave: Waveform?) {
        tap.clear()
        player.setMediaItem(MediaItem.fromUri(song.uri))
        player.prepare()
        waveform = wave
        _state.value = _state.value.copy(song = song, cues = listOf(null, null, null, null), bpm = wave?.bpm ?: 0f)
    }

    fun setWaveform(wave: Waveform?) {
        waveform = wave
        _state.value = _state.value.copy(bpm = wave?.bpm ?: 0f)
    }

    fun togglePlay() {
        if (_state.value.song == null) return
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.playWhenReady = !player.playWhenReady
    }

    fun play() { if (_state.value.song != null) player.playWhenReady = true }
    fun pause() { player.playWhenReady = false }

    fun cue() { player.seekTo(0) }

    /** Fader move by hand: SYNC lets go, like on a real deck. */
    fun setTempo(percent: Float) {
        _state.value = _state.value.copy(sync = false)
        bend = 0f
        applyTempo(percent)
    }

    /** Tempo set by SYNC (keeps SYNC on). */
    internal fun applyTempo(percent: Float) {
        val p = percent.coerceIn(-MAX_TEMPO, MAX_TEMPO)
        _state.value = _state.value.copy(tempo = p)
        pushSpeed()
    }

    /** Small extra speed (percent) that SYNC uses to slide the beats into line; not shown on the fader. */
    internal var bend = 0f
        set(value) {
            if (abs(value - field) < 0.05f) return
            field = value
            pushSpeed()
        }

    private var lastSpeed = 1f
    private fun pushSpeed() {
        val speed = 1f + (_state.value.tempo + bend) / 100f
        if (abs(speed - lastSpeed) < 0.0004f) return
        lastSpeed = speed
        player.playbackParameters = PlaybackParameters(speed)
    }

    internal fun setSync(on: Boolean) {
        _state.value = _state.value.copy(sync = on)
        if (!on) bend = 0f
    }

    /** Playing speed right now, 1 = normal. */
    val speed: Float get() = lastSpeed

    fun setVolume(v: Float) {
        _state.value = _state.value.copy(volume = v.coerceIn(0f, 1f))
        applyVolume()
    }

    fun setEq(hi: Float = _state.value.hi, mid: Float = _state.value.mid, low: Float = _state.value.low) {
        _state.value = _state.value.copy(hi = hi.coerceIn(-12f, 12f), mid = mid.coerceIn(-12f, 12f), low = low.coerceIn(-12f, 12f))
        applyEq()
    }

    /** First tap stores the point, next taps jump to it (and start playing). */
    fun hotCue(i: Int) {
        val cues = _state.value.cues
        val at = cues[i]
        if (at == null) {
            _state.value = _state.value.copy(cues = cues.toMutableList().also { it[i] = player.currentPosition })
        } else {
            player.seekTo(at)
            play()
        }
    }

    fun clearCue(i: Int) {
        _state.value = _state.value.copy(cues = _state.value.cues.toMutableList().also { it[i] = null })
    }

    /** Jog wheel: move the song by [deltaMs] (negative = back). */
    fun nudge(deltaMs: Long) {
        if (_state.value.song == null) return
        val d = player.duration.takeIf { it > 0 } ?: return
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, d))
    }

    val positionMs: Long get() = player.currentPosition
    val durationMs: Long get() = player.duration.takeIf { it > 0 } ?: (_state.value.song?.durationMs ?: 0L)

    fun release() {
        runCatching { eq?.release() }
        player.release()
    }

    /**
     * The usual chain (silence skip, then speed change) with our meter before it and the record
     * tap after it, so the recording has the tempo the listener hears.
     */
    private class DeckChain(pre: AudioProcessor, post: AudioProcessor) : AudioProcessorChain {
        private val silence = SilenceSkippingAudioProcessor()
        private val sonic = SonicAudioProcessor()
        private val all = arrayOf<AudioProcessor>(pre, silence, sonic, post)
        override fun getAudioProcessors(): Array<AudioProcessor> = all
        override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
            sonic.setSpeed(playbackParameters.speed)
            sonic.setPitch(playbackParameters.pitch)
            return playbackParameters
        }
        override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
            silence.setEnabled(skipSilenceEnabled)
            return skipSilenceEnabled
        }
        override fun getMediaDuration(playoutDuration: Long): Long =
            if (sonic.isActive) sonic.getMediaDuration(playoutDuration) else playoutDuration
        override fun getSkippedOutputFrameCount(): Long = silence.skippedFrames
    }

    companion object { const val MAX_TEMPO = 10f }

    /** RMS of the decoded audio, smoothed, for the LED meter. */
    private class LevelSink : TeeAudioProcessor.AudioBufferSink {
        @Volatile var level = 0f
        @Volatile private var encoding = C.ENCODING_PCM_16BIT
        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) { this.encoding = encoding }
        override fun handleBuffer(buffer: ByteBuffer) {
            val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            var peak = 0f
            var n = 0
            when (encoding) {
                C.ENCODING_PCM_16BIT -> while (b.remaining() >= 2 && n < 4096) { peak = max(peak, abs(b.short / 32768f)); n++ }
                C.ENCODING_PCM_FLOAT -> while (b.remaining() >= 4 && n < 4096) { peak = max(peak, abs(b.float)); n++ }
                else -> return
            }
            level = max(peak, level * 0.85f)
        }
    }
}
