package com.vikash.mp3player.ui

import android.app.LocaleManager
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.vikash.mp3player.BuildConfig
import com.vikash.mp3player.R
import com.vikash.mp3player.ui.theme.Ampli
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.vikash.mp3player.ui.skin.SkinButton as Button
import com.vikash.mp3player.ui.skin.SkinCard as Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import com.vikash.mp3player.data.ThemeMode
import androidx.compose.material3.MaterialTheme
import com.vikash.mp3player.ui.skin.SkinOutlinedButton as OutlinedButton
import androidx.compose.material3.Slider
import com.vikash.mp3player.ui.skin.SkinSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.playback.EqualizerController
import com.vikash.mp3player.playback.SleepTimer
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    adsRemoved: Boolean,
    price: String?,
    onRemoveAds: () -> Unit,
    onTestPro: (Boolean) -> Unit,
    playReport: String = "",
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    seekStyle: SeekStyle,
    onSeekStyle: (SeekStyle) -> Unit,
    onBackup: (Uri) -> Unit,
    onRestore: (Uri) -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenParty: () -> Unit = {},
    onOpenImport: () -> Unit = {},
    onOpenCarMode: () -> Unit,
    onOpenDuplicates: () -> Unit,
    folders: List<Pair<String, Int>>,
    hiddenFolders: Set<String>,
    onFolderHidden: (String, Boolean) -> Unit,
    onLibraryChanged: () -> Unit,
    onOpenHelp: () -> Unit,
    proUnlocked: Boolean = adsRemoved,
    looksUnlocked: Boolean = proUnlocked,
    supporter: Boolean = false,
    tipPrices: Map<String, String> = emptyMap(),
    tipsReceived: Int = 0,
    onTip: (String) -> Unit = {},
    songs: List<com.vikash.mp3player.data.Song> = emptyList(),
    onOpenNetwork: () -> Unit = {},
    menuStyle: MenuStyle = MenuStyle.Raised,
    onMenuStyle: (MenuStyle) -> Unit = {},
    vaultSongs: List<com.vikash.mp3player.data.Song> = emptyList(),
    onPlayVault: (List<com.vikash.mp3player.data.Song>, Int) -> Unit = { _, _ -> },
    cataclysm: Boolean = true,
    onBuyCataclysm: () -> Unit = onRemoveAds,
) {
    // Settings home lists groups; each group opens its own page with that group's cards. A lazy
    // list on both pages keeps opening and scrolling smooth.
    var groupId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var moreLooks by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val group = SettingsGroup.from(groupId)
    androidx.activity.compose.BackHandler(enabled = group != null) { groupId = null }
    val groupTexts = SettingsGroup.entries.associateWith { g ->
        (stringResource(g.title) + " " + stringResource(g.desc) + " " + stringResource(g.keywords)).lowercase()
    }
    val words = query.trim().lowercase().split(" ").filter { it.isNotEmpty() }
    val shown = SettingsGroup.entries.filter { g -> words.all { w -> groupTexts.getValue(g).contains(w) } }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(groupId) { listState.scrollToItem(0) }
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (group == null) {
            item { SettingsTitle(query) { query = it } }
            if (words.isEmpty()) {
                item { ProCard(adsRemoved, price, onRemoveAds, supporter = supporter) }
                // Pro owners have no "Get Pro" button, so the plan needs its own way in.
                if (!cataclysm) item { com.vikash.mp3player.ui.skin.CataclysmCard(onBuyCataclysm) }
                if (adsRemoved) item { HelpShapeAmpliCard() }
                item {
                    SettingsQuickTiles(
                        onSleep = { groupId = SettingsGroup.Playback.id },
                        onSound = { groupId = SettingsGroup.Sound.id },
                        onCar = onOpenCarMode,
                    )
                }
            }
            item { SettingsGroupList(shown) { groupId = it.id } }
            if (words.isEmpty()) {
                // Owner, 2026-12-20: the Ampli line-up sits at the very bottom of Settings.
                item { DoNotDieCard() }
                item { MoreFromAmpliCard() }
                if (BuildConfig.DEBUG) item { TestProCard(adsRemoved, onTestPro, playReport) }
            }
        } else {
            item { SettingsGroupBar(group) { groupId = null } }
            when (group) {
                SettingsGroup.Look -> {
                    // Owner, 2026-12-19: too many look settings confused people. The ones that
                    // matter come first (app style, background, day/night, language); the rest
                    // fold away. App style moved out of the fold on 2026-12-25: the mood looks
                    // and the Cataclysm look were too hard to find in there.
                    item { com.vikash.mp3player.ui.skin.SkinPickerCard(looksUnlocked, onRemoveAds, onBuyCataclysm) }
                    item { AmpliLookCard() }
                    item { AppearanceCard(themeMode, onThemeMode) }
                    item { LanguageCard() }
                    item { MoreLooksRow(open = moreLooks) { moreLooks = !moreLooks } }
                    if (moreLooks) {
                        item { ProLookCard(looksUnlocked, onRemoveAds) }
                        item { NavStyleCard(looksUnlocked, onRemoveAds) }
                        item { LockArtStyleCard(looksUnlocked, onRemoveAds) }
                        item { MenuStyleCard(menuStyle, onMenuStyle) }
                        item { SeekStyleCard(seekStyle, isPro = looksUnlocked, onPick = onSeekStyle, onGetPro = onRemoveAds) }
                        item { DiscAnimationCard() }
                        item { LiteModeCard() }
                    }
                }
                SettingsGroup.Sound -> {
                    item { EqualizerCard() }
                    item { ProSoundCard(proUnlocked, onRemoveAds) }
                    item { AmpliBoostCard(proUnlocked, onRemoveAds) }
                    item { AmpliSpaceCard(proUnlocked, onRemoveAds) }
                    item { FadeCard() }
                    item { EvenVolumeCard() }
                    item { AudioOutputCard(isPro = proUnlocked, onGetPro = onRemoveAds) }
                }
                SettingsGroup.Playback -> {
                    item { PartyCard(onOpenParty) }
                    item { SleepTimerCard() }
                    item { com.vikash.mp3player.dj.DjModeCard(proUnlocked) }
                    item { SleepSoundsCard(proUnlocked, onRemoveAds) }
                    item { MusicAlarmCard(proUnlocked, onRemoveAds) }
                    item { KeepGoingCard() }
                    item { AutoPlayCard() }
                    item { HeadsetClicksCard() }
                    item { ShakeToSkipCard() }
                    item { LastFmCard() }
                }
                SettingsGroup.Library -> {
                    item { FoldersCard(folders, hiddenFolders, onFolderHidden) }
                    item { PrivateVaultCard(proUnlocked, onRemoveAds, vaultSongs, onPlayVault) }
                    item { LibraryCleanCard(onLibraryChanged) }
                    item { DuplicatesCard(onOpenDuplicates) }
                    item { FindMissingArtCard(songs) }
                    item { ConvertCard(onConverted = onLibraryChanged) }
                    item { NetworkFoldersCard(isPro = proUnlocked, onOpen = onOpenNetwork, onGetPro = onRemoveAds) }
                }
                SettingsGroup.Car -> {
                    item { CarModeCard(onOpenCarMode) }
                    item { CarAutoOpenCard() }
                }
                SettingsGroup.Backup -> {
                    item { BackupCard(onBackup, onRestore) }
                    item { ImportSettingsCard(onOpenImport) }
                    item { TransferCard(onOpenTransfer) }
                }
                SettingsGroup.More -> {
                    if (adsRemoved) item { HelpShapeAmpliCard() }
                    item { DoNotDieCard() }
                    item { MoreFromAmpliCard() }
                    item { InviteCard() }
                }
                SettingsGroup.Help -> {
                    item { HelpCard(onOpenHelp) }
                    item { PrivacyChoicesCard() }
                    item { UsageCountsCard() }
                    item { AboutCard() }
                }
            }
        }
    }
}

