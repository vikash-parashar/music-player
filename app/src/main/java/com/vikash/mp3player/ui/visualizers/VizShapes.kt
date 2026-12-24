package com.vikash.mp3player.ui.visualizers

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import com.vikash.mp3player.playback.VisualizerTap
import com.vikash.mp3player.ui.visualizers.VizColors.AMBER
import com.vikash.mp3player.ui.visualizers.VizColors.BG
import com.vikash.mp3player.ui.visualizers.VizColors.LILAC
import com.vikash.mp3player.ui.visualizers.VizColors.ROSE
import com.vikash.mp3player.ui.visualizers.VizColors.WHITE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Shape, light and retro visualisers. Each one is a direct port of the approved browser preview.

/** Liquid Blob: three coloured liquid drops that change shape with the sound. */
class LiquidBlob : Viz() {
    private val cols = intArrayOf(ROSE, LILAC, AMBER)
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h)
        g.additive(true)
        for (j in 0 until 3) {
            val off = j / 3f; val ph = j * 2f
            g.path.reset()
            for (i in 0..72) {
                val an = i / 72f * TAU
                val k = sin(an * 2 + ph) * 0.5f + 0.5f
                val v = a.band(k * 0.6f + off * 0.4f)
                val r = m * (0.2f + v * 0.17f) + sin(an * 3 + t * (1 + j * 0.4f) + ph) * m * 0.02f
                val x = cx + cos(an + t * 0.2f * (j - 1)) * r; val y = cy + sin(an + t * 0.2f * (j - 1)) * r
                if (i == 0) g.path.moveTo(x, y) else g.path.lineTo(x, y)
            }
            g.path.close()
            g.fill.shader = RadialGradient(cx, cy, m * 0.4f, rgba(cols[j], 0.55f), rgba(cols[j], 0.12f), Shader.TileMode.CLAMP)
            g.c.drawPath(g.path, g.fill)
            g.fill.shader = null
        }
        g.additive(false)
    }
}

/** Oscilloscope: the real sound wave with a soft glow. */
class Oscilloscope : Viz() {
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val mid = h / 2
        for (i in 1 until 6) g.line(0f, h * i / 6, w, h * i / 6, rgba(WHITE, 0.05f), 1f)
        val n = a.wave.size
        g.path.reset()
        for (i in 0 until n) { val x = i / (n - 1f) * w; val y = mid + a.wave[i] * h * 0.42f; if (i == 0) g.path.moveTo(x, y) else g.path.lineTo(x, y) }
        if (!g.lite) g.strokePath(rgba(ROSE, 0.18f), 7f)
        g.strokePath(ROSE, 2.2f)
    }
}

/** Fountain: sparks shoot up from the bottom, a big burst on each beat. */
class Fountain : Viz() {
    private class P(var x: Float, var y: Float, val vx: Float, var vy: Float, val col: Int, var life: Float)
    private val ps = ArrayList<P>()
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cap = if (g.lite) 250 else 500
        val em = (a.level * 10).toInt() + if (a.beat) 40 else 0
        for (i in 0 until em) {
            if (ps.size >= cap) break
            val k = rnd()
            ps.add(P(w / 2 + rnd(-w * 0.04f, w * 0.04f), h * 0.95f, rnd(-1f, 1f) * w * 0.006f, -(h * 0.012f + a.band(k) * h * 0.022f) * rnd(0.7f, 1.1f), pal(k), 1f))
        }
        g.additive(true)
        val it = ps.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx; p.y += p.vy; p.vy += h * 0.00045f; p.life -= 0.012f
            if (p.life <= 0 || p.y > h) { it.remove(); continue }
            g.dot(p.x, p.y, 1.2f + p.life * 2.2f, rgba(p.col, p.life))
        }
        g.glow(w / 2, h * 0.97f, w * 0.12f * (0.6f + a.bass), ROSE, 0.5f)
        g.additive(false)
    }
}

