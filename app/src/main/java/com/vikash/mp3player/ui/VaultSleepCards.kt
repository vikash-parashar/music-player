package com.vikash.mp3player.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.data.Vault
import com.vikash.mp3player.playback.SleepSounds
import com.vikash.mp3player.ui.skin.SkinCard as Card
import com.vikash.mp3player.ui.skin.SkinTonalButton as FilledTonalButton

@Composable
private fun CardTitle(title: String, desc: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Private Vault (Pro): songs hidden behind a PIN. Songs go in from the song menu. */
@Composable
fun PrivateVaultCard(unlocked: Boolean, onGetPro: () -> Unit, songs: List<Song>, onPlay: (List<Song>, Int) -> Unit) {
    val context = LocalContext.current
    val open by Vault.unlocked.collectAsState()
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val wrong = stringResource(R.string.vault_wrong_pin)
    val mismatch = stringResource(R.string.vault_pin_mismatch)
    val short = stringResource(R.string.vault_pin_short, Vault.PIN_MIN)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CardTitle(stringResource(R.string.vault_title), stringResource(R.string.vault_desc))
                }
                if (open) IconButton(onClick = { Vault.lock() }) { Icon(Icons.Default.LockOpen, stringResource(R.string.vault_lock)) }
            }
            Spacer(Modifier.height(12.dp))
            when {
                !unlocked -> FilledTonalButton(onClick = onGetPro) { Text(stringResource(R.string.vault_get_pro)) }
                !open -> {
                    val setting = !Vault.hasPin(context)
                    Text(
                        stringResource(if (setting) R.string.vault_set_pin else R.string.vault_enter_pin),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    PinField(pin) { pin = it; error = null }
                    if (setting) {
                        Spacer(Modifier.height(8.dp))
                        PinField(pin2, label = stringResource(R.string.vault_pin_again)) { pin2 = it; error = null }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = {
                        when {
                            pin.length < Vault.PIN_MIN -> error = short
                            setting && pin != pin2 -> error = mismatch
                            setting -> { Vault.setPin(context, pin); pin = ""; pin2 = "" }
                            Vault.unlock(context, pin) -> pin = ""
                            else -> { error = wrong; pin = "" }
                        }
                    }) { Text(stringResource(R.string.vault_open)) }
                }
                songs.isEmpty() -> Text(stringResource(R.string.vault_empty), style = MaterialTheme.typography.bodySmall)
                else -> {
                    FilledTonalButton(onClick = { onPlay(songs, 0) }) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_play_all, songs.size))
                    }
                    Spacer(Modifier.height(8.dp))
                    songs.forEachIndexed { i, song ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onPlay(songs, i) }) { Icon(Icons.Default.PlayArrow, stringResource(R.string.common_play)) }
                            androidx.compose.material3.TextButton(onClick = { Vault.remove(context, listOf(song.id)) }) {
                                Text(stringResource(R.string.vault_take_out))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinField(value: String, label: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(8)) },
        label = label?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun layerLabel(l: SleepSounds.Layer): Int = when (l) {
    SleepSounds.Layer.Rain -> R.string.sleep_rain
    SleepSounds.Layer.Waves -> R.string.sleep_waves
    SleepSounds.Layer.Fan -> R.string.sleep_fan
    SleepSounds.Layer.Fire -> R.string.sleep_fire
}

/** Sleep sounds mixer (Pro): four made-on-phone layers, each with its own volume, and a fade-out timer. */
@Composable
fun SleepSoundsCard(unlocked: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    val s by SleepSounds.state.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CardTitle(stringResource(R.string.sleep_sounds_title), stringResource(R.string.sleep_sounds_desc))
                }
                if (s.playing) ModeBadge(stringResource(R.string.sleep_sounds_on))
            }
            Spacer(Modifier.height(8.dp))
            SleepSounds.Layer.entries.forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(layerLabel(l)), Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = s.volumes[l] ?: 0f,
                        onValueChange = { SleepSounds.setVolume(context, l, it) },
                        enabled = unlocked,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepSounds.TIMERS.forEach { m ->
                    SelectChip(
                        label = if (m == 0) stringResource(R.string.sleep_no_timer) else stringResource(R.string.sleep_timer_min, m),
                        selected = s.timerMin == m,
                        enabled = unlocked,
                        locked = !unlocked,
                    ) { SleepSounds.setTimer(context, m) }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!unlocked) {
                FilledTonalButton(onClick = onGetPro) { Text(stringResource(R.string.vault_get_pro)) }
            } else {
                FilledTonalButton(onClick = { if (s.playing) SleepSounds.stop(context) else SleepSounds.start(context) }) {
                    Text(stringResource(if (s.playing) R.string.sleep_sounds_stop else R.string.sleep_sounds_start))
                }
            }
        }
    }
}