/** What the one-time Ampli Pro purchase unlocks. Shared with the locked Videos screen. */
@Composable
fun proFeatures(): List<String> = listOf(
    stringResource(R.string.pro_feature_no_ads),
    stringResource(R.string.pro_feature_videos),
    stringResource(R.string.pro_feature_cast),
    stringResource(R.string.pro_feature_sound),
    stringResource(R.string.pro_feature_looks),
    stringResource(R.string.pro_feature_styles),
    if (com.vikash.mp3player.recognize.SongRecognizer.isConfigured) stringResource(R.string.pro_feature_recognize)
    else stringResource(R.string.pro_feature_recognize_soon),
)

@Composable
fun ProCard(isPro: Boolean, price: String?, onGetPro: () -> Unit, modifier: Modifier = Modifier, supporter: Boolean = false) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ampli.Gradient)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        supporter -> stringResource(R.string.pro_supporter_badge)
                        isPro -> stringResource(R.string.pro_you_have)
                        else -> stringResource(R.string.pro_name)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isPro) stringResource(R.string.pro_thanks)
                    else stringResource(R.string.pro_pitch),
                    color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(10.dp))
                // Tick in its own column, so a wrapped second line lines up under the text, not the tick.
                proFeatures().forEach {
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text("✓", color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(20.dp))
                        Text(it, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!isPro) {
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onGetPro,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ampli.RoseDeep),
                    ) { Text(stringResource(R.string.pro_get_for_price, price ?: stringResource(R.string.pro_display_price))) }
                }
            }
            Spacer(Modifier.width(8.dp))
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(72.dp))
        }
    }
}

