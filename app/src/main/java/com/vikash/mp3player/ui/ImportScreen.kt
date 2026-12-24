package com.vikash.mp3player.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.vikash.mp3player.R
import com.vikash.mp3player.data.ImportStore
import com.vikash.mp3player.data.ImportedPlaylist
import com.vikash.mp3player.data.ImportedTrack
import com.vikash.mp3player.data.PlaylistImport
import com.vikash.mp3player.data.ScreenshotReader
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.data.StreamingApp
import com.vikash.mp3player.data.WishItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

/** The import screens' own look: pure white with Ampli red, as approved for this flow. */
private object Im {
    val Bg = Color(0xFFFFFFFF)
    val Card = Color(0xFFF5F5F7)
    val Line = Color(0xFFE8E8ED)
    val Ink = Color(0xFF111114)
    val Mute = Color(0xFF5F5F66)
    val Red = Color(0xFFE5383B)
    val RedDeep = Color(0xFF5A2236)
    val Gold = Color(0xFFF5B94A)
    val GoldInk = Color(0xFF7A4E00)
}

private enum class Step { Source, Paste, Pick, Matching, Confirm, Done, Wishlist }

/** One picked playlist after matching; [decided] holds the user's answers for "maybe" songs. */
private class Matched(val playlist: ImportedPlaylist, val results: List<PlaylistImport.Result>) {
    val decided = mutableStateListOf<Boolean?>().apply { repeat(results.size) { add(null) } }
}

/**
 * "Bring your playlists to Ampli": choose where the list comes from, pick playlists, watch the
 * cassette match them against the phone's songs, confirm the unsure ones by swiping, celebrate,
 * then see where to get the missing songs. Only song names move; no audio is ever downloaded.
 */
