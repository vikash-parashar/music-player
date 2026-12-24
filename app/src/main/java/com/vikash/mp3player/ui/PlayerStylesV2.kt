package com.vikash.mp3player.ui

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * Now Playing styles, round 3 (owner approved 2026-12-24, preview "Ampli Now Playing styles").
 * Free: Ampli Tape, Record (turntable), Aura, Polaroid. Pro: Vinyl Sleeve, Liquid Chrome, Orbit,
 * Hi-Fi, Still Water, Glass Prism. Every one moves only while music plays (the play clock and the
 * disc angle stand still on pause and in Lite mode) and is drawn from the song's own cover.
 */

private const val TAU = (2 * PI).toFloat()

/** A short kick at about 112 beats a minute, 0 most of the time and 1 on the beat. */
internal fun kick(t: Float): Float = max(0f, sin(t * TAU * 1.87f)).pow(8)

/** A soft drop shadow: a few widening translucent rounded rects under [rect]. */
private fun DrawScope.softShadow(topLeft: Offset, sz: Size, r: Float, depth: Float, alpha: Float = 0.5f) {
    for (i in 6 downTo 1) {
        val g = depth * i / 6f
        drawRoundRect(
            Color.Black.copy(alpha = alpha / 7f), Offset(topLeft.x - g * 0.5f, topLeft.y + g * 0.6f),
            Size(sz.width + g, sz.height + g * 0.6f), CornerRadius(r + g),
        )
    }
}

private fun DrawScope.softShadowCircle(c: Offset, r: Float, depth: Float, alpha: Float = 0.5f) {
    for (i in 6 downTo 1) {
        val g = depth * i / 6f
        drawCircle(Color.Black.copy(alpha = alpha / 7f), r + g * 0.6f, c + Offset(0f, g * 0.5f))
    }
}

/** A white sheen from the top left corner, like light on glass or gloss paper. */
private fun DrawScope.sheen(topLeft: Offset, sz: Size, strength: Float = 0.22f) {
    drawRect(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = strength), 0.42f to Color.White.copy(alpha = 0f), 1f to Color.Transparent,
            start = topLeft, end = topLeft + Offset(sz.width, sz.height),
        ),
        topLeft, sz,
    )
}

/** The square the style draws in, centred in the canvas. */
private fun DrawScope.square(fraction: Float = 1f): Pair<Offset, Float> {
    val s = min(size.width, size.height) * fraction
    return Offset((size.width - s) / 2f, (size.height - s) / 2f) to s
}

// ---------------------------------------------------------------- Aura (free)

/** Just the cover, big and clean, breathing in a glow made from its own colours. */
@Composable
internal fun AuraView(uri: Uri?, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 720)
    val tint = rememberCoverTint(uri, Color(0xFFE11D48))
    val clock = rememberPlayClock(isPlaying)
    Canvas(modifier) {
        val t = clock.value
        val (o, s) = square()
        val b = if (isPlaying) beat(t * 0.5f) else 0f
        val k = if (isPlaying) kick(t) else 0f
        val glows = listOf(
            Triple(lerp(tint, Color(0xFFFFB36B), 0.45f), Offset(0.28f, 0.32f), 0f),
            Triple(lerp(tint, Color(0xFF7C3AED), 0.5f), Offset(0.72f, 0.66f), 0.3f),
            Triple(tint, Offset(0.5f, 0.5f), 0.6f),
        )
        glows.forEach { (c, p, ph) ->
            val r = s * (0.42f + 0.06f * b + 0.05f * k + 0.02f * sin((t + ph) * 1.3f))
            val center = o + Offset(s * p.x, s * p.y)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.62f), c.copy(alpha = 0f)), center, r), r, center)
        }
        val side = s * (0.66f + 0.012f * k)
        val tl = Offset(o.x + (s - side) / 2f, o.y + (s - side) / 2f)
        val tilt = if (isPlaying) sin(t * 0.6f) * 1.6f else 0f
        rotate(tilt, center) {
            softShadow(tl, Size(side, side), side * 0.06f, side * 0.10f, 0.7f)
            drawArt(art, tl, Size(side, side), roundRect(tl, Size(side, side), side * 0.06f))
            clipPath(roundRect(tl, Size(side, side), side * 0.06f)) { sheen(tl, Size(side, side), 0.18f) }
        }
    }
}

// ---------------------------------------------------------------- Polaroid (free)