@Composable
private fun TestProCard(isPro: Boolean, onTestPro: (Boolean) -> Unit, playReport: String) {
    Card(Modifier.fillMaxWidth()) {
      Column {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_test_pro), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_test_pro_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = isPro, onCheckedChange = onTestPro)
        }
        if (playReport.isNotEmpty()) {
            Text(playReport, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        }
      }
    }
}

/** Pick the Now Playing progress bar. Each option shows a live preview. */
@Composable
private fun SeekStyleCard(current: SeekStyle, isPro: Boolean, onPick: (SeekStyle) -> Unit, onGetPro: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(stringResource(R.string.settings_seek_style), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                if (isPro) stringResource(R.string.settings_seek_style_desc_pro) else stringResource(R.string.settings_seek_style_desc_free),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(6.dp))
            SeekStyle.entries.forEachIndexed { i, style ->
                val locked = style.pro && !isPro
                // Radio and name share one line, the sample bar sits under the name: the radio used
                // to float between the two and looked out of line (owner, 2026-12-24).
                Column(
                    Modifier.fillMaxWidth()
                        .clickable { if (locked) onGetPro() else onPick(style) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = style == current, onClick = { if (locked) onGetPro() else onPick(style) }, enabled = !locked)
                        Text(stringResource(style.labelRes), style = MaterialTheme.typography.bodyLarge)
                        if (locked) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.Lock, stringResource(R.string.pro_name), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    AnimatedSeekBar(
                        progress = 0.25f + 0.07f * i,
                        // Only the chosen style moves, so ten previews don't redraw every frame.
                        playing = style == current && !com.vikash.mp3player.ui.LocalLiteMode.current,
                        style = style,
                        height = 40.dp,
                        modifier = Modifier.padding(start = 48.dp, end = 8.dp).alpha(if (locked) 0.55f else 1f),
                    )
                }
            }
        }
    }
}

/** Pick how the song menu's buttons look: soft raised circles or compact pills. */
@Composable
private fun MenuStyleCard(current: MenuStyle, onPick: (MenuStyle) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(stringResource(R.string.settings_menu_style), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                stringResource(R.string.settings_menu_style_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(6.dp))
            MenuStyle.entries.forEach { style ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(style) }.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = style == current, onClick = { onPick(style) })
                    Text(stringResource(style.labelRes), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun AppearanceCard(mode: ThemeMode, onMode: (ThemeMode) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_theme_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = { onMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        icon = {
                            Icon(
                                when (m) {
                                    ThemeMode.System -> Icons.Default.BrightnessAuto
                                    ThemeMode.Light -> Icons.Default.LightMode
                                    ThemeMode.Dark -> Icons.Default.DarkMode
                                },
                                null,
                                Modifier.size(18.dp),
                            )
                        },
                    ) { Text(stringResource(m.labelRes)) }
                }
            }
        }
    }
}

