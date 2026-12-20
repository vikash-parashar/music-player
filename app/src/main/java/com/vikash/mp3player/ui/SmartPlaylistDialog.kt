package com.vikash.mp3player.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.vikash.mp3player.ui.skin.SkinSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.SmartPlaylist
import com.vikash.mp3player.data.SmartSort
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.data.StatsData
import com.vikash.mp3player.ui.skin.SkinButton as Button

private val SortLabels = mapOf(
    SmartSort.Random to R.string.smart_sort_random,
    SmartSort.MostPlayed to R.string.smart_sort_most,
    SmartSort.NewestAdded to R.string.smart_sort_newest,
    SmartSort.Title to R.string.smart_sort_title,
    SmartSort.LeastRecent to R.string.smart_sort_least_recent,
)

/** Make or edit a smart playlist: rules on the left, a live "N songs match" count under them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartPlaylistDialog(
    initial: SmartPlaylist,
    songs: List<Song>,
    favorites: List<String>,
    stats: StatsData,
    onSave: (SmartPlaylist) -> Unit,
    onDismiss: () -> Unit,
) {
    var p by remember { mutableStateOf(initial) }
    val count = remember(p, songs, favorites, stats) { p.copy(limit = 0).apply(songs, favorites, stats).size }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(if (initial.name.isEmpty()) R.string.smart_new else R.string.smart_edit))
                // Live count stays in view while the rules below scroll.
                Text(
                    pluralStringResource(R.plurals.smart_match_count, count, count),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(p.name, { p = p.copy(name = it) }, label = { Text(stringResource(R.string.playlist_name_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(p.artist, { p = p.copy(artist = it) }, label = { Text(stringResource(R.string.smart_artist)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(p.genre, { p = p.copy(genre = it) }, label = { Text(stringResource(R.string.smart_genre)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(p.folder, { p = p.copy(folder = it) }, label = { Text(stringResource(R.string.smart_folder)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YearField(R.string.smart_year_from, p.yearFrom, Modifier.weight(1f)) { p = p.copy(yearFrom = it) }
                    YearField(R.string.smart_year_to, p.yearTo, Modifier.weight(1f)) { p = p.copy(yearTo = it) }
                }
                ToggleRow(R.string.smart_favorites_only, p.favoritesOnly) { p = p.copy(favoritesOnly = it) }
                ToggleRow(R.string.smart_never_played, p.neverPlayed) { p = p.copy(neverPlayed = it) }
                ChipGroup(R.string.smart_not_played, listOf(0, 7, 30, 90), p.notPlayedDays, { dayLabel(it) }) { p = p.copy(notPlayedDays = it) }
                ChipGroup(R.string.smart_added, listOf(0, 30, 90, 365), p.addedDays, { dayLabel(it) }) { p = p.copy(addedDays = it) }
                ChipGroup(R.string.smart_min_plays, listOf(0, 3, 10, 25), p.minPlays, { if (it == 0) stringResource(R.string.smart_any) else "$it+" }) { p = p.copy(minPlays = it) }
                ChipGroup(R.string.smart_sort, SmartSort.entries.toList(), p.sortMode(), { stringResource(SortLabels.getValue(it)) }) { p = p.copy(sort = it.name) }
                ChipGroup(R.string.smart_limit, listOf(25, 50, 100, 0), p.limit, { if (it == 0) stringResource(R.string.smart_all) else "$it" }) { p = p.copy(limit = it) }
            }
        },
        confirmButton = { Button(onClick = { onSave(p) }, enabled = p.name.isNotBlank()) { Text(stringResource(R.string.common_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun dayLabel(days: Int): String =
    if (days == 0) stringResource(R.string.smart_any) else pluralStringResource(R.plurals.smart_days, days, days)

@Composable
private fun YearField(@StringRes label: Int, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    OutlinedTextField(
        if (value == 0) "" else value.toString(),
        { t -> onChange(t.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun ToggleRow(@StringRes label: Int, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(value, onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipGroup(@StringRes label: Int, options: List<T>, selected: T, text: @Composable (T) -> String, onPick: (T) -> Unit) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 2.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(text(o)) }) }
        }
    }
}