/** The cover as an instant photo with the song name written under it, swaying gently on a stack. */
@Composable
internal fun PolaroidView(uri: Uri?, title: String, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 640)
    val clock = rememberPlayClock(isPlaying)
    val text = rememberTextMeasurer()
    Canvas(modifier) {
        val (o, s) = square(0.94f)
        val c = o + Offset(s / 2f, s / 2f)
        val w = s * 0.62f
        val h = w * 1.2f
        val tl = Offset(c.x - w / 2f, c.y - h / 2f)
        listOf(-8f to Color(0xFFD8CFC2), 6f to Color(0xFFE8E0D4)).forEach { (deg, col) ->
            rotate(deg, c) {
                softShadow(tl, Size(w, h), 4f, w * 0.05f, 0.35f)
                drawRect(col, tl, Size(w, h))
            }
        }
        val sway = if (isPlaying) sin(clock.value * 1.1f) * 2.6f else 0f
        rotate(-1.5f + sway, Offset(c.x, tl.y)) {
            softShadow(tl, Size(w, h), 4f, w * 0.08f, 0.6f)
            drawRect(Color(0xFFF7F3EC), tl, Size(w, h))
            val m = w * 0.07f
            val ph = w - 2 * m
            val pt = tl + Offset(m, m)
            drawArt(art, pt, Size(ph, ph), roundRect(pt, Size(ph, ph), 2f))
            clipRect(pt.x, pt.y, pt.x + ph, pt.y + ph) { sheen(pt, Size(ph, ph), 0.2f) }
            val style = TextStyle(
                color = Color(0xFF1D2A6B), fontFamily = FontFamily.Cursive, fontWeight = FontWeight.SemiBold,
                fontSize = (w * 0.085f).toSp(),
            )
            val layout = text.measure(
                title.ifBlank { " " }, style, overflow = TextOverflow.Ellipsis, maxLines = 1,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = ph.toInt().coerceAtLeast(1)),
            )
            drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, pt.y + ph + (h - ph - m - layout.size.height) / 2f))
            // A strip of tape holding it to the stack.
            rotate(28f, tl + Offset(w * 0.86f, 0f)) {
                drawRect(Color(0xFFE8D9A8).copy(alpha = 0.8f), tl + Offset(w * 0.7f, -w * 0.05f), Size(w * 0.34f, w * 0.09f))
            }
        }
    }
}

// ---------------------------------------------------------------- Turntable (free, "Record")

/**
 * Seen from above: a wooden turntable with a strobe-dotted platter, a record whose grooves catch a
 * fixed light, the cover as the label, and a tone arm that moves inward as the song plays.
 */
@Composable
internal fun TurntableView(uri: Uri?, isPlaying: Boolean, progress: () -> Float, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 512)
    val spin = LocalDiscAngle.current
    val text = rememberTextMeasurer()
    val armTarget by animateFloatAsState(
        if (isPlaying) 1f else 0f, tween(if (LocalLiteMode.current) 0 else 900), label = "arm",
    )
    Canvas(modifier) {
        val (o, s) = square(0.96f)
        val w = s
        val h = s * 0.94f
        val top = o.y + (s - h) / 2f
        val tl = Offset(o.x, top)
        val r = w * 0.045f
        softShadow(tl, Size(w, h), r, w * 0.05f, 0.6f)
        // Walnut plinth with grain.
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7A5232), Color(0xFF4C2F1A)), top, top + h), tl, Size(w, h), CornerRadius(r))
        clipPath(roundRect(tl, Size(w, h), r)) {
            for (i in 0 until 46) {
                val y = top + h * i / 46f
                val p = Path().apply {
                    moveTo(tl.x, y)
                    cubicTo(tl.x + w * 0.33f, y + 6f * sin(i * 1f), tl.x + w * 0.66f, y - 7f * cos(i * 0.7f), tl.x + w, y + 3f)
                }
                drawPath(p, Color(0xFF28140A).copy(alpha = 0.08f + 0.1f * abs(sin(i * 1.7f))), style = Stroke(1f + 2f * abs(sin(i.toFloat()))))
            }
            drawRect(Color.White.copy(alpha = 0.06f), tl, Size(w, h * 0.02f))
        }
        val c = Offset(tl.x + w * 0.44f, top + h * 0.5f)
        val R = w * 0.37f
        // Platter rim with strobe dots.
        drawCircle(Color(0xFFBFC3C7), R * 1.06f, c)
        rotate(spin.value * 0.2f, c) {
            for (k in 0 until 96) {
                val a = k / 96f * TAU
                drawCircle(if (k % 2 == 0) Color(0xFF8B9095) else Color(0xFFDADDE0), R * 0.012f, c + Offset(cos(a), sin(a)) * (R * 1.03f))
            }
        }
        // Record with grooves and two fixed highlights.
        drawCircle(Color(0xFF0B0B0C), R, c)
        var q = R * 0.34f
        var n = 0
        while (q < R) {
            drawCircle(if (n % 3 == 0) Color(0xFF1C1C1F) else Color(0xFF121214), q, c, style = Stroke(1.2f))
            q += R * 0.014f; n++
        }
        listOf(-50f, 130f).forEach { start ->
            drawArc(
                Color.White.copy(alpha = 0.12f), start, 26f, useCenter = true,
                topLeft = c - Offset(R, R), size = Size(2 * R, 2 * R),
            )
        }
        drawCircle(Color(0xFF0B0B0C), R * 0.33f, c)
        rotate(spin.value, c) { drawArt(art, c - Offset(R * 0.31f, R * 0.31f), Size(R * 0.62f, R * 0.62f), circle(c, R * 0.31f)) }
        drawCircle(Color(0xFFDDDDDD), R * 0.025f, c)
        // Tone arm: from rest (0) to the outer groove, then inward with the song.
        val p = progress().coerceIn(0f, 1f)
        val armPos = armTarget * (0.35f + 0.35f * p)
        val pv = Offset(tl.x + w * 0.86f, top + h * 0.17f)
        drawCircle(Color(0xFF9AA0A6), w * 0.055f, pv)
        drawCircle(Color(0xFF55595E), w * 0.03f, pv)
        val ang = (1.88f + armPos * 0.62f)
        val len = w * 0.56f
        val end = pv + Offset(cos(ang), sin(ang)) * len
        drawLine(Color.Black.copy(alpha = 0.3f), pv + Offset(8f, 10f), end + Offset(8f, 10f), w * 0.016f, StrokeCap.Round)
        drawLine(Color(0xFFD4D8DC), pv, end, w * 0.014f, StrokeCap.Round)
        rotate(ang * 180f / PI.toFloat() + 30f, end) {
            drawRoundRect(Color(0xFF222222), end - Offset(w * 0.02f, w * 0.012f), Size(w * 0.065f, w * 0.038f), CornerRadius(4f))
        }
        drawCircle(Color(0xFF6B7076), w * 0.032f, pv - Offset(cos(ang), sin(ang)) * (w * 0.08f))
        // Speed button and power light.
        val bt = Offset(tl.x + w * 0.80f, top + h * 0.84f)
        drawRoundRect(Color(0xFF2B2B2E), bt, Size(w * 0.11f, w * 0.05f), CornerRadius(5f))
        label(text, "33", bt + Offset(0f, w * 0.005f), w * 0.11f, 11, Color(0xFFDDDDDD), bold = true, center = true)
        drawCircle(if (isPlaying) Color(0xFFFF3B3B) else Color(0xFF5A1A1A), w * 0.011f, Offset(tl.x + w * 0.855f, top + h * 0.77f))
    }
}

