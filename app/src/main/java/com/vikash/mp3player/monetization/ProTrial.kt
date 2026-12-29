package com.vikash.mp3player.monetization

import android.content.Context
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/**
 * Free Pro time. Every new install gets [WELCOME_DAYS] days of full Pro with no ads (counted from
 * the day the app was installed), and after that a free user can watch one ad for another
 * [HOURS] hours. People who have lived with Pro for two weeks buy it far more often than people
 * who only read about it.
 *
 * Setting the phone's clock back must not bring free Pro back. The app remembers the latest time it
 * has ever seen; free time left is always counted from that time, so turning the clock back by ten
 * days takes those ten days off the trial instead of adding them, and an ended welcome trial stays
 * ended for good.
 */
object ProTrial {
    const val HOURS = 24
    const val WELCOME_DAYS = 14

    /**
     * Since the Dec 2026 one-plan change, listening is free and everything else needs Pro from day
     * one: new installs get no welcome trial. Phones that installed before this moment keep the
     * 14 days they were promised (it simply runs out). 2026-12-30 00:00 IST.
     */
    const val NO_WELCOME_FROM = 1_798_569_000_000L
    private const val PREFS = "pro_trial"
    private const val KEY_UNTIL = "until"
    private const val KEY_SEEN = "seen"
    private const val KEY_WELCOME_OVER = "welcome_over"

    internal const val LENGTH_MS = HOURS * 60L * 60L * 1000L
    internal const val WELCOME_MS = WELCOME_DAYS * 24L * 60L * 60L * 1000L

    private val _until = MutableStateFlow(0L)
    /** When free Pro ends (epoch ms), 0 if there is none. */
    val until: StateFlow<Long> = _until.asStateFlow()

    /** When the welcome trial ends (epoch ms); 0 if it could not be worked out or is over. */
    @Volatile
    var welcomeUntil = 0L
        private set

    /** What [compute] decided: when each kind of free Pro ends on today's clock, and what to remember. */
    internal data class State(val welcomeUntil: Long, val rewardedUntil: Long, val seen: Long, val welcomeOver: Boolean)

    /**
     * Pure trial arithmetic (unit tested). [now] is the phone clock, [installed] the first install
     * time, [seen] the latest clock time ever seen before, [rewardedEnd] when the ad trial ends,
     * [welcomeOver] whether the welcome trial was already seen to end.
     */
    internal fun compute(now: Long, installed: Long, seen: Long, rewardedEnd: Long, welcomeOver: Boolean): State {
        val latest = maxOf(now, seen)
        // Time left is counted from the latest time ever seen, then placed on today's clock.
        fun leftFrom(end: Long): Long = if (end <= latest) 0L else now + (end - latest)
        val welcomeEnd = if (installed in 1..latest && installed < NO_WELCOME_FROM) installed + WELCOME_MS else 0L
        val over = welcomeOver || welcomeEnd == 0L || latest >= welcomeEnd
        val welcome = if (over) 0L else leftFrom(welcomeEnd)
        // More than 24 h left on an ad trial means the clock was set back: end it instead of stretching it.
        val rewarded = if (rewardedEnd - latest > LENGTH_MS) 0L else leftFrom(rewardedEnd)
        return State(welcome, rewarded, latest, over && installed > 0L)
    }

    fun init(context: Context) = refresh(context)

    /** Re-checks the clock (app start and every time the app comes back). */
    fun refresh(context: Context, now: Long = System.currentTimeMillis()) {
        val installed = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        }.getOrDefault(0L)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val s = compute(
            now = now,
            installed = installed,
            seen = prefs.getLong(KEY_SEEN, 0L),
            rewardedEnd = prefs.getLong(KEY_UNTIL, 0L),
            welcomeOver = prefs.getBoolean(KEY_WELCOME_OVER, false),
        )
        prefs.edit().putLong(KEY_SEEN, s.seen).putBoolean(KEY_WELCOME_OVER, s.welcomeOver).apply()
        welcomeUntil = s.welcomeUntil
        _until.value = maxOf(s.rewardedUntil, s.welcomeUntil)
    }

    fun isActive(now: Long = System.currentTimeMillis()) = now < _until.value && _until.value - now <= WELCOME_MS

    /** True while the 14-day welcome trial is the free Pro that is running. */
    fun inWelcome(now: Long = System.currentTimeMillis()) = welcomeUntil > now && _until.value == welcomeUntil

    /** Whole days of free Pro left, rounded up (0 when none). */
    fun daysLeft(now: Long = System.currentTimeMillis()): Int {
        val left = _until.value - now
        return if (left <= 0) 0 else ((left + 86_399_999L) / 86_400_000L).toInt()
    }

    /** The rewarded-ad trial: 24 more hours of Pro, never shortening a longer trial already running. */
    fun grant(context: Context, now: Long = System.currentTimeMillis()) {
        val end = now + LENGTH_MS
        // An ad was just watched on today's clock: count from now. (A clock that once ran ahead
        // would otherwise eat the whole 24 hours.) The welcome trial stays over if it was.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_UNTIL, end).putLong(KEY_SEEN, now).apply()
        _until.value = maxOf(end, _until.value)
        com.vikash.mp3player.data.OwnerHooks.event("pro_trial")
    }

    const val TRYOUT_MINUTES = 10
    private const val KEY_TRYOUT_DAY = "tryout_day"

    /** "Try Pro for 10 minutes": once a calendar day, only when no longer free Pro is running. */
    fun canTryout(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        !isActive(now) && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_TRYOUT_DAY, -1L) != now / 86_400_000L

    fun startTryout(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (!canTryout(context, now)) return false
        val end = now + TRYOUT_MINUTES * 60_000L
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_UNTIL, end).putLong(KEY_SEEN, now).putLong(KEY_TRYOUT_DAY, now / 86_400_000L).apply()
        _until.value = maxOf(end, _until.value)
        com.vikash.mp3player.data.OwnerHooks.event("pro_tryout")
        return true
    }

    /** True while a trial runs; flips back to false the moment it ends. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val active: Flow<Boolean> = _until.transformLatest { end ->
        val left = end - System.currentTimeMillis()
        if (left in 1..WELCOME_MS) {
            emit(true)
            delay(left)
        }
        emit(false)
    }.distinctUntilChanged()
}
