package com.vikash.mp3player.ui.visualizers

import android.graphics.LinearGradient
import android.graphics.Shader
import com.vikash.mp3player.ui.visualizers.VizColors.AMBER
import com.vikash.mp3player.ui.visualizers.VizColors.ICE
import com.vikash.mp3player.ui.visualizers.VizColors.LILAC
import com.vikash.mp3player.ui.visualizers.VizColors.MINT
import com.vikash.mp3player.ui.visualizers.VizColors.ROSE
import com.vikash.mp3player.ui.visualizers.VizColors.WHITE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Space-themed visualisers. Each one is a direct port of the approved browser preview.

/** Eclipse: a black moon with a glowing corona; a diamond-ring flash on beats. */
class Eclipse : Viz() {
    private val stars = Stars(70)
    private var rot = 0f
    private var diamond = 0f
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h); val r = m * 0.19f
        rot += 0.002f + a.mid * 0.006f
        stars.draw(g, w, h, t, 0.15f, 0.35f * (0.5f + a.high))
        g.additive(true)
        g.glow(cx, cy, r * (2.4f + a.bass * 1.2f), ROSE, 0.07f + a.bass * 0.12f)
        g.glow(cx, cy, r * 1.9f, AMBER, 0.35f + a.level * 0.3f)
        val n = if (g.lite) 90 else 150
        for (i in 0 until n) {
            val ang = i / n.toFloat() * TAU + rot
            val k = abs(sin(i / n.toFloat() * PI.toFloat() * 3))
            val v = a.band(k * 0.9f)
            val wob = sin(i * 12.9898f + t * 2) * 0.5f + 0.5f
            val len = r * (0.12f + v * 1.35f + wob * 0.12f)
            g.path.reset()
            g.path.moveTo(cx + cos(ang) * r, cy + sin(ang) * r)
            g.path.quadTo(cx + cos(ang + 0.06f) * (r + len * 0.6f), cy + sin(ang + 0.06f) * (r + len * 0.6f), cx + cos(ang + 0.1f) * (r + len), cy + sin(ang + 0.1f) * (r + len))
            g.strokePath(rgba(mix(AMBER, ROSE, k), 0.35f + v * 0.3f), 1.4f + v * 2f)
        }
        g.additive(false)
        g.dot(cx, cy, r, 0xFF050407.toInt())
        g.ellipse(cx, cy, r, r, rgba(0xFFE6C8, 0.55f + a.level * 0.4f), 1.5f)
        diamond = max(diamond * 0.92f, if (a.beat) 1f else 0f)
        if (diamond > 0.05f) {
            val dx = cx + cos(-0.8f) * r; val dy = cy + sin(-0.8f) * r
            g.additive(true)
            g.glow(dx, dy, r * 0.9f * diamond, 0xFFFFF5E6.toInt(), 0.9f * diamond)
            g.line(dx - r * 0.8f * diamond, dy, dx + r * 0.8f * diamond, dy, rgba(WHITE, 0.8f * diamond), 1.2f)
            g.line(dx, dy - r * 0.5f * diamond, dx, dy + r * 0.5f * diamond, rgba(WHITE, 0.8f * diamond), 1.2f)
            g.additive(false)
        }
    }
}

/** Comet: flies a looping path with a sparkling tail; longer tail when louder. */
class Comet : Viz() {
    private val stars = Stars(100)
    private class P(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float, val col: Int, val size: Float)
    private val px = ArrayList<P>()
    private var tt = 0f
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        stars.draw(g, w, h, t, 0.15f, 0.4f, 1.1f)
        tt += 0.012f + a.level * 0.03f
        val x = w / 2 + sin(tt) * w * 0.33f + sin(tt * 2.3f) * w * 0.06f
        val y = h / 2 + sin(tt * 1.6f) * h * 0.28f
        val m = min(w, h)
        val n = (if (g.lite) 2 else 3) + (a.level * 10).toInt() + if (a.beat) 25 else 0
        for (i in 0 until n) {
            if (px.size > 700) break
            val k = rnd(); val burst = a.beat && i > 8
            val sp = m * if (burst) 0.01f else 0.002f
            px.add(P(x, y, rnd(-1f, 1f) * sp, rnd(-1f, 1f) * sp, 1f, pal(k), 1f + a.band(k) * 3f))
        }
        g.additive(true)
        val it = px.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx; p.y += p.vy; p.life -= 0.012f + (1 - a.level) * 0.01f
            if (p.life <= 0) { it.remove(); continue }
            g.dot(p.x, p.y, p.size * p.life + 0.5f, rgba(p.col, p.life * 0.8f))
        }
        g.glow(x, y, m * (0.06f + a.bass * 0.06f), AMBER, 0.8f)
        g.glow(x, y, m * 0.02f, WHITE, 1f)
        g.additive(false)
    }
}