// ---------------------------------------------------------------- Vinyl Sleeve (Pro)

/** The cover is the record sleeve: the record slides out and turns while music plays. */
@Composable
internal fun VinylSleeveView(uri: Uri?, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 720)
    val spin = LocalDiscAngle.current
    val text = rememberTextMeasurer()
    val out by animateFloatAsState(if (isPlaying) 1f else 0f, tween(if (LocalLiteMode.current) 0 else 900), label = "sleeve")
    Canvas(modifier) {
        val (o, s) = square(0.96f)
        val side = s * 0.68f
        val sl = Offset(o.x + s * 0.04f, o.y + (s - side) / 2f)
        val R = side * 0.47f
        val c = Offset(sl.x + side * 0.5f + side * 0.42f * out, sl.y + side / 2f)
        softShadowCircle(c, R, R * 0.12f, 0.5f)
        drawCircle(Color(0xFF0B0B0C), R, c)
        var q = R * 0.36f
        var n = 0
        while (q < R) {
            drawCircle(if (n % 3 == 0) Color(0xFF1D1D20) else Color(0xFF121214), q, c, style = Stroke(1.2f))
            q += R * 0.016f; n++
        }
        listOf(-60f, 120f).forEach { start ->
            drawArc(Color.White.copy(alpha = 0.11f), start, 24f, useCenter = true, topLeft = c - Offset(R, R), size = Size(2 * R, 2 * R))
        }
        rotate(spin.value * 1.2f, c) {
            drawCircle(Color(0xFFE2557A), R * 0.32f, c)
            label(text, "ampli", c + Offset(-R * 0.3f, -R * 0.2f), R * 0.6f, 12, Color.White, bold = true, center = true)
        }
        drawCircle(Color(0xFF111111), R * 0.03f, c)
        // Sleeve on top.
        softShadow(sl, Size(side, side), 3f, side * 0.08f, 0.7f)
        drawArt(art, sl, Size(side, side), roundRect(sl, Size(side, side), 3f))
        sheen(sl, Size(side, side), 0.16f)
        drawRect(Color.Black.copy(alpha = 0.18f), Offset(sl.x + side - side * 0.025f, sl.y), Size(side * 0.025f, side))
        drawRect(Color.White.copy(alpha = 0.10f), sl, Size(side, side), style = Stroke(2f))
    }
}

// ---------------------------------------------------------------- Liquid Chrome (Pro)

/** The cover held in a chrome drop that melts and reshapes on the beat. */
@Composable
internal fun LiquidChromeView(uri: Uri?, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 640)
    val clock = rememberPlayClock(isPlaying)
    Canvas(modifier) {
        val t = clock.value
        val k = if (isPlaying) kick(t) else 0f
        val (o, s) = square()
        val c = o + Offset(s / 2f, s / 2f)
        val base = s * 0.36f
        val n = 72
        val pts = List(n) { i ->
            val a = i / n.toFloat() * TAU
            val r = base + s * (0.032f * sin(a * 3 + t * 1.3f) + 0.022f * sin(a * 5 - t * 1.9f) + 0.045f * k * sin(a * 2 + t))
            c + Offset(cos(a), sin(a)) * r
        }
        val blob = Path().apply {
            for (i in 0 until n) {
                val p = pts[i]
                val nx = pts[(i + 1) % n]
                val mid = Offset((p.x + nx.x) / 2f, (p.y + nx.y) / 2f)
                if (i == 0) moveTo(mid.x, mid.y) else quadraticTo(p.x, p.y, mid.x, mid.y)
            }
            val p = pts[0]
            val nx = pts[1]
            quadraticTo(p.x, p.y, (p.x + nx.x) / 2f, (p.y + nx.y) / 2f)
            close()
        }
        softShadowCircle(c, base, s * 0.06f, 0.55f)
        clipPath(blob) {
            drawRect(
                Brush.verticalGradient(
                    0f to Color(0xFFF5F5F7), 0.35f to Color(0xFF8A8D96), 0.5f to Color(0xFF2A2C33),
                    0.62f to Color(0xFFC9CCD4), 1f to Color(0xFF4A4C55), startY = c.y - base * 1.2f, endY = c.y + base * 1.2f,
                ),
            )
            val hl = c + Offset(-base * 0.45f, -base * 0.6f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.8f), Color.Transparent), hl, base * 0.55f), base * 0.55f, hl)
        }
        val cr = base * (0.72f + 0.03f * k)
        drawArt(art, c - Offset(cr, cr), Size(2 * cr, 2 * cr), circle(c, cr))
        drawCircle(Color.White.copy(alpha = 0.7f), cr, c, style = Stroke(3f))
    }
}

