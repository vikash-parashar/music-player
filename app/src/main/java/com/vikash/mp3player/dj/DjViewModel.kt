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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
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

    /** Recording time in seconds while REC is on, null when off. */
    private val _rec = MutableStateFlow<Int?>(null)
    val recSeconds: StateFlow<Int?> = _rec.asStateFlow()

    /** The last saved mix, until the user closes the banner. */
    private val _saved = MutableStateFlow<MixRecorder.Saved?>(null)
    val saved: StateFlow<MixRecorder.Saved?> = _saved.asStateFlow()

    /** One-shot notes for the screen (SYNC could not match, recording failed…). */
    private val _note = MutableStateFlow<Note?>(null)
    val note: StateFlow<Note?> = _note.asStateFlow()

    enum class Note { NoBpm, TooFar, RecFailed, LoadBoth }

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
        viewModelScope.launch { syncLoop() }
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

    /**
     * PLAY A + B: both decks play together right now, so the mix is heard live (nothing is
     * recorded). The crossfader moves to the middle if it sat at one end, where one deck would be
     * silent, and B follows A's beat when the tempos are close. Tapped again it stops both.
     * Returns the first empty deck, so the screen can open the song picker for it.
     */
    fun playBoth(): DjDeck? {
        if (a.state.value.playing && b.state.value.playing) { a.pause(); b.pause(); return null }
        val empty = listOf(a, b).firstOrNull { it.state.value.song == null }
        if (empty != null) { _note.value = Note.LoadBoth; return empty }
        takeFocus()
        fadeJob?.cancel()
        if (_xf.value < 0.15f || _xf.value > 0.85f) setCrossfader(0.5f)
        if (!a.state.value.sync && !b.state.value.sync && a.state.value.bpm > 0f && b.state.value.bpm > 0f && tempoFor(b, a) != null) {
            b.setSync(true)
        }
        a.play(); b.play()
        return null
    }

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

    // ------------------------------------------------------------------ SYNC

    /** The deck [deck] follows: the other of A/B; Deck C follows the side the crossfader is on. */
    private fun masterOf(deck: DjDeck): DjDeck = when (deck) {
        a -> b
        b -> a
        else -> if (_xf.value < 0.5f) a else b
    }

    /** SYNC button: match this deck's tempo to the other deck and keep the beats in line. */
    fun toggleSync(deck: DjDeck) {
        if (deck.state.value.sync) { deck.setSync(false); return }
        val m = masterOf(deck)
        if (deck.state.value.bpm <= 0f || m.state.value.bpm <= 0f) { _note.value = Note.NoBpm; return }
        if (tempoFor(deck, m) == null) { _note.value = Note.TooFar; return }
        // Two decks following each other would chase forever: the other one becomes the leader.
        if (m.state.value.sync) m.setSync(false)
        deck.setSync(true)
        follow(deck, m)
    }

    fun clearNote() { _note.value = null }

    /**
     * Tempo (percent) that brings [deck] to [m]'s speed, and the beat ratio used (1, 2 or ½ for
     * songs at double or half time), or null when it needs more than ±10 %.
     */
    private fun tempoFor(deck: DjDeck, m: DjDeck): Pair<Float, Float>? {
        val own = deck.state.value.bpm
        val target = m.state.value.bpm * (1 + m.state.value.tempo / 100f)
        return listOf(1f, 2f, 0.5f)
            .map { ratio -> ((target * ratio / own - 1f) * 100f) to ratio }
            .filter { abs(it.first) <= DjDeck.MAX_TEMPO }
            .minByOrNull { abs(it.first) }
    }

    /** One step of SYNC: tempo, then a small speed bend that slides the beats onto the leader's. */
    private fun follow(deck: DjDeck, m: DjDeck) {
        val (tempo, ratio) = tempoFor(deck, m) ?: return
        if (abs(deck.state.value.tempo - tempo) > 0.01f) deck.applyTempo((tempo * 100).roundToInt() / 100f)
        val wd = deck.waveform; val wm = m.waveform
        if (wd == null || wm == null || !deck.state.value.playing || !m.state.value.playing) { deck.bend = 0f; return }
        val beatM = 60_000f / wm.bpm
        val beatD = 60_000f / wd.bpm
        val fm = frac((m.positionMs - wm.firstBeatMs) / beatM)
        val fd = frac((deck.positionMs - wd.firstBeatMs) / beatD)
        // Where this deck should be within its beat; at half time it can line up on either half.
        val want = if (ratio >= 1f) frac(fm * ratio) else listOf(frac(fm * ratio), frac(fm * ratio + 0.5f)).minBy { abs(wrap(it - fd)) }
        val diffMs = wrap(want - fd) * beatD / deck.speed
        // Close the gap over ~3 s with at most 4 % extra speed; ignore the last few ms.
        deck.bend = if (abs(diffMs) < 6f) 0f else (diffMs / 30f).coerceIn(-4f, 4f)
    }

    private fun frac(x: Float) = x - floor(x)
    private fun wrap(x: Float): Float = x - floor(x + 0.5f)

    private suspend fun syncLoop() {
        while (true) {
            delay(300)
            for (d in decks) if (d.state.value.sync) {
                if (d.state.value.song == null) d.setSync(false) else follow(d, masterOf(d))
            }
        }
    }

    // ------------------------------------------------------------------ REC

    fun toggleRec() {
        if (MixRecorder.active) { MixRecorder.stop(); return }
        _saved.value = null
        val started = MixRecorder.start(getApplication(), decks) { saved ->
            _rec.value = null
            if (saved != null) _saved.value = saved else _note.value = Note.RecFailed
        }
        if (!started) return
        _rec.value = 0
        viewModelScope.launch {
            while (MixRecorder.active) {
                _rec.value = (MixRecorder.elapsedMs / 1000).toInt()
                delay(250)
            }
        }
    }

    fun closeSaved() { _saved.value = null }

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
            // Beat-match the incoming song for the fade when the two tempos are close enough.
            val wasSync = other.state.value.sync
            if (!wasSync && other.state.value.bpm > 0f && live.state.value.bpm > 0f && tempoFor(other, live) != null) {
                if (live.state.value.sync) live.setSync(false)
                other.setSync(true)
            }
            mixTo(other === b)
            // After the fade, give the deck that just finished a fresh song for the next round.
            viewModelScope.launch {
                delay(_mixSec.value * 1000L + 400)
                if (!wasSync) other.setSync(false)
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
        // Leaving DJ Mode while recording keeps the mix: the recorder thread finishes and saves it.
        if (MixRecorder.active) MixRecorder.stop()
        decks.forEach { it.release() }
        val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (val f = focus) {
            // Listener first: on Android 7 the focus is always a listener, so AudioFocusRequest is never touched.
            is AudioManager.OnAudioFocusChangeListener -> @Suppress("DEPRECATION") am.abandonAudioFocus(f)
            else -> if (Build.VERSION.SDK_INT >= 26 && f is AudioFocusRequest) am.abandonAudioFocusRequest(f)
        }
    }
}
