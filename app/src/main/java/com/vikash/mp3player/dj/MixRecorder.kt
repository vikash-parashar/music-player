package com.vikash.mp3player.dj

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Records the DJ mix: what every deck plays after its tempo change, with its fader, crossfader
 * and HI/MID/BASS applied in software (the same settings the speakers get), summed and saved as
 * an .m4a in Music/Ampli DJ. Nothing is recorded from the microphone.
 *
 * Each deck feeds a [Tap] (a [TeeAudioProcessor] sink after the speed change). The tap turns the
 * audio into 44.1 kHz stereo floats and keeps it in a small ring. While recording, a thread takes
 * the same amount of time from every playing deck's ring each 20 ms, adds them up and encodes AAC.
 */
object MixRecorder {
    const val RATE = 44_100
    private const val FOLDER = "Ampli DJ"
    private const val MIME = "audio/mp4a-latm"
    private const val MAX_MS = 2 * 60 * 60 * 1000L

    @Volatile var active = false
        private set
    @Volatile private var stopAsked = false
    private var thread: Thread? = null
    private var taps: List<Tap> = emptyList()
    @Volatile var elapsedMs = 0L
        private set

    class Saved(val uri: Uri, val name: String)

    /** Starts recording [decks]; [onDone] runs on the recorder thread with the saved file (null if nothing). */
    fun start(context: Context, decks: List<DjDeck>, onDone: (Saved?) -> Unit): Boolean {
        if (active) return false
        val app = context.applicationContext
        taps = decks.map { it.tap }
        taps.forEach { it.clear() }
        stopAsked = false
        elapsedMs = 0
        active = true
        thread = Thread({
            val saved = runCatching { run(app) }.getOrNull()
            active = false
            taps.forEach { it.clear() }
            onDone(saved)
        }, "ampli-dj-rec").apply { priority = Thread.NORM_PRIORITY + 1; start() }
        return true
    }

    fun stop() { stopAsked = true }

