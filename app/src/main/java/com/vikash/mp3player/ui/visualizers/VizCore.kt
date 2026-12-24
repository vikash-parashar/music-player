package com.vikash.mp3player.ui.visualizers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.vikash.mp3player.playback.VisualizerTap
import kotlin.math.min
import kotlin.math.pow

const val TAU = (Math.PI * 2).toFloat()

/** Ampli palette for the visualisers: plum night, rose, amber and lilac. */
object VizColors {
    const val BG = 0xFF0F0C13.toInt()
    const val ROSE = 0xFFF0457A.toInt()
    const val AMBER = 0xFFFFB36B.toInt()
    const val LILAC = 0xFF9C8CFF.toInt()
    const val MINT = 0xFF6EE7B7.toInt()
    const val ICE = 0xFFC8DCFF.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
}

fun rgba(c: Int, a: Float): Int = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or (c and 0xFFFFFF)

fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * k).toInt()
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/** Lilac -> rose -> amber, the shared colour ramp (0..1). */
fun pal(t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    return if (k < 0.5f) mix(VizColors.LILAC, VizColors.ROSE, k * 2) else mix(VizColors.ROSE, VizColors.AMBER, (k - 0.5f) * 2)
}

private val rng = java.util.Random()
fun rnd(a: Float, b: Float) = a + rng.nextFloat() * (b - a)
fun rnd() = rng.nextFloat()

/**
 * What the visualisers read each frame: the 48 log bands from [VisualizerTap], the raw wave,
 * bass/mid/high energy and a beat pulse. Updated once per drawn frame.
 */
class Audio {
    val bands = FloatArray(VisualizerTap.BARS)
    var wave = FloatArray(VisualizerTap.WAVE)
    var bass = 0f; var mid = 0f; var high = 0f; var level = 0f
    var beat = false; var pulse = 0f
    private var prevBass = 0f
    private var bassAvg = 0f
    private var lastBeat = 0L

    fun update(levels: FloatArray, w: FloatArray, playing: Boolean, nowMs: Long) {
        val n = bands.size
        for (i in 0 until n) {
            val raw = if (playing && i < levels.size) levels[i] else 0f
            // Same shaping as the approved preview: quieter lows lifted less, highs a little more.
            val v = min(1f, raw.pow(1.6f) * (1f + i / n.toFloat() * 0.6f))
            bands[i] = bands[i] * 0.35f + v * 0.65f
        }
        wave = if (playing) w else FloatArray(w.size)
        bass = avg(0, 8); mid = avg(8, 28); high = avg(28, n); level = avg(0, n)
        bassAvg = bassAvg * 0.93f + bass * 0.07f
        beat = false
        if (bass > bassAvg * 1.25f && bass - prevBass > 0.04f && bass > 0.25f && nowMs - lastBeat > 240) {
            beat = true; lastBeat = nowMs; pulse = 1f
        }
        prevBass = bass
        pulse *= 0.9f
    }

    private fun avg(a: Int, b: Int): Float { var s = 0f; for (i in a until b) s += bands[i]; return s / (b - a) }

    /** Band at x in 0..1, smoothly between bars. */
    fun band(x: Float): Float {
        val p = x.coerceIn(0f, 1f) * (bands.size - 1)
        val i = p.toInt(); val f = p - i
        return bands[i] * (1 - f) + bands[min(bands.size - 1, i + 1)] * f
    }
}

/** Drawing helpers shared by every visualiser, so each one stays short. */
class G {
    lateinit var c: Canvas
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val path = Path()
    private val rect = RectF()
    private val addMode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    /** Lite mode: no soft glows, fewer particles. */
    var lite = false

    /** Colours add up like light (for glows and particles). */
    fun additive(on: Boolean) {
        val x = if (on) addMode else null
        fill.xfermode = x; stroke.xfermode = x; bmpPaint.xfermode = x
    }