// ---------------------------------------------------------------- Orbit (Pro)

/** The cover as a planet with small moons in its colours circling it. */
@Composable
internal fun OrbitView(uri: Uri?, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 640)
    val tint = rememberCoverTint(uri, Color(0xFFE2557A))
    val spin = LocalDiscAngle.current
    val clock = rememberPlayClock(isPlaying)
    Canvas(modifier) {
        val (o, s) = square()
        val c = o + Offset(s / 2f, s / 2f)
        for (i in 0 until 70) {
            val p = o + Offset(((i * 137) % 600) / 600f * s, ((i * 91) % 600) / 600f * s)
            drawCircle(Color.White.copy(alpha = 0.15f + 0.4f * ((i * 37) % 10) / 10f), 1.3f, p)
        }
        val tiltRad = -0.25f
        val orbits = listOf(s * 0.36f to s * 0.13f, s * 0.44f to s * 0.17f)
        rotate(tiltRad * 180f / PI.toFloat(), c) {
            orbits.forEach { (a, b) -> drawOval(Color.White.copy(alpha = 0.10f), c - Offset(a, b), Size(2 * a, 2 * b), style = Stroke(1.5f)) }
        }
        val moonColors = listOf(lerp(tint, Color(0xFF7C3AED), 0.5f), lerp(tint, Color(0xFFFFB36B), 0.5f), lerp(tint, Color(0xFF22C1C3), 0.6f), tint)
        val moons = moonColors.mapIndexed { i, col ->
            val (a, b) = orbits[i % 2]
            val ang = i * 1.6f + spin.value * PI.toFloat() / 180f * 0.3f
            val x = cos(ang) * a
            val y = sin(ang) * b
            val rx = x * cos(tiltRad) - y * sin(tiltRad)
            val ry = x * sin(tiltRad) + y * cos(tiltRad)
            Triple(c + Offset(rx, ry), col, sin(ang))
        }
        fun moon(m: Triple<Offset, Color, Float>) {
            val r = s * (0.035f + 0.012f * m.third)
            drawCircle(Brush.radialGradient(listOf(m.second.copy(alpha = 0.5f), Color.Transparent), m.first, r * 2.2f), r * 2.2f, m.first)
            drawCircle(m.second, r, m.first)
            drawCircle(Color.White.copy(alpha = 0.25f), r * 0.4f, m.first - Offset(r * 0.3f, r * 0.3f))
        }
        moons.filter { it.third < 0f }.forEach { moon(it) }
        val k = if (isPlaying) kick(clock.value) else 0f
        val pr = s * (0.21f + 0.006f * k)
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.45f), Color.Transparent), c, pr * 1.6f), pr * 1.6f, c)
        rotate(spin.value * 0.1f, c) { drawArt(art, c - Offset(pr * 1.08f, pr * 1.08f), Size(pr * 2.16f, pr * 2.16f), circle(c, pr)) }
        drawCircle(
            Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), c - Offset(pr * 0.4f, pr * 0.4f), pr * 1.5f),
            pr, c,
        )
        moons.filter { it.third >= 0f }.forEach { moon(it) }
    }
}

// ---------------------------------------------------------------- Hi-Fi (Pro)

