package com.example.expensetracking.core.data.backup

import android.content.Context
import android.net.Uri
import com.example.expensetracking.core.common.AppDispatcher
import com.example.expensetracking.core.common.Dispatcher
import com.example.expensetracking.core.database.dao.AccountDao
import com.example.expensetracking.core.database.dao.BackupDao
import com.example.expensetracking.core.database.dao.BudgetDao
import com.example.expensetracking.core.database.dao.CategoryDao
import com.example.expensetracking.core.database.dao.TransactionDao
import com.example.expensetracking.core.database.entity.AccountEntity
import com.example.expensetracking.core.database.entity.BudgetEntity
import com.example.expensetracking.core.database.entity.CategoryEntity
import com.example.expensetracking.core.database.entity.TransactionEntity
import com.example.expensetracking.core.domain.repository.BackupResult
import com.example.expensetracking.core.domain.repository.BackupService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.security.GeneralSecurityException
import java.time.LocalDate
import javax.inject.Inject

/** Writes/reads files the user picked with the system file picker (no storage permission needed). */
internal class DefaultBackupService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val budgetDao: BudgetDao,
    private val backupDao: BackupDao,
    @param:Dispatcher(AppDispatcher.IO) private val io: CoroutineDispatcher,
) : BackupService {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun exportEncrypted(uri: String, password: CharArray): BackupResult = withContext(io) {
        runCatching {
            val snapshot = BackupFile(
                version = 1,
                accounts = accountDao.getAll().map(AccountDto::from),
                categories = categoryDao.getAll().map(CategoryDto::from),
                transactions = transactionDao.getAllRaw().map(TransactionDto::from),
                budgets = budgetDao.getAll().map { BudgetDto(it.categoryId, it.limitMinor, it.updatedAt) },
            )
            val bytes = BackupCodec.encrypt(json.encodeToString(BackupFile.serializer(), snapshot).toByteArray(), password)
            write(uri, bytes)
            BackupResult.Success(snapshot.transactions.count { !it.isDeleted })
        }.getOrElse { BackupResult.Failed(it.message ?: "Couldn't write the file") }
    }

    override suspend fun restoreEncrypted(uri: String, password: CharArray): BackupResult = withContext(io) {
        try {
            val bytes = context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() }
                ?: return@withContext BackupResult.Failed("Couldn't open the file")
            val snapshot = json.decodeFromString(BackupFile.serializer(), BackupCodec.decrypt(bytes, password).decodeToString())
            // Merge by id: entries already on this phone are updated, nothing is deleted.
            backupDao.restore(
                accounts = snapshot.accounts.map { it.toEntity() },
                categories = snapshot.categories.map { it.toEntity() },
                transactions = snapshot.transactions.map { it.toEntity() },
                budgets = snapshot.budgets.map { BudgetEntity(it.categoryId, it.limitMinor, it.updatedAt) },
            )
            BackupResult.Success(snapshot.transactions.count { !it.isDeleted })
        } catch (_: NotABackupException) {
            BackupResult.NotABackup
        } catch (_: GeneralSecurityException) {
            BackupResult.WrongPassword
        } catch (_: SerializationException) {
            BackupResult.NotABackup
        } catch (e: Exception) {
            BackupResult.Failed(e.message ?: "Restore failed")
        }
    }

    /** Same columns as the original Google Sheet, so it opens straight in Sheets or Excel. */
    override suspend fun exportCsv(uri: String): BackupResult = withContext(io) {
        runCatching {
            val rows = transactionDao.getAllWithRelations()
            val csv = buildString {
                appendLine("Date,Type,Amount,From,To,Category,For")
                rows.forEach { r ->
                    val t = r.transaction
                    val type = when {
                        t.kind == "INCOME" && r.category.kind == "EXPENSE" -> "Refund"
                        else -> t.kind.lowercase().replaceFirstChar { it.uppercase() }
                    }
                    listOf(
                        LocalDate.ofEpochDay(t.dateEpochDay).toString(),
                        type,
                        BigDecimal.valueOf(t.amountMinor, 2).toPlainString(),
                        r.account.name,
                        r.toAccount?.name.orEmpty(),
                        if (t.kind == "TRANSFER") "" else r.category.name,
                        t.note,
                    ).joinTo(this, ",") { field -> escape(field) }
                    appendLine()
                }
            }
            write(uri, csv.toByteArray())
            BackupResult.Success(rows.size)
        }.getOrElse { BackupResult.Failed(it.message ?: "Couldn't write the file") }
    }

    private fun write(uri: String, bytes: ByteArray) {
        val stream = context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: error("Couldn't open the file")
        stream.use { it.write(bytes) }
    }

    private fun escape(field: String): String {
        // Also neutralise spreadsheet formulas ("=...") in free text.
        val safe = if (field.firstOrNull() in listOf('=', '+', '-', '@') && field.toBigDecimalOrNull() == null) "'$field" else field
        return if (safe.any { it == ',' || it == '"' || it == '\n' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}

@Serializable
internal data class BackupFile(
    val version: Int,
    val accounts: List<AccountDto>,
    val categories: List<CategoryDto>,
    val transactions: List<TransactionDto>,
    val budgets: List<BudgetDto> = emptyList(),
)

@Serializable
internal data class AccountDto(
    val id: String, val name: String, val type: String, val emoji: String, val lastFourDigits: String?,
    val isArchived: Boolean, val sortOrder: Int, val createdAt: Long, val updatedAt: Long,
) {
    fun toEntity() = AccountEntity(id, name, type, emoji, lastFourDigits, isArchived, sortOrder, createdAt, updatedAt)

    companion object {
        fun from(e: AccountEntity) = AccountDto(e.id, e.name, e.type, e.emoji, e.lastFourDigits, e.isArchived, e.sortOrder, e.createdAt, e.updatedAt)
    }
}

@Serializable
internal data class CategoryDto(
    val id: String, val name: String, val emoji: String, val colorArgb: Long, val kind: String,
    val isArchived: Boolean, val sortOrder: Int, val createdAt: Long, val updatedAt: Long,
) {
    fun toEntity() = CategoryEntity(
        id = id, name = name, emoji = emoji, colorArgb = colorArgb, kind = kind,
        isArchived = isArchived, sortOrder = sortOrder, createdAt = createdAt, updatedAt = updatedAt,
    )

    companion object {
        fun from(e: CategoryEntity) = CategoryDto(e.id, e.name, e.emoji, e.colorArgb, e.kind, e.isArchived, e.sortOrder, e.createdAt, e.updatedAt)
    }
}

@Serializable
internal data class TransactionDto(
    val id: String, val amountMinor: Long, val kind: String, val accountId: String, val categoryId: String,
    val dateEpochDay: Long, val note: String, val createdAt: Long, val updatedAt: Long, val isDeleted: Boolean,
    val toAccountId: String? = null, val refundOfId: String? = null,
) {
    fun toEntity() = TransactionEntity(
        id, amountMinor, kind, accountId, categoryId, dateEpochDay, note, createdAt, updatedAt, isDeleted, toAccountId, refundOfId,
    )

    companion object {
        fun from(e: TransactionEntity) = TransactionDto(
            e.id, e.amountMinor, e.kind, e.accountId, e.categoryId, e.dateEpochDay, e.note, e.createdAt, e.updatedAt,
            e.isDeleted, e.toAccountId, e.refundOfId,
        )
    }
}

@Serializable
internal data class BudgetDto(val categoryId: String, val limitMinor: Long, val updatedAt: Long)