/** Tunnel: a hexagon tunnel you travel through with the song. */
class Tunnel : Viz() {
    private class R(var z: Float, val col: Int, val v: Float)
    private val rings = ArrayList<R>()
    private var f = 0
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        f++
        if (f % 7 == 0 || a.beat) rings.add(R(1f, pal(a.mid * 1.4f), a.level))
        val cx = w / 2 + sin(t * 0.5f) * w * 0.03f; val cy = h / 2 + cos(t * 0.4f) * h * 0.03f; val m = max(w, h)
        val it = rings.iterator()
        while (it.hasNext()) {
            val r = it.next()
            r.z *= 0.965f - a.level * 0.02f
            if (r.z < 0.02f) { it.remove(); continue }
            val rad = m * 0.04f / r.z
            g.path.reset()
            for (k in 0..6) { val an = k / 6f * TAU + t * 0.3f + r.z; val x = cx + cos(an) * rad; val y = cy + sin(an) * rad; if (k == 0) g.path.moveTo(x, y) else g.path.lineTo(x, y) }
            g.strokePath(rgba(r.col, min(1f, (1 - r.z) * 1.2f)), max(1f, 3 * (1 - r.z) + r.v * 3))
        }
    }
}

/** Spectro Waterfall: a colour map of the sound flowing downwards. */
class SpectroWaterfall : Viz() {
    private val cols = VisualizerTap.BARS
    private val rows = 160
    private val px = IntArray(cols * rows) { BG }
    private val bmp: Bitmap = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        System.arraycopy(px, 0, px, cols, cols * (rows - 1))
        for (i in 0 until cols) { val v = a.bands[i]; px[i] = mix(BG, pal(v), min(1f, v.pow(1.3f) * 1.5f)) }
        bmp.setPixels(px, 0, cols, 0, 0, cols, rows)
        g.additive(false)
        g.bitmap(bmp, 0f, 0f, w, h)
        g.fill.shader = LinearGradient(0f, 0f, 0f, h, rgba(BG, 0f), rgba(BG, 0.9f), Shader.TileMode.CLAMP)
        g.c.drawRect(0f, 0f, w, h, g.fill); g.fill.shader = null
    }
}

/** Neon Sun: a striped sunset over a moving grid, with mountains made of the sound. */
class NeonSun : Viz() {
    private var off = 0f
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        val hz = h * 0.58f
        g.additive(false)
        g.fill.shader = LinearGradient(0f, 0f, 0f, hz, 0xFF120D1C.toInt(), 0xFF3A1430.toInt(), Shader.TileMode.CLAMP)
        g.c.drawRect(0f, 0f, w, hz, g.fill); g.fill.shader = null
        g.fill.color = 0xFF0D0A12.toInt(); g.c.drawRect(0f, hz, w, h, g.fill)
        val r = min(w, h) * (0.22f + a.bass * 0.05f); val cx = w / 2; val cy = hz - r * 0.15f
        g.c.save(); g.c.clipRect(0f, 0f, w, hz)
        g.fill.shader = LinearGradient(0f, cy - r, 0f, cy + r, AMBER, ROSE, Shader.TileMode.CLAMP)
        g.c.drawCircle(cx, cy, r, g.fill); g.fill.shader = null
        g.fill.color = 0xFF3A1430.toInt()
        for (i in 0 until 7) { val y = cy + r * (0.1f + i * 0.14f); g.c.drawRect(cx - r, y, cx + r, y + 1 + i * 1.3f, g.fill) }
        g.c.restore()
        val n = VisualizerTap.BARS
        g.path.reset(); g.path.moveTo(0f, hz)
        for (i in 0..n) { val v = a.bands[min(n - 1, abs(n / 2 - i) * 2)]; g.path.lineTo(i / n.toFloat() * w, hz - v * h * 0.18f - abs(sin(i * 1.7f)) * h * 0.03f) }
        g.path.lineTo(w, hz)
        g.fillPath(0xFF1A1023.toInt())
        g.strokePath(rgba(LILAC, 0.8f), 1.2f)
        off = (off + 0.01f + a.level * 0.03f) % 1f
        for (i in 0 until 12) { val k = (i + off) / 12f; val y = hz + k.pow(2.2f) * (h - hz); g.line(0f, y, w, y, rgba(ROSE, 0.7f * k), 1f) }
        for (i in -10..10) g.line(cx + i * w * 0.04f, hz, cx + i * w * 0.3f, h, rgba(ROSE, 0.7f), 1f)
    }
}

