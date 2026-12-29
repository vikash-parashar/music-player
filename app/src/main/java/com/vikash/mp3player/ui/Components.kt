package com.vikash.mp3player.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.vikash.mp3player.R
import com.vikash.mp3player.data.INTERNAL_STORAGE
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.data.UNKNOWN_ALBUM
import com.vikash.mp3player.ui.theme.Ampli
import com.vikash.mp3player.playback.PlayerUiState

/** "Start radio" from a song, provided by the app; null where radio isn't available. */
val LocalStartRadio = androidx.compose.runtime.staticCompositionLocalOf<((Song) -> Unit)?> { null }

/** Album art with a music-note placeholder for files that have none. */
@Composable
fun Artwork(uri: Uri?, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (size > 100.dp) 16.dp else 6.dp)
    // Songs without album art get the Ampli mark on the brand gradient.
    val placeholder = @Composable {
        Box(Modifier.fillMaxSize().background(Ampli.Gradient), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    // Load again when "Find album art" saves a cover, so albums with no art pick it up.
    val artVersion by com.vikash.mp3player.data.AlbumArtFinder.version.collectAsState()
    val skin = com.vikash.mp3player.ui.skin.LocalSkin.current
    // Full themes frame the cover: a black sticker outline, or a jelly shine on top.
    val frame = when (skin.look) {
        com.vikash.mp3player.ui.skin.TactileLook.Sticker -> Modifier.border(if (size > 100.dp) 3.dp else 2.dp, skin.edge, shape)
        else -> Modifier
    }
    Box(modifier.size(size).clip(shape).then(frame)) {
        if (uri == null) placeholder() else key(artVersion) {
            SubcomposeAsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                loading = { placeholder() },
                error = { placeholder() },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (skin.look == com.vikash.mp3player.ui.skin.TactileLook.Jelly) Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.White.copy(alpha = 0.35f), 0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.08f)),
            ),
        )
    }
}

/** Heart toggle: filled rose when the song is in My Favorites. */
@Composable
fun FavoriteButton(isFavorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    // The heart pops and throws a small burst when it turns on, with a light tap.
    val haptics = rememberHaptics()
    var burst by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(burst) {
        if (burst == 0) return@LaunchedEffect
        pop.snapTo(0.7f)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 500f))
    }
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = Alignment.Center) {
        HeartBurst(burst, Ampli.Rose, Modifier.matchParentSize())
        IconButton(onClick = {
            if (!isFavorite) { burst++; haptics.confirm() } else haptics.tick()
            onToggle()
        }) {
            Icon(
                if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                stringResource(if (isFavorite) R.string.favorites_remove else R.string.favorites_add),
                tint = if (isFavorite) Ampli.Rose else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    }
}

/** One entry in a song's menu. [icon] shows in the round button; [danger] tints it red (Delete). */
data class SongAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    actions: List<SongAction>,
    isFavorite: Boolean? = null,
    onToggleFavorite: () -> Unit = {},
    /** Swipe the row to the right to play the song next (a common Musicolet request). */
    onSwipePlayNext: (() -> Unit)? = null,
    /** Long-press starts multi-select. */
    onLongClick: (() -> Unit)? = null,
    /** Non-null while multi-select is on: shows a checkbox instead of the heart and menu. */
    selected: Boolean? = null,
) {
    if (onSwipePlayNext == null || selected != null) {
        SongRowContent(song, isCurrent, onClick, actions, isFavorite, onToggleFavorite, onLongClick, selected)
        return
    }
    val onSwipe by rememberUpdatedState(onSwipePlayNext)
    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) onSwipe()
            false // always spring back; the song stays in the list
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = swipeState,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            // Only while swiping, so see-through rows in the Pro styles don't show it.
            if (swipeState.dismissDirection != SwipeToDismissBoxValue.Settled) Row(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.song_play_next), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        },
    ) {
        Surface(color = com.vikash.mp3player.ui.skin.skinScreenColor()) { SongRowContent(song, isCurrent, onClick, actions, isFavorite, onToggleFavorite, onLongClick, null) }
    }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.ic_logo_mark), contentDescription = null, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

/** App bar: logo + wordmark, with a "Get Pro" pill until the user has Pro. */
@Composable
fun BrandHeader(showAdFreePill: Boolean, isPro: Boolean = false, onAdFreeClick: () -> Unit, onRecognize: () -> Unit, onHelp: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.ic_logo_mark), contentDescription = null, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(8.dp))
        // AMPLI wordmark: Live Shimmer for free users, Colour Tiles for Pro.
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { AmpliWordmark(isPro) }
        // Pro app styles: the yellow-to-red help key with its tooltip.
        if (onHelp != null && !com.vikash.mp3player.ui.skin.LocalSkin.current.isClassic) {
            com.vikash.mp3player.ui.skin.HelpBubble(stringResource(R.string.help_tooltip), onHelp, Modifier.padding(end = 4.dp))
        }
        // Narrow phones with the Get Pro pill showing: icon-only, so the AMPLI wordmark keeps its room
        // (the Home "Song playing nearby?" card explains it in words).
        FindSongPill(onRecognize, compact = showAdFreePill && LocalConfiguration.current.screenWidthDp < 380)
        if (showAdFreePill) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Ampli.Gradient)
                    .clickable(onClick = onAdFreeClick).padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.common_get_pro), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Big round play/pause button; drawn in the luxury style (see [LuxPlayButton]). */
@Composable
fun GradientPlayButton(isPlaying: Boolean, size: Dp, onClick: () -> Unit) = LuxPlayButton(isPlaying, size, onClick)

/**
 * Display name for a library group (folder, album...). The built-in group names are kept in
 * English as keys, so they are translated here for display.
 */
@Composable
fun groupLabel(name: String): String = when (name) {
    INTERNAL_STORAGE -> stringResource(R.string.library_internal_storage)
    UNKNOWN_ALBUM -> stringResource(R.string.library_unknown_album)
    com.vikash.mp3player.data.UNKNOWN_GENRE -> stringResource(R.string.genre_unknown)
    else -> name
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return ""
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Top-bar "Find song" pill: sound bars + words, so users see what the button does. */
@Composable
fun FindSongPill(onClick: () -> Unit, compact: Boolean = false) {
    val ink = MaterialTheme.colorScheme.onSurface
    val label = stringResource(R.string.find_song_short)
    Row(
        Modifier.padding(end = 6.dp).clip(RoundedCornerShape(50)).border(1.5.dp, ink, RoundedCornerShape(50))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(start = if (compact) 7.dp else 8.dp, end = if (compact) 7.dp else 11.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.GraphicEq, if (compact) label else null, tint = ink, modifier = Modifier.size(17.dp))
        if (!compact) {
            Spacer(Modifier.width(4.dp))
            Text(label, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
    }
}
