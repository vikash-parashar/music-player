package com.vikash.mp3player.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Shared between the UI and [PlaybackService]; the service pauses playback when it fires. */
object SleepTimer {
    private val _endsAtMillis = MutableStateFlow<Long?>(null)
    val endsAtMillis: StateFlow<Long?> = _endsAtMillis.asStateFlow()

    /** The length the user picked (15, 30...), so the matching chip can show as selected. */
    private val _minutes = MutableStateFlow<Int?>(null)
    val minutes: StateFlow<Int?> = _minutes.asStateFlow()

    fun start(minutes: Int) {
        com.vikash.mp3player.data.OwnerHooks.event("feature_sleep_timer")
        _minutes.value = minutes
        _endsAtMillis.value = System.currentTimeMillis() + minutes * 60_000L
    }

    /** "End of this song": pause when the current song finishes. */
    private val _stopAfterSong = MutableStateFlow(false)
    val stopAfterSong: StateFlow<Boolean> = _stopAfterSong.asStateFlow()

    fun setStopAfterSong(on: Boolean) {
        _stopAfterSong.value = on
    }

    /** Pro: the last [FADE_MS] of a timer fade the music out instead of cutting it. */
    const val FADE_MS = 30_000L

    fun fadeEnabled(context: android.content.Context): Boolean =
        context.getSharedPreferences("ampli_sleep", android.content.Context.MODE_PRIVATE).getBoolean("fade", true)

    fun setFadeEnabled(context: android.content.Context, on: Boolean) =
        context.getSharedPreferences("ampli_sleep", android.content.Context.MODE_PRIVATE).edit().putBoolean("fade", on).apply()

    fun cancel() {
        _endsAtMillis.value = null
        _stopAfterSong.value = false
    }
}