/** Mandala: a twelve-part flower that turns; each petal ring follows one part of the sound. */
class Mandala : Viz() {
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h)
        g.c.save(); g.c.translate(cx, cy); g.c.rotate(Math.toDegrees(t * 0.12).toFloat())
        g.additive(true)
        for (s in 0 until 12) {
            g.c.save(); g.c.rotate(s * 30f)
            for (l in 0 until 4) {
                val v = a.band(l / 4f + 0.05f); val rr = m * (0.1f + l * 0.09f) * (1 + v * 0.6f)
                g.path.reset(); g.path.moveTo(0f, 0f)
                g.path.quadTo(rr * 0.35f, -rr * 0.3f * (1 + v), rr, 0f)
                g.path.quadTo(rr * 0.35f, rr * 0.3f * (1 + v), 0f, 0f)
                g.fillPath(rgba(pal(l / 3f), 0.04f + v * 0.12f))
                g.strokePath(rgba(pal(l / 3f), 0.35f + v * 0.5f), 0.8f)
            }
            g.c.restore()
        }
        g.c.restore()
        g.glow(cx, cy, m * 0.06f * (1 + a.pulse), AMBER, 0.6f)
        g.additive(false)
    }
}

/** Lava Lamp: slow floating soft lights; each grows with its part of the sound. */
class LavaLamp : Viz() {
    private val cols = intArrayOf(ROSE, LILAC, AMBER)
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val m = min(w, h)
        g.additive(true)
        for (i in 0 until 7) {
            val v = a.band(i / 7f + 0.04f)
            val x = w * (0.5f + 0.36f * sin(t * 0.23f * (1 + i * 0.13f) + i * 2)); val y = h * (0.5f + 0.38f * cos(t * 0.17f * (1 + i * 0.1f) + i * 1.3f))
            g.glow(x, y, m * (0.18f + v * 0.28f), cols[i % 3], 0.45f + v * 0.4f)
        }
        g.additive(false)
    }
}

/** Ripples: a drop falls into water on each beat and rings spread out. */
class Ripples : Viz() {
    private class R(val x: Float, val y: Float, var r: Float, val col: Int, val s: Float)
    private val rs = ArrayList<R>()
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        if (a.beat) rs.add(R(rnd(0.2f, 0.8f) * w, rnd(0.25f, 0.75f) * h, 2f, ROSE, 1f))
        if (a.high > 0.12f && rnd() < a.high * 0.5f) rs.add(R(rnd() * w, rnd() * h, 1f, LILAC, 0.4f))
        val m = min(w, h)
        val it = rs.iterator()
        while (it.hasNext()) {
            val r = it.next()
            r.r += m * 0.008f * (0.6f + r.s)
            val al = 1 - r.r / (m * 0.5f * r.s + 10)
            if (al <= 0) { it.remove(); continue }
            for (k in 0 until if (r.s > 0.5f) 3 else 1) { val rr = r.r - k * 8; if (rr > 0) g.ellipse(r.x, r.y, rr, rr * 0.55f, rgba(r.col, al), 1 + r.s * 1.5f) }
        }
    }
}

/** Hi-Fi LED: glowing LED blocks like an old high-end stereo, with a peak that holds. */
class HiFiLed : Viz() {
    private val colsN = 24; private val rowsN = 16
    private val peak = FloatArray(colsN); private val hold = IntArray(colsN)
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val px = w * 0.06f; val py = h * 0.1f; val cw = (w - px * 2) / colsN; val ch = (h - py * 2) / rowsN
        for (i in 0 until colsN) {
            val v = max(a.bands[i * 2], a.bands[i * 2 + 1]); val lit = (v * rowsN).roundToInt()
            when {
                lit >= peak[i] -> { peak[i] = lit.toFloat(); hold[i] = 20 }
                hold[i] > 0 -> hold[i] -= 1
                else -> peak[i] = max(0f, peak[i] - 0.35f)
            }
            for (r in 0 until rowsN) {
                val y = h - py - (r + 1) * ch; val k = r / rowsN.toFloat()
                val col = if (k < 0.6f) LILAC else if (k < 0.85f) AMBER else ROSE
                g.fill.color = if (r < lit) col else rgba(col, 0.07f)
                g.c.drawRect(px + i * cw + 1.5f, y + 1.5f, px + i * cw + cw - 1.5f, y + ch - 1.5f, g.fill)
            }
            val pr = peak[i].roundToInt()
            if (pr > 0) { g.fill.color = WHITE; val y = h - py - pr * ch; g.c.drawRect(px + i * cw + 1.5f, y + 1.5f, px + i * cw + cw - 1.5f, y + ch - 1.5f, g.fill) }
        }
    }
}

