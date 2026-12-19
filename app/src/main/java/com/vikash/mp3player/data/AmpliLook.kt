package com.vikash.mp3player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Ampli look's Now Playing background (owner, 2026-12-19): Rose Pink for every song (default),
 * or the song's own cover colour pulled toward rose so it never turns loud orange or brown.
 */
object AmpliLook {
    enum class Backdrop(val id: String) { Rose("rose"), Song("song") }

    private const val PREFS = "ampli_look"
    private val _backdrop = MutableStateFlow(Backdrop.Rose)
    val backdrop: StateFlow<Backdrop> = _backdrop.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("backdrop", null)
        _backdrop.value = Backdrop.entries.firstOrNull { it.id == id } ?: Backdrop.Rose
    }

    fun setBackdrop(context: Context, b: Backdrop) {
        _backdrop.value = b
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("backdrop", b.id).apply()
    }
}