@Composable
fun ImportScreen(
    library: List<Song>,
    store: ImportStore,
    startApp: StreamingApp?,
    openWishlist: Boolean,
    onCreatePlaylist: (name: String, songIds: List<String>) -> String,
    onPlay: (List<Song>, Int, String) -> Unit,
    onRescan: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (openWishlist) Step.Wishlist else Step.Source) }
    var app by remember { mutableStateOf(startApp) }
    var found by remember { mutableStateOf<List<ImportedPlaylist>>(emptyList()) }
    val chosen = remember { mutableStateListOf<Int>() }
    var matched by remember { mutableStateOf<List<Matched>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf<List<Pair<String, List<Song>>>>(emptyList()) }

    LightStatusBar()
    LaunchedEffect(Unit) { com.vikash.mp3player.data.OwnerHooks.event("feature_playlist_import") }

    fun back() {
        step = when (step) {
            Step.Paste, Step.Pick -> Step.Source
            Step.Wishlist -> if (made.isNotEmpty()) Step.Done else { onClose(); return }
            Step.Source, Step.Done -> { onClose(); return }
            Step.Matching, Step.Confirm -> return
        }
    }
    BackHandler(onBack = ::back)

    fun gotLists(lists: List<ImportedPlaylist>) {
        busy = false
        if (lists.isEmpty()) { error = context.getString(R.string.import_nothing_read); return }
        error = null
        found = lists
        chosen.clear(); chosen.addAll(lists.indices.take(3))
        step = Step.Pick
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch { gotLists(withContext(Dispatchers.IO) { PlaylistImport.readFile(context, uri) }) }
        }
    }
    val shotPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) {
            busy = true
            scope.launch {
                val lines = withContext(Dispatchers.Default) { ScreenshotReader.readLines(context, uris) }
                val name = context.getString(R.string.import_screenshot_name, app?.label ?: "Ampli")
                gotLists(listOfNotNull(withContext(Dispatchers.Default) { PlaylistImport.fromScreenshotLines(lines, library, name) }))
            }
        }
    }

    fun startMatching() {
        val picked = chosen.sorted().mapNotNull { found.getOrNull(it) }
        if (picked.isEmpty()) return
        busy = true
        scope.launch {
            matched = withContext(Dispatchers.Default) { picked.map { Matched(it, PlaylistImport.match(it.tracks, library)) } }
            busy = false
            step = Step.Matching
        }
    }

    fun finish() {
        val byId = library.associateBy { it.id }
        val wishes = mutableListOf<WishItem>()
        made = matched.map { m ->
            val songs = m.results.mapIndexedNotNull { i, r ->
                when {
                    r.match == PlaylistImport.Match.Found -> r.song
                    r.match == PlaylistImport.Match.Maybe && m.decided[i] == true -> r.song
                    else -> null
                }
            }.distinctBy { it.id }
            val id = onCreatePlaylist(m.playlist.name, songs.map { it.id })
            m.results.forEachIndexed { i, r ->
                val missing = r.match == PlaylistImport.Match.Missing ||
                    (r.match == PlaylistImport.Match.Maybe && m.decided[i] != true)
                if (missing) wishes += WishItem(r.track.title, r.track.artist, id, m.playlist.name)
            }
            m.playlist.name to songs.mapNotNull { byId[it.id] }
        }
        store.addWishes(wishes)
        store.importsDone = store.importsDone + 1
        com.vikash.mp3player.data.OwnerHooks.event("playlist_import_done")
        step = Step.Done
    }

    Box(Modifier.fillMaxSize().background(Im.Bg).systemBarsPadding()) {
        AnimatedContent(
            targetState = step,
            transitionSpec = { (fadeIn(tween(300)) + slideInHorizontally(tween(320)) { it / 8 }) togetherWith fadeOut(tween(180)) },
            label = "import-step",
        ) { s ->
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                when (s) {
                    Step.Source -> SourceStep(
                        app = app, busy = busy, error = error,
                        onBack = ::back,
                        onPickApp = { app = it },
                        onFile = { filePicker.launch(arrayOf("*/*")) },
                        onPaste = { step = Step.Paste },
                        onScreenshot = { shotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onWishlist = { step = Step.Wishlist },
                        wishCount = store.wishlist().size,
                    )
                    Step.Paste -> PasteStep(onBack = ::back) { text ->
                        gotLists(listOfNotNull(PlaylistImport.parseText(text, context.getString(R.string.import_pasted_name))))
                    }
                    Step.Pick -> PickStep(found, chosen, busy, onBack = ::back, onGo = ::startMatching)
                    Step.Matching -> MatchingStep(matched) {
                        step = if (matched.any { m -> m.results.any { it.match == PlaylistImport.Match.Maybe } }) Step.Confirm else { finish(); Step.Done }
                    }
                    Step.Confirm -> ConfirmStep(matched, onDone = ::finish)
                    Step.Done -> DoneStep(
                        made = made,
                        missing = store.wishlist().count { w -> made.any { it.first == w.playlistName } },
                        onPlay = { songs, label -> if (songs.isNotEmpty()) { onPlay(songs, 0, label); onClose() } },
                        onWishlist = { step = Step.Wishlist },
                        onClose = onClose,
                    )
                    Step.Wishlist -> WishlistStep(store, library, onBack = ::back, onRescan = onRescan)
                }
            }
        }
    }
}

/** Dark status-bar icons on the white screen; puts the app's own setting back when leaving. */
@Composable
private fun LightStatusBar() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = ctl?.isAppearanceLightStatusBars
        val beforeNav = ctl?.isAppearanceLightNavigationBars
        ctl?.isAppearanceLightStatusBars = true
        ctl?.isAppearanceLightNavigationBars = true
        onDispose {
            if (before != null) ctl?.isAppearanceLightStatusBars = before
            if (beforeNav != null) ctl?.isAppearanceLightNavigationBars = beforeNav
        }
    }
}

@Composable
private fun TopBar(title: String, onBack: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.import_back), tint = Im.Ink)
        }
        Text(title, color = Im.Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun RedButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
            .background(if (enabled) Im.Red else Im.Line)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) Color.White else Im.Mute, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center) }
}

@Composable
private fun LineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
            .border(1.5.dp, Im.Line, RoundedCornerShape(26.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Im.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center) }
}

