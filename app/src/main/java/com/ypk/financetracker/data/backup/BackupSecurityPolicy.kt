package com.ypk.financetracker.data.backup

import com.ypk.financetracker.data.local.DateEpochs
import java.nio.charset.StandardCharsets
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.format.DateTimeParseException
import java.util.Base64

/**
 * Resource and semantic limits for backup documents.
 *
 * Backups are untrusted input. These checks intentionally run before a database transaction and,
 * for encrypted documents, before the caller performs attacker-tunable cryptographic work.
 */
internal object BackupSecurityPolicy {
    const val MAX_BACKUP_BYTES = 50 * 1024 * 1024
    const val MAX_DECRYPTED_PAYLOAD_BYTES = 38 * 1024 * 1024
    const val MAX_PAYLOAD_BASE64_CHARS = 50 * 1024 * 1024

    const val MAX_CATEGORIES = 10_000
    const val MAX_TRANSACTIONS = 200_000
    const val MAX_BUDGET_MONTHS = 1_200
    const val MAX_BUDGET_ITEMS = 200_000
    const val MAX_TOTAL_RECORDS = 250_000

    const val MAX_ID_LENGTH = 128
    const val MAX_APP_VERSION_LENGTH = 100
    const val MAX_CATEGORY_NAME_LENGTH = 50
    const val MAX_NOTE_LENGTH = 200
    const val MAX_MONEY_MINOR = 10_000_000_000_000L
    const val MIN_EXPORT_PASSPHRASE_LENGTH = 12
    const val MAX_PASSPHRASE_LENGTH = 128
    const val AAD_VERSION = 1

    private val base64 = Base64.getDecoder()

    fun validateEnvelope(envelope: BackupDto) {
        requireBackup(envelope.schemaVersion == BACKUP_SCHEMA_VERSION, "schemaVersion")
        requireBackup(
            envelope.appVersion.isNotBlank() &&
                envelope.appVersion.length <= MAX_APP_VERSION_LENGTH,
            "appVersion",
        )
        requireBackup(envelope.currency == "MMK", "currency")
        try {
            OffsetDateTime.parse(envelope.exportedAt)
        } catch (_: DateTimeParseException) {
            throw BackupValidationException("exportedAt")
        }

        if (envelope.encrypted) {
            requireBackup(envelope.data == null, "data")
            val kdf = envelope.kdf ?: throw BackupValidationException("kdf")
            val cipher = envelope.cipher ?: throw BackupValidationException("cipher")
            val payload = envelope.payloadBase64
                ?: throw BackupValidationException("payloadBase64")

            requireBackup(kdf.algorithm == BackupCrypto.KDF_ALGORITHM, "kdf.algorithm")
            // Version 1 has exactly one supported work factor. An allowlist prevents a backup from
            // turning this field into an attacker-controlled CPU dial.
            requireBackup(kdf.iterations == BackupCrypto.ITERATIONS, "kdf.iterations")
            decodeBase64Exact(
                kdf.saltBase64,
                BackupCrypto.SALT_BYTES,
                "kdf.saltBase64",
            ).fill(0)

            requireBackup(cipher.algorithm == BackupCrypto.CIPHER_ALGORITHM, "cipher.algorithm")
            requireBackup(cipher.tagBits == BackupCrypto.TAG_BITS, "cipher.tagBits")
            requireBackup(
                cipher.aadVersion == null || cipher.aadVersion == AAD_VERSION,
                "cipher.aadVersion",
            )
            decodeBase64Exact(
                cipher.ivBase64,
                BackupCrypto.IV_BYTES,
                "cipher.ivBase64",
            ).fill(0)
            validatePayloadBase64(payload)
        } else {
            requireBackup(envelope.data != null, "data")
            requireBackup(envelope.kdf == null, "kdf")
            requireBackup(envelope.cipher == null, "cipher")
            requireBackup(envelope.payloadBase64 == null, "payloadBase64")
        }
    }

