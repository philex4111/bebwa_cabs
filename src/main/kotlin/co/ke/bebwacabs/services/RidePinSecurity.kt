package co.ke.bebwacabs.services

import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class RidePinSecurity(secret: String) {
    private val key = MessageDigest.getInstance("SHA-256")
        .digest("bebwa-cabs:ride-pin-hmac:v1:$secret".toByteArray(UTF_8))

    fun hash(pin: String): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(key, HMAC_ALGORITHM))
        return mac.doFinal(pin.toByteArray(UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun matches(pin: String, expectedHash: String): Boolean = MessageDigest.isEqual(
        hash(pin).toByteArray(UTF_8),
        expectedHash.toByteArray(UTF_8)
    )

    private companion object {
        const val HMAC_ALGORITHM = "HmacSHA256"
    }
}