// ------------------------------------------------------------------ 1. where the list comes from

@Composable
private fun SourceStep(
    app: StreamingApp?,
    busy: Boolean,
    error: String?,
    wishCount: Int,
    onBack: () -> Unit,
    onPickApp: (StreamingApp) -> Unit,
    onFile: () -> Unit,
    onPaste: () -> Unit,
    onScreenshot: () -> Unit,
    onWishlist: () -> Unit,
) {
    val context = LocalContext.current
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TopBar(stringResource(R.string.import_title), onBack) }
        item {
            Text(stringResource(R.string.import_headline), color = Im.Ink, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.import_sub), color = Im.Mute, fontSize = 15.sp)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StreamingApp.entries.forEach { a ->
                    val on = a == app
                    Box(
                        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (on) Im.Ink else Im.Card).clickable { onPickApp(a) }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(a.label, color = if (on) Color.White else Im.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
        if (app != null) item { HowToCard(app, ::open, onFile) }
        item { SourceRow(Icons.Default.Description, stringResource(R.string.import_src_file), stringResource(R.string.import_src_file_sub), onFile) }
        item { SourceRow(Icons.Default.TableChart, stringResource(R.string.import_src_csv), stringResource(R.string.import_src_csv_sub), onFile) }
        item { SourceRow(Icons.Default.ContentPaste, stringResource(R.string.import_src_paste), stringResource(R.string.import_src_paste_sub), onPaste) }
        item { SourceRow(Icons.Default.Image, stringResource(R.string.import_src_shot), stringResource(R.string.import_src_shot_sub), onScreenshot) }
        if (busy) item { Text(stringResource(R.string.import_reading), color = Im.Red, fontWeight = FontWeight.SemiBold) }
        if (error != null) item { Text(error, color = Im.Red) }
        if (wishCount > 0) item {
            LineButton(stringResource(R.string.import_open_wishlist, wishCount), Modifier.fillMaxWidth(), onWishlist)
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Im.Card).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Lock, null, tint = Im.Red, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.import_privacy), color = Im.Mute, fontSize = 13.sp)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun HowToCard(app: StreamingApp, open: (String) -> Unit, onFile: () -> Unit) {
    val steps = when (app) {
        StreamingApp.Spotify -> listOf(R.string.import_sp_1, R.string.import_sp_2, R.string.import_sp_3, R.string.import_sp_4)
        else -> listOf(R.string.import_csv_1, R.string.import_csv_2, R.string.import_csv_3)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Im.Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.import_howto, app.label), color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        steps.forEachIndexed { i, res ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Im.Red), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text(stringResource(res, app.label), color = Im.Ink, fontSize = 14.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton(
                stringResource(if (app == StreamingApp.Spotify) R.string.import_open_spotify_page else R.string.import_open_csv_site),
                Modifier.weight(1f),
            ) { open(if (app == StreamingApp.Spotify) PlaylistImport.SPOTIFY_DATA_URL else PlaylistImport.CSV_HELP_URL) }
            RedButton(stringResource(R.string.import_choose_file), Modifier.weight(1f), onClick = onFile)
        }
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(16.dp))
            .border(1.dp, Im.Line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Im.Card), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Im.Red)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Im.Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(sub, color = Im.Mute, fontSize = 13.sp)
        }
    }
}

// ------------------------------------------------------------------ paste

@Composable
private fun PasteStep(onBack: () -> Unit, onRead: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(stringResource(R.string.import_src_paste), onBack)
        Text(stringResource(R.string.import_paste_hint), color = Im.Mute)
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().weight(1f),
            placeholder = { Text("Kesariya - Arijit Singh\nPasoori - Ali Sethi\n…", color = Im.Mute) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Im.Ink, unfocusedTextColor = Im.Ink,
                focusedBorderColor = Im.Red, unfocusedBorderColor = Im.Line, cursorColor = Im.Red,
            ),
        )
        RedButton(stringResource(R.string.import_read_list), Modifier.fillMaxWidth().padding(bottom = 16.dp), enabled = text.isNotBlank()) { onRead(text) }
    }
}

