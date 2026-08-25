package com.ypk.financetracker.data.backup

import java.util.Base64
import javax.crypto.AEADBadTagException
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BackupCryptoTest {
    private val crypto = BackupCrypto()

    @Test
    fun `legacy payload without AAD remains decryptable`() {
        val plaintext = "legacy backup".encodeToByteArray()
        val encrypted = crypto.encrypt(plaintext, strongPassphrase())

        val decrypted = crypto.decrypt(
            payloadBase64 = encrypted.payloadBase64,
            saltBase64 = encrypted.saltBase64,
            ivBase64 = encrypted.ivBase64,
            iterations = encrypted.iterations,
            passphrase = strongPassphrase(),
        )

        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun `versioned AAD round trips and detects envelope tampering`() {
        val plaintext = "authenticated backup".encodeToByteArray()
        val aad = BackupSecurityPolicy.backupAad(
            schemaVersion = 1,
            appVersion = "1.0.0",
            exportedAt = "2026-08-25T12:00:00+06:30",
            currency = "MMK",
        )
        val encrypted = crypto.encrypt(plaintext, strongPassphrase(), aad)

        val decrypted = crypto.decrypt(
            payloadBase64 = encrypted.payloadBase64,
            saltBase64 = encrypted.saltBase64,
            ivBase64 = encrypted.ivBase64,
            iterations = encrypted.iterations,
            passphrase = strongPassphrase(),
            associatedData = aad,
        )
        assertArrayEquals(plaintext, decrypted)

        val tamperedAad = BackupSecurityPolicy.backupAad(
            schemaVersion = 1,
            appVersion = "9.9.9",
            exportedAt = "2026-08-25T12:00:00+06:30",
            currency = "MMK",
        )
        assertThrows(AEADBadTagException::class.java) {
            crypto.decrypt(
                payloadBase64 = encrypted.payloadBase64,
                saltBase64 = encrypted.saltBase64,
                ivBase64 = encrypted.ivBase64,
                iterations = encrypted.iterations,
                passphrase = strongPassphrase(),
                associatedData = tamperedAad,
            )
        }
    }

    @Test
    fun `attacker controlled PBKDF2 work factor is rejected before key derivation`() {
        val passphrase = strongPassphrase()

        val error = assertThrows(BackupValidationException::class.java) {
            crypto.decrypt(
                payloadBase64 = Base64.getEncoder()
                    .encodeToString(ByteArray(BackupCrypto.TAG_BYTES)),
                saltBase64 = Base64.getEncoder()
                    .encodeToString(ByteArray(BackupCrypto.SALT_BYTES)),
                ivBase64 = Base64.getEncoder()
                    .encodeToString(ByteArray(BackupCrypto.IV_BYTES)),
                iterations = Int.MAX_VALUE,
                passphrase = passphrase,
            )
        }

        assertEquals("kdf.iterations", error.field)
        assertTrue(passphrase.all { it == '\u0000' })
    }

    @Test
    fun `cryptographic operations clear mutable passphrase copies`() {
        val encryptionPassphrase = strongPassphrase()
        val encrypted = crypto.encrypt("backup".encodeToByteArray(), encryptionPassphrase)
        assertTrue(encryptionPassphrase.all { it == '\u0000' })

        val decryptionPassphrase = strongPassphrase()
        crypto.decrypt(
            payloadBase64 = encrypted.payloadBase64,
            saltBase64 = encrypted.saltBase64,
            ivBase64 = encrypted.ivBase64,
            iterations = encrypted.iterations,
            passphrase = decryptionPassphrase,
        )
        assertTrue(decryptionPassphrase.all { it == '\u0000' })
    }

    @Test
    fun `rejected weak export passphrase is also cleared`() {
        val weakPassphrase = "short".toCharArray()

        assertThrows(BackupValidationException::class.java) {
            crypto.encrypt("backup".encodeToByteArray(), weakPassphrase)
        }

        assertTrue(weakPassphrase.all { it == '\u0000' })
    }

    private fun strongPassphrase(): CharArray = "correct horse battery staple".toCharArray()
}
