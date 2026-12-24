package com.vikash.mp3player.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.Lyrics
import com.vikash.mp3player.data.LyricsRepository
import com.vikash.mp3player.data.PlayerStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The big picture at the top of Now Playing, in the style the user picked. Every style moves only
 * while music plays (and not in Lite mode), and none of them is ever woken while the screen is off.
 */
@Composable
fun PlayerPicture(
    style: PlayerStyle,
    artworkUri: Uri?,
    songId: String,
    title: String,
    artist: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    intro: () -> Float = { 1f },
    isPro: Boolean = false,
    onGetPro: () -> Unit = {},
) {
    // Duration is 0 until a new song is ready: show 0 then, not a full bar for a moment.
    val progress = { if (durationMs <= 0) 0f else positionMs.toFloat() / durationMs }
    when (style) {
        PlayerStyle.Tape -> AmpliTapeView(artworkUri, title, artist, isPlaying, progress, durationMs, isPro, modifier)
        PlayerStyle.Record -> TurntableView(artworkUri, isPlaying, progress, modifier)
        PlayerStyle.Aura -> AuraView(artworkUri, isPlaying, modifier)
        PlayerStyle.Polaroid -> PolaroidView(artworkUri, title, isPlaying, modifier)
        PlayerStyle.Sleeve -> VinylSleeveView(artworkUri, isPlaying, modifier)
        PlayerStyle.Chrome -> LiquidChromeView(artworkUri, isPlaying, modifier)
        PlayerStyle.Orbit -> OrbitView(artworkUri, isPlaying, modifier)
        PlayerStyle.HiFi -> HiFiView(artworkUri, title, artist, isPlaying, progress, modifier)
        PlayerStyle.Water -> StillWaterView(artworkUri, isPlaying, modifier)
        PlayerStyle.Prism -> GlassPrismView(artworkUri, isPlaying, modifier)
        PlayerStyle.Cassette -> GlassCassettePlayer(artworkUri, title, artist, isPlaying, progress, modifier)
        PlayerStyle.Boombox -> BoomboxView(artworkUri, title, isPlaying, modifier)
        PlayerStyle.Lyrics -> LyricsFirstView(songId, positionMs, onSeek, modifier) {
            // No timed lyrics for this song: show the turntable instead.
            TurntableView(artworkUri, isPlaying, progress, Modifier.fillMaxSize())
        }
    }
}

/** Seconds of music played while this view is open; stands still on pause and in Lite mode. */
@Composable
internal fun rememberPlayClock(isPlaying: Boolean): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    val lite = LocalLiteMode.current
    LaunchedEffect(isPlaying, lite) {
        if (!isPlaying || lite) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) t.floatValue += ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
            }
        }
    }
    return t
}

/** A soft 0..1 pulse at about 120 beats a minute. */
internal fun beat(t: Float, phase: Float = 0f) = 0.5f + 0.5f * sin((t * 2f + phase) * 2f * PI.toFloat())

internal val ArtFallback = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFE11D48), Color(0xFF4C1D95)))

internal fun DrawScope.drawArt(art: Painter?, topLeft: Offset, sz: Size, clip: Path) {
    clipPath(clip) {
        if (art != null) translate(topLeft.x, topLeft.y) { with(art) { draw(sz) } }
        else drawRect(ArtFallback, topLeft, sz)
    }
}

internal fun roundRect(topLeft: Offset, sz: Size, r: Float) = Path().apply { addRoundRect(RoundRect(Rect(topLeft, sz), CornerRadius(r))) }
internal fun circle(c: Offset, r: Float) = Path().apply { addOval(Rect(c, r)) }

internal fun DrawScope.label(
    text: TextMeasurer, s: String, topLeft: Offset, width: Float, sizeSp: Int, color: Color,
    bold: Boolean = false, center: Boolean = false,
) {
    if (s.isEmpty() || width <= 0f) return
    drawText(
        text, s, topLeft,
        TextStyle(
            color = color, fontSize = sizeSp.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
        ),
        overflow = TextOverflow.Ellipsis, maxLines = 1, size = Size(width, sizeSp.sp.toPx() * 1.6f),
    )
}

/** A reel or cassette hub: [teeth] spokes turned by [angle]. */
internal fun DrawScope.hub(c: Offset, r: Float, angle: Float, color: Color, teeth: Int = 6) {
    drawCircle(color, r, c, style = Stroke(r * 0.22f))
    rotate(angle, c) {
        for (i in 0 until teeth) {
            val a = (i * 360f / teeth) * PI.toFloat() / 180f
            drawLine(color, c + Offset(cos(a), sin(a)) * (r * 0.35f), c + Offset(cos(a), sin(a)) * (r * 0.85f), r * 0.16f, StrokeCap.Round)
        }
    }
}

// ---------------------------------------------------------------- Cassette

/**
 * The Glass Cassette (approved 11 Nov 2026): the tape winds from left to right as the song plays.
 * The arrows under it switch between the 17 looks; the choice is shared with Car mode.
 */
@Composable
private fun GlassCassettePlayer(artworkUri: Uri?, title: String, artist: String, isPlaying: Boolean, progress: () -> Float, modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val spin = LocalDiscAngle.current
    var lookIndex by remember { androidx.compose.runtime.mutableIntStateOf(com.vikash.mp3player.widget.GlassCassette.playerLook(context)) }
    val looks = com.vikash.mp3player.widget.GlassCassette.LOOKS
    fun pick(i: Int) {
        lookIndex = i.mod(looks.size)
        com.vikash.mp3player.widget.GlassCassette.setPlayerLook(context, lookIndex)
    }
    androidx.compose.foundation.layout.Column(
        modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        GlassCassetteView(
            looks[lookIndex], title, artist, progress,
            hubAngle = { spin.value * 2f },
            modifier = Modifier.fillMaxWidth(),
            artwork = artworkUri?.toString(),
        )
        androidx.compose.foundation.layout.Row(
            Modifier.padding(top = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            androidx.compose.material3.IconButton(onClick = { pick(lookIndex - 1) }) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.ChevronLeft, androidx.compose.ui.res.stringResource(com.vikash.mp3player.R.string.common_previous))
            }
            androidx.compose.material3.Text(
                "${lookIndex + 1}/${looks.size} · ${looks[lookIndex].name}",
                style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            )
            androidx.compose.material3.IconButton(onClick = { pick(lookIndex + 1) }) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.ChevronRight, androidx.compose.ui.res.stringResource(com.vikash.mp3player.R.string.common_next))
            }
        }
    }
}