// ------------------------------------------------------------------ 2. pick playlists

private val CoverPairs = listOf(
    Color(0xFFE5383B) to Color(0xFF5A2236), Color(0xFFF5B94A) to Color(0xFF8A4B1F),
    Color(0xFF6E5AA8) to Color(0xFF2A1F33), Color(0xFF2E9E8F) to Color(0xFF113A35),
    Color(0xFF3D6FD8) to Color(0xFF1A2A55),
)

@Composable
private fun PickStep(lists: List<ImportedPlaylist>, chosen: MutableList<Int>, busy: Boolean, onBack: () -> Unit, onGo: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.import_pick_title), onBack)
        Text(stringResource(R.string.import_pick_found, lists.size), color = Im.Mute, modifier = Modifier.padding(bottom = 10.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(lists.size) { i ->
                val p = lists[i]
                val on = i in chosen
                val (a, b) = CoverPairs[i % CoverPairs.size]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .border(BorderStroke(1.5.dp, if (on) Im.Red else Im.Line), RoundedCornerShape(18.dp))
                        .clickable { if (on) chosen.remove(i) else chosen.add(i) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(a, b))),
                        contentAlignment = Alignment.Center,
                    ) { Text(p.name.take(1).uppercase(), color = Color.White, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, fontSize = 26.sp) }
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Im.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.import_n_songs, p.tracks.size), color = Im.Mute, fontSize = 13.sp)
                    }
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(if (on) Im.Red else Color.Transparent)
                            .border(2.dp, if (on) Im.Red else Im.Line, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Text("✓", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
        RedButton(
            if (busy) stringResource(R.string.import_reading) else stringResource(R.string.import_bring_n, chosen.size),
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            enabled = chosen.isNotEmpty() && !busy,
            onClick = onGo,
        )
    }
}

// ------------------------------------------------------------------ 3. cassette matching