@Composable
internal fun SleepTimerCard() {
    val endsAt by SleepTimer.endsAtMillis.collectAsState()
    val afterSong by SleepTimer.stopAfterSong.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null) { now = System.currentTimeMillis(); delay(1000) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_sleep_timer), style = MaterialTheme.typography.titleMedium)
            val remaining = endsAt?.let { it - now }
            Text(
                when {
                    afterSong -> stringResource(R.string.settings_sleep_after_song)
                    remaining != null -> stringResource(R.string.settings_sleep_stops_in, formatDuration(remaining.coerceAtLeast(0)))
                    else -> stringResource(R.string.settings_sleep_desc)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = afterSong,
                    onClick = { SleepTimer.setStopAfterSong(!afterSong) },
                    label = { Text(stringResource(R.string.settings_sleep_end_of_song)) },
                )
                val pickedMinutes by SleepTimer.minutes.collectAsState()
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    FilterChip(
                        selected = endsAt != null && pickedMinutes == m,
                        onClick = { SleepTimer.start(m) },
                        label = { Text(stringResource(R.string.settings_minutes, m)) },
                    )
                }
                if (endsAt != null || afterSong) OutlinedButton(onClick = SleepTimer::cancel) { Text(stringResource(R.string.common_cancel)) }
            }
            // Pro: fade out over the last 30 seconds instead of stopping at once.
            val sleepCtx = LocalContext.current
            val sleepPro by (sleepCtx.applicationContext as com.vikash.mp3player.MusicApp).proUnlocked.collectAsState()
            var fade by remember { mutableStateOf(SleepTimer.fadeEnabled(sleepCtx)) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sleep_fade_title), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(if (sleepPro) R.string.sleep_fade_desc else R.string.sleep_fade_pro),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = fade && sleepPro, enabled = sleepPro, onCheckedChange = { fade = it; SleepTimer.setFadeEnabled(sleepCtx, it) })
            }
        }
    }
}

@Composable
internal fun EqualizerCard() {
    val context = LocalContext.current
    val eq by EqualizerController.state.collectAsState()
    // One plan (Dec 2026): the equalizer is Pro; a free tap on the switch opens the Pro screen.
    val app = context.applicationContext as com.vikash.mp3player.MusicApp
    val isPro by app.proUnlocked.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_equalizer), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (eq.available && eq.enabled) {
                    // Same "On: <mode>" badge as Ampli Boost, so the chosen sound is clear at a glance.
                    ModeBadge(eq.presets.getOrNull(eq.currentPreset) ?: stringResource(R.string.prosound_custom))
                    Spacer(Modifier.width(8.dp))
                }
                if (eq.available) Switch(
                    checked = eq.enabled && isPro,
                    onCheckedChange = { if (isPro) EqualizerController.setEnabled(context, it) else app.requestPro() },
                )
            }
            if (!eq.available) {
                Text(
                    stringResource(R.string.settings_equalizer_unavailable),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Text(
                stringResource(R.string.settings_equalizer_output, eq.outputLabel),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                eq.presets.forEachIndexed { i, name ->
                    SelectChip(
                        label = name,
                        selected = eq.enabled && i == eq.currentPreset,
                        enabled = eq.enabled,
                        onClick = { EqualizerController.usePreset(context, i.toShort()) },
                    )
                }
            }
            eq.bands.forEach { band ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val hz = band.centerHz
                    Text(if (hz >= 1000) "${hz / 1000}k" else "$hz", Modifier.width(48.dp))
                    Slider(
                        value = band.levelMb.toFloat(),
                        onValueChange = { EqualizerController.setBandLevel(context, band.index, it.toInt().toShort()) },
                        valueRange = eq.minLevelMb.toFloat()..eq.maxLevelMb.toFloat(),
                        enabled = eq.enabled,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${band.levelMb / 100} dB", Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Save favorites, settings, equalizer and listening history to a file, or load them back. */
@Composable
private fun BackupCard(onBackup: (Uri) -> Unit, onRestore: (Uri) -> Unit) {
    // One plan (Dec 2026): backup and restore are Pro; a free tap opens the Pro screen instead.
    val app = LocalContext.current.applicationContext as com.vikash.mp3player.MusicApp
    val isPro by app.proUnlocked.collectAsState()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onBackup(uri)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestore(uri)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_backup), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_backup_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (!isPro) app.requestPro() else save.launch("ampli-backup-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())}.json") }) { Text(stringResource(R.string.settings_backup_button)) }
                OutlinedButton(onClick = { if (!isPro) app.requestPro() else open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) {
                    Text(stringResource(R.string.settings_restore_button))
                }
            }
        }
    }
}