/** Polar Bloom: a flower that opens in a circle; every direction is one part of the sound. */
class PolarBloom : Viz() {
    private val layers = arrayOf(floatArrayOf(0f, 1f), floatArrayOf(0.7f, 0.8f), floatArrayOf(1.4f, 0.6f))
    private val cols = intArrayOf(ROSE, LILAC, AMBER)
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h)
        g.additive(true)
        for (j in 0 until 3) {
            val rot = layers[j][0]; val sc = layers[j][1]
            g.path.reset()
            for (i in 0..180) {
                val an = i / 180f * TAU; val k = abs(sin(an * 3))
                val r = m * (0.12f + a.band(k) * 0.3f) * sc + m * 0.06f
                val x = cx + cos(an + rot + t * 0.1f) * r; val y = cy + sin(an + rot + t * 0.1f) * r
                if (i == 0) g.path.moveTo(x, y) else g.path.lineTo(x, y)
            }
            g.path.close()
            g.fillPath(rgba(cols[j], 0.16f))
            g.strokePath(rgba(cols[j], 0.85f), 1.6f)
        }
        g.additive(false)
    }
}

/** Fireflies: glowing bugs drifting in the dark, each blinking on its own note. */
class Fireflies : Viz() {
    private val n = 70
    private var init = false
    private val x = FloatArray(n); private val y = FloatArray(n)
    private val dir = FloatArray(n) { rnd() * TAU }; private val k = FloatArray(n) { rnd() }
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        if (!init) { for (i in 0 until n) { x[i] = rnd() * w; y[i] = rnd() * h }; init = true }
        g.additive(true)
        val sp = 0.3f + a.level * 2
        for (i in 0 until n) {
            dir[i] += rnd(-0.2f, 0.2f)
            x[i] = (x[i] + cos(dir[i]) * sp + w) % w; y[i] = (y[i] + sin(dir[i]) * sp + h) % h
            val v = a.band(k[i])
            g.glow(x[i], y[i], 4 + v * 18, if (k[i] < 0.33f) AMBER else if (k[i] < 0.66f) ROSE else LILAC, 0.2f + v * 0.8f)
            g.fill.color = rgba(0xFFF0DC, 0.5f + v * 0.5f); g.c.drawRect(x[i] - 1, y[i] - 1, x[i] + 1, y[i] + 1, g.fill)
        }
        g.additive(false)
    }
}

/** Silk Waves: silk ribbons flowing in the air, each with its own group of notes. */
class SilkWaves : Viz() {
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        g.additive(true)
        val layers = if (g.lite) 1 else 3
        for (r in 0 until 6) {
            val v = a.band(r / 6f + 0.05f); val amp = h * (0.04f + v * 0.28f); val ph = t * (0.8f + r * 0.15f) + r
            for (s in 0 until layers) {
                g.path.reset()
                for (i in 0..80) {
                    val x = i / 80f * w; val env = sin(i / 80f * PI.toFloat())
                    val y = h / 2 + sin(i / 80f * TAU * (1 + r * 0.3f) + ph + s * 0.08f) * amp * env + (r - 2.5f) * h * 0.03f
                    if (i == 0) g.path.moveTo(x, y) else g.path.lineTo(x, y)
                }
                g.strokePath(rgba(pal(r / 5f), 0.25f - s * 0.06f), 2.5f - s * 0.6f)
            }
        }
        g.additive(false)
    }
}

