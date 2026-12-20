package com.vikash.mp3player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.R
import com.vikash.mp3player.playback.AmpliSpace
import com.vikash.mp3player.playback.ProSound
import com.vikash.mp3player.ui.skin.SkinCard as Card
import com.vikash.mp3player.ui.skin.SkinSwitch as Switch
import com.vikash.mp3player.ui.skin.SkinTonalButton as FilledTonalButton

private fun boostLabel(m: ProSound.BoostMode): Int = when (m) {
    ProSound.BoostMode.Balanced -> R.string.boost_mode_balanced
    ProSound.BoostMode.BassMax -> R.string.boost_mode_bass
    ProSound.BoostMode.Vocal -> R.string.boost_mode_vocal
    ProSound.BoostMode.Live -> R.string.boost_mode_live
    ProSound.BoostMode.Night -> R.string.boost_mode_night
    ProSound.BoostMode.Custom -> R.string.boost_mode_custom
}

private fun spaceLabel(m: AmpliSpace.Mode): Int = when (m) {
    AmpliSpace.Mode.Off -> R.string.space_off
    AmpliSpace.Mode.Wide -> R.string.space_wide
    AmpliSpace.Mode.Rotate -> R.string.space_rotate
    AmpliSpace.Mode.Hall -> R.string.space_hall
}

@Composable
private fun TitleRow(title: String, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun Small(text: String, modifier: Modifier = Modifier) = Text(
    text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier,
)

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, suffix: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(120.dp), style = MaterialTheme.typography.bodySmall)
        Slider(value = value, onValueChange = onChange, valueRange = range, enabled = enabled, modifier = Modifier.weight(1f))
        Text(suffix, Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall)
    }
}

/** Ampli Boost: free Balanced boost, Pro modes and sliders. */
@Composable
fun AmpliBoostCard(unlocked: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    val s by ProSound.state.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            TitleRow(stringResource(R.string.boost_title)) {
                if (s.boostActive) {
                    ModeBadge(stringResource(boostLabel(s.boostMode)))
                    Spacer(Modifier.width(8.dp))
                }
                if (s.eqAvailable) Switch(checked = s.boostOn, onCheckedChange = { ProSound.setBoostOn(context, it) })
            }
            Small(stringResource(R.string.boost_desc))
            if (!s.eqAvailable) {
                Small(stringResource(R.string.boost_unavailable), Modifier.padding(top = 8.dp))
                return@Column
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProSound.BoostMode.entries.forEach { m ->
                    val locked = !unlocked && !m.free
                    SelectChip(
                        label = stringResource(boostLabel(m)),
                        selected = s.boostOn && s.boostMode == m,
                        locked = locked,
                        onClick = { if (locked) onGetPro() else ProSound.setBoostMode(context, m) },
                    )
                }
            }
            if (!unlocked) {
                Small(stringResource(R.string.boost_pro_note), Modifier.padding(top = 8.dp))
            } else {
                val b = s.boost
                Spacer(Modifier.height(6.dp))
                LabeledSlider(stringResource(R.string.boost_volume), b.volumeDb, 0f..ProSound.MAX_BOOST_DB, s.boostOn, "+%.0f dB".format(b.volumeDb)) {
                    ProSound.setBoostLevels(context, b.copy(volumeDb = it))
                }
                LabeledSlider(stringResource(R.string.boost_bass), b.bass, 0f..1f, s.boostOn, "${(b.bass * 100).toInt()}%") {
                    ProSound.setBoostLevels(context, b.copy(bass = it))
                }
                LabeledSlider(stringResource(R.string.boost_vocal), b.vocal, 0f..1f, s.boostOn, "${(b.vocal * 100).toInt()}%") {
                    ProSound.setBoostLevels(context, b.copy(vocal = it))
                }
                LabeledSlider(stringResource(R.string.boost_detail), b.detail, 0f..1f, s.boostOn, "${(b.detail * 100).toInt()}%") {
                    ProSound.setBoostLevels(context, b.copy(detail = it))
                }
            }
            if (s.boostActive && s.boost.volumeDb > ProSound.LOUD_DB) {
                Text(
                    stringResource(R.string.boost_hearing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Ampli Space (Pro): 3D Wide, 8D Rotate, Concert Hall. */
@Composable
fun AmpliSpaceCard(unlocked: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    val s by AmpliSpace.state.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            TitleRow(stringResource(R.string.space_title)) {
                if (s.active) ModeBadge(if (s.mode == AmpliSpace.Mode.Off) stringResource(R.string.karaoke_title) else stringResource(spaceLabel(s.mode)))
            }
            Small(stringResource(R.string.space_desc))
            if (!unlocked) {
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = onGetPro) { Text(stringResource(R.string.space_unlock)) }
                return@Column
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AmpliSpace.Mode.entries.forEach { m ->
                    SelectChip(label = stringResource(spaceLabel(m)), selected = s.mode == m, onClick = { AmpliSpace.setMode(context, m) })
                }
            }
            if (s.mode == AmpliSpace.Mode.Rotate) {
                LabeledSlider(stringResource(R.string.space_speed), s.speed, 0f..1f, true, "${(s.speed * 100).toInt()}%") {
                    AmpliSpace.setSpeed(context, it)
                }
            }
            if (s.mode != AmpliSpace.Mode.Off) {
                LabeledSlider(stringResource(R.string.space_room), s.room, 0f..1f, true, "${(s.room * 100).toInt()}%") {
                    AmpliSpace.setRoom(context, it)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.karaoke_title), style = MaterialTheme.typography.titleSmall)
                    Small(stringResource(R.string.karaoke_desc))
                }
                Switch(checked = s.karaoke, onCheckedChange = { AmpliSpace.setKaraoke(context, it) })
            }
        }
    }
}

/** Ampli look: the Now Playing background, Rose Pink (default) or the song's colour. */
@Composable
fun AmpliLookCard() {
    val context = LocalContext.current
    androidx.compose.runtime.remember { com.vikash.mp3player.data.AmpliLook.load(context) }
    val b by com.vikash.mp3player.data.AmpliLook.backdrop.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            TitleRow(stringResource(R.string.look_bg_title)) {}
            Small(stringResource(R.string.look_bg_desc))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip(
                    label = stringResource(R.string.look_bg_rose),
                    selected = b == com.vikash.mp3player.data.AmpliLook.Backdrop.Rose,
                    onClick = { com.vikash.mp3player.data.AmpliLook.setBackdrop(context, com.vikash.mp3player.data.AmpliLook.Backdrop.Rose) },
                )
                SelectChip(
                    label = stringResource(R.string.look_bg_song),
                    selected = b == com.vikash.mp3player.data.AmpliLook.Backdrop.Song,
                    onClick = { com.vikash.mp3player.data.AmpliLook.setBackdrop(context, com.vikash.mp3player.data.AmpliLook.Backdrop.Song) },
                )
            }
        }
    }
}

/** "More looks" fold: tap to show the older look options. */
@Composable
fun MoreLooksRow(open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.look_more), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(if (open) "▲" else "▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

