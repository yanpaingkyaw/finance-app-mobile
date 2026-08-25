package com.ypk.financetracker.data.backup

import java.util.Base64
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class BackupSecurityPolicyTest {

    @Test
    fun `schema one encrypted envelope accepts only the fixed PBKDF2 work factor`() {
        assertDoesNotThrow { BackupSecurityPolicy.validateEnvelope(validEncryptedEnvelope()) }

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateEnvelope(
                validEncryptedEnvelope().copy(
                    kdf = validEncryptedEnvelope().kdf!!.copy(iterations = Int.MAX_VALUE),
                ),
            )
        }

        assertEquals("kdf.iterations", error.field)
    }

    @Test
    fun `envelope rejects oversized base64 metadata before decoding`() {
        val envelope = validEncryptedEnvelope().copy(
            kdf = validEncryptedEnvelope().kdf!!.copy(saltBase64 = "A".repeat(10_000)),
        )

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateEnvelope(envelope)
        }

        assertEquals("kdf.saltBase64", error.field)
    }

    @Test
    fun `envelope rejects malformed ciphertext base64`() {
        val envelope = validEncryptedEnvelope().copy(payloadBase64 = "%".repeat(24))

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.decodePayloadBase64(envelope.payloadBase64!!)
        }

        assertEquals("payloadBase64", error.field)
    }

    @Test
    fun `envelope rejects contradictory plaintext and encryption fields`() {
        val envelope = validEncryptedEnvelope().copy(data = validData())

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateEnvelope(envelope)
        }

        assertEquals("data", error.field)
    }

    @Test
    fun `data accepts documented legacy timestamp transaction dates`() {
        val data = validData().copy(
            transactions = validData().transactions.map {
                it.copy(date = "2026-01-20T12:00:00.000Z")
            },
        )

        assertDoesNotThrow { BackupSecurityPolicy.validateData(data) }
    }

    @Test
    fun `data rejects date with a valid prefix and arbitrary suffix`() {
        val data = validData().copy(
            transactions = validData().transactions.map { it.copy(date = "2026-01-20malicious") },
        )

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("transaction.date", error.field)
    }

    @Test
    fun `data rejects malformed transaction enum`() {
        val data = validData().copy(
            transactions = validData().transactions.map { it.copy(type = "TRANSFER") },
        )

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("transaction.type", error.field)
    }

    @Test
    fun `data rejects transaction type that disagrees with its category`() {
        val data = validData().copy(
            transactions = validData().transactions.map { it.copy(type = "INCOME") },
        )

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("transaction.type", error.field)
    }

    @Test
    fun `data rejects duplicate identifiers before persistence`() {
        val transaction = validData().transactions.single()
        val data = validData().copy(transactions = listOf(transaction, transaction))

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("transaction.id", error.field)
    }

    @Test
    fun `data rejects duplicate category name and type before persistence`() {
        val category = validData().categories.single()
        val duplicate = category.copy(id = "different-id")
        val data = validData().copy(categories = listOf(category, duplicate))

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("category.name", error.field)
    }

    @Test
    fun `data rejects individual values capable of destabilizing money aggregates`() {
        val data = validData().copy(
            transactions = validData().transactions.map { it.copy(amountMinor = Long.MAX_VALUE) },
        )

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("transaction.amountMinor", error.field)
    }

    @Test
    fun `data rejects record counts above the category quota`() {
        val category = validData().categories.single()
        val data = validData().copy(
            categories = List(BackupSecurityPolicy.MAX_CATEGORIES + 1) { category },
        )

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateData(data)
        }

        assertEquals("categories", error.field)
    }

    @Test
    fun `merge rejects category ID collision with incompatible existing semantics`() {
        val imported = validData().categories.single()

        val typeError = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateCategoryMergeCollision(
                imported = imported,
                existingName = imported.name,
                existingType = "INCOME",
            )
        }
        val nameError = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateCategoryMergeCollision(
                imported = imported,
                existingName = "Transport",
                existingType = imported.type,
            )
        }

        assertEquals("category.id", typeError.field)
        assertEquals("category.id", nameError.field)
    }

    @Test
    fun `merge preserves compatible same ID and same name-type category behavior`() {
        val imported = validData().categories.single()

        assertDoesNotThrow {
            BackupSecurityPolicy.validateCategoryMergeCollision(
                imported = imported,
                existingName = imported.name,
                existingType = imported.type,
            )
        }
    }

    @Test
    fun `merge rejects budget month ID collision with a different year-month`() {
        val imported = validData().budgetMonths.single()

        val error = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateBudgetMonthMergeCollision(
                imported = imported,
                existingYearMonth = "2025-12",
            )
        }

        assertEquals("budgetMonth.id", error.field)
    }

    @Test
    fun `merge preserves compatible same ID and same year-month behavior`() {
        val imported = validData().budgetMonths.single()

        assertDoesNotThrow {
            BackupSecurityPolicy.validateBudgetMonthMergeCollision(
                imported = imported,
                existingYearMonth = imported.yearMonth,
            )
        }
    }

    @Test
    fun `merge detects a globally reused budget item ID outside the target month`() {
        val collision = BackupSecurityPolicy.hasBudgetItemMergeCollision(
            importedId = "item-in-another-existing-month",
            targetMonthId = "import-target-month",
            targetCategoryId = "expense-category",
            existingIds = setOf("item-in-another-existing-month"),
            existingMonthCategoryPairs = emptySet(),
        )

        assertEquals(true, collision)
    }

    @Test
    fun `new exports require a nonblank twelve character passphrase`() {
        val short = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateExportPassphrase("too-short".toCharArray())
        }
        val blank = assertThrows(BackupValidationException::class.java) {
            BackupSecurityPolicy.validateExportPassphrase("            ".toCharArray())
        }

        assertEquals("passphrase", short.field)
        assertEquals("passphrase", blank.field)
        assertDoesNotThrow {
            BackupSecurityPolicy.validateExportPassphrase("correct horse battery staple".toCharArray())
        }
    }

    @Test
    fun `legacy imports may retain a short nonblank passphrase`() {
        assertDoesNotThrow {
            BackupSecurityPolicy.validateImportPassphrase("old-pin".toCharArray())
        }
    }

    private fun validEncryptedEnvelope(): BackupDto = BackupDto(
        schemaVersion = BACKUP_SCHEMA_VERSION,
        appVersion = "1.0.0",
        exportedAt = "2026-08-25T12:00:00+06:30",
        encrypted = true,
        kdf = BackupKdfDto(
            algorithm = BackupCrypto.KDF_ALGORITHM,
            iterations = BackupCrypto.ITERATIONS,
            saltBase64 = Base64.getEncoder().encodeToString(ByteArray(BackupCrypto.SALT_BYTES)),
        ),
        cipher = BackupCipherDto(
            algorithm = BackupCrypto.CIPHER_ALGORITHM,
            ivBase64 = Base64.getEncoder().encodeToString(ByteArray(BackupCrypto.IV_BYTES)),
            tagBits = BackupCrypto.TAG_BITS,
        ),
        payloadBase64 = Base64.getEncoder().encodeToString(ByteArray(BackupCrypto.TAG_BYTES)),
    )

    private fun validData(): BackupDataDto = BackupDataDto(
        categories = listOf(
            BackupCategoryDto(
                id = "expense-category",
                name = "Food",
                type = "EXPENSE",
                isSeed = false,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
        transactions = listOf(
            BackupTransactionDto(
                id = "transaction-1",
                amountMinor = 1_000L,
                type = "EXPENSE",
                date = "2026-01-20",
                note = "Lunch",
                categoryId = "expense-category",
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
        budgetMonths = listOf(
            BackupBudgetMonthDto(
                id = "month-1",
                yearMonth = "2026-01",
                carryoverPoolMinor = 0L,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
        budgetItems = listOf(
            BackupBudgetItemDto(
                id = "item-1",
                budgetMonthId = "month-1",
                categoryId = "expense-category",
                plannedMinor = 2_000L,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
    )
}
