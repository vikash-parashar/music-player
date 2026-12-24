package com.vikash.mp3player.ui.skin

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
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

/**
 * The Collision story (smoke, Earths, collision, pieces, new world) drawn in Now Playing's picture
 * slot, in a rounded frame, following the song through [LocalSongProgress].
 */
@Composable
fun CollisionStage(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val mood = rememberMoodClock()
    val earths = rememberMoodEarths()
    val song = LocalSongProgress.current
    androidx.compose.foundation.Canvas(
        modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(
                Brush.horizontalGradient(listOf(Color(0xFF241B08), Color(0xFF0B0A10), Color(0xFF07201A))),
            ),
    ) {
        drawMoodEffect(UiSkin.Collision, mood.value, earths, song.value, story = true, storyHeight = 1f)
    }
}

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

internal fun motionOff(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
    if (pm?.isPowerSaveMode == true) return true
    return runCatching {
        android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

/** Two rotating Earth strips (36 frames of 160 px, from NASA Blue/Black Marble) for Collision Mode. */
class MoodEarths(val gold: ImageBitmap, val green: ImageBitmap, val goldPiece: ImageBitmap, val greenPiece: ImageBitmap, val goldSmoke: ImageBitmap, val greenSmoke: ImageBitmap)

@Composable
fun rememberMoodEarths(): MoodEarths {
    val gold = ImageBitmap.imageResource(R.drawable.mood_earth_gold)
    val green = ImageBitmap.imageResource(R.drawable.mood_earth_green)
    val goldPiece = ImageBitmap.imageResource(R.drawable.mood_earth_gold_piece)
    val greenPiece = ImageBitmap.imageResource(R.drawable.mood_earth_green_piece)
    val goldSmoke = ImageBitmap.imageResource(R.drawable.mood_smoke_gold)
    val greenSmoke = ImageBitmap.imageResource(R.drawable.mood_smoke_green)
    return remember(gold, green, goldPiece, greenPiece, goldSmoke, greenSmoke) { MoodEarths(gold, green, goldPiece, greenPiece, goldSmoke, greenSmoke) }
}

private const val EARTH_FRAMES = 36

fun DrawScope.drawMoodEffect(skin: UiSkin, t: Float, earths: MoodEarths? = null, song: SongProgress = SongProgress(), story: Boolean = true, storyHeight: Float = 0.36f) {
    when (skin) {
        UiSkin.Dusk -> drawDusk(t)
        UiSkin.Emerald -> drawTimeRing(t)
        UiSkin.Collision -> if (story) drawCollision(t, earths, song, storyHeight) else drawCollisionCalm(t)
        UiSkin.Romance -> drawRomance(t)
        UiSkin.Siren -> drawSiren(t)
        UiSkin.Quest -> drawQuest(t)
        else -> Unit
    }
}

private fun wave(t: Float, cycles: Int = 1) = sin(2 * PI * t * cycles).toFloat()

/**
 * The Collision look behind the lists (Home, playlists, audio, video, settings): gold light from
 * the top-left, green from the top-right, faint green scan lines, two edge lines and a few embers
 * drifting up. Quiet enough that every row stays easy to read; the Earth story is for Now Playing.
 */
private fun DrawScope.drawCollisionCalm(t: Float) {
    val w = size.width
    val h = size.height
    val gold = Color(0xFFF5C451)
    val green = Color(0xFF3BE08A)
    drawRect(Brush.radialGradient(listOf(gold.copy(alpha = 0.20f), Color.Transparent), Offset(0f, 0f), w * 0.9f))
    drawRect(Brush.radialGradient(listOf(green.copy(alpha = 0.18f), Color.Transparent), Offset(w, 0f), w * 0.9f))
    // scan lines on the green half, drifting down slowly and fading out
    val step = 6f * density
    val shift = (t * 10f % 1f) * step
    var y = shift
    val band = h * 0.28f
    while (y < band) {
        val a = 0.06f * (1f - y / band)
        drawRect(green.copy(alpha = a), Offset(w * 0.5f, y), androidx.compose.ui.geometry.Size(w * 0.5f, 2f * density))
        y += step
    }
    // edge lines
    val edge = 3f * density
    drawRect(Brush.verticalGradient(listOf(gold.copy(alpha = 0.7f), Color.Transparent), 0f, h * 0.7f), Offset(0f, 0f), androidx.compose.ui.geometry.Size(edge, h))
    drawRect(Brush.verticalGradient(listOf(green.copy(alpha = 0.7f), Color.Transparent), 0f, h * 0.7f), Offset(w - edge, 0f), androidx.compose.ui.geometry.Size(edge, h))
    // embers
    val embers = listOf(0.10f to 0f, 0.21f to 0.36f, 0.31f to 0.69f, 0.74f to 0.17f, 0.85f to 0.51f, 0.64f to 0.83f)
    embers.forEachIndexed { i, (x, phase) ->
        val k = ((t * 1.7f) + phase) % 1f
        val a = if (k < 0.15f) k / 0.15f * 0.8f else 0.8f * (1f - (k - 0.15f) / 0.85f)
        drawCircle(if (i < 3) gold.copy(alpha = a) else green.copy(alpha = a), 1.6f * density, Offset(w * x, h * 0.36f - k * h * 0.2f))
    }
}

/** A low sun with a breathing halo over two dune lines, in the top third. */
private fun DrawScope.drawDusk(t: Float) {
    val w = size.width
    val h = size.height * 0.34f
    // The sun sits low behind the top bar and stays faint: a bright disc used to land on the search
    // bar, the tab labels and the lyrics, and made them hard to read.
    val sun = Offset(w * 0.82f, h * 0.30f)
    val r = w * 0.11f
    drawCircle(Color(0xFFF2B36B).copy(alpha = 0.06f + 0.04f * wave(t, 3)), r * 1.6f, sun)
    drawCircle(Color(0xFFE8792B).copy(alpha = 0.22f), r, sun)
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

/** Where the playing song is, for Collision Mode's story. */
data class SongProgress(val posMs: Long = 0, val durMs: Long = 0, val songId: String? = null)

val LocalSongProgress = androidx.compose.runtime.compositionLocalOf<State<SongProgress>> { androidx.compose.runtime.mutableStateOf(SongProgress()) }

/** Polls the player a few times a second, only while Collision Mode is on. */
@Composable
fun rememberSongProgress(player: com.vikash.mp3player.playback.PlayerConnection, active: Boolean): State<SongProgress> {
    val st = remember { androidx.compose.runtime.mutableStateOf(SongProgress()) }
    androidx.compose.runtime.LaunchedEffect(player, active) {
        if (!active) return@LaunchedEffect
        while (true) {
            val ui = player.state.value
            st.value = SongProgress(player.positionMs(), ui.durationMs, ui.current?.mediaId)
            kotlinx.coroutines.delay(if (ui.isPlaying) 200L else 1000L)
        }
    }
    return st
}

internal fun DrawScope.drawEarth(img: ImageBitmap, t: Float, turns: Int, center: Offset, diam: Float, alpha: Float = 1f) {
    val fw = img.width / EARTH_FRAMES
    val f = ((t * turns * EARTH_FRAMES).toInt()) % EARTH_FRAMES
    val d = diam.toInt()
    drawImage(
        img, srcOffset = IntOffset(f * fw, 0), srcSize = IntSize(fw, img.height),
        dstOffset = IntOffset((center.x - d / 2f).toInt(), (center.y - d / 2f).toInt()), dstSize = IntSize(d, d), alpha = alpha,
    )
}

/**
 * The 50 pieces each planet breaks into (owner, 2026-12-24): 5 rings cut into 4, 8, 12, 12 and 14
 * curved tiles, in a unit square with the planet's centre at 0.5/0.5. Because every piece keeps its
 * place in the disc, pieces from both planets put back in their slots make a whole new planet.
 */
private class Piece(val outline: FloatArray, val cx: Float, val cy: Float)

private val PIECES: List<Piece> = run {
    val rings = floatArrayOf(0f, .1f, .2f, .3f, .39f, .47f)
    val counts = intArrayOf(4, 8, 12, 12, 14)
    val out = ArrayList<Piece>(50)
    for (k in counts.indices) {
        val r0 = rings[k]; val r1 = rings[k + 1]
        val off = (k * 0.37f) % 1f
        for (j in 0 until counts[k]) {
            val a0 = (2 * PI * (j + off) / counts[k]).toFloat()
            val a1 = (2 * PI * (j + 1 + off) / counts[k]).toFloat()
            val pts = ArrayList<Float>()
            for (m in 0..3) { val a = a0 + (a1 - a0) * m / 3f; pts += .5f + r1 * kotlin.math.cos(a); pts += .5f + r1 * sin(a) }
            if (r0 == 0f) { pts += .5f; pts += .5f } else {
                for (m in 3 downTo 0) { val a = a0 + (a1 - a0) * m / 3f; pts += .5f + r0 * kotlin.math.cos(a); pts += .5f + r0 * sin(a) }
            }
            var cx = 0f; var cy = 0f
            for (i in pts.indices step 2) { cx += pts[i]; cy += pts[i + 1] }
            val n = pts.size / 2
            out += Piece(pts.toFloatArray(), cx / n, cy / n)
        }
    }
    out
}

private fun ease(x: Float) = (x * x * (3 - 2 * x)).coerceIn(0f, 1f)
/**
 * A flat band around a planet, like Saturn's ring, tilted by [tiltDeg]. Drawn in two halves:
 * the back half before the planet and the front half after it, so the planet sits inside the ring.
 * With [split] the band is gold on the left and that colour on the right.
 */
internal fun DrawScope.drawOrbitRing(center: Offset, diam: Float, color: Color, tiltDeg: Float, front: Boolean, alpha: Float, split: Color? = null) {
    if (alpha <= 0f) return
    val rw = diam * 1.62f
    val rh = diam * 0.37f
    val topLeft = Offset(center.x - rw / 2f, center.y - rh / 2f)
    val size = androidx.compose.ui.geometry.Size(rw, rh)
    val start = if (front) 0f else 180f
    rotate(tiltDeg, pivot = center) {
        if (split == null) {
            drawArc(color.copy(alpha = 0.22f * alpha), start, 180f, false, topLeft, size, style = Stroke(diam * 0.09f))
            drawArc(color.copy(alpha = 0.8f * alpha), start, 180f, false, topLeft, size, style = Stroke(diam * 0.035f))
        } else {
            // 0..90 is lower-right, 90..180 lower-left (angles run clockwise from 3 o'clock)
            drawArc(split.copy(alpha = 0.85f * alpha), start, 90f, false, topLeft, size, style = Stroke(diam * 0.035f))
            drawArc(color.copy(alpha = 0.85f * alpha), start + 90f, 90f, false, topLeft, size, style = Stroke(diam * 0.035f))
        }
    }
}

private fun span(p: Float, a: Float, b: Float) = if (b <= a) (if (p >= b) 1f else 0f) else ((p - a) / (b - a)).coerceIn(0f, 1f)

private var pathsFor = -1f
private var pathsCache: List<Path> = emptyList()

/** Piece outlines at this size, built once and reused every frame. */
private fun piecePaths(diam: Float): List<Path> {
    if (diam != pathsFor) {
        pathsCache = PIECES.map { pc ->
            Path().apply {
                val o = pc.outline
                moveTo(o[0] * diam, o[1] * diam)
                var k = 2
                while (k < o.size) { lineTo(o[k] * diam, o[k + 1] * diam); k += 2 }
                close()
            }
        }
        pathsFor = diam
    }
    return pathsCache
}

/** A small fixed random number per song and piece, so each song builds its own planet. */
private fun rnd(seed: Int, i: Int, salt: Int): Float {
    var x = seed * 374761393 + i * 668265263 + salt * 2147483647
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

/**
 * One planet's 50 pieces: out = how far they have flown apart (0..1), gather = how far the chosen
 * ones have come back to the middle. Pieces not chosen for the new planet drift away and fade.
 */
private fun DrawScope.drawPieces(img: ImageBitmap, from: Offset, diam: Float, out: Float, drift: Float, gather: Float, isGold: Boolean, centre: Offset, seed: Int) {
    val d = diam.toInt()
    PIECES.forEachIndexed { i, pc ->
        val chosen = (rnd(seed, i, 1) < 0.5f) == isGold
        val dx = pc.cx - .5f; val dy = pc.cy - .5f
        val ang = kotlin.math.atan2(dy, dx) + (rnd(seed, i, if (isGold) 2 else 3) - .5f)
        val dist = diam * (0.45f + 0.5f * rnd(seed, i, if (isGold) 4 else 5)) * (1f + 0.2f * drift)
        val side = if (isGold) -diam * 0.18f else diam * 0.18f
        val scattered = from + Offset((kotlin.math.cos(ang) * dist + side) * ease(out), sin(ang) * dist * 0.75f * ease(out))
        val spin = (rnd(seed, i, if (isGold) 6 else 7) - .5f) * 320f
        val alpha: Float
        val pos: Offset
        val rot: Float
        if (chosen) {
            pos = scattered + (centre - scattered) * ease(gather)
            rot = spin * ease(out) * (1f + 0.3f * drift) * (1f - ease(gather))
            alpha = 1f
        } else {
            pos = scattered + (scattered - centre) * ease(gather) * 0.8f
            rot = spin * (ease(out) + drift * 0.3f + gather)
            alpha = 1f - ease(gather)
        }
        if (alpha <= 0.01f) return@forEachIndexed
        val path = piecePaths(diam)[i]
        withTransform({
            translate(pos.x - diam / 2f, pos.y - diam / 2f)
            rotate(rot, Offset(pc.cx * diam, pc.cy * diam))
        }) {
            clipPath(path) { drawImage(img, dstSize = IntSize(d, d), alpha = alpha) }
        }
    }
}

/**
 * Collision Mode (owner's story, 2026-12-24): as the song plays the two Earths drift towards each
 * other, collide about halfway, break apart and float, and about 25 seconds before the end the
 * pieces come together into one new world (gold on one side, green on the other). A new song
 * starts the story again. With no song or no duration the two Earths rest apart.
 */
private fun DrawScope.drawCollision(t: Float, earths: MoodEarths?, song: SongProgress, area: Float = 0.36f) {
    val w = size.width
    val h = size.height * area
    val gold = Color(0xFFF5C451)
    val green = Color(0xFF3BE08A)
    val diam = minOf(w * 0.42f, h * 0.62f)
    val centre = Offset(w * 0.5f, h * (if (area >= 1f) 0.5f else 0.55f))

    val dur = song.durMs
    val p = if (dur > 0) (song.posMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val mergeP = if (dur > 0) ((dur - 25_000f) / dur).coerceIn(0.65f, 0.95f) else 1f
    val hitP = minOf(0.45f, mergeP - 0.25f)
    val scatterEnd = hitP + (mergeP - hitP) * 0.45f
    val gatherStart = scatterEnd + (mergeP - scatterEnd) * 0.4f

    // retro scan lines on the right half, rolling down
    val step = 10f
    var y = (t * 12 % 1f) * step
    while (y < h) { drawLine(green.copy(alpha = 0.07f), Offset(w * 0.5f, y), Offset(w, y), strokeWidth = 2f); y += step }

    // Opening: gold smoke from the left and green from the right push against each other, like two
    // powers fighting; the Earths rise out of it. The smoke stays as a faint haze and flares at impact.
    val smokeEnd = if (dur > 0) minOf(0.14f, hitP * 0.3f) else 0f
    if (earths != null) {
        val clash = if (dur > 0) 1f - ease(span(p, smokeEnd * 0.8f, smokeEnd * 1.3f)) else 0f
        val flare = if (dur > 0) (1f - kotlin.math.abs(p - hitP) / 0.05f).coerceIn(0f, 1f) else 0f
        val strength = 0.3f + 0.7f * maxOf(clash, flare)
        val enter = if (dur > 0) ease(span(p, 0f, smokeEnd * 0.3f)) else 1f
        val fight = w * 0.08f * wave(t, 5) * clash
        val reach = w * (0.15f + 0.2f * maxOf(clash, flare))
        val sw = (w * 1.1f).toInt(); val sh = (h * 1.25f).toInt()
        drawImage(earths.goldSmoke, dstOffset = IntOffset((-w * 0.55f + reach * enter + fight).toInt(), (-h * 0.1f).toInt()), dstSize = IntSize(sw, sh), alpha = strength * enter)
        drawImage(earths.greenSmoke, dstOffset = IntOffset((w * 0.45f - reach * enter + fight).toInt(), (-h * 0.1f).toInt()), dstSize = IntSize(sw, sh), alpha = strength * enter)
    }
    val rise = if (dur > 0) ease(span(p, smokeEnd * 0.6f, smokeEnd)) else 1f
    val approach = ease(span(p, smokeEnd, hitP))
    val apart = w * 0.36f
    val near = diam * 0.33f
    val gap = apart + (near - apart) * approach
    val left = Offset(centre.x - gap, centre.y)
    val right = Offset(centre.x + gap, centre.y)

    if (p < hitP || dur <= 0) {
        if (earths != null && rise > 0f) {
            val dl = diam * (0.6f + 0.4f * rise)
            drawOrbitRing(left, dl, gold, -16f, front = false, alpha = rise)
            drawOrbitRing(right, dl, green, 16f, front = false, alpha = rise)
            drawEarth(earths.gold, t, 4, left, dl, rise)
            drawEarth(earths.green, t, 3, right, dl, rise)
            drawOrbitRing(left, dl, gold, -16f, front = true, alpha = rise)
            drawOrbitRing(right, dl, green, 16f, front = true, alpha = rise)
        } else {
            drawCircle(gold.copy(alpha = 0.35f), diam / 2.4f, left, style = Stroke(2f))
            drawCircle(green.copy(alpha = 0.40f), diam / 2.4f, right, style = Stroke(2f))
        }
        // No light at all while the smoke fights and the Earths rise; it starts with the surge.
        val surgeStart = smokeEnd * 1.1f
        val lit = dur <= 0 || p >= surgeStart
        // glowing seam where the two worlds will meet
        if (lit) {
        val seam = Path().apply {
            moveTo(w * 0.5f, h * 0.15f); lineTo(w * 0.49f, h * 0.38f); lineTo(w * 0.515f, h * 0.55f); lineTo(w * 0.488f, h * 0.75f); lineTo(w * 0.505f, h * 0.95f)
        }
        drawPath(seam, Color(0xFFFFF4D6).copy(alpha = 0.3f + 0.25f * wave(t, 5) + 0.3f * approach), style = Stroke(3f, join = StrokeJoin.Round))
        }
        // soft gold lightning on the left, twice per loop, only once the smoke fight is over
        val strike = if (!lit) 0f else listOf(0.18f, 0.66f).maxOf { s -> (1f - kotlin.math.abs(t - s) / 0.012f).coerceIn(0f, 1f) }
        if (strike > 0f) {
            val bolt = Path().apply {
                moveTo(w * 0.14f, 0f); lineTo(w * 0.19f, h * 0.22f); lineTo(w * 0.15f, h * 0.23f); lineTo(w * 0.23f, h * 0.48f); lineTo(w * 0.19f, h * 0.49f); lineTo(w * 0.30f, h * 0.78f)
            }
            drawRect(gold.copy(alpha = 0.06f * strike), size = androidx.compose.ui.geometry.Size(w * 0.5f, h))
            drawPath(bolt, gold.copy(alpha = 0.9f * strike), style = Stroke(4f, join = StrokeJoin.Round, cap = StrokeCap.Round))
        }
        // The moment the collision begins (smoke settles, Earths appear): a surge of golden light
        // from above with a few bolts, flickering a couple of times. No light while the smoke fights.
        if (dur > 0) {
            val sp = span(p, surgeStart, surgeStart + 0.05f)
            if (sp > 0f && sp < 1f) {
                val flick = if (sp < 0.15f) sp / 0.15f else if (sp < 0.25f) 0.4f else if (sp < 0.35f) 1f else if (sp < 0.45f) 0.55f else 1f - ease((sp - 0.45f) / 0.55f)
                drawRect(
                    Brush.radialGradient(listOf(Color(0xFFFFE7A3).copy(alpha = 0.8f * flick), gold.copy(alpha = 0.3f * flick), Color.Transparent), Offset(w * 0.5f, 0f), h * 1.1f),
                    size = androidx.compose.ui.geometry.Size(w, h * 1.1f),
                )
                val surge = Path().apply {
                    moveTo(w * 0.5f, 0f); lineTo(w * 0.465f, h * 0.17f); lineTo(w * 0.515f, h * 0.19f); lineTo(w * 0.435f, h * 0.39f); lineTo(w * 0.49f, h * 0.4f); lineTo(w * 0.38f, h * 0.66f)
                    moveTo(w * 0.5f, 0f); lineTo(w * 0.545f, h * 0.2f); lineTo(w * 0.495f, h * 0.22f); lineTo(w * 0.59f, h * 0.43f); lineTo(w * 0.54f, h * 0.45f); lineTo(w * 0.64f, h * 0.69f)
                    moveTo(w * 0.35f, 0f); lineTo(w * 0.325f, h * 0.12f); lineTo(w * 0.36f, h * 0.13f); lineTo(w * 0.285f, h * 0.31f)
                    moveTo(w * 0.67f, 0f); lineTo(w * 0.695f, h * 0.13f); lineTo(w * 0.66f, h * 0.15f); lineTo(w * 0.74f, h * 0.33f)
                }
                drawPath(surge, Color(0xFFFFF1C2).copy(alpha = flick), style = Stroke(4f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            }
        }
    } else if (earths != null) {
        val out = span(p, hitP, scatterEnd)
        val drift = span(p, scatterEnd, gatherStart)
        val gather = span(p, gatherStart, mergeP)
        val seed = (song.songId ?: "").hashCode()
        drawPieces(earths.goldPiece, Offset(centre.x - near, centre.y), diam, out, drift, gather, isGold = true, centre = centre, seed = seed)
        drawPieces(earths.greenPiece, Offset(centre.x + near, centre.y), diam, out, drift, gather, isGold = false, centre = centre, seed = seed)
        // the new world glows gold on one side and green on the other once it is whole
        val whole = ease(span(p, mergeP - (mergeP - gatherStart) * 0.15f, mergeP))
        // Over the rebuilt pieces, the new world turns into one real rotating Earth: gold on the
        // left, green on the right, blended softly in the middle (no hard seam or cross), with
        // sphere shading so it reads as 3D, not as flat tiles (owner, build 383).
        if (whole > 0f) {
            drawEarth(earths.gold, t, 2, centre, diam, whole)
            val slices = 8
            val band = diam * 0.24f
            for (i in 0 until slices) {
                val x0 = centre.x - band / 2f + band * i / slices
                val a = whole * (i + 1f) / (slices + 1f)
                clipRect(left = x0, right = x0 + band / slices + 1f) { drawEarth(earths.green, t, 2, centre, diam, a) }
            }
            clipRect(left = centre.x + band / 2f) { drawEarth(earths.green, t, 2, centre, diam, whole) }
        }
        val shade = ease(span(p, gatherStart, mergeP))
        if (shade > 0f) {
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.22f * shade),
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.6f * shade),
                    center = centre + Offset(-diam * 0.16f, -diam * 0.18f), radius = diam * 0.72f,
                ),
                radius = diam / 2f, center = centre,
            )
        }
        if (whole > 0f) {
            val rr = diam * 0.47f
            drawCircle(gold.copy(alpha = 0.55f * whole), rr, centre + Offset(-3f, 0f), style = Stroke(6f))
            drawCircle(green.copy(alpha = 0.55f * whole), rr, centre + Offset(3f, 0f), style = Stroke(6f))
            drawOrbitRing(centre, diam * 1.02f, gold, -12f, front = true, alpha = whole, split = green)
        }
    }
    // the flash of impact, a soft glow only around the meeting point
    val flash = (1f - kotlin.math.abs(p - hitP) / 0.03f).coerceIn(0f, 1f)
    if (flash > 0f && dur > 0) {
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFF8E1).copy(alpha = 0.9f * flash), Color(0x00FFECAA)), centre, diam * (0.4f + 0.5f * flash)),
            diam * (0.4f + 0.5f * flash), centre,
        )
    }
    if (area < 1f) drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF0B0A10), startY = h * 0.8f, endY = h * 1.3f), topLeft = Offset(0f, h * 0.8f))
}


