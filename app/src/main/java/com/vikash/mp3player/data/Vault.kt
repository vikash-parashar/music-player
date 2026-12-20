package com.vikash.mp3player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Private Vault (Pro): songs moved here leave the Library, search, mixes and recents, and only
 * show behind a PIN. The files stay where they are; only the app hides them. The PIN is kept as a
 * salted SHA-256 hash, and the vault locks again when the app process ends.
 */
object Vault {
    private const val PREFS = "ampli_vault"
    private const val KEY_IDS = "ids"
    private const val KEY_SALT = "salt"
    private const val KEY_HASH = "hash"
    const val PIN_MIN = 4

    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context) {
        _ids.value = prefs(context).getStringSet(KEY_IDS, emptySet()).orEmpty().toSet()
    }

    fun hasPin(context: Context): Boolean = prefs(context).getString(KEY_HASH, null) != null

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs(context).edit().putString(KEY_SALT, salt).putString(KEY_HASH, hash(salt, pin)).apply()
        _unlocked.value = true
    }

    /** True and unlocks when [pin] matches. */
    fun unlock(context: Context, pin: String): Boolean {
        val p = prefs(context)
        val salt = p.getString(KEY_SALT, null) ?: return false
        val ok = p.getString(KEY_HASH, null) == hash(salt, pin)
        if (ok) _unlocked.value = true
        return ok
    }

    fun lock() { _unlocked.value = false }

    fun add(context: Context, songIds: Collection<String>) = save(context, _ids.value + songIds)

    fun remove(context: Context, songIds: Collection<String>) = save(context, _ids.value - songIds.toSet())

    private fun save(context: Context, next: Set<String>) {
        _ids.value = next
        prefs(context).edit().putStringSet(KEY_IDS, next).apply()
    }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
}
