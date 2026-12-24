package com.vikash.mp3player.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.vikash.mp3player.R
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * One-time festival greeting shown on app open, once per install and season:
 * Christmas from 24 to 30 December, New Year from 31 December to 6 January (local time).
 * Works every year; the New Year title shows the year that is starting.
 */
object FestivalGreeting {
    enum class Kind { CHRISTMAS, NEW_YEAR }

    class Season(val kind: Kind, val year: Int) {
        val key get() = "festival_seen_${kind.name.lowercase()}_$year"
    }

    fun current(now: Calendar = Calendar.getInstance()): Season? {
        val y = now.get(Calendar.YEAR)
        val m = now.get(Calendar.MONTH)
        val d = now.get(Calendar.DAY_OF_MONTH)
        return when {
            m == Calendar.DECEMBER && d in 24..30 -> Season(Kind.CHRISTMAS, y)
            m == Calendar.DECEMBER && d == 31 -> Season(Kind.NEW_YEAR, y + 1)
            m == Calendar.JANUARY && d in 1..6 -> Season(Kind.NEW_YEAR, y)
            else -> null
        }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("ampli_prefs", Context.MODE_PRIVATE)

    /** The season to greet now, or null if there is none or it was already shown. */
    fun toShow(c: Context): Season? = current()?.takeIf { !prefs(c).getBoolean(it.key, false) }

    fun markSeen(c: Context, s: Season) {
        prefs(c).edit().putBoolean(s.key, true).apply()
    }
}

private val Gold = Color(0xFFFFC857)
private val Cream = Color(0xFFF6E7D2)
private val Peach = Color(0xFFFFD9A0)
private val Rose = Color(0xFFE8436F)
private val Lights = listOf(
    Color(0xFFFFC857), Color(0xFFFF5E7E), Color(0xFF7BDFF2),
    Color(0xFFF7AEF8), Color(0xFFB8F2E6), Color(0xFFFF9F1C),
)

private class Flake(var x: Float, var y: Float, val r: Float, val v: Float, val phase: Float)
private class Star(val x: Float, val y: Float, val r: Float, val phase: Float)
private class Spark(
    var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Color,
    val gravity: Float = 0.06f, val drag: Float = 0.975f, val radius: Float = 2.4f,
    val strobe: Boolean = false, val trail: Boolean = false,
)

/** Firework shapes: round, ring, two rings, golden willow, crackling strobe, thick palm arms. */
private enum class Shell { PEONY, RING, DOUBLE, WILLOW, CRACKLE, PALM }
/** A rocket launched at [launch] s from the ground that bursts at ([x], [y]) (screen fractions). */
private class Rocket(val launch: Float, val x: Float, val y: Float, val shell: Shell)

private const val ROCKET_FLIGHT = 0.65f
private val ROCKETS = listOf(
    Rocket(4.4f, 0.3f, 0.2f, Shell.PEONY), Rocket(5.3f, 0.72f, 0.16f, Shell.RING), Rocket(6.2f, 0.45f, 0.12f, Shell.CRACKLE),
    Rocket(7.1f, 0.6f, 0.22f, Shell.WILLOW), Rocket(8.0f, 0.35f, 0.18f, Shell.DOUBLE),
)
private class Confetti(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, val w: Float, val color: Color)

/** 0..1 progress of [t] between [start] and [start] + [dur]. */
private fun prog(t: Float, start: Float, dur: Float) = ((t - start) / dur).coerceIn(0f, 1f)

private const val TREE_TIERS = 6
private const val TREE_POP = 3.2f

/** Snow storm strength: builds 1.4-3.0 s into a white-out, then calms after the tree pops. */
private fun storm(t: Float) = if (t < TREE_POP) prog(t, 1.4f, 1.6f) else 1f - prog(t, TREE_POP, 1.2f)

private class Puff(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, var life: Float)
private class Pine(val x: Float, val h: Float)
private class PineLayer(val count: Int, val scale: Float, val color: Color, val base: Float, val ground: Color, val zoom: Float)

/** Far, middle and near rows of snowy pines; the camera slowly moves into the forest (3D depth). */
private val PINE_LAYERS = listOf(
    PineLayer(10, 0.45f, Color(0xFF22406B), 0.62f, Color(0x5A1E3C64), 0.04f),
    PineLayer(8, 0.6f, Color(0xFF173452), 0.7f, Color(0x4D142D50), 0.08f),
    PineLayer(6, 0.85f, Color(0xFF0C2236), 0.8f, Color(0xFFDFEAF7), 0.16f),
)

private fun DrawScope.pine(x: Float, base: Float, height: Float, color: Color) {
    val half = height * 0.42f
    for (k in 0 until 3) {
        val y0 = base - height + k * height * 0.26f
        val y1 = y0 + height * 0.42f
        val ww = half * (0.55f + k * 0.25f)
        drawPath(Path().apply { moveTo(x, y0); lineTo(x + ww, y1); lineTo(x - ww, y1); close() }, color)
        drawPath(Path().apply { moveTo(x, y0); lineTo(x + ww * 0.35f, y0 + height * 0.15f); lineTo(x - ww * 0.35f, y0 + height * 0.15f); close() }, Color(0xD9EBF4FF))
    }
}

private fun DrawScope.forest(pines: List<List<Pine>>, t: Float, px: Float) {
    val w = size.width
    val h = size.height
    val tt = minOf(t, TREE_POP)
    PINE_LAYERS.forEachIndexed { li, layer ->
        val row = pines.getOrNull(li) ?: return@forEachIndexed
        val base = h * layer.base
        val z = 1f + tt * layer.zoom
        withTransform({ scale(z, z, Offset(w / 2, base)) }) {
            for (p in row) pine(p.x * w * 1.2f - w * 0.1f, base, 150 * px * layer.scale * p.h * 1.6f, layer.color)
            drawRect(layer.ground, Offset(-w, base - 2 * px), Size(w * 3, h))
        }
    }
}
private const val TREE_LIGHTS = 3 + 4 + 5 + 6 + 7 + 8 // lights per tier: 3 + tier

@Composable
fun FestiveGreetingScreen(season: FestivalGreeting.Season, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val xmas = season.kind == FestivalGreeting.Kind.CHRISTMAS
    val haptic = LocalHapticFeedback.current
    val title = if (xmas) stringResource(R.string.xmas_title) else stringResource(R.string.newyear_title, season.year)
    val message = if (xmas) stringResource(R.string.xmas_msg) else stringResource(R.string.newyear_msg, season.year)
    FestiveSound(xmas)

    var time by remember { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(Size.Zero) }
    var flash by remember { mutableFloatStateOf(0f) }
    val rnd = remember { Random(24122026) }
    val stars = remember { mutableListOf<Star>() }
    val flakes = remember { mutableListOf<Flake>() }
    val puffs = remember { mutableListOf<Puff>() }
    val pines = remember { mutableListOf<List<Pine>>() }
    val sparks = remember { mutableListOf<Spark>() }
        val confetti = remember { mutableListOf<Confetti>() }

    LaunchedEffect(canvasSize) {
        if (canvasSize == Size.Zero) return@LaunchedEffect
        val w = canvasSize.width
        val h = canvasSize.height
        if (stars.isEmpty()) {
            repeat(80) { stars += Star(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.55f, 0.4f + rnd.nextFloat() * 1.2f, rnd.nextFloat() * 6f) }
            if (xmas) PINE_LAYERS.forEach { layer -> pines += List(layer.count) { i -> Pine((i + 0.1f + rnd.nextFloat() * 0.8f) / layer.count, 0.75f + rnd.nextFloat() * 0.4f) } }
            if (xmas) repeat(110) { flakes += Flake(rnd.nextFloat() * w, -h + rnd.nextFloat() * 2 * h, 0.8f + rnd.nextFloat() * 2f, 0.3f + rnd.nextFloat() * 0.8f, rnd.nextFloat() * 6f) }
        }
        val start = withFrameNanos { it }
        var last = start
        var rocketsFired = 0
        var lit = 0
        var puffed = false
        var lastTick = -1
        var lastBuzz = 0f
        var volleyFired = 0
        var confettiDone = false
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 16_666_667f).coerceIn(0.2f, 3f) // in 60 fps frames
            last = now
            val t = (now - start) / 1_000_000_000f
            val px = w / 360f

            if (xmas) {
                // Tree lights switch on one by one, with a light tick every few lights.
                // Snow thickens into a white-out (0-3.2 s); at 3.2 s the tree springs out of the snow.
                val litNow = ((t - TREE_POP + 0.2f - 0.6f) / 0.07f).toInt().coerceIn(0, TREE_LIGHTS)
                if (litNow > lit) { if (litNow / 4 > lit / 4) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); lit = litNow }
                if (!puffed && t >= TREE_POP) {
                    puffed = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    repeat(70) { puffs += Puff(w / 2 + (rnd.nextFloat() - 0.5f) * 140 * px, h * 0.9f, (rnd.nextFloat() - 0.5f) * 6 * px, -(2f + rnd.nextFloat() * 7f) * px, (3f + rnd.nextFloat() * 6f) * px, 40f + rnd.nextFloat() * 40f) }
                }
                val itP = puffs.iterator()
                while (itP.hasNext()) {
                    val q = itP.next()
                    q.x += q.vx * dt; q.y += q.vy * dt; q.vy += 0.15f * px * dt; q.life -= dt
                    if (q.life <= 0f) itP.remove()
                }
                val st = storm(t)
                for (f in flakes) {
                    f.y += f.v * px * dt * (1f + st * 5f)
                    f.x += (sin(t + f.phase) * 0.3f + st * 2.5f) * dt
                    if (f.y > h || f.x > w + 10) { f.y = -5f; f.x = -w * 0.3f + rnd.nextFloat() * w * 1.3f }
                }
            } else {
                // Odometer wheels roll (ticks), countdown 3-2-1 (ticks), then at 3 s the new year
                // lands with a volley of six different shells and a "brr brr" buzz; then a chakri, an anar and five rockets.
                val tick = if (t < 1.4f) wheelValues(t, season.year).sumOf { floor(it + 0.5f).toInt() } else if (t < 3f) 1000 + ((t - 1.5f) / 0.5f).toInt() else -1
                if (tick >= 0 && tick != lastTick) { lastTick = tick; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                if ((t in 3f..3.6f || t in 3.8f..4.3f) && t - lastBuzz > 0.08f) { lastBuzz = t; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                VOLLEY.forEachIndexed { k, (fx, fy, shell) ->
                    if (k >= volleyFired && t >= 3f + k * 0.12f) { volleyFired = k + 1; flash = if (k == 0) 1f else maxOf(flash, 0.25f); burst(sparks, rnd, w * fx, h * fy, shell, px) }
                }
                // A fixed show, so the sound track (res/raw/festive_newyear) matches what is seen.
                ROCKETS.forEachIndexed { i, r ->
                    if (rocketsFired and (1 shl i) == 0 && t >= r.launch + ROCKET_FLIGHT) {
                        rocketsFired = rocketsFired or (1 shl i)
                        burst(sparks, rnd, w * r.x, h * r.y, r.shell, px); flash = maxOf(flash, 0.25f)
                    }
                }
                val groundY = h * 0.95f
                if (t > 3.6f && t < 6.6f) { // chakri: a spinning wheel on the ground
                    val cx0 = w * 0.2f
                    for (k in 0 until 6) {
                        val a = t * 24f + k * 1.047f
                        sparks += Spark(cx0 + cos(a) * 12 * px, groundY + sin(a) * 12 * px * 0.45f, -sin(a) * 5 * px, cos(a) * 2 * px - 0.8f * px, 20f + rnd.nextFloat() * 14f, if (k % 2 == 1) Gold else Color(0xFF7BDFF2), 0.05f, 0.93f, 2.1f)
                    }
                }
                if (t > 3.8f && t < 6.8f) { // anar: a fountain of sparks
                    val power = minOf(1f, (t - 3.8f) / 0.6f) * minOf(1f, (6.8f - t) / 0.6f)
                    repeat(6) {
                        sparks += Spark(w * 0.8f, groundY - 8 * px, (rnd.nextFloat() * 3.2f - 1.6f) * px, -(4.5f + rnd.nextFloat() * 2.5f) * px * power, 30f + rnd.nextFloat() * 25f, if (rnd.nextFloat() < 0.6f) Color(0xFFFFD27A) else Color.White, 0.16f, 0.985f, 1.5f, strobe = rnd.nextFloat() < 0.3f)
                    }
                }
                val trails = mutableListOf<Spark>()
                val itS = sparks.iterator()
                while (itS.hasNext()) {
                    val p = itS.next()
                    p.x += p.vx * dt; p.y += p.vy * dt
                    p.vy += p.gravity * px * dt
                    val drag = p.drag.pow(dt)
                    p.vx *= drag; p.vy *= drag
                    p.life -= dt
                    if (p.trail && rnd.nextFloat() < 0.5f) trails += Spark(p.x, p.y, 0f, 0f, 25f, p.color, 0.02f, 0.9f, p.radius * 0.5f)
                    if (p.life <= 0f) itS.remove()
                }
                sparks += trails
                flash = (flash - 0.04f * dt).coerceAtLeast(0f)
                if (!confettiDone && t >= 3f) {
                    confettiDone = true
                    repeat(90) { i ->
                        confetti += Confetti(w / 2 + (rnd.nextFloat() - 0.5f) * 80 * px, h * 0.78f, (rnd.nextFloat() - 0.5f) * 8 * px, -(4f + rnd.nextFloat() * 6f) * px, rnd.nextFloat() * 6f, (3f + rnd.nextFloat() * 3f) * px, Lights[i % Lights.size])
                    }
                }
                val itC = confetti.iterator()
                while (itC.hasNext()) {
                    val c = itC.next()
                    c.x += c.vx * dt; c.y += c.vy * dt; c.vy += 0.18f * px * dt; c.rot += 0.2f * dt
                    if (c.y > h + 20) itC.remove()
                }
            }
            time = t
        }
    }

