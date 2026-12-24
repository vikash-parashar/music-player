package com.vikash.mp3player.ui.skin

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.vikash.mp3player.R
import androidx.compose.ui.platform.LocalContext
import com.vikash.mp3player.data.UiSkin
import kotlin.math.PI
import kotlin.math.sin

/*
 * Moving backgrounds for the Pro mood looks (owner, 2026-12-24). All original drawings: dunes and a
 * low sun (Desert Dusk), a slow emerald "time ring" (Iron Emerald), and two worlds meeting with soft
 * gold lightning on the left and a retro green signal on the right (Collision Mode).
 *
 * Kept gentle on purpose: effects sit in the top part of the screen behind the content, lightning
 * never flashes the whole screen and strikes at most once every few seconds. In Battery Saver, or
 * when the phone has animations turned off, the picture stays still.
 */

/** 0..1 looping clock for the mood effects, or a still value when motion should stay off. */
@Composable
fun rememberMoodClock(): State<Float> {
    val ctx = LocalContext.current
    val lite = com.vikash.mp3player.ui.LocalLiteMode.current
    val still = lite || remember(ctx) { motionOff(ctx) }
    if (still) return remember { mutableFloatStateOf(0.3f) }
    val t = rememberInfiniteTransition(label = "mood")
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart), label = "moodClock")
}

private fun motionOff(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
    if (pm?.isPowerSaveMode == true) return true
    return runCatching {
        android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

/** Two rotating Earth strips (36 frames of 160 px, from NASA Blue/Black Marble) for Collision Mode. */
class MoodEarths(val gold: ImageBitmap, val green: ImageBitmap)

@Composable
fun rememberMoodEarths(): MoodEarths {
    val gold = ImageBitmap.imageResource(R.drawable.mood_earth_gold)
    val green = ImageBitmap.imageResource(R.drawable.mood_earth_green)
    return remember(gold, green) { MoodEarths(gold, green) }
}

private const val EARTH_FRAMES = 36

fun DrawScope.drawMoodEffect(skin: UiSkin, t: Float, earths: MoodEarths? = null) {
    when (skin) {
        UiSkin.Dusk -> drawDusk(t)
        UiSkin.Emerald -> drawTimeRing(t)
        UiSkin.Collision -> drawCollision(t, earths)
        else -> Unit
    }
}

private fun wave(t: Float, cycles: Int = 1) = sin(2 * PI * t * cycles).toFloat()

/** A low sun with a breathing halo over two dune lines, in the top third. */
private fun DrawScope.drawDusk(t: Float) {
    val w = size.width
    val h = size.height * 0.34f
    val sun = Offset(w * 0.7f, h * 0.55f)
    val r = w * 0.16f
    drawCircle(Color(0xFFF2B36B).copy(alpha = 0.10f + 0.06f * wave(t, 3)), r * 1.6f, sun)
    drawCircle(Color(0xFFE8792B).copy(alpha = 0.55f), r, sun)
    val drift = w * 0.03f * wave(t)
    fun dune(y: Float, amp: Float, color: Color) {
        val p = Path().apply {
            moveTo(0f, y)
            cubicTo(w * 0.25f + drift, y - amp, w * 0.55f + drift, y + amp, w, y - amp * 0.4f)
            lineTo(w, h * 1.25f); lineTo(0f, h * 1.25f); close()
        }
        drawPath(p, color)
    }
    dune(h * 0.78f, h * 0.10f, Color(0xFF8C4A22).copy(alpha = 0.55f))
    dune(h * 0.95f, h * 0.08f, Color(0xFFC9874F).copy(alpha = 0.35f))
    // fade into the plain background so lists stay easy to read
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF1B110C), startY = h * 0.8f, endY = h * 1.3f), topLeft = Offset(0f, h * 0.8f))
}