    fun validateData(data: BackupDataDto) {
        requireBackup(data.categories.size <= MAX_CATEGORIES, "categories")
        requireBackup(data.transactions.size <= MAX_TRANSACTIONS, "transactions")
        requireBackup(data.budgetMonths.size <= MAX_BUDGET_MONTHS, "budgetMonths")
        requireBackup(data.budgetItems.size <= MAX_BUDGET_ITEMS, "budgetItems")
        val totalRecords = listOf(
            data.categories.size,
            data.transactions.size,
            data.budgetMonths.size,
            data.budgetItems.size,
        ).fold(0L) { total, count -> checkedAdd(total, count.toLong(), "recordCount") }
        requireBackup(totalRecords <= MAX_TOTAL_RECORDS, "recordCount")

        val categoryById = HashMap<String, BackupCategoryDto>(data.categories.size)
        val categoryNameTypes = HashSet<Pair<String, String>>(data.categories.size)
        for (category in data.categories) {
            validateId(category.id, "category.id")
            requireBackup(categoryById.put(category.id, category) == null, "category.id")
            requireBackup(
                category.type == "INCOME" || category.type == "EXPENSE",
                "category.type",
            )
            requireBackup(
                category.name.isNotBlank() &&
                    category.name == category.name.trim() &&
                    category.name.length <= MAX_CATEGORY_NAME_LENGTH,
                "category.name",
            )
            requireBackup(
                categoryNameTypes.add(category.name to category.type),
                "category.name",
            )
            validateTimestamps(category.createdAt, category.updatedAt, null, "category")
        }

        val transactionIds = HashSet<String>(data.transactions.size)
        var totalTransactionAmount = 0L
        for (transaction in data.transactions) {
            validateId(transaction.id, "transaction.id")
            requireBackup(transactionIds.add(transaction.id), "transaction.id")
            requireMoney(transaction.amountMinor, allowZero = false, "transaction.amountMinor")
            totalTransactionAmount = checkedAdd(
                totalTransactionAmount,
                transaction.amountMinor,
                "transaction.amountMinor",
            )
            requireBackup(
                transaction.type == "INCOME" || transaction.type == "EXPENSE",
                "transaction.type",
            )
            val category = categoryById[transaction.categoryId]
                ?: throw BackupValidationException("transaction.categoryId")
            requireBackup(transaction.type == category.type, "transaction.type")
            validateBackupDate(transaction.date)
            requireBackup(
                transaction.note == null || transaction.note.length <= MAX_NOTE_LENGTH,
                "transaction.note",
            )
            validateTimestamps(
                transaction.createdAt,
                transaction.updatedAt,
                null,
                "transaction",
            )
        }

        val monthById = HashMap<String, BackupBudgetMonthDto>(data.budgetMonths.size)
        val yearMonths = HashSet<String>(data.budgetMonths.size)
        var totalCarryover = 0L
        for (month in data.budgetMonths) {
            validateId(month.id, "budgetMonth.id")
            requireBackup(monthById.put(month.id, month) == null, "budgetMonth.id")
            try {
                YearMonth.parse(month.yearMonth)
            } catch (_: DateTimeParseException) {
                throw BackupValidationException("budgetMonth.yearMonth")
            }
            requireBackup(yearMonths.add(month.yearMonth), "budgetMonth.yearMonth")
            requireMoney(month.carryoverPoolMinor, allowZero = true, "budgetMonth.carryoverPoolMinor")
            totalCarryover = checkedAdd(
                totalCarryover,
                month.carryoverPoolMinor,
                "budgetMonth.carryoverPoolMinor",
            )
            validateTimestamps(month.createdAt, month.updatedAt, month.closedAt, "budgetMonth")
        }

        val budgetItemIds = HashSet<String>(data.budgetItems.size)
        val monthCategoryPairs = HashSet<String>(data.budgetItems.size)
        var totalPlanned = 0L
        for (item in data.budgetItems) {
            validateId(item.id, "budgetItem.id")
            requireBackup(budgetItemIds.add(item.id), "budgetItem.id")
            requireBackup(monthById.containsKey(item.budgetMonthId), "budgetItem.budgetMonthId")
            val category = categoryById[item.categoryId]
                ?: throw BackupValidationException("budgetItem.categoryId")
            requireBackup(category.type == "EXPENSE", "budgetItem.categoryId")
            requireBackup(
                monthCategoryPairs.add("${item.budgetMonthId}\u0000${item.categoryId}"),
                "budgetItem.categoryId",
            )
            requireMoney(item.plannedMinor, allowZero = true, "budgetItem.plannedMinor")
            totalPlanned = checkedAdd(totalPlanned, item.plannedMinor, "budgetItem.plannedMinor")
            validateTimestamps(item.createdAt, item.updatedAt, null, "budgetItem")
        }
    }

    /** Ensures merge-mode ID reuse cannot change the meaning of an imported category. */
    fun validateCategoryMergeCollision(
        imported: BackupCategoryDto,
        existingName: String,
        existingType: String,
    ) {
        requireBackup(imported.name == existingName, "category.id")
        requireBackup(imported.type == existingType, "category.id")
    }

    /** Ensures merge-mode ID reuse cannot attach imported items to a different budget month. */
    fun validateBudgetMonthMergeCollision(
        imported: BackupBudgetMonthDto,
        existingYearMonth: String,
    ) {
        requireBackup(imported.yearMonth == existingYearMonth, "budgetMonth.id")
    }

    /** Merge treats either global ID reuse or target month/category reuse as an existing item. */
    fun hasBudgetItemMergeCollision(
        importedId: String,
        targetMonthId: String,
        targetCategoryId: String,
        existingIds: Set<String>,
        existingMonthCategoryPairs: Set<String>,
    ): Boolean =
        importedId in existingIds ||
            "$targetMonthId\u0000$targetCategoryId" in existingMonthCategoryPairs