/*
 * Film-mood looks, round 2 (owner OK 2026-12-24). Original drawings only: no film names, characters,
 * logos or stills. Same rules as above: top of the screen, soft, still in Battery Saver.
 */

/** Vintage Romance: faint film-reel sprockets down both edges, rose petals drifting down slowly. */
private fun DrawScope.drawRomance(t: Float) {
    val w = size.width
    val h = size.height
    val strip = w * 0.035f // narrow, so text inset 24dp keeps clear air from the film edge
    val hole = Color(0xFF4E382D).copy(alpha = 0.55f)
    drawRect(Color(0xFF1A110E).copy(alpha = 0.6f), Offset.Zero, androidx.compose.ui.geometry.Size(strip, h))
    drawRect(Color(0xFF1A110E).copy(alpha = 0.6f), Offset(w - strip, 0f), androidx.compose.ui.geometry.Size(strip, h))
    val step = strip * 1.6f
    val roll = (t * step * 6f) % step
    var y = -step + roll
    while (y < h) {
        val hs = androidx.compose.ui.geometry.Size(strip * 0.45f, strip * 0.6f)
        val cr = androidx.compose.ui.geometry.CornerRadius(strip * 0.12f)
        drawRoundRect(hole, Offset(strip * 0.27f, y), hs, cr)
        drawRoundRect(hole, Offset(w - strip * 0.72f, y), hs, cr)
        y += step
    }
    val rose = Color(0xFFD9776A)
    for (i in 0 until 8) {
        val seed = i * 0.618f % 1f
        val ph = (t + seed) % 1f
        val px = w * (0.12f + 0.76f * seed) + w * 0.04f * wave(ph, 2)
        val py = h * 0.45f * ph
        val a = 0.45f * (1f - ph)
        rotate(ph * 360f + i * 40f, Offset(px, py)) {
            drawOval(rose.copy(alpha = a), Offset(px - 9f, py - 5f), androidx.compose.ui.geometry.Size(18f, 10f))
        }
    }
    // soft warm vignette at the top, like an old projector
    drawRect(Brush.radialGradient(listOf(Color(0xFFD9B26F).copy(alpha = 0.10f), Color.Transparent), Offset(w * 0.5f, 0f), w * 0.8f))
}