/** A black and champagne amplifier: one warm analog meter, a big knob that turns with the song. */
@Composable
internal fun HiFiView(uri: Uri?, title: String, artist: String, isPlaying: Boolean, progress: () -> Float, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 256)
    val clock = rememberPlayClock(isPlaying)
    val text = rememberTextMeasurer()
    val level = remember { FloatArray(1) }
    Canvas(modifier) {
        val (o, s) = square()
        val w = s
        val h = s * 0.64f
        val tl = Offset(o.x, o.y + (s - h) / 2f)
        val r = w * 0.03f
        softShadow(tl, Size(w, h), r, w * 0.06f, 0.75f)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1B1B1F), Color(0xFF0B0B0D)), tl.y, tl.y + h), tl, Size(w, h), CornerRadius(r))
        val cheek = w * 0.032f
        listOf(tl.x, tl.x + w - cheek).forEach { x ->
            drawRect(
                Brush.horizontalGradient(listOf(Color(0xFF8A7350), Color(0xFFE9D4A7), Color(0xFF8A7350)), x, x + cheek),
                Offset(x, tl.y + h * 0.03f), Size(cheek, h * 0.94f),
            )
        }
        // Meter.
        val mx = tl.x + w * 0.09f
        val my = tl.y + h * 0.1f
        val mw = w * 0.54f
        val mh = h * 0.56f
        drawRoundRect(Color.Black, Offset(mx - 6f, my - 6f), Size(mw + 12f, mh + 12f), CornerRadius(w * 0.02f))
        val lit = isPlaying
        drawRoundRect(
            Brush.radialGradient(
                listOf(if (lit) Color(0xFFFFE3A6) else Color(0xFFB89A64), if (lit) Color(0xFFD69A3C) else Color(0xFF6E5530)),
                Offset(mx + mw / 2f, my + mh), mw * 0.9f,
            ),
            Offset(mx, my), Size(mw, mh), CornerRadius(w * 0.015f),
        )
        val pv = Offset(mx + mw / 2f, my + mh + mh * 0.16f)
        val rad = mh * 0.92f
        val ink = Color(0xFF2A1D0C)
        val red = Color(0xFFA3261D)
        drawArc(ink, -135f, 90f, false, pv - Offset(rad, rad), Size(2 * rad, 2 * rad), style = Stroke(2f))
        drawArc(red, -63f, 18f, false, pv - Offset(rad, rad), Size(2 * rad, 2 * rad), style = Stroke(5f))
        for (i in 0..20) {
            val a = (-135f + i * 4.5f) * PI.toFloat() / 180f
            val len = if (i % 5 == 0) rad * 0.11f else rad * 0.055f
            drawLine(if (i > 16) red else ink, pv + Offset(cos(a), sin(a)) * rad, pv + Offset(cos(a), sin(a)) * (rad - len), if (i % 5 == 0) 2.5f else 1.5f)
        }
        label(text, "ampli", Offset(mx, my + mh * 0.55f), mw, 13, ink, bold = true, center = true)
        label(text, "LEVEL", Offset(mx, my + mh * 0.72f), mw, 9, ink, center = true)
        val t = clock.value
        val target = if (isPlaying) 0.25f + 0.5f * beat(t * 1.6f) + 0.25f * kick(t) else 0f
        level[0] = level[0] * 0.85f + target * 0.15f
        val na = (-132f + 84f * level[0]) * PI.toFloat() / 180f
        clipRect(mx, my, mx + mw, my + mh) {
            drawLine(Color(0xFF111111), pv, pv + Offset(cos(na), sin(na)) * (rad * 1.04f), 2.5f, StrokeCap.Round)
        }
        clipPath(roundRect(Offset(mx, my), Size(mw, mh), w * 0.015f)) { sheen(Offset(mx, my), Size(mw, mh), 0.25f) }
        // Big knob, turned by the song's position.
        val kc = Offset(tl.x + w * 0.81f, tl.y + h * 0.38f)
        val kr = w * 0.12f
        softShadowCircle(kc, kr, kr * 0.25f, 0.8f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFF6E6C3), Color(0xFFB79A68), Color(0xFF5E4B2C)), kc - Offset(kr * 0.3f, kr * 0.35f), kr * 1.3f), kr, kc)
        drawCircle(Brush.sweepGradient(List(13) { if (it % 2 == 0) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.13f) }, kc), kr * 0.88f, kc)
        rotate(-135f + 270f * progress().coerceIn(0f, 1f), kc) { drawCircle(ink, kr * 0.08f, kc - Offset(0f, kr * 0.68f)) }
        // Song chip and power light.
        val cs = h * 0.2f
        val cp = Offset(tl.x + w * 0.09f, tl.y + h * 0.74f)
        drawArt(art, cp, Size(cs, cs), roundRect(cp, Size(cs, cs), cs * 0.12f))
        label(text, title, cp + Offset(cs * 1.25f, cs * 0.05f), w * 0.5f, 14, Color(0xFFE9D4A7), bold = true)
        label(text, artist, cp + Offset(cs * 1.25f, cs * 0.52f), w * 0.5f, 11, Color(0xFF9B927F))
        drawCircle(if (lit) Color(0xFF7CF2A0) else Color(0xFF23402C), w * 0.01f, Offset(kc.x, tl.y + h * 0.84f))
    }
}

// ---------------------------------------------------------------- Still Water (Pro)