    fun validateExportPassphrase(passphrase: CharArray) {
        requireBackup(
            passphrase.size in MIN_EXPORT_PASSPHRASE_LENGTH..MAX_PASSPHRASE_LENGTH &&
                passphrase.any { !it.isWhitespace() },
            "passphrase",
        )
    }

    fun validateImportPassphrase(passphrase: CharArray) {
        // Old backups may legitimately use a short passphrase, so imports enforce only resource
        // and blank-value limits. New exports use the stronger policy above.
        requireBackup(
            passphrase.isNotEmpty() &&
                passphrase.size <= MAX_PASSPHRASE_LENGTH &&
                passphrase.any { !it.isWhitespace() },
            "passphrase",
        )
    }

    fun validatePayloadBase64(payloadBase64: String) {
        requireBackup(
            payloadBase64.length in MIN_GCM_PAYLOAD_BASE64_CHARS..MAX_PAYLOAD_BASE64_CHARS,
            "payloadBase64",
        )
        val maximumDecodedBytes = decodedBase64UpperBound(payloadBase64.length)
        requireBackup(
            maximumDecodedBytes <= MAX_DECRYPTED_PAYLOAD_BYTES + BackupCrypto.TAG_BYTES,
            "payloadBase64",
        )
    }

    fun decodePayloadBase64(payloadBase64: String): ByteArray {
        validatePayloadBase64(payloadBase64)
        val decoded = decodeBase64(payloadBase64, "payloadBase64")
        requireBackup(
            decoded.size in BackupCrypto.TAG_BYTES..
                (MAX_DECRYPTED_PAYLOAD_BYTES + BackupCrypto.TAG_BYTES),
            "payloadBase64",
        )
        return decoded
    }

    fun decodeBase64Exact(value: String, expectedBytes: Int, field: String): ByteArray {
        // Reject oversized values before allocating their decoded representation.
        requireBackup(value.length <= encodedBase64Length(expectedBytes), field)
        val decoded = decodeBase64(value, field)
        if (decoded.size != expectedBytes) {
            decoded.fill(0)
            throw BackupValidationException(field)
        }
        return decoded
    }

    fun backupAad(envelope: BackupDto): ByteArray {
        requireBackup(envelope.cipher?.aadVersion == AAD_VERSION, "cipher.aadVersion")
        return backupAad(
            schemaVersion = envelope.schemaVersion,
            appVersion = envelope.appVersion,
            exportedAt = envelope.exportedAt,
            currency = envelope.currency,
        )
    }

    fun backupAad(
        schemaVersion: Int,
        appVersion: String,
        exportedAt: String,
        currency: String,
    ): ByteArray {
        val fields = listOf(
            "finance-tracker-backup-aad-v$AAD_VERSION",
            schemaVersion.toString(),
            appVersion,
            exportedAt,
            currency,
        )
        return buildString {
            fields.forEach { field ->
                val encodedLength = field.toByteArray(StandardCharsets.UTF_8).size
                append(encodedLength).append(':').append(field)
            }
        }.toByteArray(StandardCharsets.UTF_8)
    }

    private fun validateBackupDate(value: String) {
        try {
            DateEpochs.parseBackupDate(value)
        } catch (_: DateTimeParseException) {
            throw BackupValidationException("transaction.date")
        }
    }

    private fun validateId(value: String, field: String) {
        requireBackup(value.isNotBlank() && value.length <= MAX_ID_LENGTH, field)
    }

    private fun validateTimestamps(
        createdAt: Long,
        updatedAt: Long,
        closedAt: Long?,
        field: String,
    ) {
        requireBackup(createdAt >= 0L, "$field.createdAt")
        requireBackup(updatedAt >= createdAt, "$field.updatedAt")
        requireBackup(closedAt == null || closedAt >= createdAt, "$field.closedAt")
    }

    private fun requireMoney(value: Long, allowZero: Boolean, field: String) {
        val minimum = if (allowZero) 0L else 1L
        requireBackup(value in minimum..MAX_MONEY_MINOR, field)
    }

    private fun checkedAdd(left: Long, right: Long, field: String): Long = try {
        Math.addExact(left, right)
    } catch (_: ArithmeticException) {
        throw BackupValidationException(field)
    }

    private fun decodeBase64(value: String, field: String): ByteArray = try {
        base64.decode(value)
    } catch (_: IllegalArgumentException) {
        throw BackupValidationException(field)
    }

    private fun decodedBase64UpperBound(encodedChars: Int): Int =
        ((encodedChars.toLong() + 3L) / 4L * 3L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private fun encodedBase64Length(bytes: Int): Int = ((bytes + 2) / 3) * 4

    private fun requireBackup(condition: Boolean, field: String) {
        if (!condition) throw BackupValidationException(field)
    }

    private const val MIN_GCM_PAYLOAD_BASE64_CHARS = 24
}

internal class BackupValidationException(val field: String) : RuntimeException(field)
