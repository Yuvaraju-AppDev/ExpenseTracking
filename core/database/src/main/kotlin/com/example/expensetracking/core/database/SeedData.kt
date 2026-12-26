package com.example.expensetracking.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Default accounts ("From") and categories ("Type"), based on the original Google Sheet.
 *
 * Category review (v2) compared with the sheet:
 * - Kept as they were: Grocery, Rent, Entertainment, Stationery, School Fee, Office Day, Investment.
 * - Renamed to say what they cover: Food → Food & Dining, Essential → Household & Essentials,
 *   Medicine → Medicine & Health, Clothing → Clothing & Shopping, OTT → OTT & Subscriptions,
 *   Gym → Gym & Fitness, Trip → Trip & Travel, Gift → Gifts & Donations, Due → EMI & Dues.
 * - Moved to income: Credit → "Credit & Refunds" (money coming in is not spending).
 * - Retired: Onetime. "One-time" describes how often something happens, not what it was for,
 *   so it is archived. Old entries keep it, and new one-off spends go under their real category or "Other".
 * - Added (common Indian household spends the sheet had no place for): Bills & Utilities,
 *   Transport & Fuel, Insurance, Personal Care, Family Support, plus income categories
 *   Salary, Interest & Dividends and Other Income.
 */
internal object SeedData {

    private data class SeedAccount(val id: String, val name: String, val type: String, val emoji: String)

    private data class SeedCategory(
        val id: String,
        val name: String,
        val emoji: String,
        val color: Long,
        val kind: String = EXPENSE,
    )

    private const val EXPENSE = "EXPENSE"
    private const val INCOME = "INCOME"

    private val accounts = listOf(
        SeedAccount("acc_sbi", "SBI", "BANK", "🏦"),
        SeedAccount("acc_hdfc", "HDFC", "BANK", "🏦"),
        SeedAccount("acc_icici", "ICICI", "BANK", "🏦"),
        SeedAccount("acc_cc", "Credit card", "CREDIT_CARD", "💳"),
        SeedAccount("acc_cash", "Hand cash", "CASH", "💵"),
    )

    /** Ordered roughly by how often a typical month uses them, so the most common chips come first. */
    private val categories = listOf(
        // Daily living
        SeedCategory("cat_food", "Food & Dining", "🍔", 0xFFEF6C00),
        SeedCategory("cat_grocery", "Grocery", "🛒", 0xFF558B2F),
        SeedCategory("cat_transport", "Transport & Fuel", "🚗", 0xFF1565C0),
        SeedCategory("cat_office_day", "Office Day", "💼", 0xFF37474F),
        SeedCategory("cat_essential", "Household & Essentials", "🧴", 0xFF00838F),
        // Monthly commitments
        SeedCategory("cat_rent", "Rent", "🏠", 0xFF4E342E),
        SeedCategory("cat_bills", "Bills & Utilities", "💡", 0xFFF9A825),
        SeedCategory("cat_due", "EMI & Dues", "🧾", 0xFFC62828),
        SeedCategory("cat_insurance", "Insurance", "🛡️", 0xFF283593),
        SeedCategory("cat_ott", "OTT & Subscriptions", "📺", 0xFF6A1B9A),
        SeedCategory("cat_gym", "Gym & Fitness", "🏋️", 0xFF2E7D32),
        // Health, family, education
        SeedCategory("cat_medicine", "Medicine & Health", "💊", 0xFFC62828),
        SeedCategory("cat_school_fee", "School Fee", "🎓", 0xFF1565C0),
        SeedCategory("cat_stationery", "Stationery", "✏️", 0xFFF9A825),
        SeedCategory("cat_family", "Family Support", "👪", 0xFF00838F),
        // Lifestyle
        SeedCategory("cat_clothing", "Clothing & Shopping", "👕", 0xFFAD1457),
        SeedCategory("cat_personal_care", "Personal Care", "💇", 0xFFAD1457),
        SeedCategory("cat_entertainment", "Entertainment", "🎬", 0xFF6A1B9A),
        SeedCategory("cat_trip", "Trip & Travel", "✈️", 0xFF00838F),
        SeedCategory("cat_gift", "Gifts & Donations", "🎁", 0xFFEF6C00),
        // Money
        SeedCategory("cat_investment", "Investment", "📈", 0xFF2E7D32),
        SeedCategory("cat_other", "Other", "📦", 0xFF37474F),
        // Income
        SeedCategory("cat_salary", "Salary", "💸", 0xFF2E7D32, INCOME),
        SeedCategory("cat_credit", "Credit & Refunds", "💰", 0xFF558B2F, INCOME),
        SeedCategory("cat_interest", "Interest & Dividends", "💹", 0xFF00838F, INCOME),
        SeedCategory("cat_other_income", "Other Income", "➕", 0xFF37474F, INCOME),
    )

