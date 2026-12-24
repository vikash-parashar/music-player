package com.vikash.mp3player.dj

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vikash.mp3player.R
import com.vikash.mp3player.monetization.ProTrial
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal object Dj {
    val Bg = Color(0xFF0B0A0D)
    val BgTop = Color(0xFF1C1222)
    val Panel = Color(0xFF16121A)
    val Panel2 = Color(0xFF1D1922)
    val Edge = Color(0xFF2B2532)
    val Ink = Color(0xFFF3EEF8)
    val Mut = Color(0xFF9A90A8)
    val A = Color(0xFFFF4D6D)
    val B = Color(0xFF9B7BFF)
    val C = Color(0xFFE8B15A)
    val Gold = Color(0xFFC9A96E)
    val Go = Color(0xFF7EF0B5)
    val Cue = Color(0xFFFFB85C)
    val Rec = Color(0xFFFF3B47)
    fun color(d: DjDeck) = when (d.id) { 'A' -> A; 'B' -> B; else -> C }
}

/** Milliseconds of the current frame, so canvases that read the players redraw every frame. */
@Composable
private fun frameClock(): Long {
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { t = it } }
    return t
}

@Composable
fun DjScreen(vm: DjViewModel, isPro: Boolean, onGetPro: () -> Unit, onBack: () -> Unit) {
    var pickFor by remember { mutableStateOf<DjDeck?>(null) }
    val deckC by vm.deckCOn.collectAsStateWithLifecycle()
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Dj.BgTop, Dj.Bg, Dj.Bg))),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
            val land = maxWidth > maxHeight
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TopBar(vm, onBack, onAddC = { if (deckC) vm.setDeckC(false) else pickFor = vm.c })
                if (land) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            WaveStrip(vm.a, Modifier.fillMaxWidth().height(34.dp))
                            DeckPanel(vm, vm.a, land = true, tempoLeft = false, Modifier.weight(1f)) { pickFor = vm.a }
                        }
                        Mixer(vm, deckC, land = true, Modifier.weight(0.8f).fillMaxHeight()) { pickFor = it }
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            WaveStrip(vm.b, Modifier.fillMaxWidth().height(34.dp))
                            DeckPanel(vm, vm.b, land = true, tempoLeft = true, Modifier.weight(1f)) { pickFor = vm.b }
                        }
                    }
                } else {
                    WaveStrip(vm.a, Modifier.fillMaxWidth().height(38.dp))
                    WaveStrip(vm.b, Modifier.fillMaxWidth().height(38.dp))
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DeckPanel(vm, vm.a, land = false, tempoLeft = false, Modifier.weight(1f)) { pickFor = vm.a }
                        DeckPanel(vm, vm.b, land = false, tempoLeft = false, Modifier.weight(1f)) { pickFor = vm.b }
                    }
                    Mixer(vm, deckC, land = false, Modifier.fillMaxWidth()) { pickFor = it }
                }
            }
        }
        pickFor?.let { target ->
            SongPicker(vm, target, onPick = { deck, song -> vm.load(deck, song); pickFor = null }, onDismiss = { pickFor = null })
        }
        SavedBanner(vm, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp))
        Notes(vm)
        if (!isPro) ProLock(onGetPro)
    }
}

/** Short messages from SYNC / REC as toasts. */
@Composable
private fun Notes(vm: DjViewModel) {
    val note by vm.note.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(note) {
        val n = note ?: return@LaunchedEffect
        val res = when (n) {
            DjViewModel.Note.NoBpm -> R.string.dj_sync_no_bpm
            DjViewModel.Note.TooFar -> R.string.dj_sync_too_far
            DjViewModel.Note.RecFailed -> R.string.dj_rec_failed
            DjViewModel.Note.LoadBoth -> R.string.dj_load_both
        }
        android.widget.Toast.makeText(context, res, android.widget.Toast.LENGTH_LONG).show()
        vm.clearNote()
    }
}

/** After REC stops: where the mix went, with Share. */
@Composable
private fun SavedBanner(vm: DjViewModel, modifier: Modifier) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    val s = saved ?: return
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.dj_share)
    Row(
        modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1A1520)).border(1.dp, Dj.Rec, RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Dj.Rec))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.dj_rec_saved), color = Dj.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.name, color = Dj.Mut, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.uri.scheme == "content") {
            Text(
                shareTitle, color = Dj.Ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Dj.Rec.copy(alpha = 0.25f))
                    .clickable {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "audio/mp4"
                            putExtra(android.content.Intent.EXTRA_STREAM, s.uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(android.content.Intent.createChooser(send, shareTitle)) }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        IconButton(onClick = vm::closeSaved) { Icon(Icons.Filled.Close, null, tint = Dj.Mut) }
    }
}

