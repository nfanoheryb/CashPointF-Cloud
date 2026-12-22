package com.example.data

import android.content.Context
import java.security.SecureRandom

/**
 * Local offline 4-digit PIN lock + recovery/keygen code store.
 * Both the PIN and recovery code are stored exclusively as salted PBKDF2-HMAC-SHA256 hashes
 * via [PasswordHasher] — never in plaintext.
 */
class AppLockStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isLockEnabled(): Boolean =
        prefs.getBoolean(KEY_ENABLED, false) &&
            !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrBlank()

    fun hasRecoveryCode(): Boolean =
        !prefs.getString(KEY_RECOVERY_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_RECOVERY_SALT, null).isNullOrBlank()

    /**
     * Enables (or updates) the 4-digit PIN lock and generates a fresh recovery code
     * returned once so the user can copy/save it safely.
     */
    fun enableOrUpdatePin(pin: String): String {
        val cleanPin = pin.filter(Char::isDigit)
        require(cleanPin.length == 4) { "Ny kaody hidiny dia tokony ho isa 4." }
        val hashedPin = PasswordHasher.hashPassword(cleanPin)
        val recoveryCode = generateRecoveryCode()
        val hashedRecovery = PasswordHasher.hashPassword(normalizeRecoveryCode(recoveryCode))
        prefs.edit()
            .putBoolean(KEY_ENABLED, true)
            .putString(KEY_PIN_HASH, hashedPin.hashBase64)
            .putString(KEY_PIN_SALT, hashedPin.saltBase64)
            .putString(KEY_RECOVERY_HASH, hashedRecovery.hashBase64)
            .putString(KEY_RECOVERY_SALT, hashedRecovery.saltBase64)
            .apply()
        return recoveryCode
    }

    /** Generates a new recovery code without changing the current 4-digit PIN. */
    fun regenerateRecoveryCode(): String {
        val recoveryCode = generateRecoveryCode()
        val hashedRecovery = PasswordHasher.hashPassword(normalizeRecoveryCode(recoveryCode))
        prefs.edit()
            .putString(KEY_RECOVERY_HASH, hashedRecovery.hashBase64)
            .putString(KEY_RECOVERY_SALT, hashedRecovery.saltBase64)
            .apply()
        return recoveryCode
    }

    fun verifyPin(pin: String): Boolean {
        val cleanPin = pin.filter(Char::isDigit)
        if (cleanPin.length != 4) return false
        val hash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        return PasswordHasher.verifyPassword(cleanPin, hash, salt)
    }

    fun verifyRecoveryCode(rawCode: String): Boolean {
        val normalized = normalizeRecoveryCode(rawCode)
        if (normalized.length < 8) return false
        val hash = prefs.getString(KEY_RECOVERY_HASH, null) ?: return false
        val salt = prefs.getString(KEY_RECOVERY_SALT, null) ?: return false
        return PasswordHasher.verifyPassword(normalized, hash, salt)
    }

    fun disableLock() {
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_RECOVERY_HASH)
            .remove(KEY_RECOVERY_SALT)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "cashpointf_app_lock"
        private const val KEY_ENABLED = "lock_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_RECOVERY_HASH = "recovery_hash"
        private const val KEY_RECOVERY_SALT = "recovery_salt"
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun generateRecoveryCode(): String {
            val random = SecureRandom()
            fun block(len: Int): String = buildString(len) {
                repeat(len) { append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]) }
            }
            return "CPF-${block(4)}-${block(4)}"
        }

        fun normalizeRecoveryCode(raw: String): String =
            raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    }
}
