package com.vikash.mp3player.data

/**
 * The picture at the top of Now Playing. Ampli Tape (the default) is free (one plan, Dec 2026:
 * Record, Aura and Polaroid moved to Pro); the rest need Pro (free users get a short preview). Round 3 line-up, owner approved
 * 2026-12-24: Click wheel, Jukebox, Car, Reel-to-reel, Neon rings and Old radio were removed, and a
 * saved pick of one of them falls back to Ampli Tape.
 */
enum class PlayerStyle(val id: String, val pro: Boolean) {
    Tape("tape", false),
    Record("record", true),
    Aura("aura", true),
    Polaroid("polaroid", true),
    Sleeve("sleeve", true),
    Chrome("chrome", true),
    Orbit("orbit", true),
    HiFi("hifi", true),
    Water("water", true),
    Prism("prism", true),
    Cassette("cassette", true),
    Boombox("boombox", true),
    Lyrics("lyrics", true);

    companion object {
        fun from(id: String?): PlayerStyle = entries.firstOrNull { it.id == id } ?: Tape
    }
}
