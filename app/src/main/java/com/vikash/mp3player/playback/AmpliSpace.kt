package com.vikash.mp3player.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ampli Space (Pro): 3D Wide, 8D Rotate and Concert Hall, made inside Ampli for any stereo song.
 * Settings live here; [SpaceAudioProcessor] reads them on the audio thread.
 */
object AmpliSpace {
    enum class Mode { Off, Wide, Rotate, Hall }

    data class State(
        val mode: Mode = Mode.Off,
        /** 0..1: how fast the sound circles the head in 8D (about one turn every 20 s up to every 2.5 s). */
        val speed: Float = 0.3f,
        /** 0..1: how big the room sounds (reverb amount and length). */
        val room: Float = 0.5f,
        val unlocked: Boolean = false,
        /** Karaoke: cut the singer (centre of the mix), keep the music and the bass. */
        val karaoke: Boolean = false,
    ) {
        val active: Boolean get() = unlocked && (mode != Mode.Off || karaoke)
    }

    private const val PREFS = "ampli_space"
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Read on the audio thread; replaced as a whole so it is always consistent. */
    @Volatile
    internal var live: State = State()
        private set

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        update(
            _state.value.copy(
                mode = Mode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: Mode.Off,
                speed = p.getFloat("speed", 0.3f),
                room = p.getFloat("room", 0.5f),
                karaoke = p.getBoolean("karaoke", false),
            ),
        )
    }

    fun setUnlocked(unlocked: Boolean) {
        if (_state.value.unlocked != unlocked) update(_state.value.copy(unlocked = unlocked))
    }

    fun setMode(context: Context, mode: Mode) = save(context, _state.value.copy(mode = mode))
    fun setSpeed(context: Context, speed: Float) = save(context, _state.value.copy(speed = speed.coerceIn(0f, 1f)))
    fun setRoom(context: Context, room: Float) = save(context, _state.value.copy(room = room.coerceIn(0f, 1f)))
    fun setKaraoke(context: Context, on: Boolean) = save(context, _state.value.copy(karaoke = on))

    private fun save(context: Context, s: State) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", s.mode.name).putFloat("speed", s.speed).putFloat("room", s.room)
            .putBoolean("karaoke", s.karaoke).apply()
        update(s)
    }

    private fun update(s: State) {
        _state.value = s
        live = s
    }
}

/**
 * Stereo 16-bit or float PCM in, same format out. When Ampli Space is off it copies the audio
 * through untouched, so it can stay in the chain all the time (switching needs no player rebuild).
 */
@OptIn(UnstableApi::class)
class SpaceAudioProcessor : BaseAudioProcessor() {
    private var sampleRate = 44100
    private var float = false

    // 8D rotation phase and the "behind the head" low-pass memory.
    private var phase = 0.0
    private var lpL = 0f
    private var lpR = 0f
    // Karaoke: low-passed centre, so the bass stays when the voice goes.
    private var lpK = 0f

