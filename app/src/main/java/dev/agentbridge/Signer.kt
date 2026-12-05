package dev.agentbridge

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Request signing. signature = hex(HMAC_SHA256(secret, "<unix-seconds>.<body>")).
 * Sent as headers X-Bridge-Timestamp and X-Bridge-Signature.
 * The same scheme is used in both directions; see relay/bridge_sign.py.
 */
object Signer {
    const val MAX_SKEW_SECONDS = 300L

    fun sign(secret: String, timestamp: Long, body: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val raw = mac.doFinal("$timestamp.$body".toByteArray(Charsets.UTF_8))
        return raw.joinToString("") { "%02x".format(it) }
    }

    fun verify(secret: String, timestamp: Long, body: String, signature: String, nowSeconds: Long): Boolean {
        if (secret.isEmpty() || signature.isEmpty()) return false
        if (kotlin.math.abs(nowSeconds - timestamp) > MAX_SKEW_SECONDS) return false
        val expected = sign(secret, timestamp, body)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            signature.lowercase().toByteArray(Charsets.UTF_8),
        )
    }
}
