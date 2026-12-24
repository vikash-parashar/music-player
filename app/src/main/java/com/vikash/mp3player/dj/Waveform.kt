package com.vikash.mp3player.dj

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max

/**
 * A song's loudness, [PER_SEC] values a second (0..1), for the scrolling waveform, plus a tempo
 * guess in BPM (0 when unsure) and where the first beat of that grid falls, for SYNC. Made once per song by decoding it at full speed in the background.
 */
class Waveform(val peaks: FloatArray, val bpm: Float, val firstBeatMs: Float = 0f) {
    companion object {
        const val PER_SEC = 50
        private const val MAX_SECONDS = 20 * 60
        private val cache = object : LinkedHashMap<String, Waveform>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Waveform>?) = size > 8
        }

        suspend fun of(context: Context, id: String, uri: Uri): Waveform? {
            synchronized(cache) { cache[id] }?.let { return it }
            val w = withContext(Dispatchers.Default) { runCatching { decode(context, uri) }.getOrNull() } ?: return null
            synchronized(cache) { cache[id] = w }
            return w
        }

        private suspend fun decode(context: Context, uri: Uri): Waveform? {
            val ex = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                ex.setDataSource(context, uri, null)
                val track = (0 until ex.trackCount).firstOrNull {
                    ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return null
                ex.selectTrack(track)
                val fmt = ex.getTrackFormat(track)
                val mime = fmt.getString(MediaFormat.KEY_MIME)!!
                var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                codec = MediaCodec.createDecoderByType(mime).apply { configure(fmt, null, null, 0); start() }
                val out = ArrayList<Float>(60 * PER_SEC * 5)
                var win = rate / PER_SEC
                var isFloat = false
                var acc = 0f
                var count = 0
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone && out.size < MAX_SECONDS * PER_SEC) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val i = codec.dequeueInputBuffer(5_000)
                        if (i >= 0) {
                            val buf = codec.getInputBuffer(i)!!
                            val n = ex.readSampleData(buf, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                                ex.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 5_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        win = rate / PER_SEC
                        isFloat = f.containsKey("pcm-encoding") && f.getInteger("pcm-encoding") == android.media.AudioFormat.ENCODING_PCM_FLOAT
                    } else if (o >= 0) {
                        val b = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                        b.position(info.offset); b.limit(info.offset + info.size)
                        if (isFloat) {
                            val s = b.asFloatBuffer()
                            while (s.remaining() >= ch) {
                                acc = max(acc, abs(s.get()))
                                for (k in 1 until ch) s.get()
                                if (++count >= win) { out.add(acc); acc = 0f; count = 0 }
                            }
                        } else {
                            val s = b.asShortBuffer()
                            while (s.remaining() >= ch) {
                                acc = max(acc, abs(s.get() / 32768f))
                                for (k in 1 until ch) s.get()
                                if (++count >= win) { out.add(acc); acc = 0f; count = 0 }
                            }
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
                if (out.isEmpty()) return null
                val top = out.max().coerceAtLeast(0.01f)
                val peaks = FloatArray(out.size) { (out[it] / top).coerceIn(0f, 1f) }
                val bpm = guessBpm(peaks)
                return Waveform(peaks, bpm, guessFirstBeat(peaks, bpm))
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                ex.release()
            }
        }

        /**
         * Where the beats sit: the offset (ms, within one beat) whose grid lands on the most onsets,
         * refined between the 20 ms steps with a parabola.
         */
        internal fun guessFirstBeat(p: FloatArray, bpm: Float): Float {
            if (bpm <= 0f || p.size < PER_SEC * 10) return 0f
            val period = 60f * PER_SEC / bpm
            val on = FloatArray(p.size) { if (it == 0) 0f else max(0f, p[it] - p[it - 1]) }
            val steps = period.toInt().coerceAtLeast(2)
            val score = FloatArray(steps)
            for (s in 0 until steps) {
                var sum = 0f
                var t = s.toFloat()
                while (t < on.size - 1) {
                    val i = t.toInt(); val f = t - i
                    sum += on[i] * (1 - f) + on[i + 1] * f
                    t += period
                }
                score[s] = sum
            }
            var best = 0
            for (s in 1 until steps) if (score[s] > score[best]) best = s
            val a = score[(best - 1 + steps) % steps]; val b = score[best]; val c = score[(best + 1) % steps]
            val d = a - 2 * b + c
            val shift = if (d != 0f) (0.5f * (a - c) / d).coerceIn(-0.5f, 0.5f) else 0f
            val ms = (best + shift) * 1000f / PER_SEC
            val beatMs = 60_000f / bpm
            return ((ms % beatMs) + beatMs) % beatMs
        }

        /**
         * Tempo from the rise in loudness (onsets), by autocorrelation over 70..180 BPM, using up to
         * 90 seconds from the middle of the song. Good enough for a display and the beat grid.
         */
        internal fun guessBpm(p: FloatArray): Float {
            if (p.size < PER_SEC * 10) return 0f
            val from = (p.size / 2 - 45 * PER_SEC).coerceAtLeast(1)
            val to = (from + 90 * PER_SEC).coerceAtMost(p.size)
            val on = FloatArray(to - from) { max(0f, p[from + it] - p[from + it - 1]) }
            val minLag = (60f * PER_SEC / 180f).toInt()
            val maxLag = (60f * PER_SEC / 70f).toInt()
            val score = FloatArray(maxLag + 2)
            var bestLag = 0
            for (lag in minLag - 1..maxLag + 1) {
                var s = 0f
                for (i in 0 until on.size - lag) s += on[i] * on[i + lag]
                score[lag] = s
            }
            for (lag in minLag..maxLag) if (bestLag == 0 || score[lag] > score[bestLag]) bestLag = lag
            if (bestLag == 0 || score[bestLag] <= 0f) return 0f
            // Parabola through the peak and its neighbours: a finer lag than whole 20 ms steps.
            val a = score[bestLag - 1]; val b = score[bestLag]; val c = score[bestLag + 1]
            val d = a - 2 * b + c
            val shift = if (d != 0f) (0.5f * (a - c) / d).coerceIn(-0.5f, 0.5f) else 0f
            return 60f * PER_SEC / (bestLag + shift)
        }
    }
}