@Composable
private fun MatchingStep(matched: List<Matched>, onDone: () -> Unit) {
    val all = remember(matched) { matched.flatMap { m -> m.results.map { m.playlist.name to it } } }
    val total = all.size
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(all) {
        val ms = (total * 90).coerceIn(1_800, 5_500)
        reveal.animateTo(total.toFloat(), tween(ms, easing = LinearEasing))
        delay(700)
        onDone()
    }
    val shown = reveal.value.toInt().coerceIn(0, total)
    val currentName = all.getOrNull((shown - 1).coerceAtLeast(0))?.first ?: matched.firstOrNull()?.playlist?.name.orEmpty()
    val foundCount = all.take(shown).count { it.second.match == PlaylistImport.Match.Found }
    val spinning = shown < total

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.import_matching, currentName), color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Cassette(currentName, progress = if (total == 0) 1f else shown / total.toFloat(), spinning = spinning, modifier = Modifier.fillMaxWidth().height(170.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text("$foundCount", color = Im.Red, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 56.sp)
            Text("  " + stringResource(R.string.import_of_found, total), color = Im.Mute, modifier = Modifier.padding(bottom = 10.dp))
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val rows = all.withIndex().take(shown).reversed().take(14)
            items(rows, key = { it.index }) { row -> MatchRow(row.value.second, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun MatchRow(r: PlaylistImport.Result, modifier: Modifier = Modifier) {
    val (mark, bg, fg, label) = when (r.match) {
        PlaylistImport.Match.Found -> Quad("✓", Im.Red, Color.White, stringResource(R.string.import_row_found))
        PlaylistImport.Match.Maybe -> Quad("?", Im.Gold, Im.Ink, stringResource(R.string.import_row_maybe))
        PlaylistImport.Match.Missing -> Quad("✕", Im.Line, Im.Mute, stringResource(R.string.import_row_missing))
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Im.Card).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Text(mark, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(r.track.title, color = Im.Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(r.track.artist, label).filter { it.isNotBlank() }.joinToString(" · "), color = Im.Mute, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private data class Quad(val a: String, val b: Color, val c: Color, val d: String)

/** Ampli's cassette: label with the playlist name, spinning reels, tape that grows as songs land. */
@Composable
private fun Cassette(name: String, progress: Float, spinning: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "reels")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    val spin = if (spinning) angle else 0f
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(300.dp).height(156.dp)) {
            val w = size.width; val h = size.height
            drawRoundRect(Color(0xFFF1F1F4), cornerRadius = CornerRadius(18.dp.toPx()))
            drawRoundRect(Im.Line, cornerRadius = CornerRadius(18.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            // label strip
            drawRoundRect(Im.Ink, topLeft = Offset(18.dp.toPx(), 12.dp.toPx()), size = Size(w - 36.dp.toPx(), 44.dp.toPx()), cornerRadius = CornerRadius(8.dp.toPx()))
            // window
            val winTop = 66.dp.toPx(); val winH = 56.dp.toPx()
            drawRoundRect(Color.White, topLeft = Offset(60.dp.toPx(), winTop), size = Size(w - 120.dp.toPx(), winH), cornerRadius = CornerRadius(winH / 2))
            val r = 22.dp.toPx()
            listOf(60.dp.toPx() + 8.dp.toPx() + r, w - 60.dp.toPx() - 8.dp.toPx() - r).forEach { cx ->
                val c = Offset(cx, winTop + winH / 2)
                drawCircle(Color(0xFFF1F1F4), r, c)
                for (k in 0 until 6) {
                    val a = Math.toRadians((spin + k * 60).toDouble())
                    val inner = r * 0.45f; val outer = r * 0.92f
                    drawLine(
                        Im.Red,
                        Offset(c.x + inner * kotlin.math.cos(a).toFloat(), c.y + inner * kotlin.math.sin(a).toFloat()),
                        Offset(c.x + outer * kotlin.math.cos(a).toFloat(), c.y + outer * kotlin.math.sin(a).toFloat()),
                        strokeWidth = 3.dp.toPx(),
                    )
                }
            }
            // tape
            val tw = (w - 140.dp.toPx()) * progress.coerceIn(0f, 1f)
            drawRoundRect(Im.Red, topLeft = Offset(70.dp.toPx(), h - 20.dp.toPx()), size = Size(tw, 6.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()))
        }
        Row(
            Modifier.width(264.dp).offset(y = (-44).dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, color = Color.White, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("Ampli · Side A", color = Color(0xFFBDBDC6), fontSize = 11.sp)
        }
    }
}

// ------------------------------------------------------------------ 4. swipe to confirm

@Composable
private fun ConfirmStep(matched: List<Matched>, onDone: () -> Unit) {
    val queue = remember(matched) {
        matched.flatMap { m -> m.results.indices.filter { m.results[it].match == PlaylistImport.Match.Maybe }.map { m to it } }
    }
    var index by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    LaunchedEffect(index) { if (index >= queue.size) onDone() }
    fun decide(yes: Boolean) {
        val (m, i) = queue.getOrNull(index) ?: return
        m.decided[i] = yes
        scope.launch {
            dx.animateTo(if (yes) 1400f else -1400f, tween(260))
            dx.snapTo(0f)
            index++
        }
    }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.import_confirm_title, (queue.size - index).coerceAtLeast(0)), color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Text(stringResource(R.string.import_confirm_sub), color = Im.Mute, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            queue.getOrNull(index + 1)?.let { (m, i) -> ConfirmCard(m.results[i], Modifier.graphicsLayer { scaleX = 0.94f; scaleY = 0.94f; translationY = 28f; alpha = 0.6f }) }
            queue.getOrNull(index)?.let { (m, i) ->
                ConfirmCard(
                    m.results[i],
                    Modifier
                        .offset { IntOffset(dx.value.roundToInt(), 0) }
                        .graphicsLayer { rotationZ = dx.value / 40f }
                        .pointerInput(index) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        dx.value > 220f -> decide(true)
                                        dx.value < -220f -> decide(false)
                                        else -> scope.launch { dx.animateTo(0f, spring()) }
                                    }
                                },
                            ) { change, drag -> change.consume(); scope.launch { dx.snapTo(dx.value + drag) } }
                        },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineButton(stringResource(R.string.import_no), Modifier.weight(1f)) { decide(false) }
            Box(
                Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(Im.Gold).clickable { decide(true) },
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.import_yes), color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        }
    }
}

@Composable
private fun ConfirmCard(r: PlaylistImport.Result, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(24.dp)).background(Color.White)
            .border(1.dp, Im.Line, RoundedCornerShape(24.dp)).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.import_row_maybe), color = Im.GoldInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(r.track.title, color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (r.track.artist.isNotBlank()) Text(r.track.artist, color = Im.Mute)
        Spacer(Modifier.weight(1f))
        val s = r.song
        if (s != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Im.Card).padding(12.dp)) {
            Text(stringResource(R.string.import_file_on_phone), color = Im.Mute, fontSize = 13.sp)
            Text(s.fileName.ifBlank { s.title }, color = Im.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(s.artist, s.folder).filter { it.isNotBlank() }.joinToString(" · "), color = Im.Mute, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------------ 5. done

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoneStep(
    made: List<Pair<String, List<Song>>>,
    missing: Int,
    onPlay: (List<Song>, String) -> Unit,
    onWishlist: () -> Unit,
    onClose: () -> Unit,
) {
    val first = made.firstOrNull()
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
    Box(Modifier.fillMaxSize()) {
        Confetti()
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.import_close), tint = Im.Ink) }
            }
            Box(
                Modifier.size(230.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -12f }
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Im.Red, Im.RedDeep, Color(0xFF2A1F33)))),
                contentAlignment = Alignment.BottomStart,
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(first?.first.orEmpty(), color = Color.White, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 40.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.import_cover_sub, first?.second?.size ?: 0), color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(if (made.size > 1) R.string.import_done_many else R.string.import_done_one, made.size), color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 30.sp, textAlign = TextAlign.Center)
            Text(stringResource(R.string.import_done_sub), color = Im.Mute, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.import_chip_found, made.sumOf { it.second.size }))
                if (missing > 0) Chip(stringResource(R.string.import_chip_wish, missing))
                made.drop(1).take(3).forEach { Chip(stringResource(R.string.import_chip_ready, it.first)) }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (missing > 0) LineButton(stringResource(R.string.import_where_get, missing), Modifier.weight(1f), onWishlist)
                RedButton("▶ " + stringResource(R.string.import_play_now), Modifier.weight(1f), enabled = first?.second?.isNotEmpty() == true) {
                    first?.let { onPlay(it.second, it.first) }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Im.Card).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, color = Im.Mute, fontSize = 13.sp)
    }
}

