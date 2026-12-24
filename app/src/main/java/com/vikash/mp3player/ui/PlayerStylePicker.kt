package com.vikash.mp3player.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.PlayerStyle

@StringRes
fun playerStyleLabel(style: PlayerStyle): Int = when (style) {
    PlayerStyle.Tape -> R.string.pstyle_tape
    PlayerStyle.Record -> R.string.pstyle_record
    PlayerStyle.Aura -> R.string.pstyle_aura
    PlayerStyle.Polaroid -> R.string.pstyle_polaroid
    PlayerStyle.Sleeve -> R.string.pstyle_sleeve
    PlayerStyle.Chrome -> R.string.pstyle_chrome
    PlayerStyle.Orbit -> R.string.pstyle_orbit
    PlayerStyle.HiFi -> R.string.pstyle_hifi
    PlayerStyle.Water -> R.string.pstyle_water
    PlayerStyle.Prism -> R.string.pstyle_prism
    PlayerStyle.Cassette -> R.string.pstyle_cassette
    PlayerStyle.Boombox -> R.string.pstyle_boombox
    PlayerStyle.Lyrics -> R.string.pstyle_lyrics
}

/**
 * A still of the real style, drawn at Now Playing size and shrunk into the card, so the sheet shows
 * what you get instead of an emoji (owner, 2026-12-24).
 */
@Composable
private fun StyleThumb(style: PlayerStyle, artworkUri: android.net.Uri?, songId: String, title: String, artist: String, isPro: Boolean) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        val full = 320.dp
        val k = maxWidth / full
        Box(
            Modifier.requiredSize(full).graphicsLayer { scaleX = k; scaleY = k },
            contentAlignment = Alignment.Center,
        ) {
            PlayerPicture(
                style = style, artworkUri = artworkUri, songId = songId, title = title, artist = artist,
                isPlaying = false, positionMs = 0L, durationMs = 0L, onSeek = {}, onTogglePlay = {}, onNext = {}, onPrevious = {},
                modifier = Modifier.fillMaxSize().padding(8.dp), isPro = isPro && style == PlayerStyle.Tape,
            )
        }
    }
}

/** Bottom sheet with every Now Playing style. Picking a Pro style without Pro opens the Pro screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerStyleSheet(
    current: PlayerStyle,
    unlocked: Boolean,
    onPick: (PlayerStyle) -> Unit,
    onGetPro: () -> Unit,
    onDismiss: () -> Unit,
    /** A locked style was tapped: play its short Pro preview. Null falls back to [onGetPro]. */
    onPreview: ((PlayerStyle) -> Unit)? = null,
    /** The playing song, drawn in each style's picture. */
    artworkUri: android.net.Uri? = null,
    songId: String = "",
    title: String = "",
    artist: String = "",
    isPro: Boolean = false,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Slide the sheet down first, then close it, instead of it vanishing at once.
    val close = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }; Unit }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.pstyle_title), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text(stringResource(R.string.pstyle_desc), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), textAlign = TextAlign.Center)
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(PlayerStyle.entries) { style ->
                    val selected = style == current
                    val locked = style.pro && !unlocked
                    OutlinedCard(
                        onClick = {
                            when {
                                !locked -> { onPick(style); close() }
                                onPreview != null -> { onPreview(style); close() }
                                else -> onGetPro()
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            StyleThumb(style, artworkUri, songId, title, artist, isPro)
                            Text(stringResource(playerStyleLabel(style)), style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp))
                            Text(
                                stringResource(
                                    when {
                                        !style.pro -> R.string.pstyle_free
                                        locked && onPreview != null -> R.string.pstyle_try
                                        else -> R.string.pstyle_pro
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (style.pro) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
