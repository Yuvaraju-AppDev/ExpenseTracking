package com.example.expensetracking.core.database.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Sync-ready by design: string UUID ids, [updatedAt] and a soft-delete
 * tombstone ([isDeleted]) let a future Firebase/Supabase sync merge changes.
 */
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("accountId"), Index("categoryId"), Index("dateEpochDay")],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    /** Amount in minor units (paise). */
    val amountMinor: Long,
    /** [com.example.expensetracking.core.model.TransactionKind] name. */
    val kind: String,
    val accountId: String,
    val categoryId: String,
    val dateEpochDay: Long,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    /** Destination account of a TRANSFER (no foreign key: added in v4 by auto-migration). */
    val toAccountId: String? = null,
    /** For refunds: the expense this gives money back for. */
    val refundOfId: String? = null,
)

data class TransactionWithRelations(
    @Embedded val transaction: TransactionEntity,
    @Relation(parentColumn = "accountId", entityColumn = "id")
    val account: AccountEntity,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity,
    @Relation(parentColumn = "toAccountId", entityColumn = "id")
    val toAccount: AccountEntity?,
)
