package com.vikash.mp3player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import com.vikash.mp3player.ui.skin.LocalSkin
import com.vikash.mp3player.ui.skin.PaperKey
import com.vikash.mp3player.ui.skin.PaperPanel
import com.vikash.mp3player.ui.skin.skinBackdrop
import com.vikash.mp3player.ui.skin.skinScreenColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.vikash.mp3player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.vikash.mp3player.playback.PlayerConnection
import com.vikash.mp3player.playback.PlayerUiState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    player: PlayerConnection,
    favorites: List<String>,
    onToggleFavorite: (id: String, title: String) -> Unit,
    seekStyle: SeekStyle,
    onSetRingtone: () -> Unit,
    abLoop: AbLoop,
    onCycleAb: () -> Unit,
    onCarMode: () -> Unit,
    isPro: Boolean,
    onGetPro: () -> Unit,
    onClose: () -> Unit,
    onVisualizer: () -> Unit = {},
    onMakeStatus: () -> Unit = {},
    introToken: Int = 0,
    introShown: Int = 0,
    onIntroShown: (Int) -> Unit = {},
    playerStyle: com.vikash.mp3player.data.PlayerStyle = com.vikash.mp3player.data.PlayerStyle.Tape,
    stylesUnlocked: Boolean = false,
    onPickStyle: (com.vikash.mp3player.data.PlayerStyle) -> Unit = {},
    /** Free users: a native ad card under the controls. */
    showAd: Boolean = false,
    /** Song radio from the current song. */
    onStartRadio: () -> Unit = {},
    /** Pro: Smart shuffle on/off (free users get the Pro screen). */
    onSmartShuffle: (Boolean) -> Unit = {},
    /** Party mode: play this song on many phones at once. */
    onParty: () -> Unit = {},
) {
    androidx.compose.runtime.LaunchedEffect(Unit) { com.vikash.mp3player.data.OwnerHooks.event("feature_record_player") }
    var showCast by remember { mutableStateOf(false) }
    val casting by com.vikash.mp3player.cast.CastState.casting.collectAsState()
    var showQueue by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSound by remember { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showStyles by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val dockCtx = androidx.compose.ui.platform.LocalContext.current
    var dockTools by remember { mutableStateOf(NpDock.load(dockCtx)) }
    // Free users: a locked style plays for a few seconds ("Pro preview"), then asks to unlock.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var previewStyle by remember { mutableStateOf<com.vikash.mp3player.data.PlayerStyle?>(null) }
    var lockedStyle by remember { mutableStateOf<com.vikash.mp3player.data.PlayerStyle?>(null) }
    var previewLeft by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(previewStyle) {
        val s = previewStyle ?: return@LaunchedEffect
        for (left in StylePreview.SECONDS downTo 1) { previewLeft = left; delay(1000) }
        lockedStyle = s
        previewStyle = null
    }
    LaunchedEffect(stylesUnlocked) { if (stylesUnlocked) { previewStyle = null; lockedStyle = null } }
    val bookmarkStore = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.vikash.mp3player.MusicApp).bookmarks
    val allBookmarks by bookmarkStore.all.collectAsState()
    // Predictive back (Android 14+): the player shrinks with the gesture so you see where it goes.
    var backProgress by remember { mutableFloatStateOf(0f) }
    androidx.activity.compose.PredictiveBackHandler { events ->
        try {
            events.collect { if (!showQueue) backProgress = it.progress }
            if (showQueue) showQueue = false else onClose()
        } finally {
            backProgress = 0f
        }
    }
    // A song tapped in a list: the record drops onto the deck and the arm swings in, once per tap.
    // Keyed on the tap only, so marking it shown doesn't cut the animation short.
    val intro = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(introToken) {
        if (introToken != 0 && introToken != introShown) {
            onIntroShown(introToken)
            intro.snapTo(0f)
            intro.animateTo(1f, androidx.compose.animation.core.tween(1500, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    val current = state.current
    if (current == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val haptics = rememberHaptics()
    // The cover's own colour, washed softly behind the player.
    val rawTint = rememberCoverTint(current.artworkUri, androidx.compose.ui.graphics.Color.Transparent)
    // Ampli look: Rose Pink by default, or the cover colour pulled toward rose (owner, 2026-12-19).
    val ampliSkin = LocalSkin.current.skin == com.vikash.mp3player.data.UiSkin.Ampli
    val lookContext = androidx.compose.ui.platform.LocalContext.current
    remember { com.vikash.mp3player.data.AmpliLook.load(lookContext) }
    val ampliBackdrop by com.vikash.mp3player.data.AmpliLook.backdrop.collectAsState()
    val rose = androidx.compose.ui.graphics.Color(0xFFE11D48)
    val coverTint = when {
        !ampliSkin -> rawTint
        ampliBackdrop == com.vikash.mp3player.data.AmpliLook.Backdrop.Rose -> rose
        rawTint.alpha < 0.05f -> rose
        else -> androidx.compose.ui.graphics.lerp(rawTint.copy(alpha = 1f), rose, 0.35f)
    }
    val washStrength = if (ampliSkin) 0.42f else 0.30f

    // Poll the position while visible; the controller doesn't push position updates.
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.current, state.isPlaying) {
        while (true) {
            if (!dragging) position = player.positionMs()
            delay(if (state.isPlaying) 100 else 500) // frequent updates keep the animated bar smooth
        }
    }

    Surface(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val k = backProgress
                scaleX = 1f - k * 0.1f
                scaleY = 1f - k * 0.1f
                translationX = k * 24.dp.toPx()
                shape = androidx.compose.foundation.shape.RoundedCornerShape((k * 28f).dp)
                clip = k > 0f
            }
            .dragDownToClose(enabled = !showQueue, onClose = onClose)
            .skinBackdrop(),
        color = skinScreenColor(),
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(Modifier.fillMaxSize().coverWash(coverTint, washStrength).systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.player_close)) }
                // One line for the title; Cast, Party, Car mode and Ringtone live in the ⋮ menu so it
                // never wraps (owner, 2026-12-24). The cast icon stays out while casting.
                Text(
                    if (showQueue) stringResource(R.string.player_queue) else stringResource(R.string.player_now_playing),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (casting) IconButton(onClick = { showCast = true }) {
                    Icon(Icons.Default.CastConnected, stringResource(R.string.cast_play_on_tv), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { showQueue = !showQueue }) { Icon(Icons.Default.QueueMusic, stringResource(R.string.player_queue)) }
                androidx.compose.foundation.layout.Box {
                    IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.np_more_options)) }
                    androidx.compose.material3.DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(R.string.cast_play_on_tv)) },
                            leadingIcon = { Icon(if (casting) Icons.Default.CastConnected else Icons.Default.Cast, null) },
                            onClick = { showMenu = false; showCast = true },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(R.string.party_title)) },
                            leadingIcon = { Icon(Icons.Default.Groups, null) },
                            onClick = { showMenu = false; onParty() },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(R.string.car_mode)) },
                            leadingIcon = { Icon(Icons.Default.DirectionsCar, null) },
                            onClick = { showMenu = false; onCarMode() },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(R.string.song_set_ringtone)) },
                            leadingIcon = { Icon(Icons.Default.RingVolume, null) },
                            onClick = { showMenu = false; onSetRingtone() },
                        )
                    }
                }
            }

            if (showQueue) {
                // Saved queues: tap to switch (resumes where it left off), x to remove.
                if (state.queues.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        items(state.queues.size, key = { i -> "$i:${state.queues[i].name}" }) { i ->
                            val q = state.queues[i]
                            val selected = i == state.activeQueue
                            val queueName = if (q.name == ALL_SONGS_QUEUE) stringResource(R.string.library_all_songs) else q.name
                            FilterChip(
                                selected = selected,
                                onClick = { player.switchQueue(i) },
                                label = { Text("$queueName · ${q.size}", maxLines = 1) },
                                modifier = Modifier.animateItem(),
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close, stringResource(R.string.player_remove_queue),
                                        Modifier.size(16.dp).clickable { player.removeQueue(i) },
                                    )
                                },
                            )
                        }
                    }
                }
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentIndex)
                // The same song can be in the queue twice, so each key is the song id plus which
                // copy of it this is; removing another song keeps the rest of the keys.
                val queueKeys = remember(state.queue) {
                    val seen = HashMap<String, Int>()
                    state.queue.map { item ->
                        val n = seen.getOrElse(item.mediaId) { 0 }
                        seen[item.mediaId] = n + 1
                        "${item.mediaId}#$n"
                    }
                }
                // Hold a song and drag it to a new place (the others make room); swipe it away to remove, with Undo.
                var dragFrom by remember { mutableIntStateOf(-1) }
                var dragY by remember { mutableFloatStateOf(0f) }
                var rowH by remember { mutableIntStateOf(1) }
                var undo by remember { mutableStateOf<(() -> Unit)?>(null) }
                LaunchedEffect(undo) { if (undo != null) { delay(4000); undo = null } }
                val dragTo = if (dragFrom < 0) -1 else (dragFrom + kotlin.math.round(dragY / rowH).toInt()).coerceIn(0, state.queue.lastIndex)
                LazyColumn(Modifier.weight(1f), state = listState, userScrollEnabled = dragFrom < 0) {
                    items(state.queue.size, key = { i -> queueKeys[i] }) { i ->
                        val item = state.queue[i]
                        val isCurrent = i == state.currentIndex
                        val held = i == dragFrom
                        // Rows between the dragged song and where it would land slide by one row to make room.
                        val shift = when {
                            dragFrom < 0 || held -> 0f
                            dragFrom < i && i <= dragTo -> -rowH.toFloat()
                            dragTo <= i && i < dragFrom -> rowH.toFloat()
                            else -> 0f
                        }
                        val shiftAnim by androidx.compose.animation.core.animateFloatAsState(shift, androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), label = "queueShift")
                        // The swipe state outlives a reorder, so it reads the row's index as it is now.
                        val index by rememberUpdatedState(i)
                        val nowPlaying by rememberUpdatedState(isCurrent)
                        val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(
                            confirmValueChange = { v ->
                                if (v == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart && !nowPlaying) {
                                    haptics.tick()
                                    undo = player.removeFromQueueWithUndo(index)
                                }
                                false
                            },
                            positionalThreshold = { it * 0.4f },
                        )
                        androidx.compose.material3.SwipeToDismissBox(
                            state = swipe,
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = !isCurrent && dragFrom < 0,
                            modifier = (if (held) Modifier else Modifier.animateItem())
                                .zIndex(if (held) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (held) dragY else shiftAnim
                                    if (held) { scaleX = 1.03f; scaleY = 1.03f; shadowElevation = 12.dp.toPx() }
                                }
                                .onSizeChanged { if (it.height > 0) rowH = it.height },
                            backgroundContent = {
                                if (swipe.dismissDirection != androidx.compose.material3.SwipeToDismissBoxValue.Settled) Row(
                                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) { Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.onErrorContainer) }
                            },
                        ) {
                        Row(
                            Modifier.fillMaxWidth().background(skinScreenColor()).clickable { player.skipToQueueItem(i) }
                                .pointerInput(i, state.queue.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { haptics.confirm(); dragFrom = i; dragY = 0f },
                                        onDragEnd = {
                                            if (dragFrom >= 0) {
                                                val to = (dragFrom + kotlin.math.round(dragY / rowH).toInt()).coerceIn(0, state.queue.lastIndex)
                                                player.moveInQueue(dragFrom, to)
                                            }
                                            dragFrom = -1; dragY = 0f
                                        },
                                        onDragCancel = { dragFrom = -1; dragY = 0f },
                                    ) { change, amount -> change.consume(); dragY += amount.y }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(item.artworkUri, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                if (item.mediaId in state.smartIds) Text(
                                    "✦ " + stringResource(R.string.smart_shuffle_pick),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    item.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(item.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(
                                Icons.Default.DragHandle, stringResource(R.string.queue_drag),
                                Modifier.padding(horizontal = 8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(undo != null) {
                    Surface(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                    ) {
                        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.queue_removed), Modifier.weight(1f), color = MaterialTheme.colorScheme.inverseOnSurface)
                            androidx.compose.material3.TextButton(onClick = { undo?.invoke(); undo = null }) {
                                Text(stringResource(R.string.queue_undo), color = MaterialTheme.colorScheme.inversePrimary)
                            }
                        }
                    }
                }
            } else {
                if (showLyrics) {
                    LyricsView(
                        songId = current.mediaId,
                        positionMs = position,
                        onSeek = { player.seekTo(it); position = it },
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp),
                        pro = isPro,
                        title = current.title,
                        artist = current.artist,
                    )
                } else {
                    // The chosen player style; Pro styles show the record when Pro isn't active,
                    // except during a free user's short Pro preview (or its unlock card that follows).
                    val chosen = if (!playerStyle.pro || stylesUnlocked) playerStyle else com.vikash.mp3player.data.PlayerStyle.Tape
                    val style = previewStyle ?: lockedStyle ?: chosen
                    // Swipe the picture sideways for the next or previous song.
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)
                            .then(if (lockedStyle == null) Modifier.swipeToSkip(onNext = { player.next() }, onPrevious = { player.previous() }) else Modifier),
                    ) {
                    // Collision look: the Earth story takes the picture's place, so no player style
                    // (cassette, record, ...) can sit in front of it (owner, build 383). Previews of a
                    // style and its unlock card still show the style.
                    if (LocalSkin.current.skin == com.vikash.mp3player.data.UiSkin.Collision && previewStyle == null && lockedStyle == null) {
                        com.vikash.mp3player.ui.skin.CollisionStage(Modifier.fillMaxSize())
                    } else PlayerPicture(
                        style = style,
                        artworkUri = current.artworkUri,
                        songId = current.mediaId,
                        title = current.title,
                        artist = current.artist,
                        isPlaying = state.isPlaying,
                        positionMs = position,
                        durationMs = state.durationMs,
                        onSeek = { player.seekTo(it); position = it },
                        onTogglePlay = player::togglePlay,
                        onNext = { player.next() },
                        onPrevious = { player.previous() },
                        modifier = Modifier.fillMaxSize(),
                        intro = { intro.value },
                        isPro = isPro,
                        onGetPro = onGetPro,
                    )
                    if (previewStyle != null) StylePreviewBadge(previewLeft, Modifier.align(Alignment.TopStart))
                    lockedStyle?.let { locked ->
                        StyleUnlockCard(
                            styleName = stringResource(playerStyleLabel(locked)),
                            onUnlock = { lockedStyle = null; onGetPro() },
                            onBack = { lockedStyle = null },
                        )
                    }
                    }
                    // Style switch right under the picture, so changing it is one tap (owner, 2026-12-24).
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
                        androidx.compose.material3.AssistChip(
                            onClick = { showStyles = true },
                            leadingIcon = { Icon(Icons.Default.Palette, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp)) },
                            label = { Text(stringResource(R.string.np_style_current, stringResource(playerStyleLabel(style))), maxLines = 1) },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(current.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(current.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        HiResBadge(isPro)
                    }
                    FavoriteButton(
                        isFavorite = current.mediaId in favorites,
                        onToggle = { onToggleFavorite(current.mediaId, current.title) },
                        modifier = Modifier.size(56.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            val duration = state.durationMs.coerceAtLeast(1)
            AnimatedSeekBar(
                progress = if (dragging) dragValue else if (state.durationMs <= 0) 0f else (position.toFloat() / duration).coerceIn(0f, 1f),
                playing = state.isPlaying && !dragging,
                style = seekStyle,
                onSeek = { dragging = true; dragValue = it },
                onSeekFinished = {
                    if (dragging) haptics.tick()
                    if (dragging && state.durationMs > 0) {
                        val target = (dragValue * duration).toLong()
                        player.seekTo(target)
                        position = target
                        dragging = false
                    }
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                // While dragging, the time follows the finger.
                Text(formatDuration(if (dragging) (dragValue * duration).toLong() else position).ifEmpty { "0:00" }, style = MaterialTheme.typography.bodySmall)
                Text(formatDuration(state.durationMs), style = MaterialTheme.typography.bodySmall)
            }

            if (!LocalSkin.current.isClassic) {
                // Pro app styles: the five keys rise out of one sheet of paper.
                PaperPanel(Modifier.padding(vertical = 14.dp)) {
                    PaperKey(Icons.Default.Shuffle, stringResource(R.string.player_shuffle), player::toggleShuffle, size = 44.dp, active = state.shuffle, role = Role.Switch)
                    PaperKey(Icons.Default.SkipPrevious, stringResource(R.string.common_previous), { player.previous() }, size = 54.dp)
                    PaperKey(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        stringResource(if (state.isPlaying) R.string.common_pause else R.string.common_play),
                        player::togglePlay, size = 68.dp, accent = true,
                    )
                    PaperKey(Icons.Default.SkipNext, stringResource(R.string.common_next), { player.next() }, size = 54.dp)
                    PaperKey(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        stringResource(R.string.player_repeat), player::cycleRepeat, size = 44.dp,
                        active = state.repeatMode != Player.REPEAT_MODE_OFF, role = Role.Switch,
                    )
                }
            } else Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val active = MaterialTheme.colorScheme.primary
                val inactive = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(onClick = player::toggleShuffle) {
                    Icon(Icons.Default.Shuffle, stringResource(R.string.player_shuffle), tint = if (state.shuffle) active else inactive)
                }
                IconButton(onClick = { player.previous() }) { Icon(Icons.Default.SkipPrevious, stringResource(R.string.common_previous), Modifier.size(36.dp)) }
                GradientPlayButton(state.isPlaying, 76.dp) { haptics.tick(); player.togglePlay() }
                IconButton(onClick = { player.next() }) { Icon(Icons.Default.SkipNext, stringResource(R.string.common_next), Modifier.size(36.dp)) }
                IconButton(onClick = player::cycleRepeat) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        stringResource(R.string.player_repeat),
                        tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) inactive else active,
                    )
                }
            }

            // Tools: the pinned four and More (owner picked "Tool Dock + More sheet", 2026-12-24).
            val eqOn by com.vikash.mp3player.playback.EqualizerController.state.collectAsState()
            val proEqOn by com.vikash.mp3player.playback.ProSound.state.collectAsState()
            val sleepEnds by com.vikash.mp3player.playback.SleepTimer.endsAtMillis.collectAsState()
            val sleepAfterSong by com.vikash.mp3player.playback.SleepTimer.stopAfterSong.collectAsState()
            val marks = allBookmarks[current.mediaId].orEmpty()
            val toolActive: (NpTool) -> Boolean = { t ->
                when (t) {
                    NpTool.LYRICS -> showLyrics
                    NpTool.EQ -> eqOn.enabled || proEqOn.eqEnabled
                    NpTool.SPEED -> state.speed != 1f || state.pitch != 1f
                    NpTool.SLEEP -> sleepEnds != null || sleepAfterSong
                    NpTool.AB -> abLoop.aMs != null
                    NpTool.SMART -> state.smartShuffle
                    NpTool.BOOKMARK -> marks.isNotEmpty()
                    NpTool.RADIO, NpTool.VISUALIZER, NpTool.STATUS, NpTool.STYLE -> false
                }
            }
            val toolLabel: @Composable (NpTool) -> String = { t ->
                when (t) {
                    NpTool.SPEED -> "%.2f".format(java.util.Locale.US, state.speed).trimEnd('0').trimEnd('.') + "x"
                    NpTool.AB -> when {
                        abLoop.active -> stringResource(R.string.player_ab_on)
                        abLoop.aMs != null -> stringResource(R.string.player_ab_set_b)
                        else -> stringResource(R.string.player_ab_repeat)
                    }
                    NpTool.BOOKMARK -> if (marks.isEmpty()) stringResource(R.string.bookmarks_title) else "${stringResource(R.string.bookmarks_title)} · ${marks.size}"
                    else -> stringResource(t.label)
                }
            }
            val useTool: (NpTool) -> Unit = { t ->
                showTools = false
                // One plan (Dec 2026): listening tools (sleep, radio, styles sheet) stay free; the extras are Pro.
                val proOnly = t == NpTool.LYRICS || t == NpTool.AB || t == NpTool.SMART ||
                    t == NpTool.BOOKMARK || t == NpTool.STATUS || t == NpTool.VISUALIZER
                if (proOnly && !isPro) onGetPro() else when (t) {
                    NpTool.LYRICS -> showLyrics = !showLyrics
                    NpTool.EQ -> showSound = true
                    NpTool.SPEED -> showSpeed = true
                    NpTool.SLEEP -> showSleep = true
                    NpTool.AB -> onCycleAb()
                    NpTool.SMART -> onSmartShuffle(!state.smartShuffle)
                    NpTool.RADIO -> onStartRadio()
                    NpTool.BOOKMARK -> showBookmarks = true
                    NpTool.VISUALIZER -> onVisualizer()
                    NpTool.STATUS -> onMakeStatus()
                    NpTool.STYLE -> { showLyrics = false; showStyles = true }
                }
            }
            ToolDock(dockTools, toolActive, toolLabel, useTool, onMore = { showTools = true })
            if (showTools) ToolsSheet(
                pinned = dockTools, isActive = toolActive, label = toolLabel, onTool = useTool,
                onTogglePin = { t -> haptics.tick(); dockTools = NpDock.toggle(dockCtx, dockTools, t) },
                onDismiss = { showTools = false },
            )

            // Free users: one native ad, kept well clear of the playback buttons (AdMob placement rules).
            if (showAd && !showQueue) {
                Spacer(Modifier.height(20.dp))
                com.vikash.mp3player.monetization.NativeAdCard()
            }
        }
    }

    if (showSleep) SleepSheet { showSleep = false }
    if (showStyles) PlayerStyleSheet(
        artworkUri = current.artworkUri,
        songId = current.mediaId,
        title = current.title,
        artist = current.artist,
        isPro = isPro,
        current = playerStyle,
        unlocked = stylesUnlocked,
        onPick = onPickStyle,
        onGetPro = { showStyles = false; onGetPro() },
        onDismiss = { showStyles = false },
        onPreview = { style ->
            if (StylePreview.tryUse(ctx, style)) { lockedStyle = null; previewStyle = style } else onGetPro()
        },
    )
    if (showSound) SoundSheet(isPro, onGetPro) { showSound = false }
    if (showSpeed) SpeedPitchDialog(state.speed, state.pitch, isPro, { showSpeed = false; onGetPro() }, player::setSpeedAndPitch) { showSpeed = false }
    if (showCast) CastDialog(isPro, onGetPro) { showCast = false }
    if (showBookmarks) BookmarksDialog(
        positionMs = position,
        bookmarks = allBookmarks[current.mediaId].orEmpty(),
        onAdd = { at, note -> bookmarkStore.add(current.mediaId, at, note) },
        onJump = { player.seekTo(it); position = it },
        onRemove = { bookmarkStore.remove(current.mediaId, it) },
        onDismiss = { showBookmarks = false },
    )
}

