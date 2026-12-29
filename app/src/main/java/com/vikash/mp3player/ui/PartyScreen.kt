package com.vikash.mp3player.ui

import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.party.PartyError
import com.vikash.mp3player.party.PartyRole
import com.vikash.mp3player.party.PartySession
import com.vikash.mp3player.party.PartyWire
import com.vikash.mp3player.ui.theme.Ampli
import kotlinx.coroutines.delay
import com.vikash.mp3player.ui.skin.SkinButton as Button
import com.vikash.mp3player.ui.skin.SkinCard as Card

/**
 * Party mode: many phones, one song, the same second. The host starts a party from the song
 * it is playing; friends join with the 4-digit code. Any phone can play, pause, seek and
 * change the volume (unless the host keeps control), and every phone follows.
 */
@Composable
fun PartyScreen(
    /** The host's queue from the current song on, files on this phone only. */
    queue: () -> Pair<List<Song>, Int>,
    positionMs: () -> Long,
    isPro: Boolean,
    onGetPro: () -> Unit,
    onClose: () -> Unit,
) {
    LaunchedEffect(Unit) { com.vikash.mp3player.data.OwnerHooks.event("feature_party_mode") }
    val context = LocalContext.current
    val ui by PartySession.ui.collectAsState()
    BackHandler(onBack = onClose)
    DisposableEffect(ui.role) {
        // The party plays from this screen: keep the phone awake while it is on.
        val window = (context as? Activity)?.window
        if (ui.role != PartyRole.None) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) }
                Text(stringResource(R.string.party_title), style = MaterialTheme.typography.titleMedium)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (ui.role) {
                    PartyRole.None -> StartOrJoin(
                        error = ui.error,
                        onHost = host@{
                            // One plan (Dec 2026): starting a party is Pro; joining someone's party stays free.
                            if (!isPro) { onGetPro(); return@host true }
                            val (songs, index) = queue()
                            if (songs.isEmpty()) false
                            else { PartySession.host(context, songs, index, positionMs(), isPro); true }
                        },
                        onJoin = { code, address -> PartySession.join(context, code, address) },
                    )
                    else -> LiveParty(isPro = isPro, onGetPro = onGetPro)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StartOrJoin(
    error: PartyError?,
    onHost: () -> Boolean,
    onJoin: (code: String, address: String?) -> Unit,
) {
    var needSong by remember { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var showAddress by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ampli.Gradient).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.party_title), color = Color.White, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.party_tagline), color = Color.White.copy(alpha = 0.9f))
    }

    if (error != null) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(errorText(error)), color = MaterialTheme.colorScheme.error)
                if (error == PartyError.FullFree) {
                    Text(stringResource(R.string.party_full_free_ask_host), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = PartySession::clearError) { Text(stringResource(R.string.party_ok)) }
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.party_start), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.party_start_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (needSong) Text(stringResource(R.string.party_need_song), color = MaterialTheme.colorScheme.error)
            Button(onClick = { PartySession.clearError(); needSong = !onHost() }) { Text(stringResource(R.string.party_start)) }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.party_join), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = code,
                onValueChange = { v -> code = v.filter(Char::isDigit).take(4) },
                label = { Text(stringResource(R.string.party_code_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            if (showAddress) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { v -> address = v.filter { it.isDigit() || it == '.' || it == ':' }.take(21) },
                    label = { Text(stringResource(R.string.party_address_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                TextButton(onClick = { showAddress = true }) { Text(stringResource(R.string.party_cant_find)) }
            }
            Button(
                onClick = { PartySession.clearError(); onJoin(code, address.ifBlank { null }) },
                enabled = code.length == 4,
            ) { Text(stringResource(R.string.party_join_button)) }
        }
    }

    Text(stringResource(R.string.party_same_wifi), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(stringResource(R.string.party_bt_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LiveParty(isPro: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    val ui by PartySession.ui.collectAsState()
    val host = ui.role == PartyRole.Host

    if (ui.connecting) {
        Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(stringResource(if (host) R.string.party_opening else R.string.party_searching), textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = PartySession::leave) { Text(stringResource(R.string.party_cancel)) }
        }
        return
    }

    // Code and phones
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ampli.Gradient).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (host) {
            Text(stringResource(R.string.party_code_label), color = Color.White.copy(alpha = 0.85f))
            Text(ui.code, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp)
            ui.address?.let { Text(stringResource(R.string.party_address, it), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
        }
        Text(stringResource(R.string.party_phones, ui.phones, ui.limit), color = Color.White, style = MaterialTheme.typography.titleMedium)
        if (host && ui.memberNames.isNotEmpty()) {
            Text(ui.memberNames.joinToString(" · "), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        if (host && !isPro && ui.limit < PartyWire.PRO_LIMIT) {
            TextButton(onClick = onGetPro) { Text(stringResource(R.string.party_pro_more), color = Color(0xFFFFD27A)) }
        }
    }

    // Song and controls
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (ui.loadingSong) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.party_downloading), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
            }
            Text(ui.title.ifEmpty { stringResource(R.string.party_waiting) }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (ui.artist.isNotEmpty()) Text(ui.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))

            val canControl = host || !ui.hostOnly
            var position by remember { mutableLongStateOf(0L) }
            var dragging by remember { mutableStateOf(false) }
            var dragValue by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(Unit) { while (true) { if (!dragging) position = PartySession.positionMs(); delay(250) } }
            val dur = ui.durationMs.coerceAtLeast(1)
            Slider(
                value = if (dragging) dragValue else (position.toFloat() / dur).coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = { PartySession.seekTo((dragValue * dur).toLong()); dragging = false },
                enabled = canControl,
            )
            Row {
                Text(partyTime(if (dragging) (dragValue * dur).toLong() else position), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text(partyTime(ui.durationMs), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = PartySession::previous, enabled = canControl) { Icon(Icons.Default.SkipPrevious, stringResource(R.string.party_previous)) }
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(if (canControl) Ampli.Rose else Ampli.Rose.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(onClick = PartySession::togglePlay, enabled = canControl) {
                        Icon(
                            if (ui.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            stringResource(if (ui.playing) R.string.party_pause else R.string.party_play),
                            tint = Color.White, modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                IconButton(onClick = PartySession::next, enabled = canControl && (ui.hasNext || !host)) {
                    Icon(Icons.Default.SkipNext, stringResource(R.string.party_next))
                }
            }
            Spacer(Modifier.height(8.dp))
            var volDrag by remember { mutableStateOf<Float?>(null) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.party_volume))
                Slider(
                    value = volDrag ?: (ui.volume / 100f),
                    onValueChange = { volDrag = it },
                    onValueChangeFinished = { volDrag?.let { PartySession.setVolume((it * 100).toInt()) }; volDrag = null },
                    enabled = canControl,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text("${((volDrag ?: (ui.volume / 100f)) * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            }
            if (!canControl) Text(stringResource(R.string.party_host_controls), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (host) {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.party_only_host), Modifier.weight(1f))
                Switch(checked = ui.hostOnly, onCheckedChange = PartySession::setHostOnly)
            }
        }
    }

    // Per-phone timing fix, for Bluetooth delay
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.party_sync), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.party_sync_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var nudge by remember(ui.nudgeMs) { mutableFloatStateOf(ui.nudgeMs.toFloat()) }
            Slider(
                value = nudge,
                onValueChange = { nudge = (it / 10f).toInt() * 10f },
                onValueChangeFinished = { PartySession.setNudge(nudge.toInt()) },
                valueRange = -300f..300f,
            )
            Text(stringResource(R.string.party_sync_value, nudge.toInt()), style = MaterialTheme.typography.bodySmall)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = {
            val text = context.getString(R.string.party_invite_text, "https://play.google.com/store/apps/details?id=com.vikash.ampli")
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.party_invite))) }
        }) { Text(stringResource(R.string.party_invite)) }
        TextButton(onClick = PartySession::leave) { Text(stringResource(if (host) R.string.party_end else R.string.party_leave)) }
    }
}

private fun errorText(e: PartyError): Int = when (e) {
    PartyError.NotFound -> R.string.party_err_not_found
    PartyError.WrongCode -> R.string.party_err_code
    PartyError.FullFree -> R.string.party_err_full_free
    PartyError.Full -> R.string.party_err_full
    PartyError.Lost -> R.string.party_err_lost
    PartyError.Ended -> R.string.party_err_ended
    PartyError.Network -> R.string.party_err_network
    PartyError.OldVersion -> R.string.party_err_version
}

private fun partyTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