    val t = time
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF07040C))
            .onSizeChanged { canvasSize = it.toSize() }
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val px = w / 360f
            drawRect(
                if (xmas) Brush.verticalGradient(0f to Color(0xFF050A1C), 0.5f to Color(0xFF0B1838), 0.85f to Color(0xFF102A3A), 1f to Color(0xFF1B3B33))
                else Brush.verticalGradient(0f to Color(0xFF07040C), 0.5f to Color(0xFF16121B), 1f to Color(0xFF3A1430)),
            )
            for (s in stars) drawCircle(Color.White.copy(alpha = 0.4f + 0.6f * abs(sin(t * 1.5f + s.phase))), s.r * px, Offset(s.x, s.y))
            if (xmas) {
                forest(pines, t, px)
                if (t >= TREE_POP) {
                    drawRect(Color(0xFF050A1C).copy(alpha = 0.5f * prog(t, TREE_POP, 1f)))
                    val u = prog(t, TREE_POP, 0.65f)
                    translate(0f, (1f - backOut(u)) * h * 0.4f) { tree(t - TREE_POP + 0.2f, px) }
                }
                val ground = Path().apply {
                    moveTo(0f, h); lineTo(0f, h * 0.95f)
                    quadraticTo(w * 0.5f, h * 0.88f, w, h * 0.95f)
                    lineTo(w, h); close()
                }
                drawPath(ground, Color(0xFFE9F1FF))
                for (q in puffs) drawCircle(Color.White.copy(alpha = (q.life / 40f).coerceAtMost(1f)), q.r, Offset(q.x, q.y))
                val st = storm(t)
                for (f in flakes) drawCircle(Color.White.copy(alpha = 0.85f), f.r * px * (1f + st * 2f), Offset(f.x, f.y))
                val whiteOut = if (t < TREE_POP) st.pow(2.2f) else 1f - prog(t, TREE_POP, 0.9f)
                if (whiteOut > 0f) drawRect(Color(0xFFF4F8FF).copy(alpha = whiteOut))
            } else {
                for (r in ROCKETS) {
                    val u = (t - r.launch) / ROCKET_FLIGHT
                    if (u < 0f || u >= 1f) continue
                    val ry = h * 0.9f + (h * r.y - h * 0.9f) * (1f - (1f - u) * (1f - u))
                    drawRect(Color(0x99FFDC96), Offset(w * r.x - px, ry), Size(2 * px, 26 * px))
                    drawCircle(Color(0xFFFFE7A3), 3 * px, Offset(w * r.x, ry))
                }
                val groundY = h * 0.95f
                if (t > 3.6f && t < 6.6f) drawCircle(Color(0xFFFFF6D8), 5 * px, Offset(w * 0.2f, groundY))
                if (t > 3.8f && t < 6.8f) {
                    val ax = w * 0.8f
                    drawPath(Path().apply { moveTo(ax - 8 * px, groundY + 4 * px); lineTo(ax + 8 * px, groundY + 4 * px); lineTo(ax + 3 * px, groundY - 10 * px); lineTo(ax - 3 * px, groundY - 10 * px); close() }, Color(0xFFB5482A))
                }
                for (p in sparks) {
                    var a = (p.life / 60f).coerceIn(0f, 1f)
                    if (p.strobe && Random.nextFloat() > 0.45f) a *= 0.1f
                    drawCircle(p.color.copy(alpha = a), p.radius * px, Offset(p.x, p.y), blendMode = BlendMode.Plus)
                }
                yearCounter(season.year, t, px)
                if (flash > 0f) drawRect(Color(0xFFFFF0D2).copy(alpha = flash * 0.35f))
                for (c in confetti) translate(c.x, c.y) {
                    rotate(c.rot * 57.2958f, pivot = Offset.Zero) { drawRect(c.color, Offset(-c.w / 2, -c.w / 4), Size(c.w, c.w / 2)) }
                }
            }
        }

        // The words wait for the white-out (Christmas) or the countdown (New Year) to finish.
        val d = 1.0f
        val titleIn = prog(t, 2.2f + d, 0.7f)
        val pop = if (titleIn < 1f) 0.7f + 0.3f * (1f - (1f - titleIn).pow(3)) * (1f + 0.15f * sin(titleIn * PI.toFloat())) else 1f
        val shine = ((t - 3.3f - d) / 3f).let { it - floor(it) }
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Text("AMPLI", color = Peach.copy(alpha = prog(t, 3.6f + d, 1f)), fontSize = 11.sp, letterSpacing = 5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            // 3D title: darker gold copies stacked underneath give it depth; it pops up tilting forward.
            Box(
                Modifier.graphicsLayer {
                    alpha = titleIn; scaleX = pop; scaleY = pop
                    rotationX = 70f * (1f - titleIn); translationY = (1f - titleIn) * 90f; cameraDistance = 12f * density
                },
                contentAlignment = Alignment.Center,
            ) {
                val depth = listOf(Color(0xFF66390A), Color(0xFF874F10), Color(0xFFA8681A), Color(0xFFC98A2A))
                depth.forEachIndexed { i, c ->
                    Text(
                        title, color = c, fontSize = 40.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = true), shadow = if (i == 0) Shadow(Color(0xAA000000), Offset(0f, 14f), 18f) else null),
                        modifier = Modifier.graphicsLayer { translationY = (depth.size - i) * 1.5f * density },
                    )
                }
                Text(
                    title,
                    style = TextStyle(
                        brush = Brush.linearGradient(
                            listOf(Color(0xFFB8741A), Color(0xFFFFE7A3), Gold, Color(0xFFFFF6D8), Gold, Color(0xFFB8741A)),
                            start = Offset(-600f + 1600f * shine, 0f), end = Offset(200f + 1600f * shine, 0f),
                        ),
                        shadow = Shadow(Color(0x66FF9F1C), blurRadius = 24f),
                        fontSize = 40.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            FadeUp(prog(t, 2.9f + d, 1f)) {
                Text(message, color = Cream, fontSize = 15.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 300.dp))
            }
            Spacer(Modifier.height(8.dp))
            FadeUp(prog(t, 3.3f + d, 1f)) { Text(stringResource(R.string.festive_sig), color = Color(0xFFE0B98A), fontSize = 13.sp, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(20.dp))
            val btnIn = prog(t, 4f + d, 0.8f)
            val pulse = if (xmas && t > 5.8f) ((t - 5.8f) / 2f).let { it - floor(it) } else 0f
            val cta = stringResource(R.string.festive_cta)
            FadeUp(btnIn) {
                Box(contentAlignment = Alignment.Center) {
                    if (pulse > 0f) Box(
                        Modifier
                            .graphicsLayer { scaleX = 1f + pulse * 0.25f; scaleY = 1f + pulse * 0.5f; alpha = (1f - pulse) * 0.6f }
                            .clip(RoundedCornerShape(50)).background(Gold)
                            .padding(horizontal = 28.dp, vertical = 13.dp),
                    ) { Text(cta, color = Color.Transparent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (xmas) Brush.verticalGradient(listOf(Color(0xFFFFD36E), Color(0xFFF08A24)))
                                else Brush.verticalGradient(listOf(Color(0xFFFF7A9C), Rose)),
                            )
                            .clickable(enabled = btnIn > 0.5f, onClick = onDone)
                            .padding(horizontal = 28.dp, vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(cta, color = if (xmas) Color(0xFF3A1405) else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            // Keep the words above the tree / year counter drawn in the lower part of the screen.
            Spacer(Modifier.fillMaxHeight(if (xmas) 0.4f else 0.3f))
        }
        // Skip: closes the greeting at any moment.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .systemBarsPadding()
                .padding(12.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f))
                .clickable(onClickLabel = stringResource(R.string.welcome_skip), onClick = onDone),
            contentAlignment = Alignment.Center,
        ) { Text("✕", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun FadeUp(p: Float, content: @Composable () -> Unit) {
    Box(Modifier.graphicsLayer { alpha = p; translationY = (1f - p) * 30f }) { content() }
}

/** Christmas tree with lights that switch on one by one, a star on top and three gifts. */
private fun DrawScope.tree(t: Float, px: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val base = h * 0.9f
    val top = h * 0.66f
    drawRect(Brush.radialGradient(listOf(Color(0xFFFFC85A).copy(alpha = 0.25f * prog(t, 0.5f, 2f)), Color.Transparent), center = Offset(cx, base), radius = w * 0.7f))
    for (k in 0 until TREE_TIERS) {
        val y0 = top + (base - top) * k / TREE_TIERS - 10 * px
        val y1 = top + (base - top) * (k + 1) / TREE_TIERS + 6 * px
        val hw = (18 + k * 17) * px
        drawPath(Path().apply { moveTo(cx, y0); lineTo(cx + hw, y1); lineTo(cx - hw, y1); close() }, if (k % 2 == 1) Color(0xFF14532D) else Color(0xFF166534))
    }
    drawRect(Color(0xFF5B3417), Offset(cx - 8 * px, base), Size(16 * px, 16 * px))
    var i = 0
    for (k in 0 until TREE_TIERS) {
        val y = top + (base - top) * (k + 0.75f) / TREE_TIERS
        val hw = (12 + k * 15) * px
        val m = 3 + k
        for (j in 0 until m) {
            val lx = cx - hw + 2 * hw * j / (m - 1)
            val lit = prog(t, 0.6f + i * 0.07f, 0.25f)
            i++
            if (lit > 0f) {
                val c = Lights[i % Lights.size]
                val a = lit * (0.6f + 0.4f * abs(sin(t * 3 + i)))
                drawCircle(c.copy(alpha = a * 0.5f), 7 * px, Offset(lx, y))
                drawCircle(c.copy(alpha = a), 2.6f * px, Offset(lx, y))
            }
        }
    }
    val s = prog(t, 2f, 0.6f)
    if (s > 0f) translate(cx, top - 12 * px) {
        drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.6f * s), Color.Transparent), center = Offset.Zero, radius = 26 * px), 26 * px, Offset.Zero)
        rotate(t * 0.4f * 57.2958f, pivot = Offset.Zero) {
            val star = Path()
            for (q in 0 until 10) {
                val r = (if (q % 2 == 1) 6 else 15) * px * s
                val a = q * PI / 5
                val p = Offset((sin(a) * r).toFloat(), (-cos(a) * r).toFloat())
                if (q == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
            }
            star.close()
            drawPath(star, Color(0xFFFFE7A3))
        }
    }
    val gifts = listOf(Triple(-70f, Rose, Gold), Triple(58f, Color(0xFF2A6FDB), Cream), Triple(-36f, Gold, Rose))
    gifts.forEachIndexed { q, (dx, box, ribbon) ->
        val a = prog(t, 0.3f + q * 0.15f, 0.5f)
        if (a <= 0f) return@forEachIndexed
        val gw = (if (q == 2) 22 else 28) * px
        val gx = cx + dx * px
        val gy = base + 16 * px - gw * a
        drawRect(box.copy(alpha = a), Offset(gx - gw / 2, gy), Size(gw, gw))
        drawRect(ribbon.copy(alpha = a), Offset(gx - 2 * px, gy), Size(4 * px, gw))
        drawRect(ribbon.copy(alpha = a), Offset(gx - gw / 2, gy + gw / 2 - 2 * px), Size(gw, 4 * px))
    }
}

/** The opening volley at 3 s: (x, y) as fractions of the screen, and the shell. */
private val VOLLEY = listOf(
    Triple(0.2f, 0.18f, Shell.PEONY), Triple(0.8f, 0.16f, Shell.RING), Triple(0.5f, 0.1f, Shell.CRACKLE),
    Triple(0.33f, 0.3f, Shell.WILLOW), Triple(0.68f, 0.3f, Shell.DOUBLE), Triple(0.5f, 0.24f, Shell.PALM),
)

private fun burst(out: MutableList<Spark>, rnd: Random, x: Float, y: Float, shell: Shell, px: Float) {
    val c1 = Lights[rnd.nextInt(Lights.size)]
    val c2 = Lights[rnd.nextInt(Lights.size)]
    fun add(n: Int, make: (Int, Double) -> Spark) { for (i in 0 until n) out += make(i, 2 * PI * i / n) }
    fun s(a: Double, speed: Float, color: Color, life: Float = 90f + rnd.nextFloat() * 30f, g: Float = 0.06f, drag: Float = 0.975f, r: Float = 2.4f, strobe: Boolean = false, trail: Boolean = false) =
        Spark(x, y, (cos(a) * speed * px).toFloat(), (sin(a) * speed * px).toFloat(), life, color, g, drag, r, strobe, trail)
    when (shell) {
        Shell.PEONY -> add(70) { i, a -> s(a, 3f + rnd.nextFloat() * 4.5f, if (i % 3 == 0) c2 else c1) }
        Shell.RING -> add(48) { _, a -> s(a, 6.2f, c1, r = 2.8f) }
        Shell.DOUBLE -> { add(40) { _, a -> s(a, 7f, c1) }; add(30) { _, a -> s(a + 0.1, 3.5f, c2) } }
        Shell.WILLOW -> add(90) { _, a -> s(a, 1.5f + rnd.nextFloat() * 3.5f, Color(0xFFFFD27A), 150f + rnd.nextFloat() * 40f, 0.035f, 0.985f, 1.8f, trail = true) }
        Shell.CRACKLE -> add(130) { _, _ -> s(rnd.nextDouble() * 2 * PI, 1f + rnd.nextFloat() * 5.5f, if (rnd.nextBoolean()) Color.White else Color(0xFFFFE7A3), 50f + rnd.nextFloat() * 30f, r = 1.6f, strobe = true) }
        Shell.PALM -> add(12) { _, a -> s(a, 7f + rnd.nextFloat() * 1.5f, Gold, 100f, 0.09f, r = 4f, trail = true) }
    }
}

private fun easeOut(u: Float) = 1f - (1f - u).pow(3)
private fun backOut(u: Float): Float { val c = 2.2f; val v = u - 1f; return 1f + (c + 1f) * v * v * v + c * v * v }

/** Wheel positions (7.0 shows "7"): all four roll bottom-to-top and settle on the old year one by one. */
private fun wheelValues(t: Float, year: Int): List<Float> {
    val old = (year - 1).toString().padStart(4, '0').takeLast(4)
    val stops = floatArrayOf(0.9f, 1.15f, 1.4f, 1.4f)
    val spins = floatArrayOf(22f, 30f, 38f, 46f)
    return old.mapIndexed { i, ch ->
        var v = (ch - '0') - (1f - easeOut(minOf(1f, t / stops[i]))) * spins[i]
        if (i == 3 && t >= 2.5f && t < 3f) v += 0.05f * sin(t * 40f)
        v
    }
}

/** Each digit has its own colour on the wheels. */
private val DIGIT_COLORS = listOf(
    Color(0xFFFF5E7E), Color(0xFFFF9F1C), Color(0xFFFFC857), Color(0xFFB8F26A), Color(0xFF2EC4B6),
    Color(0xFF7BDFF2), Color(0xFF7C9BFF), Color(0xFFF7AEF8), Color(0xFFC77DFF), Color(0xFFFF7AB6),
)

/** One odometer wheel: digits on a drum seen through a window, at position [v] (7.0 shows "7"). */
private fun DrawScope.wheel(cx: Float, cy: Float, w: Float, h: Float, v: Float, hot: Boolean, px: Float, paint: Paint) {
    val left = cx - w / 2
    val top = cy - h / 2
    val corner = androidx.compose.ui.geometry.CornerRadius(8 * px)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF05030A), Color(0xFF2A2233), Color(0xFF05030A)), startY = top, endY = top + h), Offset(left, top), Size(w, h), corner)
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        nc.save()
        nc.clipRect(left, top, left + w, top + h)
        val radius = h * 0.72f
        val f = floor(v).toInt()
        for (k in f - 2..f + 2) {
            val ang = (k - v) * 0.95f
            if (abs(ang) >= PI / 2) continue
            val c = cos(ang)
            val centre = abs(k - v) < 0.5f
            val digitColor = DIGIT_COLORS[(k % 10 + 10) % 10]
            paint.color = digitColor.copy(alpha = c * c * c).toArgb()
            if (hot && centre) paint.setShadowLayer(22 * px, 0f, 0f, digitColor.toArgb()) else paint.clearShadowLayer()
            nc.save()
            nc.translate(cx, cy + sin(ang) * radius)
            nc.scale(1f, c)
            nc.drawText(((k % 10 + 10) % 10).toString(), 0f, -(paint.ascent() + paint.descent()) / 2, paint)
            nc.restore()
        }
        paint.clearShadowLayer()
        nc.restore()
    }
    drawRect(
        Brush.verticalGradient(0f to Color(0xE6000000), 0.28f to Color.Transparent, 0.72f to Color.Transparent, 1f to Color(0xE6000000), startY = top, endY = top + h),
        Offset(left, top), Size(w, h),
    )
    drawRoundRect(if (hot) Gold else Gold.copy(alpha = 0.45f), Offset(left, top), Size(w, h), corner, style = androidx.compose.ui.graphics.drawscope.Stroke(2 * px))
}