/** Star Warp: flying through stars; heavier bass = faster. */
class StarWarp : Viz() {
    private val n = 260
    private val sx = FloatArray(n) { rnd(-1f, 1f) }
    private val sy = FloatArray(n) { rnd(-1f, 1f) }
    private val sz = FloatArray(n) { rnd() }
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val sp = 0.004f + a.bass * 0.03f + a.pulse * 0.02f
        val cx = w / 2; val cy = h / 2; val m = max(w, h) * 0.5f
        for (i in 0 until n) {
            val z0 = sz[i]; sz[i] -= sp
            if (sz[i] <= 0.02f) { sx[i] = rnd(-1f, 1f); sy[i] = rnd(-1f, 1f); sz[i] = 1f; continue }
            // Draw a longer streak than one frame's move so it reads as speed without trails.
            val back = min(1f, z0 + sp * 2)
            val x0 = cx + sx[i] / back * m * 0.3f; val y0 = cy + sy[i] / back * m * 0.3f
            val x1 = cx + sx[i] / sz[i] * m * 0.3f; val y1 = cy + sy[i] / sz[i] * m * 0.3f
            val al = 1 - sz[i]
            g.line(x0, y0, x1, y1, rgba(if (sx[i] > 0) ROSE else LILAC, al), al * 2.2f + 0.3f)
        }
    }
}

/** Hyperspace: a spinning tunnel of light streaks with a ring on every beat. */
class Hyperspace : Viz() {
    private val n = 340
    private val pa = FloatArray(n) { rnd() * TAU }
    private val pz = FloatArray(n) { rnd() }
    private val pk = FloatArray(n) { rnd() }
    private val rings = ArrayList<FloatArray>()
    private var spin = 0f
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        if (a.beat) rings.add(floatArrayOf(1f))
        val cx = w / 2; val cy = h / 2; val m = max(w, h) * 0.5f
        val sp = 0.006f + a.bass * 0.035f + a.pulse * 0.02f
        spin += 0.004f + a.mid * 0.01f
        g.additive(true)
        for (i in 0 until n) {
            val z0 = pz[i]; pz[i] -= sp
            if (pz[i] <= 0.03f) { pz[i] = 1f; pa[i] = rnd() * TAU; continue }
            val ang = pa[i] + spin
            val r0 = m * 0.12f / min(1f, z0 + sp * 2); val r1 = m * 0.12f / pz[i]
            val al = min(1f, (1 - pz[i]) * 1.4f)
            val k = pk[i]
            val col = if (k < 0.5f) mix(LILAC, 0xFF78C8FF.toInt(), k * 2) else mix(ROSE, AMBER, (k - 0.5f) * 2)
            g.line(cx + cos(ang) * r0, cy + sin(ang) * r0, cx + cos(ang) * r1, cy + sin(ang) * r1, rgba(col, al * (0.4f + a.band(k) * 0.8f)), 0.6f + (1 - pz[i]) * 2.6f)
        }
        val it = rings.iterator()
        while (it.hasNext()) {
            val r = it.next(); r[0] -= sp * 1.2f
            if (r[0] <= 0.05f) { it.remove(); continue }
            g.ellipse(cx, cy, m * 0.12f / r[0], m * 0.12f / r[0], rgba(ROSE, (1 - r[0]) * 0.8f), 2 + (1 - r[0]) * 5)
        }
        g.glow(cx, cy, m * 0.12f * (1 + a.bass * 0.6f), 0xFFE6E1FF.toInt(), 0.25f + a.level * 0.35f)
        g.additive(false)
    }
}

/** Galaxy: a three-armed spiral that turns with the mids and swells with the bass. */
class Galaxy : Viz() {
    private val n = 420
    private val arm = IntArray(n) { it % 3 }
    private val d = FloatArray(n) { Math.pow(rnd().toDouble(), 0.6).toFloat() }
    private val o = FloatArray(n) { rnd(-0.35f, 0.35f) }
    private val k = FloatArray(n) { rnd() }
    private var ang = 0f
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        ang += 0.004f + a.mid * 0.02f
        val cx = w / 2; val cy = h / 2; val m = min(w, h) * 0.46f * (1 + a.bass * 0.12f)
        g.additive(true)
        g.glow(cx, cy, m * 0.3f, AMBER, 0.35f + a.bass * 0.4f)
        for (i in 0 until n) {
            val an = arm[i] / 3f * TAU + d[i] * 4.2f + ang + o[i] * (1 - d[i] * 0.5f)
            val r = d[i] * m
            val v = a.band(k[i])
            val s = 1.6f + v * 3f
            g.fill.color = rgba(pal(d[i]), 0.35f + v * 0.65f)
            val x = cx + cos(an) * r; val y = cy + sin(an) * r * 0.62f
            g.c.drawRect(x, y, x + s, y + s, g.fill)
        }
        g.additive(false)
    }
}

