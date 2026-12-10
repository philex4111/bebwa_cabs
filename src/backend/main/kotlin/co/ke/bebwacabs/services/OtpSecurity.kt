package co.ke.bebwacabs.services

import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class OtpSecurity(secret: String) {
    private val hmacKey = MessageDigest.getInstance("SHA-256")
        .digest("bebwa-cabs:otp-hmac:v1:$secret".toByteArray(UTF_8))

    fun generateCode(): String = secureRandom.nextInt(1_000_000).toString().padStart(6, '0')

    fun hash(phone: String, purpose: String, code: String): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(hmacKey, HMAC_ALGORITHM))
        val payload = "$phone\u0000$purpose\u0000$code".toByteArray(UTF_8)
        return mac.doFinal(payload).joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun matches(phone: String, purpose: String, code: String, expectedHash: String): Boolean {
        val candidate = hash(phone, purpose, code).toByteArray(UTF_8)
        return MessageDigest.isEqual(candidate, expectedHash.toByteArray(UTF_8))
    }

    private companion object {
        const val HMAC_ALGORITHM = "HmacSHA256"
        val secureRandom = SecureRandom()
    }
}