/** Plasma: a flowing colour field; louder = faster flow. Drawn small and scaled up smoothly. */
class Plasma : Viz() {
    private val pw = 64; private val ph = 48
    private val px = IntArray(pw * ph)
    private val bmp: Bitmap = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
    private var tt = 0f
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        tt += 0.02f + a.level * 0.08f
        val b = a.bass
        for (y in 0 until ph) for (x in 0 until pw) {
            val v = sin(x * 0.12f + tt) + sin(y * 0.15f + tt * 0.7f) + sin(x * 0.08f + y * 0.1f + tt * 1.3f) +
                sin(hypot(x - pw / 2f, y - ph / 2f) * 0.2f * (1 + b) - tt * 2)
            val k = (v + 4) / 8
            val col = pal(k)
            val l = (0.35f + 0.65f * abs(sin(k * PI.toFloat() * 2 + tt * 0.3f)).pow(1.5f) * (0.5f + a.level)).coerceAtMost(1.6f)
            val rr = min(255, (((col shr 16) and 255) * l).toInt()); val gg = min(255, (((col shr 8) and 255) * l).toInt()); val bb = min(255, ((col and 255) * l).toInt())
            px[y * pw + x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
        bmp.setPixels(px, 0, pw, 0, 0, pw, ph)
        g.additive(false)
        g.bitmap(bmp, 0f, 0f, w, h)
    }
}

/** Sonar: the real sound wave drawn as a ring, with a sweeping scan line. */
class Sonar : Viz() {
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h); val r = m * 0.28f
        for (i in 1 until 4) g.ellipse(cx, cy, r * i / 2.4f, r * i / 2.4f, rgba(LILAC, 0.12f), 1f)
        val sweep = SweepGradient(cx, cy, intArrayOf(rgba(ROSE, 0f), rgba(ROSE, 0.25f), rgba(ROSE, 0f)), floatArrayOf(0f, 0.1f, 0.1001f))
        val mtx = android.graphics.Matrix(); mtx.setRotate(Math.toDegrees((t * 1.6f - 0.6f).toDouble()).toFloat(), cx, cy); sweep.setLocalMatrix(mtx)
        g.fill.shader = sweep; g.c.drawCircle(cx, cy, r * 1.4f, g.fill); g.fill.shader = null
        val n = a.wave.size
        g.path.reset()
        for (i in 0..n) {
            val an = i / n.toFloat() * TAU; val s = a.wave[i % n]; val rr = r + s * m * 0.22f
            val x = cx + cos(an) * rr; val y = cy + sin(an) * rr
            if (i == 0) g.path.moveTo(x, y) else g.path.lineTo(x, y)
        }
        if (!g.lite) g.strokePath(rgba(ROSE, 0.2f), 6f)
        g.strokePath(ROSE, 2f)
        g.additive(true); g.glow(cx, cy, r * 0.4f * (1 + a.pulse), AMBER, 0.6f); g.additive(false)
    }
}

/** Rain: drops fall per column; each column's note sets how hard it rains. */
class Rain : Viz() {
    private class D(val x: Float, var y: Float, val v: Float, val col: Int)
    private class S(val x: Float, val y: Float, var r: Float, val col: Int)
    private val ds = ArrayList<D>(); private val ss = ArrayList<S>()
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cols = 32
        for (i in 0 until cols) { val v = a.band(i / cols.toFloat()); if (rnd() < v * 0.5f && ds.size < 400) ds.add(D((i + 0.5f) / cols * w, -10f, 3 + v * 9, pal(i / cols.toFloat()))) }
        val di = ds.iterator()
        while (di.hasNext()) {
            val d = di.next(); d.y += d.v
            if (d.y > h * 0.92f) { ss.add(S(d.x, h * 0.92f, 1f, d.col)); di.remove(); continue }
            g.line(d.x, d.y, d.x, d.y - d.v * 3, rgba(d.col, 0.9f), 1.6f)
        }
        val si = ss.iterator()
        while (si.hasNext()) { val s = si.next(); s.r += 1.2f; if (s.r > 14) { si.remove(); continue }; g.ellipse(s.x, s.y, s.r, s.r * 0.3f, rgba(s.col, 1 - s.r / 14), 1f) }
        g.fill.color = rgba(LILAC, 0.08f); g.c.drawRect(0f, h * 0.92f, w, h, g.fill)
    }
}

