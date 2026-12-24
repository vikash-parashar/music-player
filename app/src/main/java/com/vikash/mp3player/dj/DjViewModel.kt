package com.vikash.mp3player.dj

import android.app.Application
import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.data.Song
import com.vikash.mp3player.data.UserPlaylist
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** DJ Mode: up to three decks, a crossfader and auto mix. Lives across screen rotation. */
class DjViewModel(app: Application) : AndroidViewModel(app) {

    private val music = app as MusicApp
    val a = DjDeck(app, 'A')
    val b = DjDeck(app, 'B')
    val c = DjDeck(app, 'C')
    val decks get() = listOf(a, b, c)

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()
    val playlists: StateFlow<List<UserPlaylist>> = music.playlists.playlists
    val favorites: StateFlow<List<String>> = music.prefs.favorites

    /** 0 = only A, 1 = only B. */
    private val _xf = MutableStateFlow(0f)
    val crossfader: StateFlow<Float> = _xf.asStateFlow()

    private val _deckC = MutableStateFlow(false)
    val deckCOn: StateFlow<Boolean> = _deckC.asStateFlow()

    private val _auto = MutableStateFlow(false)
    val autoMix: StateFlow<Boolean> = _auto.asStateFlow()

    /** Length of a MIX button / auto mix fade, seconds. */
    private val _mixSec = MutableStateFlow(8)
    val mixSeconds: StateFlow<Int> = _mixSec.asStateFlow()

    private var fadeJob: Job? = null
    private var focus: Any? = null

    init {
        setCrossfader(0f)
        viewModelScope.launch {
            val vault = com.vikash.mp3player.data.Vault.ids.value
            _songs.value = runCatching { music.localMusic.loadSongs() }.getOrDefault(emptyList())
                .filter { !it.isOnline && it.id !in vault }
                .sortedBy { it.title.lowercase() }
        }
        viewModelScope.launch { autoLoop() }
    }

    fun load(deck: DjDeck, song: Song) {
        takeFocus()
        deck.load(song, null)
        viewModelScope.launch {
            val w = Waveform.of(getApplication(), song.id, song.uri)
            if (deck.state.value.song?.id == song.id) deck.setWaveform(w)
        }
        if (deck === c) _deckC.value = true
    }

    fun togglePlay(deck: DjDeck) { takeFocus(); deck.togglePlay() }

    fun setCrossfader(v: Float) {
        val x = v.coerceIn(0f, 1f)
        _xf.value = x
        a.xfGain = cos(x * PI / 2).toFloat()
        b.xfGain = sin(x * PI / 2).toFloat()
    }

    fun setDeckC(on: Boolean) {
        _deckC.value = on
        if (!on) c.pause()
    }

    fun setAutoMix(on: Boolean) { _auto.value = on }
    fun setMixSeconds(s: Int) { _mixSec.value = s.coerceIn(2, 16) }

    /** Slide the crossfader to [toB] over the mix time, starting the incoming deck if needed. */
    fun mixTo(toB: Boolean) {
        val incoming = if (toB) b else a
        if (incoming.state.value.song == null) return
        takeFocus()
        incoming.play()
        val from = _xf.value
        val to = if (toB) 1f else 0f
        val ms = _mixSec.value * 1000L
        fadeJob?.cancel()
        fadeJob = viewModelScope.launch {
            val start = System.currentTimeMillis()
            while (isActive) {
                val p = ((System.currentTimeMillis() - start).toFloat() / ms).coerceIn(0f, 1f)
                setCrossfader(from + (to - from) * p)
                if (p >= 1f) break
                delay(16)
            }
            (if (toB) a else b).pause()
        }
    }

    val mixing: Boolean get() = fadeJob?.isActive == true

    /** Auto mix: when the live deck nears its end, the other deck takes over (loading a song if empty). */
    private suspend fun autoLoop() {
        while (true) {
            delay(250)
            if (!_auto.value || mixing) continue
            val live = when {
                _xf.value < 0.5f && a.state.value.playing -> a
                _xf.value >= 0.5f && b.state.value.playing -> b
                else -> null
            } ?: continue
            val left = live.durationMs - live.positionMs
            val lead = _mixSec.value * 1000L + 500
            if (live.durationMs <= 0 || left > lead) continue
            val other = if (live === a) b else a
            val pool = _songs.value
            if (other.state.value.song == null || other.state.value.song?.id == live.state.value.song?.id) {
                val next = pool.filter { it.id != live.state.value.song?.id }.randomOrNull() ?: continue
                load(other, next)
                delay(300)
            } else {
                other.player.seekTo(0)
            }
            mixTo(other === b)
            // After the fade, give the deck that just finished a fresh song for the next round.
            viewModelScope.launch {
                delay(_mixSec.value * 1000L + 400)
                val again = pool.filter { it.id != other.state.value.song?.id }.randomOrNull()
                if (_auto.value && again != null && !live.state.value.playing) load(live, again)
            }
        }
    }

    /** Pauses the main player (it gives way on lost focus) so the decks are the only sound. */
    private fun takeFocus() {
        if (focus != null) return
        val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        focus = if (Build.VERSION.SDK_INT >= 26) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener { }
                .build()
            am.requestAudioFocus(req)
            req
        } else {
            val l = AudioManager.OnAudioFocusChangeListener { }
            @Suppress("DEPRECATION") am.requestAudioFocus(l, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            l
        }
    }

    override fun onCleared() {
        decks.forEach { it.release() }
        val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (val f = focus) {
            // Listener first: on Android 7 the focus is always a listener, so AudioFocusRequest is never touched.
            is AudioManager.OnAudioFocusChangeListener -> @Suppress("DEPRECATION") am.abandonAudioFocus(f)
            else -> if (Build.VERSION.SDK_INT >= 26 && f is AudioFocusRequest) am.abandonAudioFocusRequest(f)
        }
    }
}