    /** Categories from v1 that are no longer offered for new entries (old entries keep them). */
    private val retiredCategories = mapOf("cat_onetime" to "Onetime")

    /** v1 seed names, so the upgrade only renames categories the user hasn't renamed themselves. */
    private val v1Names = mapOf(
        "cat_food" to "Food",
        "cat_essential" to "Essential",
        "cat_medicine" to "Medicine",
        "cat_clothing" to "Clothing",
        "cat_ott" to "OTT",
        "cat_gym" to "Gym",
        "cat_trip" to "Trip",
        "cat_gift" to "Gift",
        "cat_due" to "Due",
        "cat_credit" to "Credit",
    )

    val callback = object : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            accounts.forEachIndexed { index, a -> insertAccount(db, a, index, now) }
            categories.forEachIndexed { index, c -> insertCategory(db, c, index, now) }
            insertCategory(db, transferCategory, TRANSFER_SORT_ORDER, now)
        }
    }

    /**
     * Every transfer points at this hidden category (the transactions table requires one).
     * It is never shown in category pickers or totals.
     */
    private val transferCategory = SeedCategory("cat_transfer", "Transfer", "🔁", 0xFF37474F, "TRANSFER")
    private const val TRANSFER_SORT_ORDER = 999

    /** v3 -> v4: Room adds the new columns and tables; this adds the transfer category. */
    class Migration3To4 : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            insertCategory(db, transferCategory, TRANSFER_SORT_ORDER, System.currentTimeMillis())
        }
    }

    /** v1 → v2: categories get a kind (expense/income) and the reviewed default list. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `categories` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'EXPENSE'")
            val now = System.currentTimeMillis()

            categories.forEachIndexed { index, c ->
                // Kind, order, emoji and colour always follow the new defaults.
                db.update(
                    "categories",
                    SQLiteDatabase.CONFLICT_IGNORE,
                    ContentValues().apply {
                        put("kind", c.kind)
                        put("sortOrder", index)
                        put("emoji", c.emoji)
                        put("colorArgb", c.color)
                        put("updatedAt", now)
                    },
                    "id = ?",
                    arrayOf(c.id),
                )
                // Rename only if it still has the original seeded name.
                v1Names[c.id]?.let { oldName ->
                    db.update(
                        "categories",
                        SQLiteDatabase.CONFLICT_IGNORE,
                        ContentValues().apply { put("name", c.name) },
                        "id = ? AND name = ?",
                        arrayOf(c.id, oldName),
                    )
                }
                // New categories are inserted, existing ones are left alone.
                insertCategory(db, c, index, now)
            }

            retiredCategories.keys.forEach { id ->
                db.update(
                    "categories",
                    SQLiteDatabase.CONFLICT_IGNORE,
                    ContentValues().apply {
                        put("isArchived", 1)
                        put("updatedAt", now)
                    },
                    "id = ?",
                    arrayOf(id),
                )
            }
        }
    }

    private fun insertAccount(db: SupportSQLiteDatabase, a: SeedAccount, index: Int, now: Long) {
        db.insert(
            "accounts",
            SQLiteDatabase.CONFLICT_IGNORE,
            ContentValues().apply {
                put("id", a.id)
                put("name", a.name)
                put("type", a.type)
                put("emoji", a.emoji)
                putNull("lastFourDigits")
                put("isArchived", 0)
                put("sortOrder", index)
                put("createdAt", now)
                put("updatedAt", now)
            },
        )
    }

    private fun insertCategory(db: SupportSQLiteDatabase, c: SeedCategory, index: Int, now: Long) {
        db.insert(
            "categories",
            SQLiteDatabase.CONFLICT_IGNORE,
            ContentValues().apply {
                put("id", c.id)
                put("name", c.name)
                put("emoji", c.emoji)
                put("colorArgb", c.color)
                put("kind", c.kind)
                put("isArchived", 0)
                put("sortOrder", index)
                put("createdAt", now)
                put("updatedAt", now)
            },
        )
    }
}
