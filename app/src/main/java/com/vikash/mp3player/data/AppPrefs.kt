package com.vikash.mp3player.data

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.StringRes
import com.vikash.mp3player.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the Songs list (and folder, album, artist lists) are ordered. */
enum class SongSort(@StringRes val labelRes: Int) {
    Title(R.string.sort_title), Artist(R.string.sort_artist), Recent(R.string.sort_recent), Longest(R.string.sort_longest);

    fun apply(songs: List<com.vikash.mp3player.data.Song>): List<com.vikash.mp3player.data.Song> = when (this) {
        Title -> songs.sortedBy { it.title.lowercase() }
        Artist -> songs.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
        Recent -> songs.sortedByDescending { it.dateAddedSec }
        Longest -> songs.sortedByDescending { it.durationMs }
    }
}

enum class ThemeMode(@StringRes val labelRes: Int) {
    System(R.string.settings_theme_auto), Light(R.string.settings_theme_day), Dark(R.string.settings_theme_night)
}

/** Small settings + the "My Favorites" playlist, kept in SharedPreferences. */
class AppPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("ampli_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.System)
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        // Day was picked while a night-only look is on: that look has no day form, so go back to
        // the default look, which has one. Otherwise the switch would say Day and the app stay dark.
        if (mode == ThemeMode.Light && !uiSkin.value.hasDay) setUiSkin(UiSkin.Default)
    }

    /** A look picked from the Day or the Night list of the App style picker: both change together. */
    fun pickLook(skin: UiSkin, night: Boolean) {
        setUiSkin(skin)
        setThemeMode(if (night || !skin.hasDay) ThemeMode.Dark else ThemeMode.Light)
    }

    /** Name of the chosen SeekStyle for the Now Playing progress bar. */
    private val _seekStyle = MutableStateFlow(prefs.getString(KEY_SEEK_STYLE, null) ?: "Classic")
    val seekStyle: StateFlow<String> = _seekStyle.asStateFlow()

    fun setSeekStyle(name: String) {
        _seekStyle.value = name
        prefs.edit().putString(KEY_SEEK_STYLE, name).apply()
    }

    /** Look of the song menu buttons: "Raised" (soft raised circles) or "Pills" (compact chips). */
    private val _menuStyle = MutableStateFlow(prefs.getString(KEY_MENU_STYLE, null) ?: "Raised")
    val menuStyle: StateFlow<String> = _menuStyle.asStateFlow()

    fun setMenuStyle(name: String) {
        _menuStyle.value = name
        prefs.edit().putString(KEY_MENU_STYLE, name).apply()
    }

    /** Song ids, most recently liked first. */
    private val _favorites = MutableStateFlow(
        prefs.getString(KEY_FAVORITES, "").orEmpty().split('\n').filter { it.isNotBlank() }
    )
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun isFavorite(id: String) = id in _favorites.value

    /** Returns true when the song is now a favorite. */
    fun toggleFavorite(id: String): Boolean {
        val now = _favorites.value
        val added = id !in now
        val next = if (added) listOf(id) + now else now - id
        _favorites.value = next
        prefs.edit().putString(KEY_FAVORITES, next.joinToString("\n")).apply()
        return added
    }

    private val _songSort = MutableStateFlow(readSort())
    val songSort: StateFlow<SongSort> = _songSort.asStateFlow()

    fun setSongSort(sort: SongSort) {
        _songSort.value = sort
        prefs.edit().putString(KEY_SORT, sort.name).apply()
    }

    /** Folders the user hid from the Library (WhatsApp audio, call recordings...). */
    private val _hiddenFolders = MutableStateFlow(readHidden())
    val hiddenFolders: StateFlow<Set<String>> = _hiddenFolders.asStateFlow()

    fun setFolderHidden(folder: String, hidden: Boolean) {
        val next = if (hidden) _hiddenFolders.value + folder else _hiddenFolders.value - folder
        _hiddenFolders.value = next
        prefs.edit().putString(KEY_HIDDEN, next.joinToString("\n")).apply()
    }

    /** Pro: pure black backgrounds in the dark theme (saves battery on AMOLED screens). */
    private val _amoledBlack = MutableStateFlow(prefs.getBoolean(KEY_AMOLED, false))
    val amoledBlack: StateFlow<Boolean> = _amoledBlack.asStateFlow()

    fun setAmoledBlack(on: Boolean) {
        _amoledBlack.value = on
        prefs.edit().putBoolean(KEY_AMOLED, on).apply()
    }

    /** Pro: the app's colour theme (Sky blue, Milky white, Electric...). Ampli rose is the free one. */
    private val _colorProfile = MutableStateFlow(ColorProfile.from(prefs.getString(KEY_COLOR_PROFILE, null)))
    val colorProfile: StateFlow<ColorProfile> = _colorProfile.asStateFlow()

    fun setColorProfile(profile: ColorProfile) {
        _colorProfile.value = profile
        prefs.edit().putString(KEY_COLOR_PROFILE, profile.id).apply()
    }

    /** Now Playing picture style (record, cassette, boombox...). Pro styles fall back to Record without Pro. */
    private val _playerStyle = MutableStateFlow(PlayerStyle.from(prefs.getString(KEY_PLAYER_STYLE, null)))
    val playerStyle: StateFlow<PlayerStyle> = _playerStyle.asStateFlow()

    fun setPlayerStyle(style: PlayerStyle) {
        _playerStyle.value = style
        prefs.edit().putString(KEY_PLAYER_STYLE, style.id).apply()
    }

    /** Whole-app look (Pro). Classic is today's free look. */
    private val _uiSkin = MutableStateFlow(run {
        // 2026-12-20: the owner brought the old Ampli background back as the default. Phones that
        // got Studio while it was the default (builds 281-29x) go back to it once.
        if (!prefs.getBoolean(KEY_SKIN_RESET_2612, false)) {
            val edit = prefs.edit().putBoolean(KEY_SKIN_RESET_2612, true)
            if (prefs.getString(KEY_UI_SKIN, null) == UiSkin.Studio.id) edit.remove(KEY_UI_SKIN)
            edit.apply()
        }
        // 2026-12-19: the owner approved the new Ampli design as the default. Phones still on the
        // old default (Neumorphic) move to it once; anyone who picked another look keeps it.
        if (!prefs.getBoolean(KEY_SKIN_RESET_AMPLI, false)) {
            val edit = prefs.edit().putBoolean(KEY_SKIN_RESET_AMPLI, true)
            if (prefs.getString(KEY_UI_SKIN, null) == UiSkin.Neu.id) edit.remove(KEY_UI_SKIN)
            edit.apply()
        }
        prefs.getString(KEY_UI_SKIN, null)?.let { UiSkin.from(it) } ?: UiSkin.Default
    })
    val uiSkin: StateFlow<UiSkin> = _uiSkin.asStateFlow()

    fun setUiSkin(skin: UiSkin) {
        _uiSkin.value = skin
        prefs.edit().putString(KEY_UI_SKIN, skin.id).apply()
    }

    /** Bottom bar style: Audio Center (default), Player Dock, Soft Tiles or Classic Cassette. */
    private val _navStyle = MutableStateFlow(NavStyle.from(prefs.getString(KEY_NAV_STYLE, null)))
    val navStyle: StateFlow<NavStyle> = _navStyle.asStateFlow()

    fun setNavStyle(style: NavStyle) {
        _navStyle.value = style
        prefs.edit().putString(KEY_NAV_STYLE, style.id).apply()
    }

    /** Colour of the main buttons in the Pro looks. */
    private val _keyColor = MutableStateFlow(KeyColor.from(prefs.getString(KEY_KEY_COLOR, null)))
    val keyColor: StateFlow<KeyColor> = _keyColor.asStateFlow()

    fun setKeyColor(color: KeyColor) {
        _keyColor.value = color
        prefs.edit().putString(KEY_KEY_COLOR, color.id).apply()
    }

    /** Light vibration on taps in the Pro looks. */
    private val _skinHaptics = MutableStateFlow(prefs.getBoolean(KEY_SKIN_HAPTICS, true))
    val skinHaptics: StateFlow<Boolean> = _skinHaptics.asStateFlow()

    fun setSkinHaptics(on: Boolean) {
        _skinHaptics.value = on
        prefs.edit().putBoolean(KEY_SKIN_HAPTICS, on).apply()
    }

    /** Song radio continues when a queue ends (Spotify's "Autoplay"). */
    private val _keepGoing = MutableStateFlow(prefs.getBoolean(KEY_KEEP_GOING, true))
    val keepGoing: StateFlow<Boolean> = _keepGoing.asStateFlow()

    fun setKeepGoing(on: Boolean) {
        _keepGoing.value = on
        prefs.edit().putBoolean(KEY_KEEP_GOING, on).apply()
    }

    /** Robot arm CD change animation when a song is tapped. */
    private val _discAnimation = MutableStateFlow(prefs.getBoolean(KEY_DISC_ANIM, true))
    val discAnimation: StateFlow<Boolean> = _discAnimation.asStateFlow()

    fun setDiscAnimation(on: Boolean) {
        _discAnimation.value = on
        prefs.edit().putBoolean(KEY_DISC_ANIM, on).apply()
    }

    /** Pro: colours taken from the phone's wallpaper (Android 12+), instead of Ampli rose. */
    private val _wallpaperColors = MutableStateFlow(prefs.getBoolean(KEY_WALLPAPER, false))
    val wallpaperColors: StateFlow<Boolean> = _wallpaperColors.asStateFlow()

    fun setWallpaperColors(on: Boolean) {
        _wallpaperColors.value = on
        prefs.edit().putBoolean(KEY_WALLPAPER, on).apply()
    }

    /**
     * Lite mode for phones with about 3 GB of RAM or less: the dance buddy, visualiser, spinning
     * discs and other looping animations rest, and transitions are shorter. The first value is
     * guessed from the phone's memory; after that the user's own choice in Settings is kept.
     */
    private val _liteMode = MutableStateFlow(readLiteMode(context))
    val liteMode: StateFlow<Boolean> = _liteMode.asStateFlow()

    fun setLiteMode(on: Boolean) {
        _liteMode.value = on
        prefs.edit().putBoolean(KEY_LITE, on).apply()
    }

    /** True once the first-run welcome screens were finished. */
    val welcomeDone: Boolean get() = prefs.getBoolean(KEY_WELCOME, false)

    fun setWelcomeDone() {
        val edit = prefs.edit().putBoolean(KEY_WELCOME, true)
        // A fresh install gets the "Switching from Wynk or Samsung Music?" screen next. Written
        // here so it survives the app being closed between welcome and that screen.
        if (!prefs.contains(KEY_SWITCH)) edit.putBoolean(KEY_SWITCH, false)
        edit.apply()
    }

    /**
     * True once the one-time "Switching from Wynk or Samsung Music?" screen was finished or
     * skipped. Users upgrading from a build that had already finished welcome never set the key,
     * so for them it falls back to [welcomeDone] (true) and the screen is not shown.
     */
    val switchScreenDone: Boolean get() = prefs.getBoolean(KEY_SWITCH, welcomeDone)

    fun setSwitchScreenDone() {
        prefs.edit().putBoolean(KEY_SWITCH, true).apply()
    }

    /** Checks the phone's memory only on the first run and saves the result. */
    private fun readLiteMode(context: Context): Boolean {
        if (prefs.contains(KEY_LITE)) return prefs.getBoolean(KEY_LITE, false)
        val detected = isLowMemoryPhone(context)
        prefs.edit().putBoolean(KEY_LITE, detected).apply()
        return detected
    }

    private fun readSort() = runCatching { SongSort.valueOf(prefs.getString(KEY_SORT, null) ?: "") }.getOrDefault(SongSort.Title)
    private fun readHidden() = prefs.getString(KEY_HIDDEN, "").orEmpty().split('\n').filter { it.isNotBlank() }.toSet()

    /** Re-reads everything after a restore from backup, then applies the matched favorites. */
    fun reloadAfterRestore(favorites: List<String>) {
        _themeMode.value = runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.System)
        _seekStyle.value = prefs.getString(KEY_SEEK_STYLE, null) ?: "Classic"
        _menuStyle.value = prefs.getString(KEY_MENU_STYLE, null) ?: "Raised"
        _songSort.value = readSort()
        _hiddenFolders.value = readHidden()
        _favorites.value = favorites
        prefs.edit().putString(KEY_FAVORITES, favorites.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_FAVORITES = "favorites"
        const val KEY_SEEK_STYLE = "seek_style"
        const val KEY_MENU_STYLE = "menu_style"
        const val KEY_SORT = "song_sort"
        const val KEY_HIDDEN = "hidden_folders"
        const val KEY_WELCOME = "welcome_done"
        const val KEY_SWITCH = "switch_screen_done"
        const val KEY_AMOLED = "amoled_black"
        const val KEY_COLOR_PROFILE = "color_profile"
        const val KEY_PLAYER_STYLE = "player_style"
        const val KEY_DISC_ANIM = "disc_animation"
        const val KEY_WALLPAPER = "wallpaper_colors"
        const val KEY_LITE = "lite_mode"
        const val KEY_UI_SKIN = "ui_skin"
        const val KEY_SKIN_RESET_2612 = "skin_reset_2612"
        const val KEY_SKIN_RESET_AMPLI = "skin_reset_ampli"
        const val KEY_NAV_STYLE = "nav_style"
        const val KEY_SKIN_HAPTICS = "skin_haptics"
        const val KEY_KEY_COLOR = "key_color"
        const val KEY_KEEP_GOING = "keep_going"
    }
}

/** About 3.2 GB: phones sold as "3 GB" report a little less than 3 GiB of total memory. */
private const val LITE_RAM_BYTES = 3_200_000_000L

/** True on Android Go phones and on phones with roughly 3 GB of RAM or less. */
fun isLowMemoryPhone(context: Context): Boolean = runCatching {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    if (am.isLowRamDevice) return@runCatching true
    val info = ActivityManager.MemoryInfo()
    am.getMemoryInfo(info)
    info.totalMem in 1..LITE_RAM_BYTES
}.getOrDefault(false)
