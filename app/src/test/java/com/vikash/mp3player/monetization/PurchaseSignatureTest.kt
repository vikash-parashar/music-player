package com.vikash.mp3player.monetization

import java.security.KeyPairGenerator
import java.security.Signature
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchaseSignatureTest {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val json = """{"orderId":"GPA.1234","packageName":"com.vikash.ampli","productId":"ampli_pro","purchaseState":0}"""

    private fun sign(data: String): ByteArray = Signature.getInstance("SHA1withRSA").run {
        initSign(pair.private); update(data.toByteArray()); sign()
    }

    @Test fun genuinePlaySignaturePasses() {
        val key = PurchaseSignature.parse(pair.public.encoded)!!
        assertTrue(PurchaseSignature.verify(key, json, sign(json)))
    }

    @Test fun editedPurchaseFails() {
        val key = PurchaseSignature.parse(pair.public.encoded)!!
        val forged = json.replace("ampli_pro", "ampli_pro_supporter")
        assertFalse(PurchaseSignature.verify(key, forged, sign(json)))
    }

    @Test fun fakeOrMissingSignatureFails() {
        val key = PurchaseSignature.parse(pair.public.encoded)!!
        assertFalse(PurchaseSignature.verify(key, json, null))
        assertFalse(PurchaseSignature.verify(key, json, ByteArray(0)))
        assertFalse(PurchaseSignature.verify(key, json, "fake".toByteArray()))
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val otherSig = Signature.getInstance("SHA1withRSA").run { initSign(other.private); update(json.toByteArray()); sign() }
        assertFalse(PurchaseSignature.verify(key, json, otherSig))
    }

    @Test fun badKeyIsIgnored() {
        assertNull(PurchaseSignature.parse(null))
        assertNull(PurchaseSignature.parse(byteArrayOf(1, 2, 3)))
    }
}