    // Small Schroeder reverb: 4 comb filters + 2 all-pass filters per channel.
    private val combL = arrayOfNulls<FloatArray>(4)
    private val combR = arrayOfNulls<FloatArray>(4)
    private val combPos = IntArray(8)
    private val combStore = FloatArray(8)
    private val apL = arrayOfNulls<FloatArray>(2)
    private val apR = arrayOfNulls<FloatArray>(2)
    private val apPos = IntArray(4)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (inputAudioFormat.channelCount != 2 || (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT)) {
            return AudioProcessor.AudioFormat.NOT_SET // mono or unusual formats pass by untouched
        }
        sampleRate = inputAudioFormat.sampleRate
        float = enc == C.ENCODING_PCM_FLOAT
        buildReverb()
        return inputAudioFormat
    }

    private fun buildReverb() {
        val scale = sampleRate / 44100f
        val combs = intArrayOf(1116, 1188, 1277, 1356)
        val aps = intArrayOf(556, 441)
        for (i in 0 until 4) {
            combL[i] = FloatArray((combs[i] * scale).toInt().coerceAtLeast(8))
            combR[i] = FloatArray(((combs[i] + 23) * scale).toInt().coerceAtLeast(8))
        }
        for (i in 0 until 2) {
            apL[i] = FloatArray((aps[i] * scale).toInt().coerceAtLeast(8))
            apR[i] = FloatArray(((aps[i] + 23) * scale).toInt().coerceAtLeast(8))
        }
        combPos.fill(0); combStore.fill(0f); apPos.fill(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        val s = AmpliSpace.live
        if (!s.active) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        val inBuf = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerFrame = if (float) 8 else 4
        val frames = remaining / bytesPerFrame
        val rate = 0.05 + s.speed * 0.35 // turns per second
        val step = 2 * PI * rate / sampleRate
        val wet = when (s.mode) {
            AmpliSpace.Mode.Hall -> 0.25f + s.room * 0.35f
            AmpliSpace.Mode.Rotate -> s.room * 0.25f
            AmpliSpace.Mode.Off -> 0f
            else -> s.room * 0.12f
        }
        val feedback = 0.70f + s.room * 0.18f
        val kAlpha = (2 * PI * 150.0 / sampleRate).toFloat().coerceIn(0.001f, 1f)
        repeat(frames) {
            var l: Float
            var r: Float
            if (float) { l = inBuf.float; r = inBuf.float } else { l = inBuf.short / 32768f; r = inBuf.short / 32768f }
            if (s.karaoke) {
                // Voices are usually mixed dead centre (same in both ears): L - R removes them.
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f
                lpK += kAlpha * (mid - lpK)
                l = side * 1.6f + lpK
                r = -side * 1.6f + lpK
            }
            when (s.mode) {
                AmpliSpace.Mode.Wide -> {
                    val mid = (l + r) * 0.5f
                    val side = (l - r) * 0.5f * (1.4f + s.room)
                    l = mid + side; r = mid - side
                }
                AmpliSpace.Mode.Rotate -> {
                    phase += step
                    if (phase > 2 * PI) phase -= 2 * PI
                    val pan = sin(phase).toFloat() // -1 left .. 1 right
                    val behind = (-cos(phase)).toFloat().coerceAtLeast(0f) // 0 in front .. 1 behind
                    val mono = (l + r) * 0.5f
                    val gl = sqrt((1f - pan) * 0.5f)
                    val gr = sqrt((1f + pan) * 0.5f)
                    // Keep a little of the original stereo so the song never sounds thin.
                    var pl = mono * gl * 1.2f + l * 0.25f
                    var pr = mono * gr * 1.2f + r * 0.25f
                    // Sound behind the head is duller: blend in a soft low-pass.
                    val a = 0.15f
                    lpL += a * (pl - lpL); lpR += a * (pr - lpR)
                    pl = pl * (1f - behind * 0.6f) + lpL * behind * 0.6f
                    pr = pr * (1f - behind * 0.6f) + lpR * behind * 0.6f
                    l = pl; r = pr
                }
                else -> Unit
            }
            if (wet > 0f) {
                val input = (l + r) * 0.5f
                val revL = allPass(apL, 0, allPass(apL, 1, comb(combL, 0, input, feedback)))
                val revR = allPass(apR, 2, allPass(apR, 3, comb(combR, 4, input, feedback)))
                l = l * (1f - wet * 0.5f) + revL * wet
                r = r * (1f - wet * 0.5f) + revR * wet
            }
            l = l.coerceIn(-1f, 1f); r = r.coerceIn(-1f, 1f)
            if (float) { out.putFloat(l); out.putFloat(r) } else {
                out.putShort((l * 32767f).toInt().toShort()); out.putShort((r * 32767f).toInt().toShort())
            }
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    /** Sum of the 4 parallel comb filters of one channel ([base] 0 = left, 4 = right). */
    private fun comb(lines: Array<FloatArray?>, base: Int, input: Float, feedback: Float): Float {
        var sum = 0f
        for (i in 0 until 4) {
            val buf = lines[i] ?: continue
            val k = base + i
            val y = buf[combPos[k]]
            combStore[k] = y * 0.8f + combStore[k] * 0.2f // damping
            buf[combPos[k]] = input + combStore[k] * feedback
            combPos[k] = (combPos[k] + 1) % buf.size
            sum += y
        }
        return sum * 0.25f
    }

    private fun allPass(lines: Array<FloatArray?>, k: Int, input: Float): Float {
        val buf = lines[k % 2] ?: return input
        val delayed = buf[apPos[k]]
        val out = -input + delayed
        buf[apPos[k]] = input + delayed * 0.5f
        apPos[k] = (apPos[k] + 1) % buf.size
        return out
    }

    override fun onFlush() {
        phase = 0.0; lpL = 0f; lpR = 0f; lpK = 0f
        combL.forEach { it?.fill(0f) }; combR.forEach { it?.fill(0f) }
        apL.forEach { it?.fill(0f) }; apR.forEach { it?.fill(0f) }
        combStore.fill(0f)
    }
}
