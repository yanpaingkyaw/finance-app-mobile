package com.ypk.financetracker.data.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AES-256-GCM backup encryption with PBKDF2-HMAC-SHA256 key derivation (FR-X-4, SEC-6, SEC-7).
 */
@Singleton
class BackupCrypto @Inject constructor() {

    fun encrypt(
        plaintext: ByteArray,
        passphrase: CharArray,
        associatedData: ByteArray? = null,
    ): EncryptedPayload {
        var salt = ByteArray(0)
        var iv = ByteArray(0)
        var keyBytes = ByteArray(0)
        return try {
            BackupSecurityPolicy.validateExportPassphrase(passphrase)
            if (plaintext.size > BackupSecurityPolicy.MAX_DECRYPTED_PAYLOAD_BYTES) {
                throw BackupValidationException("data")
            }
            salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
            iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
            keyBytes = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv),
            )
            associatedData?.let(cipher::updateAAD)
            val ciphertext = cipher.doFinal(plaintext)
            EncryptedPayload(
                saltBase64 = Base64.getEncoder().encodeToString(salt),
                ivBase64 = Base64.getEncoder().encodeToString(iv),
                payloadBase64 = Base64.getEncoder().encodeToString(ciphertext),
                iterations = ITERATIONS,
            )
        } finally {
            passphrase.fill('\u0000')
            keyBytes.fill(0)
            salt.fill(0)
            iv.fill(0)
        }
    }

    fun decrypt(
        payloadBase64: String,
        saltBase64: String,
        ivBase64: String,
        iterations: Int,
        passphrase: CharArray,
        associatedData: ByteArray? = null,
    ): ByteArray {
        var salt = ByteArray(0)
        var iv = ByteArray(0)
        var ciphertext = ByteArray(0)
        var keyBytes = ByteArray(0)
        return try {
            BackupSecurityPolicy.validateImportPassphrase(passphrase)
            if (iterations != ITERATIONS) {
                throw BackupValidationException("kdf.iterations")
            }
            salt = BackupSecurityPolicy.decodeBase64Exact(
                saltBase64,
                SALT_BYTES,
                "kdf.saltBase64",
            )
            iv = BackupSecurityPolicy.decodeBase64Exact(ivBase64, IV_BYTES, "cipher.ivBase64")
            ciphertext = BackupSecurityPolicy.decodePayloadBase64(payloadBase64)
            keyBytes = deriveKey(passphrase, salt, iterations)
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv),
            )
            associatedData?.let(cipher::updateAAD)
            cipher.doFinal(ciphertext)
        } finally {
            passphrase.fill('\u0000')
            keyBytes.fill(0)
            salt.fill(0)
            iv.fill(0)
            ciphertext.fill(0)
        }
    }

    private fun deriveKey(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int = ITERATIONS,
    ): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    data class EncryptedPayload(
        val saltBase64: String,
        val ivBase64: String,
        val payloadBase64: String,
        val iterations: Int,
    )

    companion object {
        const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
        const val ITERATIONS = 120_000
        const val SALT_BYTES = 16
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val TAG_BYTES = TAG_BITS / 8
        const val KEY_BITS = 256
    }
}
