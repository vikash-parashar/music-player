package com.vikash.mp3player.monetization

import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Checks that a purchase really came from Google Play: Play signs every purchase with this app's
 * private key, and [PLAY_LICENSE_KEY] is the matching public key (Play Console > Monetization setup >
 * Licensing). Fake "free purchase" apps that pretend to be Play cannot produce a valid signature, so
 * with the key set they unlock nothing.
 *
 * Without a key (empty build setting) every purchase Play's billing library hands over is trusted,
 * as before, so an unset key never locks out real buyers.
 */
object PurchaseSignature {
    private val key: PublicKey? by lazy { parse(decode(com.vikash.mp3player.BuildConfig.PLAY_LICENSE_KEY)) }

    val enabled: Boolean get() = key != null

    fun verify(signedData: String, signature: String): Boolean {
        val k = key ?: return true
        return verify(k, signedData, decode(signature))
    }

    /** android.util.Base64 (java.util.Base64 needs Android 8; Ampli runs from Android 7). */
    private fun decode(base64: String): ByteArray? {
        val clean = base64.filterNot { it.isWhitespace() }
        if (clean.isEmpty()) return null
        return runCatching { android.util.Base64.decode(clean, android.util.Base64.DEFAULT) }.getOrNull()
    }

    internal fun parse(der: ByteArray?): PublicKey? {
        if (der == null || der.isEmpty()) return null
        return runCatching { KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der)) }.getOrNull()
    }

    internal fun verify(key: PublicKey, signedData: String, sig: ByteArray?): Boolean {
        if (signedData.isEmpty() || sig == null || sig.isEmpty()) return false
        return runCatching {
            Signature.getInstance("SHA1withRSA").run {
                initVerify(key)
                update(signedData.toByteArray(Charsets.UTF_8))
                verify(sig)
            }
        }.getOrDefault(false)
    }
}
