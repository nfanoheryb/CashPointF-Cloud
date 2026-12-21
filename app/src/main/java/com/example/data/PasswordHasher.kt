package com.example.data

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hashes and verifies the user's cloud-linked CashPointF password using
 * PBKDF2-HMAC-SHA256 with a random 16-byte salt and constant-time comparison.
 * Plaintext passwords are never stored in Firestore or local preferences.
 */
object PasswordHasher {
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    data class HashedPassword(val hashBase64: String, val saltBase64: String)

    fun hashPassword(password: String): HashedPassword {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = derive(password, salt)
        return HashedPassword(
            hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
        )
    }

    fun verifyPassword(password: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
        return try {
            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val expectedHash = Base64.decode(storedHashBase64, Base64.NO_WRAP)
            val actualHash = derive(password, salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Generates a clean CashPointF Account ID such as CPF-482913 */
    fun generateAccountId(): String {
        val random = SecureRandom()
        val num = 100_000 + random.nextInt(900_000)
        return "CPF-$num"
    }

    /** Computes an internal checksum stored only in the cloud (never rendered on screen). */
    fun computeInternalChecksum(accountId: String, dateKey: String, amount: Long, operator: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$accountId|$dateKey|$amount|$operator".toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