/** Planet Orbit: planets circle a glowing sun; each grows with its own band. */
class PlanetOrbit : Viz() {
    private val ang = FloatArray(8) { rnd() * TAU }
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h)
        g.additive(true)
        g.glow(cx, cy, m * 0.15f * (1 + a.bass * 0.6f), AMBER, 0.9f)
        g.additive(false)
        for (i in 0 until 8) {
            val v = a.band(i / 8f + 0.03f); val r = m * (0.12f + i * 0.05f)
            ang[i] += (0.03f - i * 0.003f) * (1 + a.level * 2)
            g.ellipse(cx, cy, r, r * 0.7f, rgba(WHITE, 0.06f), 1f)
            val x = cx + cos(ang[i]) * r; val y = cy + sin(ang[i]) * r * 0.7f
            // A short fading tail behind each planet.
            for (s in 1..5) {
                val ta = ang[i] - s * 0.05f
                g.dot(cx + cos(ta) * r, cy + sin(ta) * r * 0.7f, (2 + v * m * 0.035f) * (1 - s / 6f), rgba(pal(i / 7f), 0.25f * (1 - s / 6f)))
            }
            g.dot(x, y, 2 + v * m * 0.035f, pal(i / 7f))
        }
    }
}

/** Nebula: soft space clouds that bloom with the bass; stars sparkle on the highs. */
class Nebula : Viz() {
    private val cols = intArrayOf(LILAC, ROSE, AMBER, ROSE, LILAC)
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val m = max(w, h)
        g.additive(true)
        for (i in 0 until 5) {
            val x = w * (0.5f + 0.3f * sin(t * 0.07f + i * 1.9f)); val y = h * (0.5f + 0.3f * cos(t * 0.05f + i * 1.3f))
            val v = a.band(i / 5f)
            g.glow(x, y, m * (0.22f + v * 0.18f + a.bass * 0.08f), cols[i], 0.10f + v * 0.12f)
        }
        val n = (a.high * 40).toInt()
        g.fill.color = rgba(WHITE, 0.9f)
        for (i in 0 until n) { val x = rnd() * w; val y = rnd() * h; g.c.drawRect(x, y, x + 1.5f, y + 1.5f, g.fill) }
        g.additive(false)
    }
}

/** Meteor Shower: shooting stars, more when louder, a big one on each beat. */
class MeteorShower : Viz() {
    private val stars = Stars(110)
    private val ms = ArrayList<FloatArray>() // x, y, speed, size, k
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        stars.draw(g, w, h, t, 0.2f, 0.5f, 1.2f)
        val m = max(w, h)
        if (rnd() < a.level * 0.9f && ms.size < 60) ms.add(floatArrayOf(rnd(0.1f, 1.3f) * w, rnd(-0.2f, 0.3f) * h, m * (0.012f + rnd() * 0.01f), 1 + rnd() * 1.5f, rnd()))
        if (a.beat) ms.add(floatArrayOf(rnd(0.5f, 1.2f) * w, -h * 0.05f, m * 0.022f, 3.5f, 0.6f))
        val dx = -0.78f; val dy = 0.62f
        g.additive(true)
        val it = ms.iterator()
        while (it.hasNext()) {
            val q = it.next()
            q[0] += dx * q[2]; q[1] += dy * q[2]
            if (q[0] < -w * 0.2f || q[1] > h * 1.2f) { it.remove(); continue }
            val len = q[2] * (6 + q[3] * 3); val tx = q[0] - dx * len; val ty = q[1] - dy * len
            val col = if (q[4] < 0.5f) ICE else if (q[4] < 0.8f) ROSE else AMBER
            g.stroke.shader = LinearGradient(q[0], q[1], tx, ty, intArrayOf(rgba(WHITE, 0.95f), rgba(col, 0.7f), rgba(col, 0f)), floatArrayOf(0f, 0.15f, 1f), Shader.TileMode.CLAMP)
            g.stroke.strokeWidth = q[3]
            g.c.drawLine(q[0], q[1], tx, ty, g.stroke)
            g.stroke.shader = null
            g.glow(q[0], q[1], q[3] * 5, col, 0.6f)
        }
        g.additive(false)
    }
}

