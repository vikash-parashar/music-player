package com.vikash.mp3player.data

import androidx.annotation.StringRes
import com.vikash.mp3player.R

/** How the bottom bar is drawn (owner's picks, 2026-12-19). */
enum class NavStyle(val id: String, @StringRes val labelRes: Int, val pro: Boolean = true) {
    /** N4: flat bar, Audio as a big round key in the middle. */
    Center("center", R.string.navstyle_center, pro = false),
    /** N9: the mini player and the tabs share one floating dock. */
    Dock("dock", R.string.navstyle_dock),
    /** N5: five soft square tiles, the open one filled. */
    Tiles("tiles", R.string.navstyle_tiles);
    // N11 Classic Cassette was removed by the owner (2026-12-24); a saved "cassette" falls back to Center.

    companion object {
        fun from(id: String?): NavStyle = entries.firstOrNull { it.id == id } ?: Center
    }
}
