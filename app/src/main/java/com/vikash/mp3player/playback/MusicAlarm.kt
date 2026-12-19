package com.vikash.mp3player.playback

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

/**
 * Pro: wake up to music. Once a day at the chosen time the app opens over the lock screen and
 * plays favourites (or everything) shuffled, getting louder over the first 30 seconds.
 *
 * Uses AlarmManager.setAlarmClock, which shows the alarm in the status bar and may open an
 * activity at the exact time. From Android 12 the user has to allow "Alarms & reminders" once.
 */
object MusicAlarm {
    const val ACTION = "com.vikash.ampli.action.MUSIC_ALARM"
    private const val PREFS = "ampli_alarm"
    const val RAMP_MS = 30_000L

    data class Settings(val enabled: Boolean, val hour: Int, val minute: Int, val favoritesOnly: Boolean)

    private val _pending = MutableStateFlow(0)
    /** Goes up by one each time the alarm fires; the app starts the music for it. */
    val pending: StateFlow<Int> = _pending.asStateFlow()
    @Volatile var playPending = false

    /** When the current alarm music started, for the volume ramp (0 = none). */
    @Volatile var rampStart = 0L

    fun rampFactor(now: Long = System.currentTimeMillis()): Float {
        val start = rampStart
        if (start == 0L) return 1f
        val f = (now - start).toFloat() / RAMP_MS
        if (f >= 1f) { rampStart = 0L; return 1f }
        return f.coerceIn(0.05f, 1f)
    }

    fun settings(context: Context): Settings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Settings(p.getBoolean("enabled", false), p.getInt("hour", 7), p.getInt("minute", 0), p.getBoolean("favorites", true))
    }

    fun save(context: Context, s: Settings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", s.enabled).putInt("hour", s.hour).putInt("minute", s.minute)
            .putBoolean("favorites", s.favoritesOnly).apply()
        schedule(context)
    }

    /** False on Android 12+ until the user allows exact alarms for Ampli. */
    fun canSchedule(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    /** The system screen where the user allows "Alarms & reminders" (Android 12+). */
    fun permissionIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + context.packageName))
        } else null

    fun nextTime(s: Settings, now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, s.hour)
            set(Calendar.MINUTE, s.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now + 5_000) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    private fun operation(context: Context): PendingIntent {
        val intent = Intent(ACTION).setClassName(context, "com.vikash.mp3player.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 7701, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Sets (or clears) the next alarm from the saved settings. Safe to call any time. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val op = operation(context)
        am.cancel(op)
        val s = settings(context)
        if (!s.enabled || !canSchedule(context)) return
        val show = PendingIntent.getActivity(
            context, 7702, Intent().setClassName(context, "com.vikash.mp3player.MainActivity"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(nextTime(s), show), op) }
    }

    /** Call from the activity with every intent. True when this is the alarm going off. */
    fun handle(context: Context, intent: Intent?): Boolean {
        if (intent?.action != ACTION) return false
        intent.action = null
        playPending = true
        _pending.value += 1
        schedule(context) // tomorrow's
        return true
    }
}

/** Alarms are cleared on reboot and app update: set the music alarm again. */
class MusicAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MusicAlarm.schedule(context)
    }
}
