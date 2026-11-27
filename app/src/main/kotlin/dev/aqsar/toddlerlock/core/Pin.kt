package dev.aqsar.toddlerlock.core

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** A salted hash of the parent PIN. The PIN itself is never stored. */
class Pin private constructor(
    private val salt: ByteArray,
    private val hash: ByteArray,
) {
    // A constant-time compare gives no hint of how many leading bytes are right.
    fun matches(entry: String) = MessageDigest.isEqual(hash, derive(entry, salt))

    fun encode() = "${encoder.encodeToString(salt)}:${encoder.encodeToString(hash)}"

    companion object {
        const val SALT_BYTES = 16

        // A slow hash, because a four-digit PIN has only 10,000 values to try.
        private const val ITERATIONS = 20_000
        private const val KEY_BITS = 256
        private val encoder = Base64.getEncoder()
        private val decoder = Base64.getDecoder()

        fun valid(pin: String) = pin.length == CODE_LENGTH && pin.all { it in '0'..'9' }

        fun create(
            pin: String,
            salt: ByteArray,
        ) = Pin(salt, derive(pin, salt))

        fun decode(text: String): Pin {
            val (salt, hash) = text.split(':')
            return Pin(decoder.decode(salt), decoder.decode(hash))
        }

        private fun derive(
            pin: String,
            salt: ByteArray,
        ): ByteArray =
            SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS))
                .encoded
    }
}
