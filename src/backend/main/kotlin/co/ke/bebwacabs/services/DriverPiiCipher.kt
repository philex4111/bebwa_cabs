package co.ke.bebwacabs.services

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets.UTF_8
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class DriverPiiCipher(encodedKey: String) {
    private val masterKey = try {
        Base64.getDecoder().decode(encodedKey)
    } catch (_: IllegalArgumentException) {
        throw IllegalArgumentException("DRIVER_PII_ENCRYPTION_KEY must be base64-encoded 32-byte key material")
    }

    private val encryptionKey = deriveKey("bebwa-driver-pii-encryption-v1")
    private val indexKey = deriveKey("bebwa-driver-pii-index-v1")

    init {
        require(masterKey.size == 32) {
            "DRIVER_PII_ENCRYPTION_KEY must be base64-encoded 32-byte key material"
        }
    }

    fun encrypt(value: String): String {
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encryptionKey, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(value.toByteArray(UTF_8))
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.size + encrypted.size).put(iv).put(encrypted).array())
    }

    fun decrypt(value: String): String {
        val payload = try {
            Base64.getDecoder().decode(value)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Stored driver identity ciphertext is invalid")
        }
        require(payload.size > IV_BYTES) { "Stored driver identity ciphertext is invalid" }
        val iv = payload.copyOfRange(0, IV_BYTES)
        val encrypted = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encryptionKey, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(encrypted).toString(UTF_8)
    }

    fun blindIndex(normalizedValue: String): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(indexKey, HMAC_ALGORITHM))
        return mac.doFinal(normalizedValue.toByteArray(UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun deriveKey(context: String): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(masterKey, HMAC_ALGORITHM))
        return mac.doFinal(context.toByteArray(UTF_8))
    }

    private companion object {
        const val AES_GCM = "AES/GCM/NoPadding"
        const val HMAC_ALGORITHM = "HmacSHA256"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        val secureRandom = java.security.SecureRandom()
    }
}

