package com.vikash.mp3player.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.INTERNAL_STORAGE
import com.vikash.mp3player.data.Backup
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.playback.EqualizerController
import com.vikash.mp3player.playback.PlayerConnection
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryState(
    val loading: Boolean = false,
    val songs: List<Song> = emptyList(),
)

/** A-B repeat: loop the part of the song between [aMs] and [bMs]. */
data class AbLoop(val aMs: Long? = null, val bMs: Long? = null, val songId: String? = null) {
    val active get() = aMs != null && bMs != null
}

data class OnlineState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<Song> = emptyList(),
    val error: String? = null,
    val configured: Boolean = true,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val musicApp = app as MusicApp
    val player = PlayerConnection(app).also { it.connect() }
    val billing = musicApp.billing
    val prefs = musicApp.prefs
    /** Every song on the phone, before hidden folders are taken out. */
    private val _library = MutableStateFlow(LibraryState())
    val library: StateFlow<LibraryState> = combine(_library, prefs.hiddenFolders, com.vikash.mp3player.data.Vault.ids) { lib, hidden, vault ->
        if (hidden.isEmpty() && vault.isEmpty()) lib
        else lib.copy(songs = lib.songs.filterNot { it.id in vault || it.folder.ifBlank { INTERNAL_STORAGE } in hidden })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LibraryState())

    /** Songs in the Private Vault (Pro); shown only behind its PIN. */
    val vaultSongs: StateFlow<List<Song>> = combine(_library, com.vikash.mp3player.data.Vault.ids) { lib, vault ->
        if (vault.isEmpty()) emptyList() else lib.songs.filter { it.id in vault }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** All folders with their song counts, hidden ones included, for Settings. */
    val folders: StateFlow<List<Pair<String, Int>>> = _library.map { lib ->
        lib.songs.groupingBy { it.folder.ifBlank { INTERNAL_STORAGE } }.eachCount().toList().sortedBy { it.first.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _online = MutableStateFlow(OnlineState(configured = musicApp.jamendo.isConfigured))
    val online: StateFlow<OnlineState> = _online.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    /** A translated app string, for snackbar messages. */
    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    /** A translated "N songs"-style string. */
    private fun plural(id: Int, count: Int, vararg args: Any): String =
        getApplication<Application>().resources.getQuantityString(id, count, count, *args)

    /** Heart a song: adds it to (or removes it from) the "My Favorites" playlist. */
    fun toggleFavorite(id: String, title: String) {
        val added = prefs.toggleFavorite(id)
        _messages.tryEmit(if (added) str(R.string.msg_added_to_favorites, title) else str(R.string.msg_removed_from_favorites))
    }


    /** Hearts several songs at once (multi-select). Songs already liked stay as they are. */
    fun addFavorites(songs: List<Song>) {
        val new = songs.filterNot { prefs.isFavorite(it.id) }
        new.asReversed().forEach { prefs.toggleFavorite(it.id) }
        _messages.tryEmit(if (new.isEmpty()) str(R.string.msg_already_in_favorites) else plural(R.plurals.msg_added_songs_to_favorites, new.size))
    }

    // ------------------------------------------------------------------ your playlists

    val playlists = musicApp.playlists.playlists

    fun createPlaylist(name: String, songs: List<Song>) {
        musicApp.playlists.create(name, songs.map { it.id })
        _messages.tryEmit(if (songs.isEmpty()) str(R.string.msg_playlist_created) else plural(R.plurals.msg_playlist_created_with_songs, songs.size))
    }

    fun addToPlaylist(id: String, songs: List<Song>) {
        val name = playlists.value.firstOrNull { it.id == id }?.name ?: return
        val added = musicApp.playlists.add(id, songs.map { it.id })
        _messages.tryEmit(
            when (added) {
                0 -> str(R.string.msg_already_in_playlist, name)
                1 -> str(R.string.msg_added_to_playlist, name)
                else -> plural(R.plurals.msg_added_songs_to_playlist, added, name)
            }
        )
    }

    fun removeFromPlaylist(id: String, song: Song) {
        musicApp.playlists.remove(id, song.id)
        _messages.tryEmit(str(R.string.msg_removed_song, song.title))
    }

    /**
     * Imports several .m3u/.m3u8 files as playlists (the Switching screen). Calls [onDone] on the
     * main thread with how many playlists were made; files that match no songs are skipped.
     */
    fun importM3uPlaylists(uris: List<android.net.Uri>, onDone: (Int) -> Unit) {
        val app = getApplication<Application>()
        val songs = _library.value.songs
        viewModelScope.launch {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                uris.mapNotNull { uri -> com.vikash.mp3player.data.M3u.import(app, uri, songs)?.takeIf { it.second.isNotEmpty() } }
            }
            found.forEach { (name, list) -> musicApp.playlists.create(name, list.map { it.id }) }
            onDone(found.size)
        }
    }

    /** Playlist import: the wishlist of songs not on the phone yet, and "seen the Home card". */
    val importStore = com.vikash.mp3player.data.ImportStore(app)

    /** Makes one imported playlist and returns its id (the wishlist points at it). */
    fun createImportedPlaylist(name: String, songIds: List<String>): String = musicApp.playlists.create(name, songIds)

    fun renamePlaylist(id: String, name: String) = musicApp.playlists.rename(id, name)

    fun deletePlaylist(id: String) {
        musicApp.playlists.delete(id)
        _messages.tryEmit(str(R.string.msg_playlist_deleted))
    }

    /** Several songs at once, in list order (multi-select). */
    fun addAllToQueue(songs: List<Song>) {
        songs.forEach { player.addToQueue(it) }
        _messages.tryEmit(plural(R.plurals.msg_added_songs_to_queue, songs.size))
    }

    private var searchJob: Job? = null

    val stats = musicApp.playStats.data

    init {
        // Wishlist songs from an imported playlist join it as soon as they show up on the phone.
        viewModelScope.launch {
            library.map { it.songs }.distinctUntilChanged().collect { songs ->
                if (songs.isEmpty()) return@collect
                val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    runCatching { importStore.resolve(songs, musicApp.playlists) }.getOrDefault(0)
                }
                if (added > 0) _messages.tryEmit(str(R.string.import_wish_added, added))
            }
        }
    }

    init {
        // Keep the music going: song radio from the last song when a queue runs out.
        player.radioSource = radio@{ seedId, exclude ->
            if (!prefs.keepGoing.value) return@radio emptyList()
            val all = library.value.songs
            val seed = all.firstOrNull { it.id == seedId } ?: return@radio emptyList()
            com.vikash.mp3player.data.MixEngine.radio(seed, all, stats.value, exclude)
        }
    }

    /** "Start radio" from a song: the song, then similar songs, as its own queue. */
    fun startRadio(song: Song) {
        val all = library.value.songs
        val rest = com.vikash.mp3player.data.MixEngine.radio(song, all, stats.value, setOf(song.id), 40)
        player.startRadio(listOf(song) + rest, str(R.string.radio_queue_name, song.title))
    }

    /** Pro: Smart shuffle mixes suggested songs into the current queue. */
    fun setSmartShuffle(on: Boolean) {
        player.setSmartShuffle(on) { ids ->
            val all = library.value.songs
            val byId = all.associateBy { it.id }
            com.vikash.mp3player.data.MixEngine.recommendFor(ids.mapNotNull { byId[it] }, all, stats.value, 15)
        }
    }

    fun clearStats() {
        musicApp.playStats.clear()
        _messages.tryEmit(str(R.string.msg_history_cleared))
    }

    private val _abLoop = MutableStateFlow(AbLoop())
    val abLoop: StateFlow<AbLoop> = _abLoop.asStateFlow()
    private var abJob: Job? = null

    /** First tap marks A, second marks B and starts looping, third turns it off. */
    fun cycleAbRepeat() {
        val pos = player.positionMs()
        val songId = player.state.value.current?.mediaId
        val loop = _abLoop.value.let { if (it.songId != songId) AbLoop() else it }
        when {
            loop.aMs == null -> {
                _abLoop.value = AbLoop(aMs = pos, songId = songId)
                _messages.tryEmit(str(R.string.msg_ab_a_set))
            }
            loop.bMs == null -> {
                if (pos <= loop.aMs + 500) {
                    _messages.tryEmit(str(R.string.msg_ab_b_after_a))
                    return
                }
                _abLoop.value = loop.copy(bMs = pos)
                startAbLoop()
            }
            else -> clearAbRepeat()
        }
    }

    private fun clearAbRepeat() {
        abJob?.cancel()
        abJob = null
        _abLoop.value = AbLoop()
    }

    private fun startAbLoop() {
        abJob?.cancel()
        val songId = _abLoop.value.songId
        abJob = viewModelScope.launch {
            while (true) {
                val loop = _abLoop.value
                val a = loop.aMs ?: break
                val b = loop.bMs ?: break
                // A different song started: the loop belonged to the old one.
                if (player.state.value.current?.mediaId != songId) { clearAbRepeat(); break }
                if (player.positionMs() >= b) player.seekTo(a)
                delay(50)
            }
        }
    }

    private val _videos = MutableStateFlow(VideoState())
    val videos: StateFlow<VideoState> = _videos.asStateFlow()

    fun loadVideos() {
        viewModelScope.launch {
            _videos.update { it.copy(loading = true) }
            val list = runCatching { musicApp.localVideos.loadVideos() }.getOrDefault(emptyList())
            _videos.value = VideoState(loading = false, videos = list)
        }
    }

    /** Set when MediaStore reports a change; returning to the app rescans only then. */
    @Volatile private var libraryDirty = true
    private val mediaObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { libraryDirty = true }
    }.also {
        runCatching { app.contentResolver.registerContentObserver(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, it) }
    }

    // Only the newest scan may publish its list, so an older, slower scan can't bring back a deleted song.
    private var loadJob: kotlinx.coroutines.Job? = null

    fun loadLibrary() {
        libraryDirty = false
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (_library.value.songs.isEmpty()) _library.update { it.copy(loading = true) }
            val songs = try {
                musicApp.localMusic.loadSongs()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            // Same list as before: keep the old one so the big lists don't re-sort and redraw.
            if (songs != _library.value.songs || _library.value.loading) _library.value = LibraryState(loading = false, songs = songs)
        }
    }

    private val _scanning = MutableStateFlow(false)
    /** True while "Scan your local songs" (Home) is running. */
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    /**
     * Home's "Scan your local songs": finds audio files Android hasn't indexed yet (a song just
     * downloaded or copied), has them indexed, reloads the library and says how many are new.
     */
    fun scanDeviceForSongs() {
        if (_scanning.value) return
        _scanning.value = true
        viewModelScope.launch {
            try {
                val before = _library.value.songs.mapTo(HashSet()) { it.id }
                runCatching { com.vikash.mp3player.data.DeviceSongScanner.scan(getApplication()) }
                libraryDirty = false
                loadJob?.cancel()
                val songs = runCatching { musicApp.localMusic.loadSongs() }.getOrNull()
                if (songs != null) {
                    if (songs != _library.value.songs || _library.value.loading) _library.value = LibraryState(loading = false, songs = songs)
                    val added = songs.count { it.id !in before }
                    _messages.tryEmit(if (added > 0) str(R.string.home_scan_found, added) else str(R.string.home_scan_none))
                }
            } finally {
                _scanning.value = false
            }
        }
    }

    /** On resume: rescan only if songs were added, changed or removed since the last scan. */
    fun loadLibraryIfChanged() {
        if (libraryDirty) loadLibrary()
    }

    /** Debounced, so typing doesn't fire a request per keystroke. Blank shows popular tracks. */
    fun searchOnline(query: String, debounce: Boolean = true) {
        _online.update { it.copy(query = query) }
        if (!musicApp.jamendo.isConfigured) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounce) delay(400)
            _online.update { it.copy(loading = true, error = null) }
            runCatching { musicApp.jamendo.search(query) }
                .onSuccess { songs -> _online.update { it.copy(loading = false, results = songs) } }
                .onFailure { e -> _online.update { it.copy(loading = false, error = e.message ?: str(R.string.online_search_failed)) } }
        }
    }

    fun download(song: Song, folder: String = com.vikash.mp3player.data.SongDownloader.DEFAULT_FOLDER) {
        runCatching { musicApp.downloader.download(song, folder) }
            .onSuccess { _messages.tryEmit(str(R.string.msg_downloading, song.title)) }
            .onFailure { _messages.tryEmit(it.message ?: str(R.string.msg_download_failed)) }
    }

    fun exportBackup(target: android.net.Uri) {
        viewModelScope.launch {
            runCatching {
                Backup.export(
                    getApplication(), target, _library.value.songs, stats.value, prefs.favorites.value,
                    musicApp.playlists.playlists.value,
                )
            }
                .onSuccess { _messages.tryEmit(str(R.string.msg_backup_saved)) }
                .onFailure { _messages.tryEmit(it.message ?: str(R.string.msg_backup_failed)) }
        }
    }

    fun restoreBackup(source: android.net.Uri) {
        viewModelScope.launch {
            runCatching { Backup.restore(getApplication(), source, _library.value.songs) }
                .onSuccess { restored ->
                    musicApp.playStats.replaceAll(restored.stats)
                    prefs.reloadAfterRestore(restored.favorites)
                    // Keep playlists made on this phone; add the ones from the backup that aren't here yet.
                    val here = musicApp.playlists.playlists.value
                    val names = here.map { it.name.lowercase() }.toSet()
                    musicApp.playlists.replaceAll(here + restored.playlists.filterNot { it.name.lowercase() in names })
                    EqualizerController.reload()
                    com.vikash.mp3player.playback.FadeSetting.reload(getApplication())
                    com.vikash.mp3player.playback.EvenVolume.reload(getApplication())
                    _messages.tryEmit(
                        str(R.string.msg_restored, restored.favorites.size, restored.playlists.size)
                    )
                }
                .onFailure { _messages.tryEmit(it.message ?: str(R.string.msg_restore_failed)) }
        }
    }

    fun notify(message: String) {
        _messages.tryEmit(message)
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver) }
        player.release()
    }
}
