package com.vikash.mp3player.dj

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vikash.mp3player.R
import com.vikash.mp3player.data.Song

/**
 * "Load a song": All songs, Playlists, Favourites and search. Every row has a button per deck
 * (A, B, and C when Deck C is on), so a song can go to any side straight away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SongPicker(vm: DjViewModel, target: DjDeck, onPick: (DjDeck, Song) -> Unit, onDismiss: () -> Unit) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val deckC by vm.deckCOn.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var openList by rememberSaveable { mutableStateOf<String?>(null) }
    val byId = remember(songs) { songs.associateBy { it.id } }
    val decks = buildList { add(vm.a); add(vm.b); if (deckC || target === vm.c) add(vm.c) }

    val shown: List<Song> = remember(tab, query, songs, favorites, openList, playlists) {
        val base = when (tab) {
            1 -> playlists.firstOrNull { it.id == openList }?.songIds?.mapNotNull { byId[it] } ?: emptyList()
            2 -> favorites.mapNotNull { byId[it] }
            else -> songs
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) base else base.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF17131B),
        contentColor = Dj.Ink,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.dj_pick), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.dj_all, R.string.dj_playlists, R.string.dj_favorites).forEachIndexed { i, res ->
                    val on = tab == i
                    Text(
                        stringResource(res), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (on) Color.White else Dj.Mut,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Dj.A.copy(alpha = 0.22f) else Color(0xFF0D0B10))
                            .border(1.dp, if (on) Dj.A else Dj.Edge, RoundedCornerShape(50))
                            .clickable { tab = i; openList = null }.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.dj_search)) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Dj.Ink, unfocusedTextColor = Dj.Ink, focusedBorderColor = Dj.A, unfocusedBorderColor = Dj.Edge,
                    cursorColor = Dj.A, focusedPlaceholderColor = Dj.Mut, unfocusedPlaceholderColor = Dj.Mut,
                ),
            )
            if (tab == 1 && openList == null) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Dj.Panel2).clickable { openList = pl.id }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(pl.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pl.songIds.size.toString(), color = Dj.Mut, fontSize = 12.sp)
                        }
                    }
                }
                if (playlists.isEmpty()) Text(stringResource(R.string.dj_no_songs), color = Dj.Mut, fontSize = 13.sp)
            } else {
                if (tab == 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { openList = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Dj.Ink) }
                        Text(playlists.firstOrNull { it.id == openList }?.name.orEmpty(), fontWeight = FontWeight.Bold)
                    }
                }
                if (shown.isEmpty()) Text(stringResource(R.string.dj_no_songs), color = Dj.Mut, fontSize = 13.sp)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(shown, key = { it.id }) { song ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Dj.Panel2).padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(7.dp)).background(Dj.Edge), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.MusicNote, null, tint = Dj.Mut, modifier = Modifier.size(18.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(song.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, color = Dj.Mut, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            decks.forEach { d ->
                                val k = Dj.color(d)
                                val label = stringResource(R.string.dj_load_to, d.id.toString())
                                Box(
                                    Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF0D0B10))
                                        .border(1.dp, if (d === target) k else Dj.Edge, RoundedCornerShape(9.dp))
                                        .clickable(onClickLabel = label) { onPick(d, song) },
                                    contentAlignment = Alignment.Center,
                                ) { Text(d.id.toString(), color = k, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
