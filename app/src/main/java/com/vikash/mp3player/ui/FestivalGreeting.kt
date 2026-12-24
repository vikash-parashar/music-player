package com.vikash.mp3player.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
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
import java.util.Locale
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
private class Rocket(val x: Float, var y: Float, val vy: Float, val targetY: Float, val shell: Shell)
private class Confetti(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, val w: Float, val color: Color)

/** 0..1 progress of [t] between [start] and [start] + [dur]. */
private fun prog(t: Float, start: Float, dur: Float) = ((t - start) / dur).coerceIn(0f, 1f)

private const val TREE_TIERS = 6
private const val TREE_LIGHTS = 3 + 4 + 5 + 6 + 7 + 8 // lights per tier: 3 + tier

@Composable
fun FestiveGreetingScreen(season: FestivalGreeting.Season, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val xmas = season.kind == FestivalGreeting.Kind.CHRISTMAS
    val haptic = LocalHapticFeedback.current
    val title = if (xmas) stringResource(R.string.xmas_title) else stringResource(R.string.newyear_title, season.year)
    val message = if (xmas) stringResource(R.string.xmas_msg) else stringResource(R.string.newyear_msg, season.year)
    FestiveVoice("$title. $message")

    var time by remember { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(Size.Zero) }
    var flash by remember { mutableFloatStateOf(0f) }
    val rnd = remember { Random(24122026) }
    val stars = remember { mutableListOf<Star>() }
    val flakes = remember { mutableListOf<Flake>() }
    val sparks = remember { mutableListOf<Spark>() }
    val rockets = remember { mutableListOf<Rocket>() }
    val confetti = remember { mutableListOf<Confetti>() }

    LaunchedEffect(canvasSize) {
        if (canvasSize == Size.Zero) return@LaunchedEffect
        val w = canvasSize.width
        val h = canvasSize.height
        if (stars.isEmpty()) {
            repeat(80) { stars += Star(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.55f, 0.4f + rnd.nextFloat() * 1.2f, rnd.nextFloat() * 6f) }
            if (xmas) repeat(110) { flakes += Flake(rnd.nextFloat() * w, -h + rnd.nextFloat() * 2 * h, 0.8f + rnd.nextFloat() * 2f, 0.3f + rnd.nextFloat() * 0.8f, rnd.nextFloat() * 6f) }
        }
        val start = withFrameNanos { it }
        var last = start
        var lastRocket = 0f
        var lit = 0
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
                val litNow = ((t - 0.6f) / 0.07f).toInt().coerceIn(0, TREE_LIGHTS)
                if (litNow > lit) { if (litNow / 4 > lit / 4) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); lit = litNow }
                for (f in flakes) {
                    f.y += f.v * px * dt
                    f.x += sin(t + f.phase) * 0.3f * dt
                    if (f.y > h) { f.y = -5f; f.x = rnd.nextFloat() * w }
                }
            } else {
                // Last digit rolls 0..6 (ticks), countdown 3-2-1 (ticks), then at 3 s the new year
                // lands with a volley of six different shells and a "brr brr" buzz.
                val tick = if (t < 1.4f) (t / 0.2f).toInt() else if (t < 3f) 10 + ((t - 1.5f) / 0.5f).toInt() else -1
                if (tick >= 0 && tick != lastTick) { lastTick = tick; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                if ((t in 3f..3.6f || t in 3.8f..4.3f) && t - lastBuzz > 0.08f) { lastBuzz = t; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                VOLLEY.forEachIndexed { k, (fx, fy, shell) ->
                    if (k >= volleyFired && t >= 3f + k * 0.12f) { volleyFired = k + 1; flash = if (k == 0) 1f else maxOf(flash, 0.25f); burst(sparks, rnd, w * fx, h * fy, shell, px) }
                }
                if (t > 4.2f && t - lastRocket > 1f) {
                    lastRocket = t
                    rockets += Rocket(w * (0.15f + rnd.nextFloat() * 0.7f), h * 0.7f, -(9f + rnd.nextFloat() * 3f) * px, h * (0.08f + rnd.nextFloat() * 0.22f), SHELLS[rnd.nextInt(SHELLS.size)])
                }
                val itR = rockets.iterator()
                while (itR.hasNext()) {
                    val r = itR.next()
                    r.y += r.vy * dt
                    if (r.y <= r.targetY) { itR.remove(); burst(sparks, rnd, r.x, r.y, r.shell, px); flash = maxOf(flash, 0.25f) }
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
                        confetti += Confetti(w / 2 + (rnd.nextFloat() - 0.5f) * 80 * px, h * 0.84f, (rnd.nextFloat() - 0.5f) * 8 * px, -(4f + rnd.nextFloat() * 6f) * px, rnd.nextFloat() * 6f, (3f + rnd.nextFloat() * 3f) * px, Lights[i % Lights.size])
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
                tree(t, px)
                for (f in flakes) drawCircle(Color.White.copy(alpha = 0.85f), f.r * px, Offset(f.x, f.y))
                val ground = Path().apply {
                    moveTo(0f, h); lineTo(0f, h * 0.95f)
                    quadraticTo(w * 0.5f, h * 0.9f, w, h * 0.95f)
                    lineTo(w, h); close()
                }
                drawPath(ground, Color(0xFFE9F1FF))
            } else {
                for (r in rockets) {
                    drawRect(Color(0x80FFDC96), Offset(r.x - px, r.y), Size(2 * px, 24 * px))
                    drawCircle(Gold, 3 * px, Offset(r.x, r.y))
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

        // On New Year the words wait for the countdown to finish.
        val d = if (xmas) 0f else 1.1f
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
            Text(
                title,
                style = TextStyle(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFB8741A), Color(0xFFFFE7A3), Gold, Color(0xFFFFF6D8), Gold, Color(0xFFB8741A)),
                        start = Offset(-600f + 1600f * shine, 0f), end = Offset(200f + 1600f * shine, 0f),
                    ),
                    shadow = Shadow(Color(0x99FF9F1C), blurRadius = 28f),
                    fontSize = 40.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                modifier = Modifier.graphicsLayer { alpha = titleIn; scaleX = pop; scaleY = pop },
            )
            Spacer(Modifier.height(12.dp))
            FadeUp(prog(t, 2.9f + d, 1f)) {
                Text(message, color = Cream, fontSize = 15.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 300.dp))
            }
            Spacer(Modifier.height(8.dp))
            FadeUp(prog(t, 3.3f + d, 1f)) { Text(stringResource(R.string.festive_sig), color = Color(0xFFE0B98A), fontSize = 13.sp, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(20.dp))
            val btnIn = prog(t, 4f + d, 0.8f)
            val pulse = if (xmas && t > 4.8f) ((t - 4.8f) / 2f).let { it - floor(it) } else 0f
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
            Spacer(Modifier.fillMaxHeight(if (xmas) 0.4f else 0.24f))
        }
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

private val SHELLS = Shell.values()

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

/**
 * The year near the bottom: its last digit rolls 0..6, a big 3-2-1 counts down in the middle,
 * and at 3 s the new year's digit slams in, glowing gold.
 */
private fun DrawScope.yearCounter(year: Int, t: Float, px: Float) {
    val cx = size.width / 2
    val y = size.height * 0.84f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 64 * px
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val head = (year / 10).toString()
    val last = year % 10
    val prev = (last + 9) % 10
    val digit = when {
        t < 1.4f -> minOf(prev, (t / 0.2f).toInt())
        t < 3f -> prev
        else -> last
    }
    val landed = t >= 3f
    val scale = if (landed) 1f + 0.6f * (1f - (t - 3f) / 0.35f).coerceIn(0f, 1f) else 1f
    val headW = paint.measureText(head)
    val digitW = paint.measureText("0")
    val left = cx - (headW + digitW) / 2
    val base = y - (paint.ascent() + paint.descent()) / 2
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        paint.color = Color.White.copy(alpha = 0.9f).toArgb()
        nc.drawText(head, left + headW / 2, base, paint)
        nc.save()
        nc.translate(left + headW + digitW / 2, y)
        nc.scale(scale, scale)
        paint.color = (if (landed) Gold else Color(0xFFFF7A9C)).toArgb()
        if (landed) paint.setShadowLayer(24 * px, 0f, 0f, Gold.toArgb())
        nc.drawText(digit.toString(), 0f, base - y, paint)
        nc.restore()
        paint.clearShadowLayer()
        if (t >= 1.5f && t < 3f) {
            val k = ((t - 1.5f) / 0.5f).toInt()
            val f = ((t - 1.5f) % 0.5f) / 0.5f
            val sc = 1.4f - 0.4f * minOf(1f, f * 3f)
            val big = Paint(paint).apply {
                textSize = 130 * px
                color = Color(0xFFFFE7A3).copy(alpha = if (f < 0.8f) 1f else (1f - f) * 5f).toArgb()
                setShadowLayer(30 * px, 0f, 0f, Color(0xFFFF7A9C).toArgb())
            }
            val cy = size.height * 0.42f
            nc.save()
            nc.translate(cx, cy)
            nc.scale(sc, sc)
            nc.drawText((3 - k).toString(), 0f, -(big.ascent() + big.descent()) / 2, big)
            nc.restore()
        }
    }
}

/**
 * Speaks the wish with the phone's own text-to-speech voice in the app's language.
 * Starts as the title appears; stops when the screen closes. If the phone has no voice
 * for that language, the screen stays silent rather than reading it with a wrong voice.
 */
@Composable
private fun FestiveVoice(line: String) {
    val context = LocalContext.current
    val locale: Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    DisposableEffect(line) {
        val handler = Handler(Looper.getMainLooper())
        var tts: TextToSpeech? = null
        var released = false
        tts = TextToSpeech(context.applicationContext, TextToSpeech.OnInitListener init@{ status ->
            val engine = tts
            if (released || engine == null || status != TextToSpeech.SUCCESS) return@init
            val ok = engine.setLanguage(locale)
            if (ok == TextToSpeech.LANG_MISSING_DATA || ok == TextToSpeech.LANG_NOT_SUPPORTED) return@init
            engine.setSpeechRate(0.92f)
            engine.setPitch(1.05f)
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            handler.postDelayed({
                if (!released) engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "festive_wish")
            }, 2200L)
        })
        onDispose {
            released = true
            handler.removeCallbacksAndMessages(null)
            tts?.stop()
            tts?.shutdown()
        }
    }
}