@Composable
private fun TopBar(vm: DjViewModel, onBack: () -> Unit, onAddC: () -> Unit) {
    val auto by vm.autoMix.collectAsStateWithLifecycle()
    val deckC by vm.deckCOn.collectAsStateWithLifecycle()
    val secs by vm.mixSeconds.collectAsStateWithLifecycle()
    val rec by vm.recSeconds.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Dj.Ink) }
        Text(stringResource(R.string.dj_title), color = Dj.Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
        Text(
            "PRO", color = Color(0xFF1A140C), fontWeight = FontWeight.ExtraBold, fontSize = 10.sp,
            modifier = Modifier.background(Dj.Gold, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
        )
        // Chips scroll sideways when a narrow phone can't fit them all.
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { TopChips(vm, rec, deckC, secs, auto, onAddC) }
        }
    }
}

@Composable
private fun TopChips(vm: DjViewModel, rec: Int?, deckC: Boolean, secs: Int, auto: Boolean, onAddC: () -> Unit) {
    RecChip(rec) { vm.toggleRec() }
    run {
        Chip(stringResource(R.string.dj_deck_c), deckC, Dj.C, onAddC)
        Chip(stringResource(R.string.dj_mix_secs, secs), false, Dj.Ink) { vm.setMixSeconds(if (secs >= 16) 4 else secs + 4) }
        Chip(stringResource(R.string.dj_auto), auto, Dj.A) { vm.setAutoMix(!auto) }
    }
}

/** REC: a red dot that blinks while recording, with the running time. */
@Composable
private fun RecChip(seconds: Int?, onClick: () -> Unit) {
    val on = seconds != null
    val t = if (on) frameClock() else 0L
    val dot = if (on && (t / 500) % 2 == 0L) Dj.Rec else if (on) Dj.Rec.copy(alpha = 0.35f) else Dj.Rec.copy(alpha = 0.7f)
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) Dj.Rec.copy(alpha = 0.22f) else Color(0xFF0D0B10))
            .border(1.dp, if (on) Dj.Rec else Dj.Edge, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        val label = stringResource(R.string.dj_rec)
        Text(
            if (seconds == null) label else "$label %d:%02d".format(seconds / 60, seconds % 60),
            maxLines = 1, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = if (on) FontFamily.Monospace else null,
            color = if (on) Color.White else Dj.Mut,
        )
    }
}

@Composable
private fun Chip(text: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Text(
        text, maxLines = 1, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        color = if (on) Color.White else Dj.Mut,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (on) color.copy(alpha = 0.22f) else Color(0xFF0D0B10))
            .border(1.dp, if (on) color else Dj.Edge, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    )
}