/** Siren Night: red light on the left and blue on the right take turns, light rain over a skyline. */
private fun DrawScope.drawSiren(t: Float) {
    val w = size.width
    val h = size.height * 0.36f
    val beat = wave(t, 8)
    val red = 0.10f + 0.16f * ((beat + 1f) / 2f)
    val blue = 0.10f + 0.16f * ((1f - beat) / 2f)
    drawRect(Brush.radialGradient(listOf(Color(0xFFFF5A5F).copy(alpha = red), Color.Transparent), Offset(0f, 0f), w * 0.75f))
    drawRect(Brush.radialGradient(listOf(Color(0xFF4D8DFF).copy(alpha = blue), Color.Transparent), Offset(w, 0f), w * 0.75f))
    // rain: thin slanted streaks that fall and loop
    val rain = Color(0xFFA3AEC2).copy(alpha = 0.16f)
    for (i in 0 until 18) {
        val seed = (i * 0.381966f) % 1f
        val x = w * seed
        val yy = ((t * 9f + seed * 3f) % 1f) * h
        drawLine(rain, Offset(x, yy), Offset(x - 6f, yy + 22f), strokeWidth = 1.5f)
    }
    // skyline silhouette fading into the background
    val base = h * 0.95f
    val tops = floatArrayOf(.72f, .6f, .8f, .55f, .7f, .62f, .85f, .58f, .75f, .66f)
    val p = Path().apply {
        moveTo(0f, h * 1.2f)
        val bw = w / tops.size
        for (k in tops.indices) { lineTo(k * bw, base * tops[k] + h * 0.25f); lineTo((k + 1) * bw, base * tops[k] + h * 0.25f) }
        lineTo(w, h * 1.2f); close()
    }
    drawPath(p, Color(0xFF060910).copy(alpha = 0.7f))
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF0A0E18), startY = h * 0.9f, endY = h * 1.25f), topLeft = Offset(0f, h * 0.9f))
}