/** Sound City: an isometric city; every building's height is one part of the sound. */
class SoundCity : Viz() {
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val n = 8; val m = 6
        val tw = min(w * 0.9f / ((n + m) / 2f), h * 0.5f / ((n + m) / 4f)); val th = tw / 2
        val ox = w / 2 + (m - n) * tw / 4; val oy = h * 0.9f - (n + m - 2) * th / 2
        for (s in 0 until n + m - 1) for (i in 0 until n) {
            val j = s - i
            if (j < 0 || j >= m) continue
            val v = a.bands[min(VisualizerTap.BARS - 1, (i * m + j) % VisualizerTap.BARS)]; val hh = 4 + v * h * 0.32f
            val x = ox + (i - j) * tw / 2; val y = oy + (i + j) * th / 2; val col = pal(v)
            g.path.reset(); g.path.moveTo(x - tw / 2, y); g.path.lineTo(x, y + th / 2); g.path.lineTo(x, y + th / 2 - hh); g.path.lineTo(x - tw / 2, y - hh); g.path.close()
            g.fillPath(mix(col, 0xFF000000.toInt(), 0.55f))
            g.path.reset(); g.path.moveTo(x + tw / 2, y); g.path.lineTo(x, y + th / 2); g.path.lineTo(x, y + th / 2 - hh); g.path.lineTo(x + tw / 2, y - hh); g.path.close()
            g.fillPath(mix(col, 0xFF000000.toInt(), 0.3f))
            g.path.reset(); g.path.moveTo(x, y - th / 2 - hh); g.path.lineTo(x + tw / 2, y - hh); g.path.lineTo(x, y + th / 2 - hh); g.path.lineTo(x - tw / 2, y - hh); g.path.close()
            g.fillPath(col)
        }
    }
}

/** Glowing Bubbles: glassy bubbles rise, swell with their note and pop into sparks on beats. */
class Bubbles : Viz() {
    private class B(var x: Float, var y: Float, val r: Float, val k: Float, val ph: Float)
    private class Sp(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float, val col: Int)
    private val bs = ArrayList<B>(); private val sp = ArrayList<Sp>()
    private var seeded = false
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val m = min(w, h)
        if (!seeded) { repeat(20) { bs.add(B(rnd() * w, rnd() * h, m * (0.02f + rnd() * 0.05f), rnd(), rnd() * TAU)) }; seeded = true }
        if (rnd() < 0.15f + a.level * 0.5f && bs.size < 45) bs.add(B(rnd() * w, h + 20, m * (0.02f + rnd() * 0.05f), rnd(), rnd() * TAU))
        if (a.beat) repeat(3) {
            if (bs.isEmpty()) return@repeat
            val b = bs.removeAt((rnd() * bs.size).toInt().coerceAtMost(bs.size - 1))
            for (j in 0 until 14) { val an = j / 14f * TAU; sp.add(Sp(b.x, b.y, cos(an) * m * 0.008f, sin(an) * m * 0.008f, 1f, pal(b.k))) }
        }
        g.additive(true)
        val it = bs.iterator()
        while (it.hasNext()) {
            val b = it.next(); val v = a.band(b.k)
            b.y -= h * 0.004f * (1 + a.level * 2.5f); b.x += sin(t * 1.5f + b.ph) * 0.6f
            if (b.y < -50) { it.remove(); continue }
            val r = b.r * (1 + v * 0.8f); val col = pal(b.k)
            g.dot(b.x, b.y, r, rgba(col, 0.10f + v * 0.18f))
            g.ellipse(b.x, b.y, r * 0.94f, r * 0.94f, rgba(col, 0.45f + v * 0.4f), 1.2f)
            g.glow(b.x - r * 0.35f, b.y - r * 0.35f, r * 0.5f, WHITE, 0.45f)
        }
        val si = sp.iterator()
        while (si.hasNext()) {
            val p = si.next(); p.x += p.vx; p.y += p.vy; p.life -= 0.04f
            if (p.life <= 0) { si.remove(); continue }
            g.fill.color = rgba(p.col, p.life); g.c.drawRect(p.x, p.y, p.x + 2, p.y + 2, g.fill)
        }
        g.additive(false)
    }
}