@Composable
private fun SpeedPitchDialog(
    speed: Float,
    pitch: Float,
    isPro: Boolean,
    onGetPro: () -> Unit,
    onChange: (Float, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var barStyle by remember { mutableStateOf(SpeedBarStyle.current(context, isPro)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.player_speed_pitch)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (barStyle == SpeedBarStyle.KNOBS) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            SpeedBar(barStyle, speed, { onChange(it, pitch) })
                            Text(stringResource(R.string.bar_speed), style = MaterialTheme.typography.labelMedium)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            SpeedBar(barStyle, pitch, { onChange(speed, it) })
                            Text(stringResource(R.string.bar_pitch), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else {
                    Text(stringResource(R.string.player_speed_value, "%.2f".format(speed)))
                    SpeedBar(barStyle, speed, { onChange(it, pitch) })
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0.75f, 1f, 1.25f, 1.5f).forEach { v ->
                        FilterChip(selected = speed == v, onClick = { onChange(v, pitch) }, label = { Text("${v}x") })
                    }
                }
                if (barStyle != SpeedBarStyle.KNOBS) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.player_pitch_value, "%.2f".format(pitch)))
                    SpeedBar(barStyle, pitch, { onChange(speed, it) })
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.bar_style_title), style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SpeedBarStyle.entries.forEach { st ->
                        val locked = !isPro && st != SpeedBarStyle.MINIMAL
                        FilterChip(
                            selected = barStyle == st,
                            onClick = {
                                if (locked) onGetPro() else { barStyle = st; SpeedBarStyle.save(context, st) }
                            },
                            label = { Text(stringResource(st.label) + if (locked) " · Pro" else "") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_done)) } },
        dismissButton = { TextButton(onClick = { onChange(1f, 1f) }) { Text(stringResource(R.string.player_reset)) } },
    )
}

