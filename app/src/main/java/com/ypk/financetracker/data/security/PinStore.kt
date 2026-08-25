package com.ypk.financetracker.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ypk.financetracker.domain.model.PinThrottlePolicy
import com.ypk.financetracker.domain.model.PinThrottleState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores the app-lock PIN as a PBKDF2-HMAC-SHA256 hash inside EncryptedSharedPreferences
 * (FR-L-3, SEC-4, SEC-5, SEC-7).
 */
@Singleton
class PinStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        prefs = EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun hasPin(): Boolean =
        prefs.contains(KEY_HASH) && prefs.contains(KEY_SALT)

    /**
     * Hashes [pin] with a fresh 16-byte salt and persists the result.
     * The [CharArray] is zeroed before return.
     */
    fun setPin(pin: CharArray) {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        try {
            check(
                prefs.edit()
                    .putString(KEY_SALT, Base64.getEncoder().encodeToString(salt))
                    .putString(KEY_HASH, Base64.getEncoder().encodeToString(hash))
                    .remove(KEY_FAILED_ATTEMPTS)
                    .remove(KEY_COOLDOWN_UNTIL_EPOCH_MS)
                    .commit(),
            ) { "Unable to persist PIN" }
        } finally {
            pin.fill('\u0000')
            salt.fill(0)
            hash.fill(0)
        }
    }

    /**
     * Constant-time verification of [pin] against the stored hash.
     * The [CharArray] is zeroed before return.
     */
    fun verifyPin(pin: CharArray): Boolean {
        val saltB64 = prefs.getString(KEY_SALT, null) ?: run {
            pin.fill('\u0000')
            return false
        }
        val hashB64 = prefs.getString(KEY_HASH, null) ?: run {
            pin.fill('\u0000')
            return false
        }
        val salt = Base64.getDecoder().decode(saltB64)
        val expected = Base64.getDecoder().decode(hashB64)
        val actual = hashPin(pin, salt)
        return try {
            constantTimeEquals(expected, actual)
        } finally {
            pin.fill('\u0000')
            salt.fill(0)
            expected.fill(0)
            actual.fill(0)
        }
    }

    fun clearPin() {
        check(
            prefs.edit()
                .remove(KEY_SALT)
                .remove(KEY_HASH)
                .remove(KEY_FAILED_ATTEMPTS)
                .remove(KEY_COOLDOWN_UNTIL_EPOCH_MS)
                .commit(),
        ) { "Unable to clear PIN" }
    }

    /**
     * Returns defensively bounded persisted throttling state. A wall-clock rollback can extend a
     * cooldown, but never beyond the policy maximum, and cannot reset the failure counter.
    */
    @Synchronized
    fun getThrottleState(nowEpochMillis: Long): PinThrottleState {
        val rawFailedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        val rawDeadline = prefs.getLong(KEY_COOLDOWN_UNTIL_EPOCH_MS, 0L)
        val sanitized = PinThrottlePolicy.sanitizePersistedState(
            failedAttempts = rawFailedAttempts,
            cooldownUntilEpochMillis = rawDeadline,
            nowEpochMillis = nowEpochMillis,
        )
        if (
            sanitized.failedAttempts != rawFailedAttempts ||
            sanitized.cooldownUntilEpochMillis != rawDeadline
        ) {
            check(
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, sanitized.failedAttempts)
                    .putLong(KEY_COOLDOWN_UNTIL_EPOCH_MS, sanitized.cooldownUntilEpochMillis)
                    .commit(),
            ) { "Unable to normalize PIN throttling state" }
        }
        return sanitized
    }

    /** Atomically records a failed attempt before returning any new cooldown deadline. */
    @Synchronized
    fun recordFailedAttempt(nowEpochMillis: Long): PinThrottleState {
        val current = getThrottleState(nowEpochMillis)
        val updated = PinThrottlePolicy.afterFailedAttempt(current, nowEpochMillis)
        check(
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, updated.failedAttempts)
                .putLong(KEY_COOLDOWN_UNTIL_EPOCH_MS, updated.cooldownUntilEpochMillis)
                .commit(),
        ) { "Unable to persist PIN throttling state" }
        return updated
    }

    @Synchronized
    fun clearThrottleState() {
        check(
            prefs.edit()
                .remove(KEY_FAILED_ATTEMPTS)
                .remove(KEY_COOLDOWN_UNTIL_EPOCH_MS)
                .commit(),
        ) { "Unable to clear PIN throttling state" }
    }

    private fun hashPin(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, ITERATIONS, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var result = 0
        for (i in a.indices) {
            result = result or (a[i].toInt() xor b[i].toInt())
        }
        return result == 0
    }

    companion object {
        private const val PREFS_NAME = "pin_store"
        private const val KEY_SALT = "pin_salt"
        private const val KEY_HASH = "pin_hash"
        private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_COOLDOWN_UNTIL_EPOCH_MS = "pin_cooldown_until_epoch_ms"
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val ITERATIONS = 120_000
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
    }
}