/** Opens the Wi-Fi transfer screen: drop songs on a laptop browser, they land on the phone. */
@Composable
private fun TransferCard(onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.transfer_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_transfer_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text(stringResource(R.string.settings_transfer_start)) }
        }
    }
}

/** Party mode: many phones play one song at the same second, like one big speaker. */
@Composable
private fun PartyCard(onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.party_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.party_settings_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text(stringResource(R.string.party_open)) }
        }
    }
}

/** Brings playlists over from Spotify, Amazon Music or YouTube Music (song names only). */
@Composable
private fun ImportSettingsCard(onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.import_settings_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.import_settings_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text(stringResource(R.string.import_settings_button)) }
        }
    }
}

/** Opens the duplicate finder: the same song saved twice wastes space and clutters shuffle. */
@Composable
private fun DuplicatesCard(onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_duplicates), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_duplicates_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text(stringResource(R.string.settings_duplicates_button)) }
        }
    }
}

/** Earphone button: press twice for next, three times for previous. */
@Composable
private fun HeadsetClicksCard() {
    val context = LocalContext.current
    val on by remember { com.vikash.mp3player.playback.HeadsetClicks.enabled(context) }.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_headset_clicks), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.settings_headset_clicks_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            com.vikash.mp3player.ui.skin.SkinSwitch(checked = on, onCheckedChange = { com.vikash.mp3player.playback.HeadsetClicks.setEnabled(context, it) })
        }
    }
}

@Composable
private fun HelpCard(onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.help_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.help_card_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text(stringResource(R.string.help_open)) }
        }
    }
}

/** Lets people stop the usage counts sent to Ampli (only when the Ampli server or Firebase is set up). */
@Composable
private fun UsageCountsCard() {
    if (!com.vikash.mp3player.data.OwnerHooks.enabled && !com.vikash.mp3player.data.UsageStats.available) return
    val context = LocalContext.current
    var on by remember { mutableStateOf(com.vikash.mp3player.data.OwnerHooks.usageOn(context)) }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.usage_counts_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.usage_counts_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = { on = it; com.vikash.mp3player.data.OwnerHooks.setUsageOn(context, it) })
        }
    }
}

/** Version and the random app ID, so people can ask support to show or delete their data. */
@Composable
private fun AboutCard() {
    val context = LocalContext.current
    val id = remember { com.vikash.mp3player.data.OwnerHooks.installId(context) }
    val copied = stringResource(R.string.about_copied)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.about_version, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.about_install_id), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    id, modifier = Modifier.weight(1f), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = {
                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Ampli app ID", id))
                    android.widget.Toast.makeText(context, copied, android.widget.Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.about_copy)) }
            }
            Text(stringResource(R.string.about_install_id_desc), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Shown only where the law requires it: lets people change their ad consent later. */
@Composable
private fun PrivacyChoicesCard() {
    val required by com.vikash.mp3player.monetization.Ads.privacyOptionsRequired.collectAsState()
    if (!required) return
    val activity = LocalContext.current as? android.app.Activity ?: return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.privacy_choices_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.privacy_choices_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { com.vikash.mp3player.monetization.Ads.showPrivacyOptions(activity) }) {
                Text(stringResource(R.string.privacy_choices_open))
            }
        }
    }
}