/** The cover floats on calm water, its reflection wavering below; every beat sends out a ripple. */
@Composable
internal fun StillWaterView(uri: Uri?, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 640)
    val tint = rememberCoverTint(uri, Color(0xFF7C3AED))
    val clock = rememberPlayClock(isPlaying)
    val ripples = remember { FloatArray(6) { -10f } }
    val lastRipple = remember { floatArrayOf(-10f) }
    Canvas(modifier) {
        val t = clock.value
        val (o, s) = square()
        val corner = s * 0.05f
        clipPath(roundRect(o, Size(s, s), corner)) {
            val hz = o.y + s * 0.56f
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1A1430), lerp(Color(0xFF2A1C3C), tint, 0.15f)), o.y, hz), o, Size(s, hz - o.y))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF120E1E), Color(0xFF07060C)), hz, o.y + s), Offset(o.x, hz), Size(s, o.y + s - hz))
            val side = s * 0.40f
            val bob = if (isPlaying) sin(t * 1.2f) * s * 0.006f else 0f
            val cl = Offset(o.x + (s - side) / 2f, hz - side - s * 0.01f + bob)
            // Reflection: thin strips of the flipped cover, each nudged by the waves.
            val strips = 28
            val sh = side / strips
            for (i in 0 until strips) {
                val y = hz + i * sh
                val off = sin(i * 0.5f + t * 3f) * (2f + i * 0.35f)
                val fade = 0.45f * (1f - i / strips.toFloat())
                clipRect(o.x, y, o.x + s, y + sh + 0.5f) {
                    translate(off, 0f) {
                        scale(1f, -1f, Offset(0f, hz)) {
                            drawArtAlpha(art, cl, Size(side, side), fade)
                        }
                    }
                }
            }
            // Ripples on the beat.
            if (isPlaying && kick(t) > 0.9f && t - lastRipple[0] > 0.4f) {
                lastRipple[0] = t
                val slot = ripples.indices.minBy { ripples[it] }
                ripples[slot] = t
            }
            ripples.forEach { start ->
                val a = (t - start) / 2.4f
                if (a in 0f..1f) {
                    val rx = s * (0.07f + 0.45f * a)
                    drawOval(
                        Color(0xFFFFDCC8).copy(alpha = 0.45f * (1f - a)), Offset(o.x + s / 2f - rx, hz + s * 0.02f - rx * 0.16f),
                        Size(2 * rx, 2 * rx * 0.16f), style = Stroke(2f),
                    )
                }
            }
            softShadow(cl, Size(side, side), side * 0.06f, side * 0.08f, 0.7f)
            drawArt(art, cl, Size(side, side), roundRect(cl, Size(side, side), side * 0.06f))
            drawRect(
                Brush.verticalGradient(listOf(Color(0x00FFB36B), Color(0x55FFB36B), Color(0x00FFB36B)), hz - 3f, hz + 6f),
                Offset(o.x, hz - 3f), Size(s, 9f),
            )
        }
    }
}

private fun DrawScope.drawArtAlpha(art: Painter?, topLeft: Offset, sz: Size, alpha: Float) {
    if (art != null) translate(topLeft.x, topLeft.y) { with(art) { draw(sz, alpha = alpha) } }
    else drawRect(ArtFallback, topLeft, sz, alpha = alpha)
}

// ---------------------------------------------------------------- Glass Prism (Pro)

/** The cover sealed in a thick block of clear glass; a streak of light crosses it on the beat. */
@Composable
internal fun GlassPrismView(uri: Uri?, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 720)
    val clock = rememberPlayClock(isPlaying)
    // Plain arrays, not state: written while drawing, so they must not trigger another draw.
    val sweep = remember { FloatArray(2) }
    Canvas(modifier) {
        val t = clock.value
        val k = if (isPlaying) kick(t) else 0f
        val dt = (t - sweep[1]).coerceIn(0f, 0.05f)
        sweep[1] = t
        sweep[0] = (sweep[0] + dt * (0.35f + 1.8f * k)) % 1.6f
        val (o, s) = square()
        val side = s * 0.72f
        val c = o + Offset(s / 2f, s / 2f)
        val tl = c - Offset(side / 2f, side / 2f)
        val r = side * 0.095f
        val inset = side * 0.095f
        val tilt = if (isPlaying) sin(t * 0.5f) * 2.2f else 0f
        rotate(tilt, c) {
            softShadow(tl, Size(side, side), r, side * 0.1f, 0.7f)
            // The cover seen through the thick edge: larger and a little washed.
            val band = Path().apply {
                fillType = PathFillType.EvenOdd
                addRoundRect(RoundRect(Rect(tl, Size(side, side)), CornerRadius(r)))
                addRoundRect(RoundRect(Rect(tl + Offset(inset, inset), Size(side - 2 * inset, side - 2 * inset)), CornerRadius(r * 0.45f)))
            }
            clipPath(band) {
                drawArtAlpha(art, tl - Offset(side * 0.03f, side * 0.03f), Size(side * 1.06f, side * 1.06f), 0.85f)
                drawRect(Color.White.copy(alpha = 0.16f), tl, Size(side, side))
            }
            val inner = tl + Offset(inset, inset)
            val isz = Size(side - 2 * inset, side - 2 * inset)
            drawArt(art, inner, isz, roundRect(inner, isz, r * 0.45f))
            drawRoundRect(Color.White.copy(alpha = 0.3f), inner, isz, CornerRadius(r * 0.45f), style = Stroke(1f))
            drawRoundRect(Color.White.copy(alpha = 0.6f), tl, Size(side, side), CornerRadius(r), style = Stroke(2f))
            clipPath(roundRect(tl, Size(side, side), r)) {
                sheen(tl, Size(side, side), 0.2f)
                val sx = tl.x - side + sweep[0] * side * 1.6f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent),
                        Offset(sx, tl.y), Offset(sx + side * 0.32f, tl.y + side),
                    ),
                    tl, Size(side, side),
                )
            }
            drawRoundRect(Color(0x44FF6B9A), tl + Offset(-2f, 2f), Size(side, side), CornerRadius(r), style = Stroke(2f))
            drawRoundRect(Color(0x446BC8FF), tl + Offset(2f, -2f), Size(side, side), CornerRadius(r), style = Stroke(2f))
        }
    }
}

// ---------------------------------------------------------------- Ampli Tape (default)

