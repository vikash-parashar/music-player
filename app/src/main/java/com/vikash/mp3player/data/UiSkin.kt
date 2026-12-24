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
    Bento("bento", R.string.skin_bento),
    // Mood looks (owner, 2026-12-24, Pro): original film-mood themes, no film names or art.
    // Desert Dusk: deep dusk brown, sand ink, spice orange; dunes and a low sun drawn behind.
    Dusk("dusk", R.string.skin_dusk),
    // Iron Emerald: steel plates with an emerald energy seam and a slow "time ring".
    Emerald("emerald", R.string.skin_emerald),
    // Collision Mode: two worlds meeting, soft gold lightning on the left, retro green signal on the right.
    Collision("collision", R.string.skin_collision),
    // Film-mood looks, round 2 (owner OK 2026-12-24), timed to big releases but with original art only.
    // Vintage Romance: sepia brown, dusty rose and old gold; film-reel edges and drifting petals.
    Romance("romance", R.string.skin_romance),
    // Siren Night: midnight navy with red and blue light taking turns, light rain over a skyline.
    Siren("siren", R.string.skin_siren),
    // Ancient Quest: carved stone brown, gold and teal; a carved border, map paths and rising dust.
    Quest("quest", R.string.skin_quest);

    /** Looks everyone can use without Pro. */
    val free: Boolean get() = this == Classic || this == Ampli || this == Neu || this == Studio

    /** True if the look has a light (day) form; night-only looks are always dark. */
    val hasDay: Boolean get() = this !in nightOnly

    companion object {
        /** What the app opens in until the user picks something else. */
        val Default = Ampli

        /** Looks that draw moving effects behind the screens (off in Battery Saver / no animations). */
        val animated = setOf(Dusk, Emerald, Collision, Romance, Siren, Quest)

        /**
         * Built but not offered yet. Collision Mode will be sold in the Cataclysm Plan, so it stays
         * out of the pickers until that plan ships (Pro buyers should not get it and then lose it).
         */
        val hidden = setOf(Collision)

        /**
         * Looks that only come in a dark form. The App style picker lists them under Night only, and
         * the app runs in night mode while one is on, so the Day/Night switch and the look agree.
         */
        val nightOnly = setOf(Midnight, Arcade, Dusk, Emerald, Collision, Romance, Siren, Quest)

        /** Looks shown in the pickers. */
        val offered: List<UiSkin> get() = entries.filter { it !in hidden }

        fun from(id: String?): UiSkin = entries.firstOrNull { it.id == id && it !in hidden } ?: Classic
    }
}