// ---------------------------------------------------------------- Boombox

@Composable
private fun BoomboxView(uri: Uri?, title: String, isPlaying: Boolean, modifier: Modifier) {
    val art = rememberStickerPainter(uri, 320)
    val clock = rememberPlayClock(isPlaying)
    val text = rememberTextMeasurer()
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val w = min(size.width * 0.96f, size.height / 0.7f)
        val h = w * 0.62f
        val o = Offset((size.width - w) / 2f, (size.height - h) / 2f + h * 0.06f)
        // Handle.
        drawRoundRect(Color(0xFF374151), o + Offset(w * 0.25f, -h * 0.14f), Size(w * 0.5f, h * 0.18f), CornerRadius(h * 0.09f), style = Stroke(h * 0.05f))
        drawRoundRect(Color(0xFF1F2937), o, Size(w, h), CornerRadius(w * 0.06f))
        val t = clock.value
        val sr = h * 0.33f
        listOf(Offset(o.x + w * 0.2f, o.y + h * 0.55f) to 0f, Offset(o.x + w * 0.8f, o.y + h * 0.55f) to 0.25f).forEach { (c, ph) ->
            val k = 1f + 0.06f * beat(t, ph)
            drawCircle(Color(0xFF4B5563), sr * 1.06f, c)
            drawCircle(Color(0xFF111111), sr * k, c)
            drawCircle(Color(0xFF374151), sr * 0.62f * k, c)
            drawCircle(Color(0xFF111111), sr * 0.5f * k, c)
            drawCircle(accent.copy(alpha = 0.9f), sr * 0.14f * k, c)
        }
        // Middle display: the cover with the song name and a little level meter.
        val ds = Size(w * 0.24f, h * 0.5f)
        val dob = Offset(o.x + (w - ds.width) / 2f, o.y + h * 0.14f)
        drawRoundRect(Color(0xFF0B1220), dob, ds, CornerRadius(w * 0.015f))
        val side = ds.width * 0.82f
        val ao = Offset(dob.x + (ds.width - side) / 2f, dob.y + ds.width * 0.09f)
        drawArt(art, ao, Size(side, side), roundRect(ao, Size(side, side), w * 0.01f))
        label(text, title, Offset(dob.x + w * 0.01f, ao.y + side + h * 0.02f), ds.width - w * 0.02f, 10, Color(0xFFE5E7EB), center = true)
        for (i in 0 until 8) {
            val bh = h * 0.12f * (0.25f + 0.75f * beat(t * 1.3f, i * 0.17f))
            drawRect(accent, Offset(dob.x + w * 0.012f + i * ds.width / 8.3f, o.y + h * 0.9f - bh), Size(ds.width / 12f, bh))
        }
        // Buttons along the top.
        for (i in 0 until 4) drawRoundRect(Color(0xFF9CA3AF), o + Offset(w * (0.36f + i * 0.08f), -h * 0.025f), Size(w * 0.05f, h * 0.05f), CornerRadius(4f))
    }
}

// ---------------------------------------------------------------- Lyrics first

/** Big karaoke lines when the song has timed lyrics; [fallback] otherwise. Tap a line to jump to it. */
@Composable
private fun LyricsFirstView(songId: String, positionMs: Long, onSeek: (Long) -> Unit, modifier: Modifier, fallback: @Composable () -> Unit) {
    val context = LocalContext.current
    var lyrics by remember(songId) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(songId) { mutableStateOf(false) }
    LaunchedEffect(songId) {
        lyrics = runCatching { LyricsRepository.load(context, songId) }.getOrNull()
        loaded = true
    }
    val timed = lyrics?.takeIf { it.synced }?.lines?.filter { it.timeMs != null && it.text.isNotBlank() }.orEmpty()
    Box(modifier, contentAlignment = Alignment.Center) {
        // Nothing until this song's lyrics are known, so the record player doesn't flash in between songs.
        if (!loaded) return@Box
        if (timed.isEmpty()) {
            fallback()
            return@Box
        }
        val idx = timed.indexOfLast { (it.timeMs ?: 0L) <= positionMs }.coerceAtLeast(0)
        AnimatedContent(
            targetState = idx,
            transitionSpec = { (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut()) },
            label = "lyric",
        ) { i ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                timed.getOrNull(i - 1)?.let { LyricLineText(it.text, false) { onSeek(it.timeMs ?: 0L) } }
                LyricLineText(timed[i].text, true) { onSeek(timed[i].timeMs ?: 0L) }
                timed.getOrNull(i + 1)?.let { LyricLineText(it.text, false) { onSeek(it.timeMs ?: 0L) } }
                timed.getOrNull(i + 2)?.let { LyricLineText(it.text, false) { onSeek(it.timeMs ?: 0L) } }
            }
        }
    }
}

@Composable
private fun LyricLineText(text: String, current: Boolean, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.clickable(onClick = onClick),
        textAlign = TextAlign.Center,
        style = if (current) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
            else MaterialTheme.typography.titleMedium,
        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
    )
}