/** Wormhole: stars spiral into a black hole ringed with light that swells with the bass. */
class Wormhole : Viz() {
    private val n = 380
    private val pa = FloatArray(n) { rnd() * TAU }
    private val pr = FloatArray(n) { 0.15f + rnd() * 1.2f }
    private val pk = FloatArray(n) { rnd() }
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        val cx = w / 2; val cy = h / 2; val m = min(w, h) * 0.5f
        val pull = 0.004f + a.bass * 0.02f
        g.additive(true)
        for (i in 0 until n) {
            val r0 = pr[i]; val a0 = pa[i]
            pr[i] -= pull * (1.2f - pr[i] * 0.4f)
            pa[i] += (0.012f + a.mid * 0.04f) / max(0.15f, pr[i])
            if (pr[i] < 0.14f) { pr[i] = 1 + rnd() * 0.4f; pa[i] = rnd() * TAU; continue }
            // Draw a few frames of arc so the swirl reads as motion.
            val a1 = a0 - (pa[i] - a0) * 2
            g.line(cx + cos(a1) * r0 * m, cy + sin(a1) * r0 * m * 0.55f, cx + cos(pa[i]) * pr[i] * m, cy + sin(pa[i]) * pr[i] * m * 0.55f,
                rgba(pal(1 - pr[i] * 0.7f), 0.3f + a.band(pk[i]) * 0.7f), 0.8f + (1 - pr[i]) * 1.6f)
        }
        val rr = m * (0.2f + a.bass * 0.05f)
        g.ellipse(cx, cy, rr * 1.25f, rr * 1.25f * 0.9f, rgba(AMBER, 0.18f + a.level * 0.3f), m * 0.03f * 1.25f)
        g.ellipse(cx, cy, rr * 1.08f, rr * 1.08f * 0.9f, rgba(AMBER, 0.45f + a.level * 0.3f), m * 0.03f * 1.08f)
        g.additive(false)
        g.fillEllipse(cx, cy, rr * 0.92f, rr * 0.83f, 0xFF030205.toInt())
        g.ellipse(cx, cy, rr * 0.92f, rr * 0.83f, rgba(0xFFEBD2, 0.7f), 1.2f)
    }
}

