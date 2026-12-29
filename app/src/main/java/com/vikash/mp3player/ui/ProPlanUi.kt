package com.vikash.mp3player.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.R
import com.vikash.mp3player.monetization.ProTrial
import com.vikash.mp3player.playback.LockArtStyle
import com.vikash.mp3player.playback.LockScreenArtLoader
import com.vikash.mp3player.ui.skin.SkinButton
import com.vikash.mp3player.ui.skin.SkinCard

/** The four things Pro is about, each with what it unlocks. Shown on the Pro screen. */
private data class Pillar(val icon: ImageVector, @StringRes val title: Int, @StringRes val items: Int)

private val Pillars = listOf(
    Pillar(Icons.Default.Equalizer, R.string.pillar_sound, R.string.pillar_sound_items),
    Pillar(Icons.Default.AutoAwesome, R.string.pillar_library, R.string.pillar_library_items),
    Pillar(Icons.Default.Palette, R.string.pillar_looks, R.string.pillar_looks_items),
    Pillar(Icons.Default.DirectionsCar, R.string.pillar_car, R.string.pillar_car_items),
)

@Composable
fun ProPillars(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Pillars.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { p ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                            Icon(p.icon, null, tint = cs.onPrimary, modifier = Modifier.size(18.dp))
                        }
                        Text(stringResource(p.title), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(stringResource(p.items), fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Settings > Look: which generated cover the lock screen shows for songs without art. */
@Composable
fun LockArtStyleCard(unlocked: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(LockArtStyle.chosen(context)) }
    val cs = MaterialTheme.colorScheme
    SkinCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.lockart_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.lockart_desc), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LockArtStyle.entries.forEach { style ->
                    val locked = style.pro && !unlocked
                    val bmp = remember(style) { LockScreenArtLoader.drawCover("Tum Hi Ho", 1, style, 192).asImageBitmap() }
                    val selected = style == chosen && !locked
                    Column(
                        Modifier.weight(1f).clickable {
                            if (locked) onGetPro() else { chosen = style; LockArtStyle.set(context, style) }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                bmp, null,
                                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                                    .border(if (selected) 2.5.dp else 0.dp, if (selected) cs.primary else cs.surface, RoundedCornerShape(10.dp)),
                            )
                            if (locked) Icon(Icons.Default.Lock, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(20.dp))
                        }
                        Text(stringResource(style.label()), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@StringRes
private fun LockArtStyle.label(): Int = when (this) {
    LockArtStyle.Vinyl -> R.string.lockart_vinyl
    LockArtStyle.Cassette -> R.string.lockart_cassette
    LockArtStyle.Gradient -> R.string.lockart_gradient
    LockArtStyle.Minimal -> R.string.lockart_minimal
}

private object TrialNotes {
    private const val PREFS = "ampli_trial_notes"
    fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun today() = System.currentTimeMillis() / 86_400_000L
}

/** Home, last two days of the welcome trial: what goes away, and the one-time price. Hidden for a day when closed. */
@Composable
fun TrialEndingCard(onGetPro: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as MusicApp
    val bought by app.billing.adsRemoved.collectAsState()
    val until by ProTrial.until.collectAsState()
    var hiddenDay by remember { mutableStateOf(TrialNotes.prefs(context).getLong("ending_hidden", -1L)) }
    val days = ProTrial.daysLeft()
    if (bought || until == 0L || !ProTrial.inWelcome() || days > 2 || hiddenDay == TrialNotes.today()) return
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
            .border(1.5.dp, cs.primary, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.trial_ending_title, days, days),
                fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Outlined.Close, stringResource(R.string.common_close), tint = cs.onSurfaceVariant,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable {
                    TrialNotes.prefs(context).edit().putLong("ending_hidden", TrialNotes.today()).apply()
                    hiddenDay = TrialNotes.today()
                }.padding(5.dp),
            )
        }
        Text(stringResource(R.string.trial_ending_list), fontSize = 13.sp, lineHeight = 19.sp, color = cs.onSurfaceVariant)
        SkinButton(onClick = onGetPro, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(stringResource(R.string.trial_ending_cta)) }
    }
}

/** Once, the first time the app opens after the welcome trial is over and Pro wasn't bought. */
@Composable
fun TrialEndedDialog(proUnlocked: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as MusicApp
    val bought by app.billing.adsRemoved.collectAsState()
    var show by remember {
        val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(0L)
        val over = installed in 1 until ProTrial.NO_WELCOME_FROM && System.currentTimeMillis() - installed > ProTrial.WELCOME_DAYS * 86_400_000L
        mutableStateOf(over && !TrialNotes.prefs(context).getBoolean("ended_shown", false))
    }
    if (!show || proUnlocked || bought) return
    fun close() { TrialNotes.prefs(context).edit().putBoolean("ended_shown", true).apply(); show = false }
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.trial_ended_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.trial_ended_body))
                Text(stringResource(R.string.trial_ending_list), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { SkinButton(onClick = { close(); onGetPro() }) { Text(stringResource(R.string.trial_ending_cta)) } },
        dismissButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.skin_not_now)) } },
    )
}