/** Ancient Quest: a carved border along the top, faint map paths and gold dust rising slowly. */
private fun DrawScope.drawQuest(t: Float) {
    val w = size.width
    val h = size.height * 0.4f
    val gold = Color(0xFFD9A441)
    val band = w * 0.035f
    drawRect(gold.copy(alpha = 0.20f), Offset.Zero, androidx.compose.ui.geometry.Size(w, band))
    val tooth = band * 1.4f
    var x = 0f
    val teeth = Path()
    while (x < w) { teeth.moveTo(x, band); teeth.lineTo(x + tooth / 2f, band + tooth * 0.6f); teeth.lineTo(x + tooth, band); teeth.close(); x += tooth }
    drawPath(teeth, gold.copy(alpha = 0.20f))
    val path = Path().apply {
        moveTo(0f, h * 0.35f)
        cubicTo(w * 0.25f, h * 0.15f, w * 0.45f, h * 0.6f, w * 0.65f, h * 0.38f)
        cubicTo(w * 0.8f, h * 0.22f, w * 0.9f, h * 0.3f, w, h * 0.45f)
    }
    drawPath(path, gold.copy(alpha = 0.16f), style = Stroke(width = 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 12f), -t * 180f)))
    val c = Offset(w * 0.82f, h * 0.72f)
    drawCircle(gold.copy(alpha = 0.12f), w * 0.11f, c, style = Stroke(width = 2f))
    rotate(t * 360f, c) { drawLine(Color(0xFF4FA69A).copy(alpha = 0.35f), Offset(c.x, c.y - w * 0.08f), Offset(c.x, c.y + w * 0.08f), strokeWidth = 3f, cap = StrokeCap.Round) }
    for (i in 0 until 12) {
        val seed = (i * 0.7548f) % 1f
        val ph = (t * 2f + seed) % 1f
        val px = w * seed + w * 0.02f * wave(ph, 3)
        val py = h * (1.1f - ph)
        drawCircle(Color(0xFFF2E5C8).copy(alpha = 0.30f * kotlin.math.sin(PI * ph).toFloat()), 2.2f, Offset(px, py))
    }
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF1C1710), startY = h * 0.85f, endY = h * 1.2f), topLeft = Offset(0f, h * 0.85f))
}
