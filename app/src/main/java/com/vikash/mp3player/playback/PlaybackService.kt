package com.vikash.mp3player.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.vikash.mp3player.MainActivity
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.R
import com.vikash.mp3player.cast.CastSwitcher
import com.vikash.mp3player.data.LocalMusicRepository
import com.vikash.mp3player.data.RADIO_HLS_PREFIX
import com.vikash.mp3player.data.RADIO_PREFIX
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.widget.WidgetState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Owns the player so music keeps going with the screen off or the app closed.
 *
 * - Lock screen, notification shade and Bluetooth car stereos: Media3 publishes the session, so
 *   they show title, artist and artwork, and get play/pause, previous, next and seek. We add
 *   Shuffle and Repeat buttons on top (see [controlButtons]).
 * - Android Auto: this is a [MediaLibraryService], so the car screen can browse Songs, Albums
 *   and Folders and start playback without touching the phone.
 */
class PlaybackService : MediaLibraryService() {

    private var session: MediaLibrarySession? = null
    // A failure inside one background job (a broken file, a car asking at a bad moment) is logged
    // and dropped. It must never take the whole player down, least of all in Android Auto.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main +
            CoroutineExceptionHandler { _, e -> android.util.Log.w(TAG, "Background job failed", e) }
    )
    private var autoPlay: AutoPlay? = null
    private lateinit var library: LocalMusicRepository
    private val resume by lazy { ResumePositions(this) }
    private var cast: CastSwitcher? = null
    private var shake: ShakeToSkip? = null
    private var phonePlayer: ExoPlayer? = null
    private val clicks = HeadsetClicks { session?.player ?: phonePlayer!! }

    /** Cached local songs for the car browse tree; reloaded when the root is requested. */
    private var songs: List<Song> = emptyList()

    // Listening time of the current song, for play counts and listening stats. Tracked here,
    // not in the UI, so songs played with the app closed still count.
    private var trackedItem: MediaItem? = null
    private var trackedDurationMs = 0L
    private var heardMs = 0L
    private var playingSince = 0L // elapsedRealtime when playback started; 0 while paused

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        library = LocalMusicRepository(this)
        // The renderers factory adds a pass-through tap that feeds the Pro visualiser.
        // Hi-Res (Pro) changes the audio pipeline, so it is read once when the player is built.
        // It needs Pro now, not just the saved switch: a trial or tester Pro may have ended.
        val hiRes = AudioOutput.hiResEnabled(this) && (application as MusicApp).proUnlocked.value
        val player = ExoPlayer.Builder(this, VisualizerTap.renderersFactory(this, hiRes = hiRes))
            // Network-folder (smb://) songs and internet radio need their own byte sources.
            .setMediaSourceFactory(DefaultMediaSourceFactory(StreamSourceFactory(this)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true, // pause for calls and other apps
            )
            .setHandleAudioBecomingNoisy(true) // pause when headphones are unplugged
            .setWakeMode(C.WAKE_MODE_NETWORK) // keep streaming with the screen off
            .build()

        phonePlayer = player
        player.addAnalyticsListener(AudioOutput.attach(this) { (application as MusicApp).proUnlocked.value })
        EqualizerController.attach(this, player.audioSessionId)
        ProSound.attach(this, player.audioSessionId)
        scope.launch { (application as MusicApp).proUnlocked.collect { ProSound.setUnlocked(it) } }
        AmpliSpace.load(this)
        scope.launch { (application as MusicApp).proUnlocked.collect { AmpliSpace.setUnlocked(it) } }
        autoPlay = AutoPlay(this) { session?.player ?: phonePlayer }.also { it.start() }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_ampli) }
        )

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val librarySession = MediaLibrarySession.Builder(this, player, Callback())
            .setSessionActivity(openApp)
            .setBitmapLoader(LockScreenArtLoader(this))
            .setCustomLayout(controlButtons(player))
            .build()
        session = librarySession
        cast = CastSwitcher(this, player, librarySession, scope)
        shake = ShakeToSkip(this) { session?.player ?: player }

        // A like from inside the app also updates the heart on the lock screen.
        scope.launch {
            (application as MusicApp).prefs.favorites.collect { librarySession.setCustomLayout(controlButtons(player)) }
        }

        // Keep the Shuffle/Repeat icons in sync wherever they are shown.
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                librarySession.setCustomLayout(controlButtons(player))
                refreshWidget(player) // the widget's "Up next" follows shuffle order
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                librarySession.setCustomLayout(controlButtons(player))
                refreshWidget(player)
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                refreshWidget(player) // queue edited: the next song may have changed
            }

            // Internet radio sends the song now on air (ICY "StreamTitle"); show it under the station name.
            override fun onMetadata(metadata: androidx.media3.common.Metadata) {
                val item = player.currentMediaItem ?: return
                if (!item.mediaId.startsWith(RADIO_PREFIX)) return
                val onAir = (0 until metadata.length()).asSequence()
                    .mapNotNull { metadata.get(it) as? androidx.media3.extractor.metadata.icy.IcyInfo }
                    .mapNotNull { it.title?.trim()?.takeIf { t -> t.isNotEmpty() && t != "-" } }
                    .firstOrNull() ?: return
                if (item.mediaMetadata.artist?.toString() == onAir) return
                player.replaceMediaItem(
                    player.currentMediaItemIndex,
                    item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtist(onAir).build()).build(),
                )
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                shake?.update()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                shake?.update()
                if (!isPlaying) resume.save(player)
                refreshWidget(player)
                if (isPlaying) {
                    if (trackedItem == null) trackedItem = player.currentMediaItem
                    playingSince = SystemClock.elapsedRealtime()
                    tellLastFm(player)
                } else {
                    addHeardTime()
                    playingSince = 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                shake?.update()
                if (playbackState == Player.STATE_READY && player.duration > 0) trackedDurationMs = player.duration
                // The length is often unknown at the song change; the widget's "/ 4:28" needs it.
                if (playbackState == Player.STATE_READY) refreshWidget(player)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                refreshWidget(player) // a seek: the widget's clock carries on from the new position
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                librarySession.setCustomLayout(controlButtons(player)) // the heart follows the song
                // Leaving a long track: remember where we were, unless it played to the end.
                trackedItem?.let { old ->
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) resume.clear(old.mediaId)
                }
                // Coming back to a long track: carry on from where it was left.
                if (mediaItem != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    resume.positionFor(mediaItem.mediaId)?.let { player.seekTo(it) }
                }
                refreshWidget(player)
                reportListening()
                trackedItem = mediaItem
                trackedDurationMs = if (player.duration > 0) player.duration else 0L
                lastFmNowPlaying = null
                if (player.isPlaying) tellLastFm(player)
                if (playingSince != 0L) playingSince = SystemClock.elapsedRealtime()
            }
        })

        // Long tracks (audiobooks, podcasts, DJ mixes): save the position every few seconds.
        scope.launch {
            while (true) {
                delay(5_000)
                if (player.isPlaying) resume.save(player)
            }
        }

        // Fade between songs: lower the volume over the last seconds of a song and raise it over
        // the first seconds of the next. A plain volume ramp, so it works with any file.
        val fade = FadeSetting.seconds(this)
        // Even volume: read each song's ReplayGain tag once its tracks are known.
        val even = EvenVolume.enabled(this)
        var gain = 1f
        fun refreshGain() { gain = if (even.value == true) EvenVolume.factor(player.currentTracks) else 1f }
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) = refreshGain()
        })
        scope.launch { even.collect { refreshGain() } }
        scope.launch {
            while (true) {
                val fadeMs = fade.value * 1000L
                val duration = player.duration
                val target = if (fadeMs > 0 && player.isPlaying && duration > fadeMs * 2 + 2000) {
                    val pos = player.currentPosition
                    val fadeIn = (pos.toFloat() / fadeMs).coerceIn(0f, 1f)
                    val fadeOut = ((duration - pos).toFloat() / fadeMs).coerceIn(0f, 1f)
                    minOf(fadeIn, fadeOut) * gain
                } else gain
                // Pro sleep fade: the last 30 seconds of the sleep timer go quiet slowly.
                val sleepEnd = SleepTimer.endsAtMillis.value
                val sleepLeft = if (sleepEnd != null) sleepEnd - System.currentTimeMillis() else Long.MAX_VALUE
                val sleepFading = sleepLeft < SleepTimer.FADE_MS && SleepTimer.fadeEnabled(this@PlaybackService) &&
                    (application as MusicApp).proUnlocked.value
                val ramp = MusicAlarm.rampFactor()
                val volume = ramp * if (sleepFading) target * (sleepLeft.toFloat() / SleepTimer.FADE_MS).coerceIn(0.03f, 1f) else target
                if (player.volume != volume) player.volume = volume
                delay(if (fadeMs > 0 || sleepFading || ramp < 1f || sleepLeft < SleepTimer.FADE_MS + 1000) 50 else 500)
            }
        }

        // "End of this song": ExoPlayer pauses by itself at the end of the current item.
        scope.launch {
            SleepTimer.stopAfterSong.collect { on -> player.pauseAtEndOfMediaItems = on }
        }
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    SleepTimer.setStopAfterSong(false)
                }
            }
        })

        // The Glass Cassette widget's tape winds with the song; redraw it about every 30 s while
        // music plays, and only when one is on the home screen.
        scope.launch {
            while (true) {
                delay(30_000)
                val playing = session?.player?.isPlaying == true
                if (!playing) continue
                runCatching {
                    val ids = androidx.glance.appwidget.GlanceAppWidgetManager(this@PlaybackService)
                        .getGlanceIds(com.vikash.mp3player.widget.CassetteWidget::class.java)
                    if (ids.isNotEmpty()) com.vikash.mp3player.widget.WidgetState.redrawCassette(this@PlaybackService)
                }
            }
        }

        scope.launch {
            SleepTimer.endsAtMillis.collectLatest { endsAt ->
                if (endsAt == null) return@collectLatest
                delay((endsAt - System.currentTimeMillis()).coerceAtLeast(0))
                player.pause()
                SleepTimer.cancel()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    /** Stop the service when the user swipes the app away while nothing is playing. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player ?: return stopSelf()
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    private fun refreshWidget(player: Player) {
        val state = WidgetState.from(player)
        scope.launch { WidgetState.update(this@PlaybackService, state) }
    }

    private fun addHeardTime() {
        if (playingSince != 0L) {
            val now = SystemClock.elapsedRealtime()
            heardMs += now - playingSince
            playingSince = now
        }
    }

    private var lastFmNowPlaying: String? = null

    /** Shows the current song on the person's Last.fm profile, once per song. */
    private fun tellLastFm(player: Player) {
        val item = player.currentMediaItem ?: return
        if (item.mediaId.startsWith(RADIO_PREFIX) || item.mediaId == lastFmNowPlaying) return
        lastFmNowPlaying = item.mediaId
        val md = item.mediaMetadata
        com.vikash.mp3player.data.LastFm.nowPlaying(
            this, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), md.albumTitle?.toString(),
            if (player.duration > 0) player.duration else 0L,
        )
    }

    /** Hands the finished song's listening time to [com.vikash.mp3player.data.PlayStats]. */
    private fun reportListening() {
        addHeardTime()
        val item = trackedItem
        if (item != null && heardMs > 0 && !item.mediaId.startsWith(RADIO_PREFIX)) {
            val md = item.mediaMetadata
            com.vikash.mp3player.data.LastFm.finished(
                this,
                title = md.title?.toString().orEmpty(),
                artist = md.artist?.toString().orEmpty(),
                album = md.albumTitle?.toString(),
                heardMs = heardMs,
                durationMs = trackedDurationMs,
            )
        }
        if (item != null && heardMs > 0) {
            (application as MusicApp).playStats.record(
                id = item.mediaId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                heardMs = heardMs,
                durationMs = trackedDurationMs,
            )
        }
        heardMs = 0L
    }

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    override fun onDestroy() {
        reportListening()
        session?.player?.let { p ->
            val state = WidgetState.from(p, playing = false)
            // The scope is cancelled below, so this update runs on its own.
            kotlinx.coroutines.GlobalScope.launch {
                WidgetState.update(applicationContext, state)
            }
        }
        clicks.release()
        AudioOutput.detach()
        shake?.release()
        shake = null
        cast?.release()
        cast = null
        scope.cancel()
        EqualizerController.release()
        ProSound.release()
        autoPlay?.release()
        autoPlay = null
        // While casting the session holds the cast player (released above); always free the phone's.
        phonePlayer?.release()
        phonePlayer = null
        session?.release()
        session = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ shuffle + repeat buttons

    private fun controlButtons(player: Player): ImmutableList<CommandButton> {
        val shuffle = CommandButton.Builder()
            .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.shuffle_on else R.string.shuffle_off))
            .setIconResId(if (player.shuffleModeEnabled) R.drawable.ic_shuffle else R.drawable.ic_shuffle_off)
            .setSessionCommand(CMD_SHUFFLE)
            .build()
        val (repeatIcon, repeatLabel) = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat to R.string.repeat_all
            Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one to R.string.repeat_one
            else -> R.drawable.ic_repeat_off to R.string.repeat_off
        }
        val repeat = CommandButton.Builder()
            .setDisplayName(getString(repeatLabel))
            .setIconResId(repeatIcon)
            .setSessionCommand(CMD_REPEAT)
            .build()
        // Heart first: the lock screen shows the first two buttons next to play/pause.
        val liked = currentSongId(player)?.let { (application as MusicApp).prefs.isFavorite(it) } == true
        val like = CommandButton.Builder()
            .setDisplayName(getString(if (liked) R.string.lock_unlike else R.string.lock_like))
            .setIconResId(if (liked) R.drawable.ic_favorite else R.drawable.ic_favorite_border)
            .setSessionCommand(CMD_LIKE)
            .build()
        return ImmutableList.of(like, shuffle, repeat)
    }

    private fun currentSongId(player: Player): String? =
        player.currentMediaItem?.mediaId?.takeIf { it.isNotEmpty() }?.substringAfterLast(SEP)

    // ------------------------------------------------------------------ Android Auto browse tree

    private fun folderItem(id: String, title: String) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    /**
     * Never throws: no permission yet, a broken MediaStore or anything else just means "no songs",
     * and the car shows the "open Ampli on your phone" item instead of an error.
     */
    private suspend fun loadSongs(): List<Song> =
        try {
            library.loadSongs().also { songs = it }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w(TAG, "Could not load songs for the car", e)
            emptyList() // storage permission not granted yet; the phone app asks for it
        }

    /**
     * Shown in the car when there is nothing to browse (new install, no music, or music access
     * not allowed yet), so the screen explains what to do instead of looking broken.
     */
    private fun emptyItem() = MediaItem.Builder()
        .setMediaId(NODE_EMPTY)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(getString(R.string.auto_no_songs_title))
                .setSubtitle(getString(R.string.auto_no_songs_text))
                .setIsBrowsable(false)
                .setIsPlayable(true) // Android Auto hides items that are neither; a tap does nothing
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
        .build()

    /** One page of [all]; an empty library gets the help item so a list is never blank. */
    private fun pageOf(all: List<MediaItem>, page: Int, pageSize: Int): ImmutableList<MediaItem> {
        val list = all.ifEmpty { if (page == 0) listOf(emptyItem()) else emptyList() }
        val size = if (pageSize <= 0) Int.MAX_VALUE else pageSize
        val from = (page.toLong() * size).coerceIn(0L, list.size.toLong()).toInt()
        val to = (from.toLong() + size).coerceIn(from.toLong(), list.size.toLong()).toInt()
        return ImmutableList.copyOf(list.subList(from, to))
    }

    /** Runs [block] off the binder call and always completes the future, with [fallback] on failure. */
    private fun <T> answer(fallback: () -> T, block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        scope.launch {
            try {
                result.set(block())
            } catch (e: kotlinx.coroutines.CancellationException) {
                result.set(fallback())
                throw e
            } catch (e: Throwable) {
                android.util.Log.w(TAG, "Android Auto request failed", e)
                result.set(fallback())
            }
        }
        return result
    }

    /** The songs under a browse node, in the order the car should queue them. */
    private fun songsUnder(parentId: String): List<Song> = when {
        parentId == NODE_SONGS -> songs
        parentId.startsWith(PREFIX_ALBUM) -> songs.filter { it.album == parentId.removePrefix(PREFIX_ALBUM) }
        parentId.startsWith(PREFIX_FOLDER) -> songs.filter { it.folder == parentId.removePrefix(PREFIX_FOLDER) }
        parentId.startsWith(PREFIX_SEARCH) -> VoiceSearch.find(songs, parentId.removePrefix(PREFIX_SEARCH))
        else -> emptyList()
    }

    private fun childrenOf(parentId: String): List<MediaItem> = when (parentId) {
        NODE_ROOT -> listOf(
            folderItem(NODE_SONGS, getString(R.string.tab_songs)),
            folderItem(NODE_ALBUMS, getString(R.string.tab_albums)),
            folderItem(NODE_FOLDERS, getString(R.string.tab_folders)),
        )
        NODE_ALBUMS -> songs.map { it.album }.distinct().sorted().map { folderItem(PREFIX_ALBUM + it, it) }
        NODE_FOLDERS -> songs.map { it.folder }.filter { it.isNotEmpty() }.distinct().sorted()
            .map { folderItem(PREFIX_FOLDER + it, it) }
        // Playable children carry "<parent>|<songId>" so a tap can queue the whole list.
        else -> songsUnder(parentId).map { song ->
            song.toMediaItem().buildUpon().setMediaId(parentId + SEP + song.id).build()
        }
    }

    private inner class Callback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(CMD_SHUFFLE)
                .add(CMD_REPEAT)
                .add(CMD_LIKE)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setCustomLayout(controlButtons(session.player))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                ACTION_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                ACTION_REPEAT -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                ACTION_LIKE -> {
                    val id = currentSongId(player) ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                    (application as MusicApp).prefs.toggleFavorite(id)
                    (session as? MediaLibrarySession)?.setCustomLayout(controlButtons(player))
                }
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        // Earphone button: 2 presses = next, 3 = previous (see HeadsetClicks).
        @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            if (session.isMediaNotificationController(controllerInfo)) return false
            if (controllerInfo.controllerVersion != MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION) return false
            if (!HeadsetClicks.enabled(this@PlaybackService).value) return false
            return clicks.onMediaButton(intent)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // MUST answer at once. For Android Auto (a legacy MediaBrowser) Media3 calls this from
            // the service's onGetRoot on the main thread and blocks that thread until the future is
            // done. A future finished later on the main thread (our scope) can then never finish:
            // the app freezes the moment the car opens it, which Play reports as "crashes at launch".
            // Start reading the library in the background; onGetChildren waits for it if needed.
            scope.launch { if (songs.isEmpty()) loadSongs() }
            return Futures.immediateFuture(LibraryResult.ofItem(folderItem(NODE_ROOT, getString(R.string.app_name)), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return answer({ LibraryResult.ofItemList(pageOf(emptyList(), page, pageSize), params) }) {
                if (songs.isEmpty()) loadSongs()
                val all = if (parentId == NODE_ROOT && songs.isEmpty()) emptyList() else childrenOf(parentId)
                LibraryResult.ofItemList(pageOf(all, page, pageSize), params)
            }
        }

        // The search box in Android Auto: say how many results there are, then hand them over.
        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            scope.launch {
                if (songs.isEmpty()) loadSongs()
                val count = runCatching { VoiceSearch.find(songs, query).size }.getOrDefault(0)
                session.notifySearchResultChanged(browser, query, count, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return answer({ LibraryResult.ofItemList(ImmutableList.of(), params) }) {
                if (songs.isEmpty()) loadSongs()
                val all = childrenOf(PREFIX_SEARCH + query)
                val from = (page.toLong() * pageSize).coerceIn(0L, all.size.toLong()).toInt()
                val to = (from.toLong() + pageSize).coerceIn(from.toLong(), all.size.toLong()).toInt()
                LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
            }
        }

        // Earbuds, the car or the quick-settings media card pressed play after Android closed the
        // app: hand back the last saved queue at the saved song and position.
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val saved = savedQueueForResumption(this@PlaybackService)
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException("No saved queue"))
            return Futures.immediateFuture(saved)
        }

        // Media items arriving from a controller have their playback URI stripped for security,
        // so the phone UI also puts it in requestMetadata and we restore it here.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val restored = mediaItems.map { item ->
                val uri = item.requestMetadata.mediaUri
                if (item.localConfiguration == null && uri != null) {
                    item.buildUpon().setUri(uri)
                        // HLS radio stations often have no .m3u8 in their address.
                        .apply { if (item.mediaId.startsWith(RADIO_HLS_PREFIX)) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }
                        .build()
                } else item
            }
                // An item with no address (the car's help item, a stale browse id) would crash the
                // player, so it is left out instead.
                .filter { it.localConfiguration != null }
                .toMutableList()
            val switcher = cast
            if (switcher == null || !switcher.isCasting) return Futures.immediateFuture(restored)
            // Casting: the TV needs Wi-Fi addresses instead of phone-only ones.
            return answer({ restored }) { switcher.adaptForCast(restored).toMutableList() }
        }

        // A tap on a song in Android Auto: queue the whole list it came from, starting at that song.
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val nothing = MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET)
            val single = mediaItems.singleOrNull()
            // The "open Ampli on your phone" help item: nothing to play.
            if (single?.mediaId == NODE_EMPTY) return Futures.immediateFuture(nothing)
            // "Hey Google, play Coldplay on Ampli": a single item that carries only a search query.
            val query = single?.requestMetadata?.searchQuery
            if (single != null && query != null && single.requestMetadata.mediaUri == null) {
                return answer({ nothing }) {
                    if (songs.isEmpty()) loadSongs()
                    val extras = single.requestMetadata.extras
                    val found = VoiceSearch.find(
                        songs, query,
                        artistHint = extras?.getString(android.provider.MediaStore.EXTRA_MEDIA_ARTIST),
                        albumHint = extras?.getString(android.provider.MediaStore.EXTRA_MEDIA_ALBUM),
                    ).let { if (query.isBlank()) it.shuffled() else it }
                    // Nothing matched: play everything shuffled rather than staying silent in the car.
                    val list = found.ifEmpty { songs.shuffled() }
                    MediaSession.MediaItemsWithStartPosition(
                        list.map { it.toMediaItem() }, if (list.isEmpty()) C.INDEX_UNSET else 0, if (list.isEmpty()) C.TIME_UNSET else 0L,
                    )
                }
            }
            val parent = single?.mediaId?.substringBeforeLast(SEP, missingDelimiterValue = "")
            if (single != null && !parent.isNullOrEmpty() && single.requestMetadata.mediaUri == null) {
                val songId = single.mediaId.substringAfterLast(SEP)
                // The service may have been restarted since the car loaded this list: reload first.
                return answer({ nothing }) {
                    if (songs.isEmpty()) loadSongs()
                    val list = songsUnder(parent)
                    val index = list.indexOfFirst { it.id == songId }
                    if (index >= 0) {
                        MediaSession.MediaItemsWithStartPosition(list.map { it.toMediaItem() }, index, 0L)
                    } else {
                        // The song is gone (deleted, or music access was taken away): play nothing.
                        nothing
                    }
                }
            }
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }
    }

    private companion object {
        const val ACTION_SHUFFLE = "ampli.SHUFFLE"
        const val ACTION_REPEAT = "ampli.REPEAT"
        val CMD_SHUFFLE = SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY)
        val CMD_REPEAT = SessionCommand(ACTION_REPEAT, Bundle.EMPTY)
        const val ACTION_LIKE = "ampli.LIKE"
        val CMD_LIKE = SessionCommand(ACTION_LIKE, Bundle.EMPTY)

        const val NODE_ROOT = "root"
        const val NODE_SONGS = "songs"
        const val NODE_ALBUMS = "albums"
        const val NODE_FOLDERS = "folders"
        const val PREFIX_ALBUM = "album:"
        const val PREFIX_FOLDER = "folder:"
        const val PREFIX_SEARCH = "search:"
        const val SEP = "|"
        const val NODE_EMPTY = "ampli.empty"
        const val TAG = "PlaybackService"
    }
}