/**
 * The year as an odometer near the bottom, four coloured wheels rolling; a big 3-2-1
 * counts down in the middle; at 3 s the last wheel clicks to the new year and everything turns gold.
 */
private fun DrawScope.yearCounter(year: Int, t: Float, px: Float) {
    val cx = size.width / 2
    val y = size.height * 0.78f
    val w = 52 * px
    val h = 76 * px
    val gap = 8 * px
    val total = 4 * w + 3 * gap
    val landed = t >= 3f
    // The last wheel clicks to the new year at 3 s, and the whole number pops.
    val values = wheelValues(t, year).mapIndexed { i, v -> if (i == 3 && landed) v + backOut(prog(t, 3f, 0.35f)) else v }
    val pop = if (landed) 1f + 0.35f * sin(prog(t, 3f, 0.45f) * PI.toFloat()) else 1f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 50 * px
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    withTransform({ scale(pop, pop, Offset(cx, y)) }) {
        values.forEachIndexed { i, v -> wheel(cx - total / 2 + i * (w + gap) + w / 2, y, w, h, v, landed, px, paint) }
    }
    if (t >= 1.5f && t < 3f) drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        val k = ((t - 1.5f) / 0.5f).toInt()
        val f = ((t - 1.5f) % 0.5f) / 0.5f
        val sc = 1.4f - 0.4f * minOf(1f, f * 3f)
        val big = Paint(paint).apply {
            textSize = 130 * px
            color = Color(0xFFFFE7A3).copy(alpha = if (f < 0.8f) 1f else (1f - f) * 5f).toArgb()
            setShadowLayer(30 * px, 0f, 0f, Color(0xFFFF7A9C).toArgb())
        }
        nc.save()
        nc.translate(cx, size.height * 0.45f)
        nc.scale(sc, sc)
        nc.drawText((3 - k).toString(), 0f, -(big.ascent() + big.descent()) / 2, big)
        nc.restore()
    }
}

/** Plays the season's short sound (silent when the phone is on silent or vibrate) (Christmas bells / New Year ticks, countdown and fireworks) once. */
@Composable
private fun FestiveSound(xmas: Boolean) {
    val context = LocalContext.current
    DisposableEffect(xmas) {
        // Respect silent / vibrate mode: the greeting then plays without sound.
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val silent = audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL
        val player = if (silent) null else runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                context.resources.openRawResourceFd(if (xmas) R.raw.festive_xmas else R.raw.festive_newyear).use {
                    setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
                setVolume(0.8f, 0.8f)
                prepare()
                start()
            }
        }.getOrNull()
        onDispose { runCatching { player?.stop() }; player?.release() }
    }
}