/** A short burst of falling paper in Ampli red, gold and grey. Skipped when animations are off. */
@Composable
private fun Confetti() {
    val context = LocalContext.current
    val off = remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    if (off) return
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(2200, easing = FastOutSlowInEasing)) }
    val bits = remember {
        val r = Random(7)
        List(46) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.4f, r.nextFloat() * 720f - 360f, r.nextInt(3).toFloat()) }
    }
    val colors = listOf(Im.Red, Im.Gold, Color(0xFFBDBDC6))
    if (p.value < 1f) Canvas(Modifier.fillMaxSize()) {
        bits.forEach { b ->
            val y = -20f + (size.height + 40f) * (p.value * (0.7f + b[1]))
            val x = size.width * b[0] + kotlin.math.sin((p.value * 6 + b[0] * 10).toDouble()).toFloat() * 18f
            val c = colors[b[3].toInt()].copy(alpha = (1f - p.value).coerceIn(0f, 1f))
            val s = 8.dp.toPx()
            rotate(b[2] * p.value, Offset(x, y)) {
                drawRoundRect(c, topLeft = Offset(x - s / 2, y - s), size = Size(s, s * 1.7f), cornerRadius = CornerRadius(2f))
            }
        }
    }
}

// ------------------------------------------------------------------ 6. wishlist

