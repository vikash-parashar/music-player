package com.vikash.mp3player

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * The language Ampli shows its screens in, picked in Settings > Look & feel > Language.
 *
 * Android 13+ keeps the choice itself (per-app language, also in the phone's App settings).
 * Older phones have no per-app language, so Ampli saves the choice and applies it to each of its
 * screens in [wrap]. Every language must also be listed in res/xml/locales_config.xml.
 */
object AppLanguage {

    /** [tag] is a BCP-47 tag; [name] is the language's name in that language, so anyone can find theirs. */
    data class Choice(val tag: String, val name: String)

    /** Owner, 2026-12-24: Ampli is global, so offer as many languages as we can. */
    val choices: List<Choice> = listOf(
        Choice("en", "English"),
        Choice("hi", "हिंदी"),
        Choice("ar", "العربية"),
        Choice("ur", "اردو"),
        Choice("bn", "বাংলা"),
        Choice("mr", "मराठी"),
        Choice("ta", "தமிழ்"),
        Choice("te", "తెలుగు"),
        Choice("gu", "ગુજરાતી"),
        Choice("kn", "ಕನ್ನಡ"),
        Choice("ml", "മലയാളം"),
        Choice("pa", "ਪੰਜਾਬੀ"),
        Choice("tr", "Türkçe"),
        Choice("fr", "Français"),
        Choice("es", "Español"),
        Choice("pt", "Português"),
        Choice("de", "Deutsch"),
        Choice("it", "Italiano"),
        Choice("nl", "Nederlands"),
        Choice("pl", "Polski"),
        Choice("ru", "Русский"),
        Choice("uk", "Українська"),
        Choice("id", "Bahasa Indonesia"),
        Choice("ms", "Bahasa Melayu"),
        Choice("vi", "Tiếng Việt"),
        Choice("th", "ไทย"),
        Choice("ja", "日本語"),
        Choice("ko", "한국어"),
        Choice("zh-CN", "简体中文"),
        Choice("zh-TW", "繁體中文"),
    )

    private const val PREFS = "ampli_app_language"
    private const val KEY_TAG = "tag"

    /** The picked tag from [choices], or "" when Ampli follows the phone's language. */
    fun current(context: Context): String {
        val saved = prefs(context).getString(KEY_TAG, "").orEmpty()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return saved
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
        if (locales == null || locales.isEmpty) return ""
        return match(locales.get(0), saved)
    }

    /** Switches Ampli to [tag] ("" = phone language) and redraws [activity] in it. */
    fun set(activity: Activity, tag: String) {
        prefs(activity).edit().putString(KEY_TAG, tag).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android restarts the screen in the new language by itself.
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            activity.recreate()
        }
    }

    /** For Android 12 and older: call from each Activity's attachBaseContext. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = prefs(base).getString(KEY_TAG, "").orEmpty()
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /** Finds which choice a system locale is: exact tag first, then the saved tag, then the language. */
    private fun match(locale: Locale, saved: String): String {
        val tag = locale.toLanguageTag()
        choices.firstOrNull { it.tag.equals(tag, ignoreCase = true) }?.let { return it.tag }
        if (saved.isNotEmpty() && Locale.forLanguageTag(saved).language == locale.language) return saved
        val lang = locale.language
        return choices.firstOrNull { Locale.forLanguageTag(it.tag).language == lang }?.tag ?: tag
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
