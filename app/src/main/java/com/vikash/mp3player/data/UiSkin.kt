package com.vikash.mp3player.data

import androidx.annotation.StringRes
import com.vikash.mp3player.R

/**
 * The whole-app look. Classic is the free look everyone has today; the rest come with Pro (free
 * users can try one for [com.vikash.mp3player.ui.skin.SkinTrial.SECONDS] seconds).
 */
enum class UiSkin(val id: String, @StringRes val labelRes: Int) {
    Classic("classic", R.string.skin_classic),
    // Studio (owner's pick, 2026-12-19): Studio White by day, Soft Lilac by night. The default look.
    Studio("studio", R.string.skin_studio),
    // Neumorphism: the default look for everyone, free users included (owner, 2026-11-02).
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
    val free: Boolean get() = this == Classic || this == Neu || this == Studio

    companion object {
        /** What the app opens in until the user picks something else. */
        val Default = Studio

        fun from(id: String?): UiSkin = entries.firstOrNull { it.id == id } ?: Classic
    }
}