    private fun run(context: Context): Saved? {
        val name = "Ampli DJ Mix " + SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US).format(Date()) + ".m4a"
        val target = Target.create(context, name)
        var muxer: MediaMuxer? = null
        var closeable: Closeable? = null
        val codec = MediaCodec.createEncoderByType(MIME)
        var ok = false
        try {
            val fmt = MediaFormat.createAudioFormat(MIME, RATE, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            target.openMuxer(context).let { muxer = it.first; closeable = it.second }
            val mx = muxer!!
            var track = -1
            var framesIn = 0L
            val info = MediaCodec.BufferInfo()
            val mix = FloatArray(RATE / 10 * 2)
            val part = FloatArray(mix.size)
            var last = System.nanoTime()
            var owed = 0.0
            var eosSent = false
            var done = false
            while (!done) {
                if (!eosSent) {
                    Thread.sleep(20)
                    val now = System.nanoTime()
                    owed += (now - last) / 1e9 * RATE
                    last = now
                    if (stopAsked || framesIn * 1000L / RATE >= MAX_MS) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            codec.queueInputBuffer(i, 0, 0, framesIn * 1_000_000L / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosSent = true
                        }
                    } else {
                        while (owed >= 1) {
                            val frames = minOf(owed.toInt(), mix.size / 2, 4096)
                            java.util.Arrays.fill(mix, 0, frames * 2, 0f)
                            for (t in taps) if (t.playing) {
                                t.read(part, frames)
                                for (k in 0 until frames * 2) mix[k] += part[k]
                            }
                            val i = codec.dequeueInputBuffer(10_000)
                            if (i < 0) break
                            val buf = codec.getInputBuffer(i)!!.order(ByteOrder.LITTLE_ENDIAN)
                            buf.clear()
                            val n = minOf(frames, buf.remaining() / 4)
                            for (k in 0 until n * 2) {
                                // Soft limit above 0.8 so two loud decks never crackle.
                                val x = mix[k]
                                val y = if (abs(x) <= 0.8f) x else (if (x > 0) 1f else -1f) * (0.8f + 0.2f * tanh((abs(x) - 0.8f) / 0.2f))
                                buf.putShort((y * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                            }
                            codec.queueInputBuffer(i, 0, n * 4, framesIn * 1_000_000L / RATE, 0)
                            framesIn += n
                            owed -= n
                            elapsedMs = framesIn * 1000L / RATE
                        }
                    }
                }
                // Drain whatever the encoder has ready.
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, if (eosSent) 10_000 else 0)
                    when {
                        o == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = mx.addTrack(codec.outputFormat); mx.start() }
                        o >= 0 -> {
                            val out = codec.getOutputBuffer(o)!!
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0 && track >= 0) {
                                out.position(info.offset); out.limit(info.offset + info.size)
                                mx.writeSampleData(track, out, info)
                            }
                            codec.releaseOutputBuffer(o, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { done = true; break }
                        }
                    }
                }
            }
            if (track >= 0) mx.stop()
            ok = track >= 0 && framesIn >= RATE // at least one second
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { muxer?.release() }
            runCatching { closeable?.close() }
            if (ok) target.publish(context) else target.discard(context)
        }
        return if (ok) Saved(target.uri, name) else null
    }

    // ------------------------------------------------------------------ one deck's audio

    /**
     * Sits after the deck's speed change. Turns its audio into 44.1 kHz stereo, applies the deck's
     * gain and 3-band EQ, and keeps the last two seconds for the recorder.
     */
    @OptIn(UnstableApi::class)
    class Tap(private val gain: () -> Float, private val eqDb: () -> Triple<Float, Float, Float>) : TeeAudioProcessor.AudioBufferSink {
        @Volatile var playing = false
        private val ring = FloatArray(RATE * 2 * 2)
        private var w = 0L
        private var r = 0L
        private var rate = 0
        private var ch = 2
        private var enc = C.ENCODING_PCM_16BIT
        private var phase = 0.0
        private var prevL = 0f
        private var prevR = 0f
        private val eq = Array(2) { arrayOf(Biquad(), Biquad(), Biquad()) }
        private var eqFor: Triple<Float, Float, Float>? = null

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            synchronized(this) {
                if (sampleRateHz != rate || channelCount != ch || encoding != enc) {
                    rate = sampleRateHz; ch = channelCount.coerceAtLeast(1); enc = encoding
                    phase = 0.0; eqFor = null
                    eq.forEach { b -> b.forEach { it.reset() } }
                }
            }
        }

        /** After a seek the audio waiting in the ring will never be heard: drop it. */
        fun clear() = synchronized(this) { r = w }

        override fun handleBuffer(buffer: ByteBuffer) {
            if (!MixRecorder.active || rate <= 0) return
            val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val bytes = when (enc) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_FLOAT -> 4; else -> return }
            val g = gain()
            val db = eqDb()
            synchronized(this) {
                if (db != eqFor) { eqFor = db; setEq(db) }
                val step = rate.toDouble() / RATE
                while (b.remaining() >= bytes * ch) {
                    var l = sample(b); var rr = if (ch > 1) sample(b) else l
                    for (k in 2 until ch) sample(b)
                    l = eq[0][2].run(eq[0][1].run(eq[0][0].run(l))) * g
                    rr = eq[1][2].run(eq[1][1].run(eq[1][0].run(rr))) * g
                    // Linear resample: emit output samples that fall between the previous and this input sample.
                    while (phase < 1.0) {
                        val f = phase.toFloat()
                        put(prevL + (l - prevL) * f, prevR + (rr - prevR) * f)
                        phase += step
                    }
                    phase -= 1.0
                    prevL = l; prevR = rr
                }
            }
        }

        private fun sample(b: ByteBuffer): Float = if (enc == C.ENCODING_PCM_FLOAT) b.float else b.short / 32768f

        private fun put(l: Float, rr: Float) {
            if (w - r >= ring.size / 2) r = w - ring.size / 2 + 1 // full: drop the oldest
            val i = ((w % (ring.size / 2)) * 2).toInt()
            ring[i] = l; ring[i + 1] = rr
            w++
        }

        /** Fills [out] with [frames] stereo frames (silence where the deck has nothing yet). */
        fun read(out: FloatArray, frames: Int) = synchronized(this) {
            val half = ring.size / 2
            for (k in 0 until frames) {
                if (r < w) {
                    val i = ((r % half) * 2).toInt()
                    out[k * 2] = ring[i]; out[k * 2 + 1] = ring[i + 1]
                    r++
                } else { out[k * 2] = 0f; out[k * 2 + 1] = 0f }
            }
        }

        private fun setEq(db: Triple<Float, Float, Float>) {
            val (hi, mid, low) = db
            for (c in 0..1) {
                eq[c][0].lowShelf(rate, 120.0, low.toDouble())
                eq[c][1].peak(rate, 1000.0, 0.8, mid.toDouble())
                eq[c][2].highShelf(rate, 8000.0, hi.toDouble())
            }
        }
    }

    /** RBJ cookbook biquad. */
    private class Biquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
        private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
        private var flat = true

        fun reset() { x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0 }

        fun run(x: Float): Float {
            if (flat) return x
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x.toDouble(); y2 = y1; y1 = y
            return y.toFloat()
        }

        private fun set(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
            b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0
        }

        fun peak(fs: Int, f0: Double, q: Double, db: Double) {
            flat = abs(db) < 0.05; if (flat) return
            val a = 10.0.pow(db / 40); val w0 = 2 * PI * f0 / fs; val al = sin(w0) / (2 * q)
            set(1 + al * a, -2 * cos(w0), 1 - al * a, 1 + al / a, -2 * cos(w0), 1 - al / a)
        }

        fun lowShelf(fs: Int, f0: Double, db: Double) {
            flat = abs(db) < 0.05; if (flat) return
            val a = 10.0.pow(db / 40); val w0 = 2 * PI * f0 / fs; val al = sin(w0) / 2 * sqrt(2.0); val c = cos(w0); val sa = 2 * sqrt(a) * al
            set(a * ((a + 1) - (a - 1) * c + sa), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - sa),
                (a + 1) + (a - 1) * c + sa, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sa)
        }

        fun highShelf(fs: Int, f0: Double, db: Double) {
            flat = abs(db) < 0.05; if (flat) return
            val a = 10.0.pow(db / 40); val w0 = 2 * PI * f0 / fs; val al = sin(w0) / 2 * sqrt(2.0); val c = cos(w0); val sa = 2 * sqrt(a) * al
            set(a * ((a + 1) + (a - 1) * c + sa), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - sa),
                (a + 1) - (a - 1) * c + sa, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - sa)
        }
    }

    // ------------------------------------------------------------------ where the file goes

    private sealed class Target(val uri: Uri) {
        abstract fun openMuxer(context: Context): Pair<MediaMuxer, Closeable?>
        abstract fun publish(context: Context)
        abstract fun discard(context: Context)

        /** Android 10+: a MediaStore entry that stays hidden until it is complete. */
        @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
        class Store(uri: Uri) : Target(uri) {
            override fun openMuxer(context: Context): Pair<MediaMuxer, Closeable?> {
                val pfd = requireNotNull(context.contentResolver.openFileDescriptor(uri, "rw")) { "Can't write file" }
                return MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4) to pfd
            }
            override fun publish(context: Context) {
                context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            }
            override fun discard(context: Context) { runCatching { context.contentResolver.delete(uri, null, null) } }
        }

        /** Android 9 and older: a plain file in Music/Ampli DJ (or the app's own folder), then a media scan. */
        class Plain(val file: File) : Target(Uri.fromFile(file)) {
            override fun openMuxer(context: Context): Pair<MediaMuxer, Closeable?> =
                MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4) to null
            override fun publish(context: Context) {
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("audio/mp4"), null)
            }
            override fun discard(context: Context) { file.delete() }
        }

        companion object {
            fun create(context: Context, name: String): Target {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                        put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$FOLDER")
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                    if (uri != null) return Store(uri)
                }
                @Suppress("DEPRECATION")
                val public = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FOLDER)
                val dir = public.takeIf { it.mkdirs() || it.isDirectory }?.takeIf { it.canWrite() }
                    ?: File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, FOLDER).apply { mkdirs() }
                var file = File(dir, name)
                var n = 2
                while (file.exists()) file = File(dir, name.removeSuffix(".m4a") + " ($n).m4a").also { n++ }
                return Plain(file)
            }
        }
    }
}