/** Scrolling waveform with the play line in the middle, beat ticks and hot cue marks. */
@Composable
private fun WaveStrip(deck: DjDeck, modifier: Modifier) {
    val st by deck.state.collectAsStateWithLifecycle()
    val k = Dj.color(deck)
    val t = frameClock()
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF060508)).border(1.dp, Color(0xFF1F1A25), RoundedCornerShape(8.dp))) {
        val w = deck.waveform
        if (st.song == null || w == null) {
            Text(
                if (st.song == null) stringResource(R.string.dj_empty_deck, deck.id.toString()) else st.song!!.title,
                color = Dj.Mut, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 10.dp),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            t // redraw every frame
            val wave = deck.waveform ?: return@Canvas
            val pos = deck.positionMs / 1000f
            val pxPerSec = 26.dp.toPx()
            val cx = size.width / 2
            val step = 2.dp.toPx()
            var x = 0f
            while (x < size.width) {
                val sec = pos + (x - cx) / pxPerSec
                val i = (sec * Waveform.PER_SEC).toInt()
                if (i in wave.peaks.indices) {
                    val h = wave.peaks[i] * size.height * 0.9f
                    drawRect(if (x < cx) k.copy(alpha = 0.5f) else k, Offset(x, (size.height - h) / 2), Size(step * 0.7f, h))
                }
                x += step
            }
            if (wave.bpm > 0) {
                val beat = 60f / wave.bpm
                var b = kotlin.math.ceil((pos - cx / pxPerSec) / beat).toInt()
                while (b * beat < pos + cx / pxPerSec) {
                    val bx = cx + (b * beat - pos) * pxPerSec
                    val bar = b % 4 == 0
                    drawRect(Color.White.copy(alpha = if (bar) 0.4f else 0.14f), Offset(bx, 0f), Size(1.dp.toPx(), size.height * if (bar) 0.3f else 0.18f))
                    b++
                }
            }
            st.cues.forEach { c ->
                if (c != null) {
                    val cx2 = cx + (c / 1000f - pos) * pxPerSec
                    drawRect(Color.White, Offset(cx2, 0f), Size(2.dp.toPx(), size.height))
                }
            }
            drawRect(Color.White, Offset(cx - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}

@Composable
private fun DeckPanel(vm: DjViewModel, deck: DjDeck, land: Boolean, tempoLeft: Boolean, modifier: Modifier, onLoad: () -> Unit) {
    val st by deck.state.collectAsStateWithLifecycle()
    val k = Dj.color(deck)
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF18141C), Color(0xFF100D13))))
            .border(1.dp, Dj.Edge, RoundedCornerShape(18.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DeckInfo(deck, st, k, land, onLoad)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (land && tempoLeft) TempoFader(deck, st.tempo, k)
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { JogWheel(deck, st, k) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoundKey(stringResource(R.string.dj_cue), Dj.Cue, false, Modifier.weight(1f)) { deck.cue() }
                    SyncKey(st.sync, k, Modifier.weight(1f)) { vm.toggleSync(deck) }
                    PlayKey(st.playing, Modifier.weight(1f)) { vm.togglePlay(deck) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    st.cues.forEachIndexed { i, c -> Pad(i, c != null, k, Modifier.weight(1f), onTap = { deck.hotCue(i) }, onLong = { deck.clearCue(i) }) }
                }
                if (!land) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.dj_tempo), color = Dj.Mut, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Slider(
                            value = st.tempo, onValueChange = { deck.setTempo((it * 10).roundToInt() / 10f) }, valueRange = -10f..10f,
                            colors = SliderDefaults.colors(thumbColor = k, activeTrackColor = k.copy(alpha = 0.5f), inactiveTrackColor = Dj.Edge),
                            modifier = Modifier.weight(1f).height(28.dp),
                        )
                    }
                }
            }
            if (land && !tempoLeft) TempoFader(deck, st.tempo, k)
        }
    }
}

@Composable
private fun DeckInfo(deck: DjDeck, st: DeckState, k: Color, land: Boolean, onLoad: () -> Unit) {
    val bpm = if (st.bpm > 0) "%.1f".format(st.bpm * (1 + st.tempo / 100f)) else "--.-"
    @Composable fun load() = Text(
        stringResource(R.string.dj_load), color = k, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF0D0B10)).border(1.dp, k, RoundedCornerShape(6.dp))
            .clickable(onClick = onLoad).padding(horizontal = 8.dp, vertical = 4.dp),
    )
    @Composable fun bpmText() = Text(bpm, color = k, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, maxLines = 1)
    @Composable fun names(m: Modifier) = Column(m) {
        Text(st.song?.title ?: stringResource(R.string.dj_tap_load), color = Dj.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (st.song != null) Text(st.song.artist, color = Dj.Mut, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (land) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            load(); names(Modifier.weight(1f)); bpmText()
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { load(); Spacer(Modifier.weight(1f)); bpmText() }
            names(Modifier.fillMaxWidth())
        }
    }
}

/**
 * Jog wheel. Spins with the music. Touch the top to hold the song (like a vinyl), turn it to move
 * back and forth; let go and it plays on.
 */