@Composable
private fun WishlistStep(store: ImportStore, library: List<Song>, onBack: () -> Unit, onRescan: () -> Unit) {
    val context = LocalContext.current
    var wishes by remember { mutableStateOf(store.wishlist()) }
    LaunchedEffect(library) { wishes = store.wishlist() }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.import_wishlist_title, wishes.size), onBack)
        Text(stringResource(R.string.import_wishlist_sub), color = Im.Mute, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Im.Card).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(stringResource(R.string.import_where_title), color = Im.Ink, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.import_where_buy), color = Im.Mute, fontSize = 13.sp)
                    Text(stringResource(R.string.import_where_free), color = Im.Mute, fontSize = 13.sp)
                    Text(stringResource(R.string.import_where_phone), color = Im.Mute, fontSize = 13.sp)
                }
            }
            if (wishes.isEmpty()) item {
                Text(stringResource(R.string.import_wishlist_empty), color = Im.Mute, modifier = Modifier.padding(vertical = 24.dp))
            }
            items(wishes, key = { "${it.playlistId}|${it.title}|${it.artist}" }) { w ->
                WishRow(
                    w,
                    onOpen = ::open,
                    onRescan = onRescan,
                    onRemove = { store.removeWish(w); wishes = store.wishlist() },
                    modifier = Modifier.animateItem(),
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WishRow(w: WishItem, onOpen: (String) -> Unit, onRescan: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val track = ImportedTrack(w.title, w.artist)
    var buyMenu by remember { mutableStateOf(false) }
    var freeMenu by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Im.Line, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.title, color = Im.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(w.artist, w.playlistName).filter { it.isNotBlank() }.joinToString(" · "), color = Im.Mute, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onRemove) { Icon(Icons.Default.Close, stringResource(R.string.import_remove), tint = Im.Mute) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box {
                Pill(stringResource(R.string.import_buy), Im.Red, Color.White) { buyMenu = true }
                DropdownMenu(buyMenu, { buyMenu = false }) {
                    PlaylistImport.buyLinks(track).forEach { (name, url) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { buyMenu = false; onOpen(url) })
                    }
                }
            }
            Box {
                Pill(stringResource(R.string.import_listen_free), Im.Card, Im.Ink) { freeMenu = true }
                DropdownMenu(freeMenu, { freeMenu = false }) {
                    PlaylistImport.listenFreeLinks(track).forEach { (name, url) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { freeMenu = false; onOpen(url) })
                    }
                }
            }
            Pill(stringResource(R.string.import_search_phone), Im.Card, Im.Ink, onRescan)
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
}

// ------------------------------------------------------------------ Home card

/**
 * "Came from Spotify? Bring your playlists": shown on Home only when Spotify, Amazon Music or
 * YouTube Music is installed, until the user imports once or closes it.
 */
@Composable
fun ImportHomeCard(store: ImportStore, onOpen: (StreamingApp) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<StreamingApp>>(emptyList()) }
    var hidden by remember { mutableStateOf(store.homeCardDismissed || store.importsDone > 0) }
    LaunchedEffect(Unit) { if (!hidden) apps = withContext(Dispatchers.IO) { PlaylistImport.installedApps(context) } }
    if (hidden || apps.isEmpty()) return
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White)
            .border(1.dp, Im.Line, RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                stringResource(R.string.import_home_title, apps.first().label),
                color = Im.Ink, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 25.sp, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { store.homeCardDismissed = true; hidden = true }) {
                Icon(Icons.Default.Close, stringResource(R.string.import_close), tint = Im.Mute)
            }
        }
        Text(stringResource(R.string.import_home_sub), color = Im.Mute, fontSize = 14.sp)
        apps.forEach { a ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(Im.Card)
                    .clickable { onOpen(a) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.import_home_from, a.label), color = Im.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("→", color = Im.Red, fontWeight = FontWeight.Bold)
            }
        }
    }
}
