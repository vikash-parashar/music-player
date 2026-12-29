package com.vikash.mp3player.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import com.vikash.mp3player.ui.skin.SkinTrialEndedDialog
import com.vikash.mp3player.ui.skin.SkinWelcomeDialog
import com.vikash.mp3player.ui.skin.skinBackdrop
import com.vikash.mp3player.ui.skin.skinScreenColor
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.vikash.mp3player.R
import android.widget.Toast
import com.vikash.mp3player.data.Song
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vikash.mp3player.data.CrashLog
import com.vikash.mp3player.monetization.Ads
import com.vikash.mp3player.play.AppUpdates
import com.vikash.mp3player.monetization.BannerAd

private val audioPermission =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private fun Context.hasAudioPermission() =
    ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED

/**
 * Asked on first launch: music access only (plus storage writes for downloads on 9 and older).
 * Notifications (13+) are asked later, the first time a song plays, so the first screen asks one thing.
 */
private val launchPermissions = buildList {
    add(audioPermission)
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
}.toTypedArray()

@Composable
fun MusicPlayerApp(vm: MainViewModel, onBuy: (String) -> Unit) {
    val context = LocalContext.current
    val library by vm.library.collectAsStateWithLifecycle()
    val scanningSongs by vm.scanning.collectAsStateWithLifecycle()
    val vaultSongs by vm.vaultSongs.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val adsRemoved by vm.billing.adsRemoved.collectAsStateWithLifecycle()
    // Pro features without the ad removal: bought Pro, or a closed-test tester (ads stay on for testers).
    val featurePro = adsRemoved || vm.billing.testerPro
    val price by vm.billing.price.collectAsStateWithLifecycle()
    val playReport by vm.billing.playReport.collectAsStateWithLifecycle()
    val adsReady by Ads.ready.collectAsStateWithLifecycle()
    // US/UK/EU and similar: no bottom banner (see AdRegion).
    val fewerAds = remember { com.vikash.mp3player.monetization.AdRegion.fewerAds(context) }
    val app = context.applicationContext as com.vikash.mp3player.MusicApp
    val proUnlocked by app.proUnlocked.collectAsStateWithLifecycle()
    val looksUnlocked by app.looksUnlocked.collectAsStateWithLifecycle()
    // No ads for Pro buyers and during any free Pro trial (the 14-day welcome, or 24 h after a rewarded ad).
    val adFree by app.adFree.collectAsStateWithLifecycle()
    val supporter by vm.billing.supporter.collectAsStateWithLifecycle()
    val looksPack by vm.billing.looksPack.collectAsStateWithLifecycle()
    val supporterPrice by vm.billing.supporterPrice.collectAsStateWithLifecycle()
    val packPrice by vm.billing.packPrice.collectAsStateWithLifecycle()
    val cataclysm by vm.billing.cataclysm.collectAsStateWithLifecycle()
    val cataclysmPrice by vm.billing.cataclysmPrice.collectAsStateWithLifecycle()
    val upgradePrice by vm.billing.upgradePrice.collectAsStateWithLifecycle()
    val trialUntil by com.vikash.mp3player.monetization.ProTrial.until.collectAsStateWithLifecycle()
    val tipPrices by vm.billing.tipPrices.collectAsStateWithLifecycle()
    val tipsReceived by vm.billing.tipsReceived.collectAsStateWithLifecycle()
    val paymentPending by vm.billing.pending.collectAsStateWithLifecycle()
    val storiesPass by vm.billing.storiesPass.collectAsStateWithLifecycle()
    val passPrice by vm.billing.passPrice.collectAsStateWithLifecycle()
    var showVisualizer by rememberSaveable { mutableStateOf(false) }
    val discAnim by app.prefs.discAnimation.collectAsStateWithLifecycle()
    val playerStyle by app.prefs.playerStyle.collectAsStateWithLifecycle()
    val liteMode = LocalLiteMode.current
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    // Tapping a song plays it at once and opens Now Playing, where the record drops onto the deck
    // and the arm swings in (one intro per tap). Lite mode skips it without changing the setting.
    var introToken by remember { mutableIntStateOf(0) }
    var introShown by remember { mutableIntStateOf(0) }
    val playWithDisc: (List<Song>, Int, String) -> Unit = { songs, i, src ->
        vm.player.play(songs, i, src)
        if (discAnim && !liteMode) {
            introToken++
            showPlayer = true
        }
    }
    val videos by vm.videos.collectAsStateWithLifecycle()
    val favorites by vm.prefs.favorites.collectAsStateWithLifecycle()
    val themeMode by vm.prefs.themeMode.collectAsStateWithLifecycle()
    val seekStyleName by vm.prefs.seekStyle.collectAsStateWithLifecycle()
    val menuStyleName by vm.prefs.menuStyle.collectAsStateWithLifecycle()
    val menuStyle = MenuStyle.entries.firstOrNull { it.name == menuStyleName } ?: MenuStyle.Raised
    val stats by vm.stats.collectAsStateWithLifecycle()
    val abLoop by vm.abLoop.collectAsStateWithLifecycle()
    // Pro styles fall back to Classic if Pro is turned off.
    val seekStyle = SeekStyle.entries.firstOrNull { it.name == seekStyleName }
        ?.takeIf { !it.pro || featurePro || looksUnlocked } ?: SeekStyle.Classic

    var hasPermission by remember { mutableStateOf(context.hasAudioPermission()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // Back on another tab goes Home first instead of closing the app (overlays register later, so they still win).
    androidx.activity.compose.BackHandler(enabled = tab != 0) { tab = 0 }
    // Stories open from Home over the tab content; the bottom bar and mini player stay.
    var showStories by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = showStories) { showStories = false }
    val chosenNavStyle by vm.prefs.navStyle.collectAsStateWithLifecycle()
    // Player Dock, Soft Tiles and Classic Cassette are Pro looks; N4 Audio Center is for everyone.
    val navStyle = if (looksUnlocked) chosenNavStyle else com.vikash.mp3player.data.NavStyle.Center
    // Ringtone maker: the song stays set while the panel slides away.
    var ringtoneSong by remember { mutableStateOf<Song?>(null) }
    var tagSong by remember { mutableStateOf<Song?>(null) }
    var deleteSongs by remember { mutableStateOf<List<Song>?>(null) }
    var moveSongs by remember { mutableStateOf<List<Song>?>(null) }
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val songSort by vm.prefs.songSort.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val hiddenFolders by vm.prefs.hiddenFolders.collectAsStateWithLifecycle()
    val playlistActions = remember(vm) {
        PlaylistActions(
            create = vm::createPlaylist,
            addTo = vm::addToPlaylist,
            removeFrom = vm::removeFromPlaylist,
            rename = vm::renamePlaylist,
            delete = vm::deletePlaylist,
        )
    }
    var showRingtone by remember { mutableStateOf(false) }
    // Status video maker: like the ringtone maker, the song stays set while the panel slides away.
    var statusSong by remember { mutableStateOf<Song?>(null) }
    var showStatus by remember { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var showTransfer by rememberSaveable { mutableStateOf(false) }
    var showImport by rememberSaveable { mutableStateOf(false) }
    var importApp by remember { mutableStateOf<com.vikash.mp3player.data.StreamingApp?>(null) }
    var showNetwork by rememberSaveable { mutableStateOf(false) }
    var showCarMode by rememberSaveable { mutableStateOf(false) }
    var showParty by rememberSaveable { mutableStateOf(false) }
    // Opened from Ampli Car Hub: go straight to Car mode and get the music going.
    val carLaunches by CarLaunch.requests.collectAsStateWithLifecycle()
    LaunchedEffect(carLaunches) { if (carLaunches > 0) showCarMode = true }
    LaunchedEffect(carLaunches, player.connected, library.songs.isNotEmpty()) {
        if (carLaunches == 0 || !player.connected) return@LaunchedEffect
        // "Hey Ampli, play <song>" from Car Hub: play the best match once the library is loaded.
        val query = CarLaunch.queryPending
        if (query != null) {
            if (library.songs.isEmpty()) return@LaunchedEffect
            CarLaunch.queryPending = null
            val match = VoiceMatch.find(listOf(query), library.songs.filter { !it.isOnline })
            if (match != null) {
                vm.player.play(match.songs, 0, match.label)
                CarLaunch.autoplayPending = false
                return@LaunchedEffect
            }
            CarLaunch.autoplayPending = true // no match: start the music anyway
        }
        if (!CarLaunch.autoplayPending) return@LaunchedEffect
        when {
            player.current != null -> { if (!player.isPlaying) vm.player.togglePlay(); CarLaunch.autoplayPending = false }
            library.songs.isNotEmpty() -> {
                vm.player.play(library.songs.filter { !it.isOnline }.shuffled(), 0, context.getString(R.string.car_mood_shuffle))
                CarLaunch.autoplayPending = false
            }
        }
    }
    // Pro music alarm: play favourites (or everything) shuffled, getting louder from quiet.
    val alarmFired by com.vikash.mp3player.playback.MusicAlarm.pending.collectAsStateWithLifecycle()
    LaunchedEffect(alarmFired, player.connected, library.songs.isNotEmpty()) {
        val alarm = com.vikash.mp3player.playback.MusicAlarm
        if (alarmFired == 0 || !alarm.playPending || !player.connected || library.songs.isEmpty()) return@LaunchedEffect
        alarm.playPending = false
        if (!proUnlocked) return@LaunchedEffect
        val local = library.songs.filter { !it.isOnline }
        val favs = favorites.toSet()
        val pick = if (alarm.settings(context).favoritesOnly) local.filter { it.id in favs }.ifEmpty { local } else local
        if (pick.isEmpty()) return@LaunchedEffect
        alarm.rampStart = System.currentTimeMillis()
        vm.player.play(pick.shuffled(), 0, context.getString(R.string.alarm_queue))
    }
    // Quick Mixes widget: start the tapped mix once the player and library are ready.
    val widgetMix by com.vikash.mp3player.widget.WidgetLaunch.pending.collectAsStateWithLifecycle()
    LaunchedEffect(widgetMix, player.connected, library.songs.isNotEmpty()) {
        val mix = widgetMix ?: return@LaunchedEffect
        if (!player.connected || library.songs.isEmpty()) return@LaunchedEffect
        com.vikash.mp3player.widget.WidgetLaunch.done()
        val local = library.songs.filter { !it.isOnline }
        val byId = local.associateBy { it.id }
        val (list, label) = when (mix) {
            com.vikash.mp3player.widget.WidgetLaunch.MIX_FAVOURITES ->
                favorites.mapNotNull { byId[it] } to context.getString(R.string.widget_mix_favourites)
            com.vikash.mp3player.widget.WidgetLaunch.MIX_RECENT ->
                local.sortedByDescending { it.dateAddedSec }.take(100) to context.getString(R.string.widget_mix_recent)
            com.vikash.mp3player.widget.WidgetLaunch.MIX_MOST_PLAYED -> {
                fun plays(id: String) = stats.songs[id]?.plays ?: 0
                local.filter { plays(it.id) > 0 }.sortedByDescending { plays(it.id) }.take(100) to context.getString(R.string.widget_mix_most)
            }
            else -> local.shuffled() to context.getString(R.string.widget_mix_shuffle)
        }
        if (list.isEmpty()) vm.notify(context.getString(R.string.widget_mix_empty)) else vm.player.play(list, 0, label)
    }
    var showDuplicates by rememberSaveable { mutableStateOf(false) }
    var showRecognize by remember { mutableStateOf(false) }
    // Right after Pro starts (purchase or trial), offer the app styles once.
    var showSkinWelcome by remember { mutableStateOf(false) }
    var wasPro by remember { mutableStateOf(proUnlocked) }
    LaunchedEffect(proUnlocked) {
        if (proUnlocked && !wasPro) showSkinWelcome = true
        wasPro = proUnlocked
    }
    var showPro by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    // Bought Pro: a one-time "thank you" with an optional one-tap feedback.
    var showThanks by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(adsRemoved) {
        if (adsRemoved && !vm.billing.testerPro && ProThanksState.shouldShow(context)) {
            showPro = false
            showThanks = true
        }
    }
    androidx.activity.compose.BackHandler(enabled = showThanks) { ProThanksState.markShown(context); showThanks = false }
    val openPro: () -> Unit = { showPro = true }
    LaunchedEffect(Unit) { app.proRequests.collect { showPro = true } }
    // One plan (Dec 2026): listening is free, the extras open only with Pro.
    fun proOnly(open: () -> Unit) { if (proUnlocked) open() else showPro = true }
    // "Get Pro" on the DJ Mode lock card closes DJ Mode and lands here.
    val djWantsPro by com.vikash.mp3player.dj.DjLaunch.wantPro.collectAsStateWithLifecycle()
    LaunchedEffect(djWantsPro) { if (djWantsPro) { com.vikash.mp3player.dj.DjLaunch.done(); showPro = true } }
    LaunchedEffect(paymentPending) {
        if (paymentPending) Toast.makeText(context, context.getString(R.string.billing_pending), Toast.LENGTH_LONG).show()
    }
    val onTip: (String) -> Unit = { id ->
        val activity = context as? android.app.Activity
        when (if (activity == null) null else vm.billing.purchaseTip(activity, id)) {
            com.vikash.mp3player.monetization.BillingManager.Buy.OPENED -> Unit
            com.vikash.mp3player.monetization.BillingManager.Buy.LOADING ->
                Toast.makeText(context, context.getString(R.string.billing_loading), Toast.LENGTH_SHORT).show()
            else -> Toast.makeText(context, context.getString(R.string.tip_unavailable), Toast.LENGTH_SHORT).show()
        }
    }
    val onBuyPass: () -> Unit = {
        val activity = context as? android.app.Activity
        when (if (activity == null) null else vm.billing.purchaseStoriesPass(activity)) {
            com.vikash.mp3player.monetization.BillingManager.Buy.OPENED -> Unit
            com.vikash.mp3player.monetization.BillingManager.Buy.LOADING ->
                Toast.makeText(context, context.getString(R.string.billing_loading), Toast.LENGTH_SHORT).show()
            else -> Toast.makeText(context, context.getString(R.string.stories_pass_unavailable), Toast.LENGTH_SHORT).show()
        }
    }
    val snackbar = remember { SnackbarHostState() }

    // Refused and Android won't show the dialog again: Home's button opens app settings instead.
    var deniedForGood by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = context.hasAudioPermission()
        if (hasPermission) vm.loadLibrary()
        val activity = context as? android.app.Activity
        deniedForGood = !hasPermission && activity != null &&
            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, audioPermission)
    }
    val askMusicAccess: () -> Unit = {
        if (deniedForGood) openAppSettings(context) else permissionLauncher.launch(launchPermissions)
    }
    // Notifications (13+): asked once, the first time music plays.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(player.isPlaying) {
        if (player.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val p = context.getSharedPreferences("first_open", Context.MODE_PRIVATE)
            if (!p.getBoolean("notif_asked", false)) {
                p.edit().putBoolean("notif_asked", true).apply()
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    // First run shows the welcome screens; its last page asks for music access.
    var welcomeDone by remember { mutableStateOf(vm.prefs.welcomeDone || context.hasAudioPermission()) }
    // Then, once, "Switching from Wynk or Samsung Music?". Users who already had music access
    // before the welcome screens existed (no welcome pref) skip it, like upgraders who finished welcome.
    var switchDone by remember {
        mutableStateOf(vm.prefs.switchScreenDone || (!vm.prefs.welcomeDone && context.hasAudioPermission()))
    }
    LaunchedEffect(Unit) {
        if (welcomeDone && !hasPermission) permissionLauncher.launch(launchPermissions)
    }
    var crashReport by remember { mutableStateOf(CrashLog.pending(context)) }
    val updateReady by AppUpdates.ready.collectAsStateWithLifecycle()
    val updateText = stringResource(R.string.update_ready)
    val updateAction = stringResource(R.string.update_restart)
    LaunchedEffect(tipsReceived) {
        if (tipsReceived > 0) snackbar.showSnackbar(context.getString(R.string.tip_thanks))
    }
    LaunchedEffect(updateReady) {
        if (updateReady) {
            val result = snackbar.showSnackbar(updateText, actionLabel = updateAction, duration = SnackbarDuration.Indefinite)
            if (result == SnackbarResult.ActionPerformed) AppUpdates.complete()
        }
    }
    // Re-scan when returning to the app if MediaStore changed (finished downloads, newly copied files).
    LifecycleResumeEffect(Unit) {
        val had = hasPermission
        hasPermission = context.hasAudioPermission()
        // Full scan when permission was just granted; otherwise only if MediaStore changed.
        if (hasPermission) { if (had) vm.loadLibraryIfChanged() else vm.loadLibrary() }
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val currentId = player.current?.mediaId
    val discoverActions = remember(vm) {
        DiscoverActions(
            play = playWithDisc,
            playNext = { vm.player.playNext(it); vm.notify(context.getString(R.string.msg_playing_next, it.title)) },
            addToQueue = { vm.player.addToQueue(it); vm.notify(context.getString(R.string.msg_added_to_queue)) },
            download = { song, folder -> vm.download(song, folder) },
        )
    }

    // Lite mode: the CDs stand still, so no frame loop runs while music plays.
    val discAngle: State<Float> = if (liteMode) remember { mutableFloatStateOf(0f) } else rememberDiscSpin(vm.player)
    val songProgress = com.vikash.mp3player.ui.skin.rememberSongProgress(vm.player, com.vikash.mp3player.ui.skin.LocalSkin.current.skin == com.vikash.mp3player.data.UiSkin.Collision)
    CompositionLocalProvider(com.vikash.mp3player.ui.skin.LocalSongProgress provides songProgress, com.vikash.mp3player.monetization.LocalListAds provides false, LocalMenuStyle provides menuStyle, LocalIsPlaying provides player.isPlaying, LocalDiscAngle provides discAngle, LocalStartRadio provides { s: Song -> vm.startRadio(s); vm.notify(context.getString(R.string.radio_started, s.title)) }) {
    Box(Modifier.fillMaxSize().skinBackdrop()) {
        Scaffold(
            containerColor = skinScreenColor(),
            // Transparent container: name the text colour, or it falls back to black on dark looks.
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
            topBar = { BrandHeader(showAdFreePill = !adFree, isPro = proUnlocked, onAdFreeClick = openPro, onRecognize = { showRecognize = true }, onHelp = { showHelp = true }) },
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    // Banner sits above the mini player with clear space, never touching playback buttons
                    // or the nav bar (AdMob's accidental-click guidance).
                    if (!adFree && adsReady && !fewerAds) {
                        androidx.compose.material3.HorizontalDivider(color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)
                        BannerAd(Modifier.padding(top = 8.dp, bottom = 10.dp))
                    }
                    // Home, Playlist, Audio, Video, Settings (owner's tabs, 2026-12-19).
                    val navTabs = listOf(
                        NavTab(stringResource(R.string.nav_home), Icons.Outlined.Home, Icons.Filled.Home),
                        NavTab(stringResource(R.string.nav_playlist), Icons.AutoMirrored.Outlined.QueueMusic, Icons.AutoMirrored.Filled.QueueMusic),
                        NavTab(stringResource(R.string.nav_audio), Icons.Outlined.Headphones, Icons.Filled.Headphones),
                        NavTab(stringResource(R.string.nav_video), Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
                        NavTab(stringResource(R.string.nav_settings), Icons.Outlined.Settings, Icons.Filled.Settings),
                    )
                    val pickTab: (Int) -> Unit = { tab = it; showStories = false }
                    val mini: @Composable (Boolean) -> Unit = { docked ->
                        MiniPlayer(
                            player,
                            onOpen = { showPlayer = true },
                            onToggle = vm.player::togglePlay,
                            onNext = vm.player::next,
                            onPrevious = vm.player::previous,
                            docked = docked,
                        )
                    }
                    when (navStyle) {
                        com.vikash.mp3player.data.NavStyle.Dock -> PlayerDock(navTabs, tab, pickTab, hasPlayer = player.current != null) { mini(true) }
                        com.vikash.mp3player.data.NavStyle.Tiles -> { mini(false); TilesNavBar(navTabs, tab, pickTab) }
                        com.vikash.mp3player.data.NavStyle.Center -> { mini(false); CenterNavBar(navTabs, tab, pickTab) }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                // Each tab keeps its scroll, open album, sub-tab and search when you switch away and back.
                if (showStories) StoriesPage(onBack = { showStories = false }) {
                    DiscoverScreen(
                        currentId = currentId,
                        actions = discoverActions,
                        showMusic = online.configured,
                        stories = {
                            StoriesSection(
                                currentId = currentId,
                                // One plan: Pro opens every episode; the monthly pass is no longer sold.
                                pass = storiesPass || proUnlocked,
                                passPrice = null,
                                onPlay = vm.player::play,
                                onBuyPass = openPro,
                            )
                        },
                    ) {
                        OnlineScreen(
                            state = online,
                            currentId = currentId,
                            onQueryChange = { vm.searchOnline(it) },
                            onLoadPopular = { vm.searchOnline("", debounce = false) },
                            onPlay = playWithDisc,
                            onPlayNext = discoverActions.playNext,
                            onAddToQueue = discoverActions.addToQueue,
                            onDownload = { vm.download(it) },
                        )
                    }
                } else tabState.SaveableStateProvider(tab) {
                    when (tab) {
                        0 -> HomeScreen(
                            songs = library.songs,
                            stats = stats,
                            favorites = favorites,
                            isPro = proUnlocked,
                            onPlay = playWithDisc,
                            onGetPro = openPro,
                            onOpenStories = { showStories = true },
                            onOpenStats = { proOnly { showStats = true } },
                            loading = library.loading,
                            hasPermission = hasPermission,
                            onRequestPermission = askMusicAccess,
                            deniedForGood = deniedForGood,
                            onScanAgain = { vm.scanDeviceForSongs() },
                            scanning = scanningSongs,
                            onScanSongs = { vm.scanDeviceForSongs() },
                            importStore = vm.importStore,
                            onOpenImport = { proOnly { importApp = it; showImport = true } },
                            onFindSong = { showRecognize = true },
                        )
                        1 -> LibraryScreen(
                            playlistsOnly = true,
                            isPro = proUnlocked,
                            onGetPro = openPro,
                            state = library,
                            hasPermission = hasPermission,
                            currentId = currentId,
                            onRequestPermission = askMusicAccess,
                            onPlay = playWithDisc,
                            onPlayNext = { vm.player.playNext(it); vm.notify(context.getString(R.string.msg_playing_next, it.title)) },
                            onAddToQueue = { vm.player.addToQueue(it); vm.notify(context.getString(R.string.msg_added_to_queue)) },
                            favorites = favorites,
                            onToggleFavorite = { vm.toggleFavorite(it.id, it.title) },
                            onSetRingtone = { proOnly { ringtoneSong = it; showRingtone = true } },
                            onMakeStatus = { statusSong = it; showStatus = true },
                            onEditTags = { proOnly { tagSong = it } },
                            onDelete = { if (it.isNotEmpty()) deleteSongs = it },
                            onMove = { if (it.isNotEmpty()) moveSongs = it },
                            stats = stats,
                            onOpenStats = { proOnly { showStats = true } },
                            playlists = playlists,
                            playlistActions = playlistActions,
                            onAddAllToQueue = vm::addAllToQueue,
                            onAddFavorites = vm::addFavorites,
                            sort = songSort,
                            onSort = vm.prefs::setSongSort,
                        )
                        2 -> LibraryScreen(
                            state = library,
                            hasPermission = hasPermission,
                            currentId = currentId,
                            onRequestPermission = askMusicAccess,
                            onPlay = playWithDisc,
                            onPlayNext = { vm.player.playNext(it); vm.notify(context.getString(R.string.msg_playing_next, it.title)) },
                            onAddToQueue = { vm.player.addToQueue(it); vm.notify(context.getString(R.string.msg_added_to_queue)) },
                            favorites = favorites,
                            onToggleFavorite = { vm.toggleFavorite(it.id, it.title) },
                            onSetRingtone = { proOnly { ringtoneSong = it; showRingtone = true } },
                            onMakeStatus = { statusSong = it; showStatus = true },
                            onEditTags = { proOnly { tagSong = it } },
                            onDelete = { if (it.isNotEmpty()) deleteSongs = it },
                            onMove = { if (it.isNotEmpty()) moveSongs = it },
                            stats = stats,
                            onOpenStats = { proOnly { showStats = true } },
                            playlists = playlists,
                            playlistActions = playlistActions,
                            onAddAllToQueue = vm::addAllToQueue,
                            onAddFavorites = vm::addFavorites,
                            sort = songSort,
                            onSort = vm.prefs::setSongSort,
                        )
                        3 -> if (proUnlocked) VideosScreen(videos, onLoad = vm::loadVideos)
                             else LockedVideos(price = price, onGetPro = openPro)
                        else -> SettingsScreen(
                            adsRemoved = adsRemoved, price = price, onRemoveAds = openPro,
                            onTestPro = vm.billing::setTestPro, playReport = playReport,
                            seekStyle = seekStyle, onSeekStyle = { vm.prefs.setSeekStyle(it.name) },
                            menuStyle = menuStyle, onMenuStyle = { vm.prefs.setMenuStyle(it.name) },
                            themeMode = themeMode, onThemeMode = vm.prefs::setThemeMode,
                            onBackup = vm::exportBackup, onRestore = vm::restoreBackup,
                            onOpenTransfer = { proOnly { showTransfer = true } },
                            onOpenImport = { proOnly { importApp = null; showImport = true } },
                            onOpenNetwork = { showNetwork = true },
                            onOpenCarMode = { showCarMode = true },
                            onOpenParty = { showParty = true },
                            onOpenDuplicates = { proOnly { showDuplicates = true } },
                            folders = folders,
                            hiddenFolders = hiddenFolders,
                            onFolderHidden = vm.prefs::setFolderHidden,
                            onLibraryChanged = vm::loadLibrary,
                            onOpenHelp = { showHelp = true },
                            proUnlocked = proUnlocked,
                            looksUnlocked = looksUnlocked,
                            supporter = supporter,
                            tipPrices = tipPrices,
                            tipsReceived = tipsReceived,
                            onTip = onTip,
                            songs = library.songs,
                            vaultSongs = vaultSongs,
                            onPlayVault = { list, i -> vm.player.play(list, i) },
                            cataclysm = cataclysm,
                            onBuyCataclysm = { onBuy(com.vikash.mp3player.monetization.BillingManager.CATACLYSM_ID) },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showPlayer && player.current != null,
            // The player grows up out of the mini player's corner and shrinks back into it.
            enter = playerEnter(),
            exit = playerExit(),
        ) {
            NowPlayingScreen(
                player, vm.player, favorites, onToggleFavorite = vm::toggleFavorite, seekStyle = seekStyle,
                onSetRingtone = {
                    // Only files on the phone can be cut; online streams aren't in the library.
                    val song = library.songs.firstOrNull { it.id == player.current?.mediaId }
                    if (song != null) proOnly { ringtoneSong = song; showRingtone = true }
                    else Toast.makeText(context, context.getString(R.string.msg_ringtone_needs_local), Toast.LENGTH_SHORT).show()
                },
                abLoop = abLoop,
                onCycleAb = vm::cycleAbRepeat,
                onCarMode = { showCarMode = true },
                onParty = { showParty = true },
                // The free Pro trial is full Pro, Now Playing included (sound, speed, cast, styles).
                isPro = proUnlocked,
                onGetPro = openPro,
                onClose = { showPlayer = false },
                // One plan (Dec 2026): visualizers are Pro.
                onVisualizer = { if (proUnlocked) showVisualizer = true else openPro() },
                onMakeStatus = {
                    val song = library.songs.firstOrNull { it.id == player.current?.mediaId }
                    if (song != null) proOnly { statusSong = song; showStatus = true }
                    else Toast.makeText(context, context.getString(R.string.status_needs_local), Toast.LENGTH_SHORT).show()
                },
                introToken = introToken,
                introShown = introShown,
                onIntroShown = { introShown = it },
                playerStyle = playerStyle,
                stylesUnlocked = looksUnlocked,
                onPickStyle = app.prefs::setPlayerStyle,
                // Owner pick 29 Dec 2026 (A + B): free users get one small native card at the bottom of
                // Now Playing, well clear of the buttons, in every country. Pro never sees it.
                showAd = !adFree && adsReady && com.vikash.mp3player.monetization.nativeAdConfigured,
                onStartRadio = {
                    val song = library.songs.firstOrNull { it.id == player.current?.mediaId }
                    if (song != null) { vm.startRadio(song); vm.notify(context.getString(R.string.radio_started, song.title)) }
                    else Toast.makeText(context, context.getString(R.string.radio_needs_local), Toast.LENGTH_SHORT).show()
                },
                onSmartShuffle = { on -> if (proUnlocked) vm.setSmartShuffle(on) else openPro() },
            )
        }

        AnimatedVisibility(
            visible = showStats,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            StatsScreen(stats, onClear = vm::clearStats, onClose = { showStats = false })
        }

        AnimatedVisibility(
            visible = showTransfer,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            // New songs show up in the Library as soon as the screen closes.
            WifiTransferScreen(onClose = { showTransfer = false; vm.loadLibrary() })
        }

        AnimatedVisibility(
            visible = showImport,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            ImportScreen(
                library = library.songs,
                store = vm.importStore,
                startApp = importApp,
                openWishlist = false,
                onCreatePlaylist = vm::createImportedPlaylist,
                onPlay = playWithDisc,
                onRescan = { vm.loadLibrary(); vm.notify(context.getString(R.string.import_rescanning)) },
                onClose = { showImport = false },
            )
        }

        AnimatedVisibility(
            visible = showNetwork,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            NetworkFoldersScreen(onPlay = playWithDisc, onClose = { showNetwork = false })
        }

        AnimatedVisibility(
            visible = showRingtone && ringtoneSong != null,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            ringtoneSong?.let { song ->
                key(song.id) { RingtoneEditorScreen(song, onClose = { showRingtone = false }) }
            }
        }

        AnimatedVisibility(
            visible = showStatus && statusSong != null,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            statusSong?.let { song ->
                key(song.id) {
                    StatusMakerScreen(song, isPro = proUnlocked, onGetPro = openPro, onClose = { showStatus = false })
                }
            }
        }

        AnimatedVisibility(
            visible = showDuplicates,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            DuplicatesScreen(library.songs, onDelete = { if (it.isNotEmpty()) deleteSongs = it }, onClose = { showDuplicates = false })
        }

        AnimatedVisibility(
            visible = showParty,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            PartyScreen(
                // The party plays the queue from the current song on; only files on this phone can be shared.
                queue = {
                    val byId = library.songs.filter { !it.isOnline }.associateBy { it.id }
                    val q = player.queue
                    val from = player.currentIndex.coerceIn(0, (q.size - 1).coerceAtLeast(0))
                    val songs = q.drop(from).mapNotNull { byId[it.mediaId] }
                    val first = player.current?.mediaId?.let { byId[it] }
                    when {
                        songs.isNotEmpty() -> songs to 0
                        first != null -> listOf(first) to 0
                        else -> emptyList<Song>() to 0
                    }
                },
                positionMs = { vm.player.positionMs() },
                isPro = proUnlocked,
                onGetPro = openPro,
                onClose = { showParty = false },
            )
        }

        AnimatedVisibility(visible = showCarMode, enter = screenFadeIn(), exit = screenFadeOut()) {
            CarModeScreen(player, vm.player, library.songs, favorites, stats, onPlay = vm.player::play, onClose = { showCarMode = false })
        }

        AnimatedVisibility(
            visible = showPro,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            ProScreen(
                isPro = adsRemoved,
                playPrice = price,
                onBuy = onBuy,
                supporter = supporter,
                looksPack = looksPack,
                supporterPrice = supporterPrice,
                packPrice = packPrice,
                cataclysm = cataclysm,
                cataclysmPrice = cataclysmPrice,
                upgradePrice = upgradePrice,
                onRestore = {
                    vm.billing.restore()
                    Toast.makeText(context, context.getString(R.string.pro_restoring), Toast.LENGTH_SHORT).show()
                },
                onTestPro = { vm.billing.setTestPro(true) },
                onClose = { showPro = false },
                trialAvailable = Ads.rewardedConfigured,
                trialUntil = trialUntil,
                onTrial = {
                    val activity = context as? android.app.Activity
                    if (activity == null) return@ProScreen
                    Ads.showRewarded(
                        activity,
                        onReward = {
                            com.vikash.mp3player.monetization.ProTrial.grant(context)
                            Toast.makeText(context, context.getString(R.string.trial_started), Toast.LENGTH_LONG).show()
                        },
                        onUnavailable = {
                            Toast.makeText(context, context.getString(R.string.trial_no_ad), Toast.LENGTH_SHORT).show()
                        },
                    )
                },
                tipPrices = tipPrices,
                onTip = onTip,
            )
        }

        // The Cataclysm Plan was just bought here: play the unlock once, then the new look stays.
        val cataclysmWelcome by vm.billing.cataclysmJustUnlocked.collectAsStateWithLifecycle()
        if (cataclysmWelcome) {
            com.vikash.mp3player.ui.skin.CataclysmUnlock(onStart = {
                showPro = false
                com.vikash.mp3player.ui.skin.SkinTrial.stop()
                app.prefs.pickLook(com.vikash.mp3player.data.UiSkin.Collision, night = true)
            }, onDone = { vm.billing.cataclysmWelcomeShown() })
        }

        AnimatedVisibility(visible = showThanks, enter = screenFadeIn(), exit = screenFadeOut()) {
            ProThanksScreen(supporter = supporter) { ProThanksState.markShown(context); showThanks = false }
        }

        AnimatedVisibility(
            visible = showHelp,
            enter = screenEnter(),
            exit = screenExit(),
        ) {
            HelpScreen(isPro = featurePro, onClose = { showHelp = false })
        }

        if (showRecognize) RecognizeDialog(isPro = proUnlocked, onGetPro = openPro, onDismiss = { showRecognize = false })

        deleteSongs?.let { songs ->
            key(songs.map { it.id }) {
                DeleteSongsDialog(
                    songs,
                    onDismiss = { deleteSongs = null },
                    onDeleted = { count ->
                        deleteSongs = null
                        vm.loadLibrary()
                        Toast.makeText(context, context.resources.getQuantityString(R.plurals.msg_songs_deleted, count, count), Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        moveSongs?.let { songs ->
            key(songs.map { it.id }) {
                MoveSongsDialog(
                    songs,
                    folders = folders.map { it.first },
                    onDismiss = { moveSongs = null },
                    onMoved = { count ->
                        moveSongs = null
                        vm.loadLibrary()
                        Toast.makeText(context, context.resources.getQuantityString(R.plurals.msg_songs_moved, count, count), Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        tagSong?.let { song ->
            key(song.id) {
                TagEditorDialog(
                    song,
                    onDismiss = { tagSong = null },
                    onSaved = {
                        tagSong = null
                        vm.loadLibrary()
                        Toast.makeText(context, context.getString(R.string.msg_song_info_saved), Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        AnimatedVisibility(visible = showVisualizer, enter = screenFadeIn(), exit = screenFadeOut()) {
            VisualizerScreen(
                title = player.current?.title.orEmpty(),
                artist = player.current?.artist.orEmpty(),
                isPlaying = player.isPlaying,
                isPro = proUnlocked,
                onTogglePlay = vm.player::togglePlay,
                onGetPro = openPro,
                onClose = { showVisualizer = false },
            )
        }

        val report = crashReport
        if (welcomeDone && report != null) {
            AlertDialog(
                onDismissRequest = { CrashLog.clear(context); crashReport = null },
                title = { Text(stringResource(R.string.crash_title)) },
                text = { Text(stringResource(R.string.crash_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching { context.startActivity(CrashLog.emailIntent(report)) }
                        CrashLog.clear(context)
                        crashReport = null
                    }) { Text(stringResource(R.string.crash_send)) }
                },
                dismissButton = {
                    TextButton(onClick = { CrashLog.clear(context); crashReport = null }) {
                        Text(stringResource(R.string.crash_skip))
                    }
                },
            )
        }

        AnimatedVisibility(
            visible = !welcomeDone,
            enter = fadeIn(),
            exit = fadeOut() + slideOutVertically { -it / 4 },
        ) {
            WelcomeScreen(onAllow = {
                vm.prefs.setWelcomeDone()
                com.vikash.mp3player.data.OwnerHooks.onboardingDone(context)
                welcomeDone = true
                permissionLauncher.launch(launchPermissions)
            })
        }

        AnimatedVisibility(
            visible = welcomeDone && hasPermission && !switchDone,
            enter = fadeIn() + slideInVertically { it / 6 },
            exit = fadeOut() + slideOutVertically { -it / 4 },
        ) {
            SwitchScreen(
                songs = library.songs,
                allFolders = folders.map { it.first },
                onImport = vm::importM3uPlaylists,
                onStart = { hide ->
                    hide.forEach { vm.prefs.setFolderHidden(it, true) }
                    vm.prefs.setSwitchScreenDone()
                    switchDone = true
                },
                onSkip = {
                    vm.prefs.setSwitchScreenDone()
                    switchDone = true
                },
            )
        }

        // Ask once, the first time music plays, on brands that kill background playback.
        var showBatteryHelp by remember { mutableStateOf(false) }
        LaunchedEffect(player.isPlaying, welcomeDone, switchDone) {
            if (player.isPlaying && welcomeDone && switchDone && BatteryHelp.shouldShow(context)) {
                kotlinx.coroutines.delay(4_000)
                showBatteryHelp = true
            }
        }
        if (showBatteryHelp) BatteryHelpDialog(onDone = {
            BatteryHelp.markDone(context)
            showBatteryHelp = false
        })

        if (showSkinWelcome) SkinWelcomeDialog(onDismiss = { showSkinWelcome = false })
        SkinTrialEndedDialog(onGetPro = openPro, proUnlocked = proUnlocked, onBuyCataclysm = { onBuy(com.vikash.mp3player.monetization.BillingManager.CATACLYSM_ID) })
        TrialEndedDialog(proUnlocked, onGetPro = openPro)
    }
    }
}
