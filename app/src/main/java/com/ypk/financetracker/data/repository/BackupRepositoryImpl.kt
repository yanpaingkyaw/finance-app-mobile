package com.ypk.financetracker.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.ypk.financetracker.data.backup.BACKUP_SCHEMA_VERSION
import com.ypk.financetracker.data.backup.BackupBudgetItemDto
import com.ypk.financetracker.data.backup.BackupBudgetMonthDto
import com.ypk.financetracker.data.backup.BackupCategoryDto
import com.ypk.financetracker.data.backup.BackupCipherDto
import com.ypk.financetracker.data.backup.BackupCrypto
import com.ypk.financetracker.data.backup.BackupDataDto
import com.ypk.financetracker.data.backup.BackupDto
import com.ypk.financetracker.data.backup.BackupKdfDto
import com.ypk.financetracker.data.backup.BackupSerializer
import com.ypk.financetracker.data.backup.BackupTransactionDto
import com.ypk.financetracker.data.local.DateEpochs
import com.ypk.financetracker.data.local.FinanceDatabase
import com.ypk.financetracker.data.local.dao.BudgetItemDao
import com.ypk.financetracker.data.local.dao.BudgetMonthDao
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.dao.TransactionDao
import com.ypk.financetracker.data.local.entity.BudgetItemEntity
import com.ypk.financetracker.data.local.entity.BudgetMonthEntity
import com.ypk.financetracker.data.local.entity.CategoryEntity
import com.ypk.financetracker.data.local.entity.TransactionEntity
import com.ypk.financetracker.di.IoDispatcher
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.ImportMode
import com.ypk.financetracker.domain.model.ImportSummary
import com.ypk.financetracker.domain.repository.BackupRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class BackupRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FinanceDatabase,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val budgetMonthDao: BudgetMonthDao,
    private val budgetItemDao: BudgetItemDao,
    private val serializer: BackupSerializer,
    private val crypto: BackupCrypto,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : BackupRepository {

    override suspend fun export(
        targetUri: String,
        passphrase: String?,
        appVersion: String,
    ): Result<Unit> = withContext(ioDispatcher) {
        try {
            val target = Uri.parse(targetUri)
            val data = snapshotData()
            val exportedAt = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            val document: BackupDto = if (passphrase.isNullOrEmpty()) {
                BackupDto(
                    schemaVersion = BACKUP_SCHEMA_VERSION,
                    appVersion = appVersion,
                    exportedAt = exportedAt,
                    currency = "MMK",
                    encrypted = false,
                    data = data,
                )
            } else {
                val plaintext = serializer.encodeData(data).encodeToByteArray()
                val encrypted = crypto.encrypt(plaintext, passphrase.toCharArray())
                BackupDto(
                    schemaVersion = BACKUP_SCHEMA_VERSION,
                    appVersion = appVersion,
                    exportedAt = exportedAt,
                    currency = "MMK",
                    encrypted = true,
                    kdf = BackupKdfDto(
                        algorithm = BackupCrypto.KDF_ALGORITHM,
                        iterations = encrypted.iterations,
                        saltBase64 = encrypted.saltBase64,
                    ),
                    cipher = BackupCipherDto(
                        algorithm = BackupCrypto.CIPHER_ALGORITHM,
                        ivBase64 = encrypted.ivBase64,
                        tagBits = BackupCrypto.TAG_BITS,
                    ),
                    payloadBase64 = encrypted.payloadBase64,
                )
            }
            val json = serializer.encode(document)
            context.contentResolver.openOutputStream(target)?.use { out ->
                out.write(json.encodeToByteArray())
                out.flush()
            } ?: return@withContext Result.Failure(
                DomainError.Validation(field = "target", reason = "Unable to open export destination"),
            )
            Result.Success(Unit)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    override suspend fun import(
        sourceUri: String,
        mode: ImportMode,
        passphrase: String?,
    ): Result<ImportSummary> = withContext(ioDispatcher) {
        try {
            val source = Uri.parse(sourceUri)
            val raw = readUriCapped(source)
                ?: return@withContext Result.Failure(
                    DomainError.Validation(field = "source", reason = "Unable to read import file"),
                )
            if (raw.size > MAX_BACKUP_BYTES) {
                return@withContext Result.Failure(
                    DomainError.Validation(field = "source", reason = "Backup exceeds 50 MB limit"),
                )
            }
            val text = raw.decodeToString()
            val envelope = try {
                serializer.decode(text)
            } catch (_: Throwable) {
                return@withContext Result.Failure(DomainError.InvalidBackupFile)
            }

            if (envelope.schemaVersion > BACKUP_SCHEMA_VERSION) {
                return@withContext Result.Failure(DomainError.UnsupportedBackupVersion)
            }

            val data = try {
                resolveData(envelope, passphrase)
            } catch (_: BackupValidationException) {
                return@withContext Result.Failure(DomainError.InvalidBackupFile)
            } catch (_: Throwable) {
                return@withContext Result.Failure(DomainError.InvalidBackupFile)
            }

            val validationError = validateData(data)
            if (validationError != null) {
                return@withContext Result.Failure(validationError)
            }

            val summary = db.withTransaction {
                when (mode) {
                    ImportMode.REPLACE -> importReplace(data)
                    ImportMode.MERGE -> importMerge(data)
                }
            }
            Result.Success(summary)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    override suspend fun eraseAll(): Result<Unit> = withContext(ioDispatcher) {
        try {
            db.withTransaction {
                db.eraseAllAndReseed()
            }
            Result.Success(Unit)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    private suspend fun snapshotData(): BackupDataDto {
        val categories = categoryDao.getAll().map {
            BackupCategoryDto(
                id = it.id,
                name = it.name,
                type = it.type,
                isSeed = it.isSeed,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt,
            )
        }
        val transactions = transactionDao.getAll().map {
            BackupTransactionDto(
                id = it.id,
                amountMinor = it.amountMinor,
                type = it.type,
                date = DateEpochs.formatDate(it.dateEpochDay),
                note = it.note,
                categoryId = it.categoryId,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt,
            )
        }
        val budgetMonths = budgetMonthDao.getAll().map {
            BackupBudgetMonthDto(
                id = it.id,
                yearMonth = it.yearMonth,
                carryoverPoolMinor = it.carryoverPoolMinor,
                closedAt = it.closedAt,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt,
            )
        }
        val budgetItems = budgetItemDao.getAll().map {
            BackupBudgetItemDto(
                id = it.id,
                budgetMonthId = it.budgetMonthId,
                categoryId = it.categoryId,
                plannedMinor = it.plannedMinor,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt,
            )
        }
        return BackupDataDto(
            categories = categories,
            transactions = transactions,
            budgetMonths = budgetMonths,
            budgetItems = budgetItems,
        )
    }

    private fun resolveData(envelope: BackupDto, passphrase: String?): BackupDataDto {
        if (!envelope.encrypted) {
            return envelope.data ?: throw BackupValidationException("data")
        }
        if (passphrase.isNullOrEmpty()) {
            throw BackupValidationException("passphrase")
        }
        val kdf = envelope.kdf ?: throw BackupValidationException("kdf")
        val cipher = envelope.cipher ?: throw BackupValidationException("cipher")
        val payload = envelope.payloadBase64 ?: throw BackupValidationException("payloadBase64")
        val plaintext = crypto.decrypt(
            payloadBase64 = payload,
            saltBase64 = kdf.saltBase64,
            ivBase64 = cipher.ivBase64,
            iterations = kdf.iterations,
            passphrase = passphrase.toCharArray(),
        )
        return serializer.decodeData(plaintext.decodeToString())
    }

    private fun validateData(data: BackupDataDto): DomainError? {
        for (c in data.categories) {
            if (c.id.isBlank()) return DomainError.InvalidBackupFile
            if (c.type != "INCOME" && c.type != "EXPENSE") return DomainError.InvalidBackupFile
            if (c.name.isBlank() || c.name.length > 50) return DomainError.InvalidBackupFile
        }
        val categoryIds = data.categories.map { it.id }.toSet()
        for (t in data.transactions) {
            if (t.id.isBlank()) return DomainError.InvalidBackupFile
            if (t.amountMinor <= 0L) return DomainError.InvalidBackupFile
            if (t.categoryId !in categoryIds) return DomainError.InvalidBackupFile
            try {
                DateEpochs.parseBackupDate(t.date)
            } catch (_: Throwable) {
                return DomainError.InvalidBackupFile
            }
        }
        val monthIds = data.budgetMonths.map { it.id }.toSet()
        for (m in data.budgetMonths) {
            if (m.id.isBlank()) return DomainError.InvalidBackupFile
            if (!DateEpochs.isValidYearMonth(m.yearMonth)) return DomainError.InvalidBackupFile
            if (m.carryoverPoolMinor < 0L) return DomainError.InvalidBackupFile
        }
        for (i in data.budgetItems) {
            if (i.id.isBlank()) return DomainError.InvalidBackupFile
            if (i.budgetMonthId !in monthIds) return DomainError.InvalidBackupFile
            if (i.categoryId !in categoryIds) return DomainError.InvalidBackupFile
            if (i.plannedMinor < 0L) return DomainError.InvalidBackupFile
        }
        return null
    }

    private suspend fun importReplace(data: BackupDataDto): ImportSummary {
        transactionDao.deleteAll()
        budgetItemDao.deleteAll()
        budgetMonthDao.deleteAll()
        categoryDao.deleteAll()
        insertAll(data)
        return ImportSummary(
            categoriesInserted = data.categories.size,
            transactionsInserted = data.transactions.size,
            budgetMonthsInserted = data.budgetMonths.size,
            budgetItemsInserted = data.budgetItems.size,
            skipped = 0,
        )
    }

    private suspend fun importMerge(data: BackupDataDto): ImportSummary {
        val idRemap = mutableMapOf<String, String>()
        var categoriesInserted = 0
        var skipped = 0

        for (c in data.categories) {
            val existingById = categoryDao.getById(c.id)
            if (existingById != null) {
                idRemap[c.id] = existingById.id
                skipped++
                continue
            }
            val existingByNameType = categoryDao.getByNameType(c.name, c.type)
            if (existingByNameType != null) {
                idRemap[c.id] = existingByNameType.id
                skipped++
                continue
            }
            categoryDao.insert(
                CategoryEntity(
                    id = c.id,
                    name = c.name,
                    type = c.type,
                    isSeed = c.isSeed,
                    createdAt = c.createdAt,
                    updatedAt = c.updatedAt,
                ),
            )
            idRemap[c.id] = c.id
            categoriesInserted++
        }

        fun mapCategory(id: String): String = idRemap[id] ?: id

        var transactionsInserted = 0
        for (t in data.transactions) {
            if (transactionDao.getById(t.id) != null) {
                skipped++
                continue
            }
            val inserted = transactionDao.insertIgnore(
                TransactionEntity(
                    id = t.id,
                    amountMinor = t.amountMinor,
                    type = t.type,
                    dateEpochDay = DateEpochs.parseBackupDate(t.date),
                    note = normalizeNote(t.note),
                    categoryId = mapCategory(t.categoryId),
                    createdAt = t.createdAt,
                    updatedAt = t.updatedAt,
                ),
            )
            if (inserted == -1L) skipped++ else transactionsInserted++
        }

        var budgetMonthsInserted = 0
        for (m in data.budgetMonths) {
            if (budgetMonthDao.getByYearMonth(m.yearMonth) != null ||
                budgetMonthDao.getById(m.id) != null
            ) {
                skipped++
                continue
            }
            val inserted = budgetMonthDao.insertIgnore(
                BudgetMonthEntity(
                    id = m.id,
                    yearMonth = m.yearMonth,
                    carryoverPoolMinor = m.carryoverPoolMinor,
                    closedAt = m.closedAt,
                    createdAt = m.createdAt,
                    updatedAt = m.updatedAt,
                ),
            )
            if (inserted == -1L) skipped++ else budgetMonthsInserted++
        }

        val monthIdRemap = mutableMapOf<String, String>()
        for (m in data.budgetMonths) {
            val byYm = budgetMonthDao.getByYearMonth(m.yearMonth)
            monthIdRemap[m.id] = byYm?.id ?: m.id
        }

        var budgetItemsInserted = 0
        for (i in data.budgetItems) {
            val monthId = monthIdRemap[i.budgetMonthId] ?: i.budgetMonthId
            val categoryId = mapCategory(i.categoryId)
            val existingItems = budgetItemDao.getForMonth(monthId)
            if (existingItems.any { it.id == i.id || it.categoryId == categoryId }) {
                skipped++
                continue
            }
            val inserted = budgetItemDao.insertIgnore(
                BudgetItemEntity(
                    id = i.id,
                    budgetMonthId = monthId,
                    categoryId = categoryId,
                    plannedMinor = i.plannedMinor,
                    createdAt = i.createdAt,
                    updatedAt = i.updatedAt,
                ),
            )
            if (inserted == -1L) skipped++ else budgetItemsInserted++
        }

        return ImportSummary(
            categoriesInserted = categoriesInserted,
            transactionsInserted = transactionsInserted,
            budgetMonthsInserted = budgetMonthsInserted,
            budgetItemsInserted = budgetItemsInserted,
            skipped = skipped,
        )
    }

    private suspend fun insertAll(data: BackupDataDto) {
        if (data.categories.isNotEmpty()) {
            categoryDao.insertAll(
                data.categories.map {
                    CategoryEntity(
                        id = it.id,
                        name = it.name,
                        type = it.type,
                        isSeed = it.isSeed,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
            )
        }
        if (data.budgetMonths.isNotEmpty()) {
            for (m in data.budgetMonths) {
                budgetMonthDao.insert(
                    BudgetMonthEntity(
                        id = m.id,
                        yearMonth = m.yearMonth,
                        carryoverPoolMinor = m.carryoverPoolMinor,
                        closedAt = m.closedAt,
                        createdAt = m.createdAt,
                        updatedAt = m.updatedAt,
                    ),
                )
            }
        }
        if (data.budgetItems.isNotEmpty()) {
            budgetItemDao.insertAll(
                data.budgetItems.map {
                    BudgetItemEntity(
                        id = it.id,
                        budgetMonthId = it.budgetMonthId,
                        categoryId = it.categoryId,
                        plannedMinor = it.plannedMinor,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
            )
        }
        if (data.transactions.isNotEmpty()) {
            transactionDao.insertAll(
                data.transactions.map {
                    TransactionEntity(
                        id = it.id,
                        amountMinor = it.amountMinor,
                        type = it.type,
                        dateEpochDay = DateEpochs.parseBackupDate(it.date),
                        note = normalizeNote(it.note),
                        categoryId = it.categoryId,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
            )
        }
    }

    private fun readUriCapped(uri: Uri): ByteArray? {
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedInputStream(input).use { buffered ->
                val buffer = ByteArray(DEFAULT_BUFFER)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = buffered.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BACKUP_BYTES) {
                        return ByteArray(MAX_BACKUP_BYTES + 1)
                    }
                    out.write(buffer, 0, read)
                }
                return out.toByteArray()
            }
        }
        return null
    }

    private class BackupValidationException(val field: String) : RuntimeException(field)

    private companion object {
        const val MAX_BACKUP_BYTES = 50 * 1024 * 1024
        const val DEFAULT_BUFFER = 8 * 1024
    }
}