/** Round to 0.05 steps so values read cleanly (1.25x, not 1.2473x). */
private fun snap(v: Float) = (Math.round(v * 20f) / 20f)


/**
 * Under the artist: "HI-RES · 24-bit · 96 kHz · FLAC" for files better than CD quality, "LOSSLESS · 16-bit ·
 * 44.1 kHz · FLAC" for CD-quality lossless files, nothing for MP3/AAC. Free users see a small PRO mark next to
 * HI-RES, since full 24-bit output is Pro. On Bluetooth, one line says the link compresses the sound.
 */
@Composable
private fun HiResBadge(isPro: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val info by com.vikash.mp3player.playback.AudioOutput.info.collectAsStateWithLifecycle()
    val show by remember { com.vikash.mp3player.playback.AudioOutput.losslessBadge(context) }.collectAsStateWithLifecycle()
    if (!show || !(info.isHiRes || info.isLossless)) return
    val label = when {
        info.isHiRes && info.bitPerfect -> stringResource(R.string.badge_hires_bit_perfect)
        info.isHiRes -> stringResource(R.string.badge_hires)
        else -> stringResource(R.string.badge_lossless)
    }
    Column {
        Row(
            Modifier.padding(top = 6.dp)
                .then(Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            Text(
                "  " + info.sourceLabel(),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info.isHiRes && !isPro) Text(
                "  PRO",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
        if (info.isBluetooth) Text(
            stringResource(R.string.lossless_bt_short),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** The sleep timer from Settings, in a sheet over Now Playing. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SleepSheet(onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) { SleepTimerCard() }
    }
}