/** "Even volume": uses ReplayGain tags so every song plays at about the same loudness. */
@Composable
internal fun EvenVolumeCard() {
    val context = LocalContext.current
    val on by remember { com.vikash.mp3player.playback.EvenVolume.enabled(context) }.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_even_volume), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_even_volume_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on == true, onCheckedChange = { com.vikash.mp3player.playback.EvenVolume.set(context, it) })
        }
    }
}

/** "Fade between songs": how many seconds the end and start of songs fade over. */
@Composable
internal fun FadeCard() {
    val context = LocalContext.current
    val seconds by remember { com.vikash.mp3player.playback.FadeSetting.seconds(context) }.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_fade), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_fade_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.vikash.mp3player.playback.FadeSetting.CHOICES.forEach { s ->
                    FilterChip(
                        selected = seconds == s,
                        onClick = { com.vikash.mp3player.playback.FadeSetting.set(context, s) },
                        label = { Text(if (s == 0) stringResource(R.string.settings_off) else stringResource(R.string.settings_seconds, s)) },
                    )
                }
            }
        }
    }
}

/** Hide folders full of non-music audio (WhatsApp voice notes, call recordings) from the Library. */
@Composable
private fun FoldersCard(folders: List<Pair<String, Int>>, hidden: Set<String>, onHidden: (String, Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_folders), style = MaterialTheme.typography.titleMedium)
            Text(
                if (hidden.isEmpty()) stringResource(R.string.settings_folders_desc)
                else stringResource(R.string.settings_folders_hidden, hidden.size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { expanded = !expanded }) { Text(if (expanded) stringResource(R.string.common_done) else stringResource(R.string.settings_folders_choose)) }
            if (expanded) {
                if (folders.isEmpty()) Text(stringResource(R.string.settings_folders_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                folders.forEach { (folder, count) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(groupLabel(folder), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(pluralStringResource(R.plurals.library_song_count, count, count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = folder !in hidden, onCheckedChange = { show -> onHidden(folder, !show) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CarModeCard(onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.car_mode), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_car_mode_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text(stringResource(R.string.settings_car_mode_start)) }
        }
    }
}

/**
 * App language. Owner, 2026-12-24: Ampli is global, so it offers as many languages as we can.
 * The card shows the current one; tapping it opens the full list, each name in its own language.
 * Works on every Android version (see [com.vikash.mp3player.AppLanguage]).
 */
@Composable
private fun LanguageCard() {
    val context = LocalContext.current
    var current by remember { mutableStateOf(com.vikash.mp3player.AppLanguage.current(context)) }
    var open by remember { mutableStateOf(false) }
    val phoneDefault = stringResource(R.string.settings_language_system)
    val choices = com.vikash.mp3player.AppLanguage.choices
    val currentName = choices.firstOrNull { it.tag == current }?.name ?: phoneDefault
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_language_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                currentName, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary, maxLines = 1,
            )
        }
    }
    if (open) LanguagePickerDialog(onDismiss = {
        open = false
        current = com.vikash.mp3player.AppLanguage.current(context)
    })
}

/** The full language list, each name in its own language. Used by Settings and the welcome screen. */
@Composable
fun LanguagePickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val current = remember { com.vikash.mp3player.AppLanguage.current(context) }
    val phoneDefault = stringResource(R.string.settings_language_system)
    val choices = com.vikash.mp3player.AppLanguage.choices
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                val rows = listOf(com.vikash.mp3player.AppLanguage.Choice("", phoneDefault)) + choices
                items(rows.size) { i ->
                    val choice = rows[i]
                    fun pick() {
                        onDismiss()
                        if (choice.tag == current) return
                        activity?.let { com.vikash.mp3player.AppLanguage.set(it, choice.tag) }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { pick() }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == choice.tag, onClick = { pick() })
                        Text(choice.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