@Composable
private fun JogWheel(deck: DjDeck, st: DeckState, k: Color) {
    var angle by remember { mutableFloatStateOf(0f) }
    val playing by rememberUpdatedState(st.playing)
    val tempo by rememberUpdatedState(st.tempo)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameMillis { now ->
            if (last != 0L && playing) angle += (now - last) / 1000f * 200f * (1 + tempo / 100f)
            last = now
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d: Dp = if (maxWidth < maxHeight) maxWidth else maxHeight
        var wasPlaying by remember { mutableStateOf(false) }
        Canvas(
            Modifier.size(d).pointerInput(deck) {
                var prev = 0f
                detectDragGestures(
                    onDragStart = { o ->
                        prev = atan2(o.y - size.height / 2f, o.x - size.width / 2f)
                        wasPlaying = deck.state.value.playing
                        deck.pause()
                    },
                    onDragEnd = { if (wasPlaying) deck.play() },
                    onDragCancel = { if (wasPlaying) deck.play() },
                    onDrag = { change, _ ->
                        val p = change.position
                        val a = atan2(p.y - size.height / 2f, p.x - size.width / 2f)
                        var delta = a - prev
                        if (delta > PI) delta -= (2 * PI).toFloat()
                        if (delta < -PI) delta += (2 * PI).toFloat()
                        prev = a
                        angle += (delta * 180 / PI).toFloat()
                        // One full turn = 1.8 seconds of music, like a 33 rpm record.
                        deck.nudge((delta / (2 * PI) * 1800).toLong())
                    },
                )
            },
        ) {
            val r = size.minDimension / 2
            val c = center
            drawCircle(k.copy(alpha = 0.25f), r)
            drawCircle(k, r - 1.dp.toPx(), style = Stroke(2.5.dp.toPx()))
            drawCircle(Color.Black, r - 4.dp.toPx())
            drawCircle(
                Brush.sweepGradient(listOf(Color(0xFF2A2430), Color(0xFF0E0C11), Color(0xFF2A2430), Color(0xFF0E0C11), Color(0xFF2A2430)), c),
                r - 5.dp.toPx(),
            )
            var g = r * 0.88f
            while (g > r * 0.36f) { drawCircle(Color(0xFF1D1922), g, style = Stroke(1.dp.toPx())); g -= 3.dp.toPx() }
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f), k, Color.Black), c, r * 0.5f), r * 0.32f)
            val rad = Math.toRadians(angle.toDouble() - 90)
            val p1 = Offset(c.x + (r * 0.62f) * cos(rad).toFloat(), c.y + (r * 0.62f) * sin(rad).toFloat())
            val p2 = Offset(c.x + (r * 0.86f) * cos(rad).toFloat(), c.y + (r * 0.86f) * sin(rad).toFloat())
            drawLine(Color.White, p1, p2, strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(Color.Black, r * 0.04f)
        }
        Text(deck.id.toString(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, modifier = Modifier.rotate(angle))
    }
}

@Composable
private fun RoundKey(text: String, color: Color, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xFF2E2735), Color(0xFF141118))))
            .border(1.dp, if (on) color else Color.Black, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1) }
}

/** SYNC: lit in the deck colour while this deck follows the other one. */
@Composable
private fun SyncKey(on: Boolean, k: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(if (on) Brush.verticalGradient(listOf(k, k.copy(alpha = 0.55f))) else Brush.verticalGradient(listOf(Color(0xFF2E2735), Color(0xFF141118))))
            .border(1.dp, if (on) k else Color.Black, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.dj_sync), color = if (on) Color(0xFF0B0A0D) else k, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1) }
}

@Composable
private fun PlayKey(playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(if (playing) Brush.verticalGradient(listOf(Dj.Go, Color(0xFF1D8F5A))) else Brush.verticalGradient(listOf(Color(0xFF2E2735), Color(0xFF141118))))
            .border(1.dp, Color.Black, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = if (playing) Color(0xFF04140B) else Dj.Go)
    }
}

@Composable
private fun Pad(i: Int, set: Boolean, k: Color, modifier: Modifier, onTap: () -> Unit, onLong: () -> Unit) {
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLong)
    Box(
        modifier.height(30.dp).clip(RoundedCornerShape(7.dp))
            .background(if (set) k.copy(alpha = 0.8f) else Dj.Panel2)
            .border(1.dp, Color.Black, RoundedCornerShape(7.dp))
            .pointerInput(Unit) { detectTapGestures(onTap = { tap() }, onLongPress = { long() }) },
        contentAlignment = Alignment.Center,
    ) { Text("${i + 1}", color = if (set) Color.White else Dj.Mut, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp) }
}