/** Emerald rings: one turns steadily, the other slows, rewinds a little, then catches up. */
private fun DrawScope.drawTimeRing(t: Float) {
    val w = size.width
    val c = Offset(w * 0.78f, size.height * 0.12f)
    val r = w * 0.30f
    val green = Color(0xFF22B573)
    rotate(t * 360f, c) {
        drawCircle(green.copy(alpha = 0.28f), r, c, style = Stroke(width = 3f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 22f))))
    }
    // time bend: forward, a short rewind, forward again
    val bend = when {
        t < 0.4f -> t / 0.4f * 200f
        t < 0.55f -> 200f - (t - 0.4f) / 0.15f * 40f
        else -> 160f + (t - 0.55f) / 0.45f * 200f
    }
    rotate(-bend, c) {
        drawCircle(Color(0xFF7FE0B0).copy(alpha = 0.22f), r * 0.7f, c, style = Stroke(width = 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(60f, 14f, 4f, 14f))))
        drawLine(Color(0xFF7FE0B0).copy(alpha = 0.35f), c, Offset(c.x, c.y - r * 0.62f), strokeWidth = 3f, cap = StrokeCap.Round)
    }
    drawCircle(green.copy(alpha = 0.25f + 0.2f * wave(t, 6)), r * 0.08f, c)
    // the emerald seam across the steel
    drawLine(green.copy(alpha = 0.18f + 0.12f * wave(t, 4)), Offset(0f, size.height * 0.26f), Offset(w, size.height * 0.16f), strokeWidth = 4f)
}

/** Two worlds meeting: gold storm on the left, retro green signal on the right, a seam between. */
private fun DrawScope.drawEarth(img: ImageBitmap, t: Float, turns: Int, center: Offset, diam: Float) {
    val fw = img.width / EARTH_FRAMES
    val f = ((t * turns * EARTH_FRAMES).toInt()) % EARTH_FRAMES
    val d = diam.toInt()
    drawImage(
        img, srcOffset = IntOffset(f * fw, 0), srcSize = IntSize(fw, img.height),
        dstOffset = IntOffset((center.x - d / 2f).toInt(), (center.y - d / 2f).toInt()), dstSize = IntSize(d, d),
    )
}

private fun DrawScope.drawCollision(t: Float, earths: MoodEarths?) {
    val w = size.width
    val h = size.height * 0.36f
    val push = w * 0.02f * wave(t, 2)
    val gold = Color(0xFFF5C451)
    val green = Color(0xFF3BE08A)
    val r = w * 0.24f
    val left = Offset(w * 0.31f + push, h * 0.55f)
    val right = Offset(w * 0.69f - push, h * 0.55f)
    if (earths != null) {
        // Real Earth on both sides, turning at slightly different speeds; the strip includes the glow.
        drawEarth(earths.gold, t, 4, left, r * 2.25f)
        drawEarth(earths.green, t, 3, right, r * 2.25f)
    } else {
        drawCircle(gold.copy(alpha = 0.35f), r, left, style = Stroke(2f))
        drawCircle(green.copy(alpha = 0.40f), r, right, style = Stroke(2f))
    }
    // retro scan lines on the right half, rolling down
    val step = 10f
    var y = (t * 12 % 1f) * step
    while (y < h) { drawLine(green.copy(alpha = 0.07f), Offset(w * 0.5f, y), Offset(w, y), strokeWidth = 2f); y += step }
    // glowing seam in the middle
    val seam = Path().apply {
        moveTo(w * 0.5f, h * 0.15f); lineTo(w * 0.49f, h * 0.38f); lineTo(w * 0.515f, h * 0.55f); lineTo(w * 0.488f, h * 0.75f); lineTo(w * 0.505f, h * 0.95f)
    }
    drawPath(seam, Color(0xFFFFF4D6).copy(alpha = 0.45f + 0.35f * wave(t, 5)), style = Stroke(3f, join = StrokeJoin.Round))
    // soft gold lightning on the left, twice per loop, short and never full screen
    val strike = listOf(0.18f, 0.66f).maxOf { s -> (1f - kotlin.math.abs(t - s) / 0.012f).coerceIn(0f, 1f) }
    if (strike > 0f) {
        val bolt = Path().apply {
            moveTo(w * 0.14f, 0f); lineTo(w * 0.19f, h * 0.22f); lineTo(w * 0.15f, h * 0.23f); lineTo(w * 0.23f, h * 0.48f); lineTo(w * 0.19f, h * 0.49f); lineTo(w * 0.30f, h * 0.78f)
        }
        drawRect(gold.copy(alpha = 0.06f * strike), size = androidx.compose.ui.geometry.Size(w * 0.5f, h))
        drawPath(bolt, gold.copy(alpha = 0.9f * strike), style = Stroke(4f, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF0B0A10), startY = h * 0.8f, endY = h * 1.3f), topLeft = Offset(0f, h * 0.8f))
}
