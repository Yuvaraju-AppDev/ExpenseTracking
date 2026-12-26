package com.example.expensetracking.core.model

/** What the money was spent on — the "Type" column of the sheet. */
data class Category(
    val id: String,
    val name: String,
    val emoji: String,
    /** ARGB colour used in charts, e.g. 0xFF2E7D32. */
    val colorArgb: Long,
    /** Expense categories show up for expenses, income categories for income. */
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val isArchived: Boolean = false,
)

/** Hidden system category used by every transfer (the database requires a category). */
const val TRANSFER_CATEGORY_ID = "cat_transfer"

/** Palette offered when creating categories; also used for seeded categories. */
object CategoryPalette {
    val colors: List<Long> = listOf(
        0xFF2E7D32, 0xFF1565C0, 0xFFC62828, 0xFF6A1B9A, 0xFFEF6C00, 0xFF00838F,
        0xFFAD1457, 0xFF4E342E, 0xFF558B2F, 0xFF283593, 0xFFF9A825, 0xFF37474F,
    )
}