    fun bg(w: Float, h: Float, color: Int = VizColors.BG) { additive(false); fill.shader = null; fill.color = color; c.drawRect(0f, 0f, w, h, fill) }

    fun dot(x: Float, y: Float, r: Float, color: Int) { fill.shader = null; fill.color = color; c.drawCircle(x, y, r, fill) }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, width: Float) {
        stroke.shader = null; stroke.color = color; stroke.strokeWidth = width; c.drawLine(x0, y0, x1, y1, stroke)
    }

    fun strokePath(color: Int, width: Float) { stroke.shader = null; stroke.color = color; stroke.strokeWidth = width; c.drawPath(path, stroke) }
    fun fillPath(color: Int) { fill.shader = null; fill.color = color; c.drawPath(path, fill) }

    // Soft round glows come from one small pre-drawn white gradient per colour, so no shader is
    // created per frame.
    private val glowCache = HashMap<Int, Bitmap>()
    private fun glowBitmap(color: Int): Bitmap = glowCache.getOrPut(color and 0xFFFFFF) {
        val s = 64
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(s / 2f, s / 2f, s / 2f, intArrayOf(rgba(color, 1f), rgba(color, 0.35f), rgba(color, 0f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawCircle(s / 2f, s / 2f, s / 2f, p)
        b
    }

    fun glow(x: Float, y: Float, r: Float, color: Int, alpha: Float) {
        if (r <= 0.5f || alpha <= 0.01f) return
        if (lite) { dot(x, y, r * 0.35f, rgba(color, alpha * 0.5f)); return }
        bmpPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        rect.set(x - r, y - r, x + r, y + r)
        c.drawBitmap(glowBitmap(color), null, rect, bmpPaint)
    }

    fun bitmap(b: Bitmap, l: Float, t: Float, r: Float, btm: Float) { bmpPaint.alpha = 255; rect.set(l, t, r, btm); c.drawBitmap(b, null, rect, bmpPaint) }

    fun roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float, color: Int) {
        fill.shader = null; fill.color = color; rect.set(l, t, r, b); c.drawRoundRect(rect, rad, rad, fill)
    }

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, color: Int, width: Float) {
        stroke.shader = null; stroke.color = color; stroke.strokeWidth = width; rect.set(cx - rx, cy - ry, cx + rx, cy + ry); c.drawOval(rect, stroke)
    }

    fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        fill.shader = null; fill.color = color; rect.set(cx - rx, cy - ry, cx + rx, cy + ry); c.drawOval(rect, fill)
    }

    fun arc(cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float, color: Int, width: Float) {
        stroke.shader = null; stroke.color = color; stroke.strokeWidth = width; rect.set(cx - r, cy - r, cx + r, cy + r); c.drawArc(rect, startDeg, sweepDeg, false, stroke)
    }

    fun wedge(cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float) { rect.set(cx - r, cy - r, cx + r, cy + r); c.drawArc(rect, startDeg, sweepDeg, true, fill) }
}

/** One visualiser. Keeps its own particles; a fresh instance is made each time it is picked. */
abstract class Viz {
    /** Called about 30 times a second with the screen size in pixels and seconds since start. */
    abstract fun draw(g: G, w: Float, h: Float, t: Float, a: Audio)
}

/** Random star field shared by the space visualisers (positions 0..1). */
class Stars(n: Int) {
    val x = FloatArray(n) { rnd() }
    val y = FloatArray(n) { rnd() }
    val p = FloatArray(n) { rnd() }
    fun draw(g: G, w: Float, h: Float, t: Float, base: Float, twinkle: Float, size: Float = 1.3f) {
        for (i in x.indices) {
            val a = base + twinkle * kotlin.math.abs(kotlin.math.sin(t * 1.2f + p[i] * 9f))
            g.fill.color = rgba(VizColors.WHITE, a)
            g.c.drawRect(x[i] * w, y[i] * h, x[i] * w + size, y[i] * h + size, g.fill)
        }
    }
}
