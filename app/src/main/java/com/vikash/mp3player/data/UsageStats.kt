package com.vikash.mp3player.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.vikash.mp3player.BuildConfig
import com.vikash.mp3player.monetization.ProTrial

/**
 * Anonymous purchase timing through Firebase Analytics, so we can learn how long people use Ampli
 * before they buy Pro. For each completed purchase one event, "ampli_purchase", goes up with:
 *  - kind and sku: which product (pro, supporter, looks_pack, stories_pass, tip)
 *  - days_since_install: whole days from install to the purchase
 *  - trial: "welcome_trial" if bought during the 14-day free Pro, else "after_trial"
 *  - active_days: on how many different days the app was opened before buying (-1 if unknown)
 *
 * No name, email, song, advertising ID or Android ID. Firebase adds its own random app-instance ID,
 * the country and the phone model. Only Play builds with the FIREBASE_* repo variables set send
 * anything, and only after the first-run screens, while Settings > Share usage statistics is on
 * (off by default where the ads consent form is required, as for [OwnerHooks]).
 */
object UsageStats {
    private const val PREFS = "usage_stats"
    private const val KEY_LAST_DAY = "last_day"
    private const val KEY_ACTIVE_DAYS = "active_days"
    private const val KEY_SENT = "sent_tokens"
    private const val DAY = 86_400_000L

    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private var analytics: FirebaseAnalytics? = null
    private var onboarded = false

    /** Firebase is set up in this build (Play build with the FIREBASE_* variables). */
    val available: Boolean get() = analytics != null

    /** The collection switch is on right now. */
    private val sending: Boolean get() = analytics != null && onboarded && OwnerHooks.usageOn(app)

    /** Called from Application.onCreate, after [OwnerHooks.init]. */
    fun init(context: Context, onboarded: Boolean) {
        app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        this.onboarded = onboarded
        countToday()
        if (BuildConfig.FIREBASE_ON) {
            analytics = runCatching {
                // The auto-start provider sets the default app from google_app_id; without it, no Firebase.
                if (FirebaseApp.getApps(app).isEmpty()) FirebaseApp.initializeApp(app)
                if (FirebaseApp.getApps(app).isEmpty()) null else FirebaseAnalytics.getInstance(app)
            }.getOrNull()
        }
        apply()
    }

    /** The first-run screens were finished. */
    fun onboardingDone() {
        if (!::prefs.isInitialized) return
        onboarded = true
        apply()
    }

    /** Turns collection on or off to match onboarding and Settings > Share usage statistics. */
    fun apply() {
        if (!::prefs.isInitialized) return
        val fa = analytics ?: return
        val on = sending
        fa.setAnalyticsCollectionEnabled(on)
        if (on) {
            fa.setConsent(
                mapOf(
                    FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to FirebaseAnalytics.ConsentStatus.GRANTED,
                    FirebaseAnalytics.ConsentType.AD_STORAGE to FirebaseAnalytics.ConsentStatus.DENIED,
                    FirebaseAnalytics.ConsentType.AD_USER_DATA to FirebaseAnalytics.ConsentStatus.DENIED,
                    FirebaseAnalytics.ConsentType.AD_PERSONALIZATION to FirebaseAnalytics.ConsentStatus.DENIED,
                ),
            )
        } else {
            // Clears the app-instance ID and anything Firebase still holds on the phone.
            fa.resetAnalyticsData()
        }
    }

    /** Counts distinct days the app was opened (kept on the phone; sent only with a purchase). */
    private fun countToday(now: Long = System.currentTimeMillis()) {
        val today = now / DAY
        if (prefs.getLong(KEY_LAST_DAY, -1L) == today) return
        prefs.edit().putLong(KEY_LAST_DAY, today).putInt(KEY_ACTIVE_DAYS, prefs.getInt(KEY_ACTIVE_DAYS, 0) + 1).apply()
    }

    /**
     * A purchase Play has completed (or one found again on a later start, e.g. bought before this
     * build). Sent once per purchase token. Timing is taken from Play's own purchase time, so an
     * older purchase still gets the right "days since install".
     */
    @Synchronized
    fun purchase(kind: String, sku: String, purchaseToken: String, purchaseTime: Long) {
        if (!::prefs.isInitialized || !sending) return
        val sent = prefs.getStringSet(KEY_SENT, emptySet()).orEmpty()
        if (purchaseToken in sent) return
        val installed = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime }.getOrDefault(0L)
        val t = timing(installed, purchaseTime, System.currentTimeMillis(), prefs.getInt(KEY_ACTIVE_DAYS, 0))
        analytics?.logEvent("ampli_purchase", Bundle().apply {
            putString("kind", kind)
            putString("sku", sku)
            putLong("days_since_install", t.daysSinceInstall)
            putString("trial", t.trial)
            putLong("active_days", t.activeDays)
        })
        prefs.edit().putStringSet(KEY_SENT, (sent + purchaseToken).toList().takeLast(50).toSet()).apply()
    }

    internal data class Timing(val daysSinceInstall: Long, val trial: String, val activeDays: Long)

    /**
     * Pure arithmetic (unit tested). [installed] is the first install time (0 if unknown),
     * [purchased] Play's purchase time, [now] the clock, [activeDays] days opened so far.
     * The active-day count only describes the purchase if it was made in the last day.
     */
    internal fun timing(installed: Long, purchased: Long, now: Long, activeDays: Int): Timing {
        val known = installed in 1..purchased
        val days = if (known) (purchased - installed) / DAY else -1L
        val trial = when {
            !known -> "unknown"
            purchased < installed + ProTrial.WELCOME_DAYS * DAY -> "welcome_trial"
            else -> "after_trial"
        }
        val fresh = purchased > 0 && now - purchased in 0..DAY
        return Timing(days, trial, if (fresh && activeDays > 0) activeDays.toLong() else -1L)
    }
}