/** Radius share (0..1 between hub and full) of a pack holding [amount] (0..1) of the tape: area grows linearly. */
internal fun packFraction(amount: Float): Float = kotlin.math.sqrt(0.08f + 0.92f * amount.coerceIn(0f, 1f)).coerceIn(0.28f, 1f)

/**
 * The Ampli cassette, round 3 (owner approved 2026-12-24): a smoked shell with five screws and a
 * gloss, a paper label with a strip of the cover and the song written by hand, and real brown tape
 * that winds from the left pack onto the right as the song plays (pack size follows position, so a
 * seek jumps it too). The smaller pack turns faster, like a real deck. Pro owners get the Studio
 * Chrome shell (black metal, champagne line).
 */
@Composable
internal fun AmpliTapeView(
    artworkUri: Uri?, title: String, artist: String, isPlaying: Boolean, progress: () -> Float, durationMs: Long,
    isPro: Boolean, modifier: Modifier,
) {
    val art = rememberStickerPainter(artworkUri, 512)
    val text = rememberTextMeasurer()
    val lite = LocalLiteMode.current
    // Hub angles: each reel turns at a speed that keeps the tape moving at one pace past the head.
    val angles = remember { floatArrayOf(0f, 0f) }
    val frame = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val prog = androidx.compose.runtime.rememberUpdatedState(progress)
    androidx.compose.runtime.LaunchedEffect(isPlaying, lite) {
        if (!isPlaying || lite) return@LaunchedEffect
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                    val p = prog.value().coerceIn(0f, 1f)
                    angles[0] += 140f * dt / packFraction(1f - p)
                    angles[1] += 140f * dt / packFraction(p)
                    frame.floatValue += dt
                }
                last = now
            }
        }
    }
    val chrome = isPro
    val gold = Color(0xFFC9A96E)
    val dur = if (durationMs > 0) "%d:%02d".format(durationMs / 60000, (durationMs / 1000) % 60) else ""
    Canvas(modifier) {
        if (frame.floatValue < 0f) return@Canvas // read so the reels redraw each frame
        val w = min(size.width * 0.98f, size.height * 1.58f)
        val h = w / 1.58f
        val x = (size.width - w) / 2f
        val y = (size.height - h) / 2f
        val r = w * 0.04f
        val tl = Offset(x, y)
        softShadow(tl, Size(w, h), r, w * 0.06f, 0.7f)
        // Smoked shell with a gloss.
        drawRoundRect(
            Brush.verticalGradient(
                if (chrome) listOf(Color(0xFF3A3A40), Color(0xFF1D1D21), Color(0xFF101012))
                else listOf(Color(0xFF3B3541), Color(0xFF221E27), Color(0xFF141217)),
                y, y + h,
            ),
            tl, Size(w, h), CornerRadius(r),
        )
        drawRoundRect(if (chrome) gold else Color(0xFF4A4352), tl, Size(w, h), CornerRadius(r), style = Stroke(2f))
        clipPath(roundRect(tl, Size(w, h), r)) { sheen(tl, Size(w * 0.6f, h), 0.12f) }
        // Five screws.
        val sr = w * 0.014f
        listOf(Offset(0.037f, 0.06f), Offset(0.963f, 0.06f), Offset(0.037f, 0.94f), Offset(0.963f, 0.94f), Offset(0.5f, 0.925f))
            .forEachIndexed { i, f ->
                val c = Offset(x + w * f.x, y + h * f.y)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFEEEEEE), Color(0xFF666666)), c - Offset(sr * 0.3f, sr * 0.3f), sr * 1.2f), sr, c)
                rotate(i * 35f, c) { drawLine(Color(0xFF333333), c - Offset(sr * 0.7f, 0f), c + Offset(sr * 0.7f, 0f), sr * 0.25f) }
            }
        // Paper label.
        val lx = x + w * 0.078f
        val ly = y + h * 0.087f
        val lw = w * 0.844f
        val lh = h * 0.59f
        val paper = if (chrome) Color(0xFF2A2A2F) else Color(0xFFF3EEE3)
        drawRoundRect(paper, Offset(lx, ly), Size(lw, lh), CornerRadius(w * 0.018f))
        clipPath(roundRect(Offset(lx, ly), Size(lw, lh), w * 0.018f)) {
            // A strip of the cover across the top of the label.
            val stripH = lh * 0.15f
            clipRect(lx, ly, lx + lw, ly + stripH) { drawArt(art, Offset(lx, ly - lw * 0.4f), Size(lw, lw), roundRect(Offset(lx, ly - lw * 0.4f), Size(lw, lw), 0f)) }
            drawRect(if (chrome) gold else Color.Black.copy(alpha = 0.1f), Offset(lx, ly + stripH), Size(lw, 2f))
            val lineCol = if (chrome) Color.White.copy(alpha = 0.08f) else Color(0x559CB7D6)
            for (k in 0 until 2) {
                val ly2 = ly + lh * (0.43f + k * 0.17f)
                drawLine(lineCol, Offset(lx + lw * 0.04f, ly2), Offset(lx + lw * 0.96f, ly2), 1.4f)
            }
            val ink = if (chrome) Color(0xFFF3EBDD) else Color(0xFF1D2A6B)
            val hand = TextStyle(color = ink, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.SemiBold, fontSize = (h * 0.085f).toSp())
            val t1 = text.measure(
                title.ifBlank { " " }, hand, overflow = TextOverflow.Ellipsis, maxLines = 1,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = (lw * 0.78f).toInt().coerceAtLeast(1)),
            )
            drawText(t1, topLeft = Offset(lx + lw * 0.05f, ly + lh * 0.43f - t1.size.height * 0.92f))
            val sub = listOf(artist, dur).filter { it.isNotBlank() }.joinToString(" · ")
            val t2 = text.measure(
                sub.ifBlank { " " }, hand.copy(color = if (chrome) Color(0xFFB9B2A6) else Color(0xFF38418A), fontSize = (h * 0.06f).toSp()),
                overflow = TextOverflow.Ellipsis, maxLines = 1,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = (lw * 0.62f).toInt().coerceAtLeast(1)),
            )
            drawText(t2, topLeft = Offset(lx + lw * 0.05f, ly + lh * 0.60f - t2.size.height * 0.92f))
            val accent = if (chrome) gold else Color(0xFFE11D48)
            val a = text.measure("A", TextStyle(color = accent, fontWeight = FontWeight.ExtraBold, fontSize = (h * 0.11f).toSp()))
            drawText(a, topLeft = Offset(lx + lw * 0.94f - a.size.width, ly + lh * 0.43f - a.size.height * 0.95f))
            val brand = text.measure(if (chrome) "ampli PRO" else "ampli", TextStyle(color = accent, fontWeight = FontWeight.Bold, fontSize = (h * 0.045f).toSp()))
            drawText(brand, topLeft = Offset(lx + lw * 0.95f - brand.size.width, ly + lh * 0.60f - brand.size.height * 0.92f))
        }
        // Window with the tape packs.
        val wx = x + w * 0.24f
        val wy = ly + lh - h * 0.23f
        val ww = w * 0.52f
        val wh = h * 0.27f
        drawRoundRect(if (chrome) Color(0xFF1B1B1F) else Color(0xFF2A2530), Offset(x + w * 0.19f, wy - h * 0.03f), Size(w * 0.62f, wh + h * 0.06f), CornerRadius(wh))
        drawRoundRect(Color(0xFF0C0B0E), Offset(wx, wy), Size(ww, wh), CornerRadius(wh / 2f))
        val p = progress().coerceIn(0f, 1f)
        val cy = wy + wh / 2f
        val hubR = w * 0.037f
        val maxR = w * 0.13f
        val leftC = Offset(x + w * 0.33f, cy)
        val rightC = Offset(x + w * 0.67f, cy)
        val leftR = hubR + (maxR - hubR) * packFraction(1f - p)
        val rightR = hubR + (maxR - hubR) * packFraction(p)
        clipPath(roundRect(Offset(wx, wy), Size(ww, wh), wh / 2f)) {
            listOf(leftC to leftR, rightC to rightR).forEach { (c, pr) ->
                drawCircle(Brush.radialGradient(listOf(Color(0xFF4A3326), Color(0xFF3A271D), Color(0xFF5A3E2E)), c, pr), pr, c)
                var q = hubR + 4f
                while (q < pr) { drawCircle(Color.White.copy(alpha = 0.06f), q, c, style = Stroke(1f)); q += w * 0.008f }
                drawArc(Color.White.copy(alpha = 0.14f), -140f, 45f, false, c - Offset(pr * 0.8f, pr * 0.8f), Size(pr * 1.6f, pr * 1.6f), style = Stroke(w * 0.008f))
            }
            drawLine(Color(0xFF3B2A22), Offset(leftC.x, cy + leftR), Offset(rightC.x, cy + rightR), 3f)
            for (k in 0 until 5) drawRect(Color.White.copy(alpha = 0.18f), Offset(x + w * 0.47f + k * w * 0.015f, wy + wh * 0.1f), Size(2f, wh * 0.12f))
        }
        listOf(leftC to angles[0], rightC to angles[1]).forEach { (c, ang) ->
            drawCircle(Color(0xFFECE9E4), hubR, c)
            hub(c, hubR * 0.85f, ang, Color(0xFF0C0B0E))
        }
        drawRoundRect(Color.White.copy(alpha = 0.06f), Offset(wx + ww * 0.04f, wy + wh * 0.06f), Size(ww * 0.92f, wh * 0.18f), CornerRadius(wh * 0.09f))
        // Bottom head ledge with the head openings and the tape running past them.
        val ledge = Path().apply {
            moveTo(x + w * 0.22f, y + h); lineTo(x + w * 0.27f, y + h * 0.82f); lineTo(x + w * 0.73f, y + h * 0.82f); lineTo(x + w * 0.78f, y + h); close()
        }
        drawPath(ledge, if (chrome) Color(0xFF0E0E10) else Color(0xFF17151A))
        drawPath(ledge, if (chrome) gold.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.1f), style = Stroke(1f))
        drawRect(Color(0xFF3B2A22), Offset(x + w * 0.31f, y + h * 0.865f), Size(w * 0.38f, 3f))
        listOf(0.36f to 0.055f, 0.47f to 0.06f, 0.585f to 0.055f).forEach { (fx, fw) ->
            drawRoundRect(Color.Black, Offset(x + w * fx, y + h * 0.88f), Size(w * fw, h * 0.065f), CornerRadius(5f))
        }
    }
}
