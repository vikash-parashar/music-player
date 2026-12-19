package com.vikash.mp3player.data

import androidx.annotation.StringRes
import com.vikash.mp3player.R

/**
 * The whole-app look. Classic is the free look everyone has today; the rest come with Pro (free
 * users can try one for [com.vikash.mp3player.ui.skin.SkinTrial.SECONDS] seconds).
 */
enum class UiSkin(val id: String, @StringRes val labelRes: Int) {
    Classic("classic", R.string.skin_classic),
    // Ampli (owner approved 2026-12-19): calm off-white by day with one rose accent, deep plum by
    // night with a rose glow. The default for everyone.
    Ampli("ampli", R.string.skin_ampli),
    // Studio: Studio White by day, Soft Lilac by night. A free option (default 18-20 Dec 2026 only).
    Studio("studio", R.string.skin_studio),
    // Neumorphism, the classic Ampli background: the default for everyone (owner, 2026-11-02; back as default 2026-12-20).
    Neu("neu", R.string.skin_neu),
    // Tactile themes (2026-11-02): paper cards, buttons rising out of them with a red/green ring.
    Paper("paper", R.string.skin_paper),
    Clay("clay", R.string.skin_clay),
    Midnight("midnight", R.string.skin_midnight),
    HiFi("hifi", R.string.skin_hifi),
    Glass("glass", R.string.skin_glass),
    Keys("keys", R.string.skin_keys),
    // Playful button themes (owner's picks, 2026-11-02).
    Jelly("jelly", R.string.skin_jelly),
    Sticker("sticker", R.string.skin_sticker),
    Bubble("bubble", R.string.skin_bubble),
    Arcade("arcade", R.string.skin_arcade),
    Minimal("minimal", R.string.skin_minimal),
    Brutal("brutal", R.string.skin_brutal),
    Bento("bento", R.string.skin_bento);

    /** Looks everyone can use without Pro. */
    val free: Boolean get() = this == Classic || this == Ampli || this == Neu || this == Studio

    companion object {
        /** What the app opens in until the user picks something else. */
        val Default = Ampli

        fun from(id: String?): UiSkin = entries.firstOrNull { it.id == id } ?: Classic
    }
}