@Composable
private fun TempoFader(deck: DjDeck, tempo: Float, k: Color) {
    Column(Modifier.width(34.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("+10", color = Dj.Mut, fontSize = 9.sp)
        VFader((tempo + 10f) / 20f, k, Modifier.weight(1f), center = true) { deck.setTempo(((it * 20f - 10f) * 10).roundToInt() / 10f) }
        Text("−10", color = Dj.Mut, fontSize = 9.sp)
        Text((if (tempo > 0) "+" else "") + "%.1f".format(tempo), color = Dj.Ink, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}

/** Vertical fader, 0 at the bottom. Double tap on a [center] fader resets it to the middle. */
@Composable
private fun VFader(value: Float, k: Color, modifier: Modifier, center: Boolean = false, onChange: (Float) -> Unit) {
    val cb by rememberUpdatedState(onChange)
    val v by rememberUpdatedState(value)
    Canvas(
        modifier.width(28.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, drag ->
                    change.consume()
                    cb((v - drag / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(center) { detectTapGestures(onDoubleTap = { if (center) cb(0.5f) }) },
    ) {
        val x = size.width / 2
        val pad = 8.dp.toPx()
        drawRoundRect(Color.Black, Offset(x - 2.dp.toPx(), pad), Size(4.dp.toPx(), size.height - 2 * pad), CornerRadius(2.dp.toPx()))
        if (center) drawRect(Dj.Mut, Offset(x - 7.dp.toPx(), size.height / 2), Size(14.dp.toPx(), 1.dp.toPx()))
        val y = pad + (1 - value) * (size.height - 2 * pad)
        drawRoundRect(k, Offset(x - 11.dp.toPx(), y - 6.dp.toPx()), Size(22.dp.toPx(), 12.dp.toPx()), CornerRadius(4.dp.toPx()))
        drawRect(Color.White.copy(alpha = 0.8f), Offset(x - 9.dp.toPx(), y - 0.5.dp.toPx()), Size(18.dp.toPx(), 1.dp.toPx()))
    }
}

@Composable
private fun Mixer(vm: DjViewModel, deckC: Boolean, land: Boolean, modifier: Modifier, onPick: (DjDeck) -> Unit) {
    val xf by vm.crossfader.collectAsStateWithLifecycle()
    val secs by vm.mixSeconds.collectAsStateWithLifecycle()
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1A161E), Color(0xFF0F0D12))))
            .border(1.dp, Dj.Edge, RoundedCornerShape(18.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().then(if (land) Modifier.weight(1f) else Modifier.height(200.dp)),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            // Bigger knobs so a thumb hits the right one; a little smaller when Deck C needs room too.
            val knob = when {
                deckC -> 36.dp
                land -> 42.dp
                else -> 46.dp
            }
            Channel(vm.a, land, knob)
            Channel(vm.b, land, knob)
            if (deckC) Channel(vm.c, land, knob, showPlay = { vm.togglePlay(vm.c) })
        }
        PlayBoth(vm, onPick)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", color = Dj.A, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            Slider(
                value = xf, onValueChange = vm::setCrossfader,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Dj.Edge, inactiveTrackColor = Dj.Edge),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            Text("B", color = Dj.B, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            MixButton("⟵ " + stringResource(R.string.dj_mix_secs, secs)) { vm.mixTo(false) }
            MixButton(stringResource(R.string.dj_mix_secs, secs) + " ⟶") { vm.mixTo(true) }
        }
    }
}

/** PLAY A + B: starts both decks together so the mix is heard live; tap again to stop both. */
@Composable
private fun PlayBoth(vm: DjViewModel, onPick: (DjDeck) -> Unit) {
    val a by vm.a.state.collectAsStateWithLifecycle()
    val b by vm.b.state.collectAsStateWithLifecycle()
    val on = a.playing && b.playing
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50))
            .background(if (on) Brush.horizontalGradient(listOf(Dj.A, Dj.B)) else Brush.verticalGradient(listOf(Color(0xFF2E2735), Color(0xFF141118))))
            .border(1.dp, if (on) Color.Transparent else Dj.Go, RoundedCornerShape(50))
            .clickable { vm.playBoth()?.let(onPick) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(if (on) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = if (on) Color.White else Dj.Go)
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(if (on) R.string.dj_stop_both else R.string.dj_play_both),
            color = if (on) Color.White else Dj.Go, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1,
        )
    }
}