/** Pulsar: a spinning star sweeping two light beams, sending a wave out on each beat. */
class Pulsar : Viz() {
    private val stars = Stars(90)
    private var ang = 0f
    private val rings = ArrayList<FloatArray>()
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        stars.draw(g, w, h, t, 0.5f, 0f, 1.1f)
        val cx = w / 2; val cy = h / 2; val m = max(w, h); val mm = min(w, h)
        ang += 0.02f + a.mid * 0.06f
        if (a.beat) rings.add(floatArrayOf(m * 0.03f))
        g.additive(true)
        val it = rings.iterator()
        while (it.hasNext()) {
            val r = it.next(); r[0] += m * 0.012f
            val al = 1 - r[0] / (m * 0.6f)
            if (al <= 0) { it.remove(); continue }
            g.c.save(); g.c.rotate(-20f, cx, cy)
            g.ellipse(cx, cy, r[0], r[0] * 0.45f, rgba(LILAC, al * 0.6f), 2f)
            g.c.restore()
        }
        for (s in 0..1) {
            val dir = ang + s * PI.toFloat(); val len = m * (0.4f + a.level * 0.4f); val sp = 0.08f + a.bass * 0.08f
            g.fill.shader = android.graphics.RadialGradient(cx, cy, len, intArrayOf(rgba(AMBER, 0.7f), rgba(ROSE, 0.25f), rgba(ROSE, 0f)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            g.wedge(cx, cy, len, Math.toDegrees((dir - sp).toDouble()).toFloat(), Math.toDegrees((sp * 2).toDouble()).toFloat())
            g.fill.shader = null
        }
        val r = mm * 0.035f * (1 + a.bass * 0.5f)
        for (i in 0 until 48) {
            val v = a.band(i / 48f); val an = i / 48f * TAU
            g.line(cx + cos(an) * r * 1.6f, cy + sin(an) * r * 1.6f, cx + cos(an) * (r * 1.6f + v * mm * 0.12f), cy + sin(an) * (r * 1.6f + v * mm * 0.12f), rgba(pal(i / 48f), 0.6f), 1.5f)
        }
        g.glow(cx, cy, r * 2.2f, 0xFFE6E6FF.toInt(), 0.45f)
        g.additive(false)
        g.dot(cx, cy, r * 0.45f, WHITE)
    }
}

/** Northern Lights: green-pink curtains of light dancing over a starry hill line. */
class NorthernLights : Viz() {
    private val stars = Stars(90)
    private val cols = intArrayOf(MINT, ROSE, LILAC)
    private var shaders: Array<LinearGradient>? = null
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.fill.shader = LinearGradient(0f, 0f, 0f, h, 0xFF07060B.toInt(), 0xFF140F1E.toInt(), Shader.TileMode.CLAMP)
        g.additive(false); g.c.drawRect(0f, 0f, w, h, g.fill); g.fill.shader = null
        for (i in stars.x.indices) {
            if (stars.y[i] > 0.8f) continue
            g.fill.color = rgba(WHITE, (0.3f + 0.7f * abs(sin(t * 1.5f + stars.p[i] * 9))) * 0.6f)
            g.c.drawRect(stars.x[i] * w, stars.y[i] * h, stars.x[i] * w + 1.3f, stars.y[i] * h + 1.3f, g.fill)
        }
        // One unit-height gradient per curtain, stretched per strip with a matrix.
        val sh = shaders ?: Array(3) { k ->
            LinearGradient(0f, 0f, 0f, 1f, intArrayOf(rgba(cols[k], 0f), rgba(cols[k], 0.16f), rgba(cols[k], 0.42f), rgba(cols[k], 0f)), floatArrayOf(0f, 0.5f, 0.85f, 1f), Shader.TileMode.CLAMP)
        }.also { shaders = it }
        g.additive(true)
        val n = (w / if (g.lite) 8f else 4f).toInt().coerceAtLeast(40); val sw = w / n + 1
        for (k in 0 until 3) {
            val off = k * 0.33f; val sp = 0.25f + k * 0.12f
            g.fill.shader = sh[k]
            for (i in 0 until n) {
                val x = i / n.toFloat()
                val v = a.band(((x + off) % 1f) * 0.85f)
                val base = h * (0.42f + k * 0.08f) + sin(x * 5 + t * sp * 2 + k) * h * 0.07f + sin(x * 13 - t * sp * 3) * h * 0.025f
                val hh = h * (0.14f + v * 0.42f + a.pulse * 0.05f) * (0.75f + 0.25f * sin(x * 21 + t * 3 + k))
                g.c.save(); g.c.translate(i * sw - 1, base - hh); g.c.scale(1f, hh * 1.08f)
                g.c.drawRect(0f, 0f, sw, 1f, g.fill)
                g.c.restore()
            }
        }
        g.fill.shader = null
        g.additive(false)
        g.path.reset(); g.path.moveTo(0f, h)
        for (i in 0..24) { val x = i / 24f * w; g.path.lineTo(x, h * 0.86f - abs(sin(i * 1.3f)) * h * 0.05f - if (i % 5 == 2) h * 0.04f else 0f) }
        g.path.lineTo(w, h); g.path.close()
        g.fillPath(0xFF08070B.toInt())
        g.additive(true); g.glow(w * 0.5f, h * 0.98f, w * 0.5f, MINT, 0.07f + a.bass * 0.08f); g.additive(false)
    }
}

/** Constellation: drifting stars join with lines when close; louder = bigger web. */
class Constellation : Viz() {
    private val n = 55
    private var init = false
    private val x = FloatArray(n); private val y = FloatArray(n)
    private val vx = FloatArray(n) { rnd(-0.3f, 0.3f) }; private val vy = FloatArray(n) { rnd(-0.3f, 0.3f) }
    private val k = FloatArray(n) { rnd() }
    override fun draw(g: G, w: Float, h: Float, t: Float, a: Audio) {
        g.bg(w, h)
        if (!init) { for (i in 0 until n) { x[i] = rnd() * w; y[i] = rnd() * h }; init = true }
        val d = min(w, h) * (0.12f + a.level * 0.3f)
        for (i in 0 until n) {
            if (a.beat) { vx[i] += rnd(-1f, 1f) * 2; vy[i] += rnd(-1f, 1f) * 2 }
            vx[i] = vx[i] * 0.98f + rnd(-0.02f, 0.02f); vy[i] = vy[i] * 0.98f + rnd(-0.02f, 0.02f)
            x[i] = (x[i] + vx[i] + w) % w; y[i] = (y[i] + vy[i] + h) % h
        }
        for (i in 0 until n) for (j in i + 1 until n) {
            val dd = hypot(x[i] - x[j], y[i] - y[j])
            if (dd < d) g.line(x[i], y[i], x[j], y[j], rgba(pal((k[i] + k[j]) / 2), (1 - dd / d) * 0.7f), 1.5f)
        }
        for (i in 0 until n) g.dot(x[i], y[i], 2f + a.band(k[i]) * 5f, pal(k[i]))
    }
}