/** Pro screen: "Try every Pro feature for 10 minutes", once a day. */
@Composable
fun TryoutButton(modifier: Modifier = Modifier, onStarted: () -> Unit) {
    val context = LocalContext.current
    var can by remember { mutableStateOf(ProTrial.canTryout(context)) }
    if (!can) return
    TextButton(
        onClick = { if (ProTrial.startTryout(context)) { can = false; onStarted() } },
        modifier = modifier,
    ) { Text(stringResource(R.string.tryout_button, ProTrial.TRYOUT_MINUTES)) }
}

/** Settings > Playback: wake up to music (Pro). */
@Composable
fun MusicAlarmCard(isPro: Boolean, onGetPro: () -> Unit) {
    val context = LocalContext.current
    val alarm = com.vikash.mp3player.playback.MusicAlarm
    var s by remember { mutableStateOf(alarm.settings(context)) }
    var allowed by remember { mutableStateOf(alarm.canSchedule(context)) }
    // Coming back from the system "Alarms & reminders" screen.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val now = alarm.canSchedule(context)
                if (now != allowed) { allowed = now; alarm.schedule(context) }
            }
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    fun update(n: com.vikash.mp3player.playback.MusicAlarm.Settings) { s = n; alarm.save(context, n) }
    val time = "%02d:%02d".format(s.hour, s.minute)
    val cs = MaterialTheme.colorScheme
    SkinCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.alarm_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (isPro) R.string.alarm_desc else R.string.alarm_pro),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
                if (!isPro) Icon(Icons.Default.Lock, null, tint = cs.onSurfaceVariant)
                else com.vikash.mp3player.ui.skin.SkinSwitch(checked = s.enabled, onCheckedChange = { update(s.copy(enabled = it)) })
            }
            if (!isPro) {
                SkinButton(onClick = onGetPro) { Text(stringResource(R.string.hires_get_pro)) }
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(time, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clickable {
                    android.app.TimePickerDialog(context, { _, h, m -> update(s.copy(hour = h, minute = m, enabled = true)) }, s.hour, s.minute,
                        android.text.format.DateFormat.is24HourFormat(context)).show()
                })
                TextButton(onClick = {
                    android.app.TimePickerDialog(context, { _, h, m -> update(s.copy(hour = h, minute = m, enabled = true)) }, s.hour, s.minute,
                        android.text.format.DateFormat.is24HourFormat(context)).show()
                }) { Text(stringResource(R.string.alarm_change_time)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.alarm_favorites), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                com.vikash.mp3player.ui.skin.SkinSwitch(checked = s.favoritesOnly, onCheckedChange = { update(s.copy(favoritesOnly = it)) })
            }
            if (s.enabled && !allowed) {
                Text(stringResource(R.string.alarm_needs_permission), style = MaterialTheme.typography.bodySmall, color = cs.error)
                SkinButton(onClick = {
                    alarm.permissionIntent(context)?.let { runCatching { context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                }) { Text(stringResource(R.string.alarm_allow)) }
            }
        }
    }
}