@Composable
private fun MixButton(text: String, onClick: () -> Unit) {
    Text(
        text, color = Dj.Ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF0D0B10)).border(1.dp, Dj.Edge, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun Channel(deck: DjDeck, land: Boolean, knob: Dp, showPlay: (() -> Unit)? = null) {
    val st by deck.state.collectAsStateWithLifecycle()
    val k = Dj.color(deck)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxHeight()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(deck.id.toString(), color = k, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            if (showPlay != null) Icon(
                if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = k,
                modifier = Modifier.size(18.dp).clickable(onClick = showPlay),
            )
        }
        val knobs: @Composable () -> Unit = {
            Knob(stringResource(R.string.dj_hi), st.hi, k, knob) { deck.setEq(hi = it) }
            Knob(stringResource(R.string.dj_mid), st.mid, k, knob) { deck.setEq(mid = it) }
            Knob(stringResource(R.string.dj_bass), st.low, k, knob) { deck.setEq(low = it) }
        }
        val fader: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Vu(deck, Modifier.fillMaxHeight().width(6.dp))
                VFader(st.volume, k, Modifier.fillMaxHeight()) { deck.setVolume(it) }
            }
        }
        if (land) {
            // Landscape is short: knobs in a column with the fader beside them.
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(
                    Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) { knobs() }
                fader(Modifier.fillMaxHeight())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { knobs() }
            fader(Modifier.weight(1f))
        }
    }
}

/** EQ knob, -12..+12 dB. Drag up or down; double tap = 0. */
@Composable
private fun Knob(label: String, value: Float, k: Color, knobSize: Dp, onChange: (Float) -> Unit) {
    val cb by rememberUpdatedState(onChange)
    val v by rememberUpdatedState(value)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier.size(knobSize)
                .pointerInput(Unit) { detectVerticalDragGestures { ch, drag -> ch.consume(); cb((v - drag / 6f).coerceIn(-12f, 12f)) } }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { cb(0f) }) },
        ) {
            val r = size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(Color(0xFF3D3545), Color(0xFF141118)), Offset(r * 0.8f, r * 0.6f), r * 1.2f), r)
            drawCircle(Color.Black, r, style = Stroke(1.dp.toPx()))
            // Ring that fills from the centre mark: shows at a glance how far HI/MID/BASS is turned.
            val ring = 2.dp.toPx()
            drawArc(
                k.copy(alpha = 0.9f), startAngle = -90f, sweepAngle = v / 12f * 135f, useCenter = false,
                topLeft = Offset(ring, ring), size = Size(size.width - 2 * ring, size.height - 2 * ring), style = Stroke(ring),
            )
            val a = Math.toRadians((v / 12f * 135f - 90).toDouble())
            drawLine(
                k, Offset(center.x + r * 0.3f * cos(a).toFloat(), center.y + r * 0.3f * sin(a).toFloat()),
                Offset(center.x + r * 0.85f * cos(a).toFloat(), center.y + r * 0.85f * sin(a).toFloat()),
                strokeWidth = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
        Text(label, color = Dj.Mut, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** LED level meter, green to yellow to red. */
@Composable
private fun Vu(deck: DjDeck, modifier: Modifier) {
    val t = frameClock()
    val st by deck.state.collectAsStateWithLifecycle()
    Canvas(modifier) {
        t
        val n = 14
        val gap = 1.dp.toPx()
        val h = (size.height - gap * (n - 1)) / n
        val lit = if (st.playing) (deck.level.coerceIn(0f, 1f) * n).roundToInt() else 0
        for (i in 0 until n) {
            val y = size.height - (i + 1) * h - i * gap
            val col = when {
                i >= lit -> Color(0xFF231E29)
                i >= 12 -> Dj.A
                i >= 9 -> Color(0xFFFFD166)
                else -> Dj.Go
            }
            drawRoundRect(col, Offset(0f, y), Size(size.width, h), CornerRadius(1.dp.toPx()))
        }
    }
}

@Composable
private fun ProLock(onGetPro: () -> Unit) {
    val context = LocalContext.current
    var canTry by remember { mutableStateOf(ProTrial.canTryout(context)) }
    Box(
        Modifier.fillMaxSize().background(Color(0xE60B0A0D)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(20.dp).widthIn(max = 360.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF1B1620))
                .border(1.dp, Dj.Gold, RoundedCornerShape(22.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.dj_lock_title), color = Dj.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.dj_lock_body), color = Color(0xFFD8CFE3), fontSize = 14.sp)
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(13.dp)).background(Dj.Gold).clickable(onClick = onGetPro),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.pro_get), color = Color(0xFF1A140C), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
            if (canTry) Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(13.dp)).border(1.dp, Dj.Edge, RoundedCornerShape(13.dp))
                    .clickable { if (ProTrial.startTryout(context)) canTry = false },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.dj_try, ProTrial.TRYOUT_MINUTES), color = Dj.Ink, fontSize = 14.sp,
                    textAlign = TextAlign.Center, maxLines = 2,
                )
            }
        }
    }
}
