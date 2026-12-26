package com.example.expensetracking.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ExpenseDatabase::class.java)

    @Test
    fun migrate1To2_reworksCategories_andKeepsEntries() {
        helper.createDatabase(DB, 1).use { db ->
            // A v1 install: original sheet categories, one renamed by the user, one entry.
            listOf("cat_food" to "Food", "cat_credit" to "Credit", "cat_onetime" to "Onetime", "cat_gym" to "My Gym")
                .forEachIndexed { i, (id, name) ->
                    db.execSQL(
                        "INSERT INTO categories VALUES ('$id', '$name', 'x', 0, 0, $i, 0, 0)",
                    )
                }
            db.execSQL("INSERT INTO accounts VALUES ('acc_hdfc', 'HDFC', 'BANK', 'x', NULL, 0, 0, 0, 0)")
            db.execSQL(
                "INSERT INTO transactions VALUES ('t1', 125050, 'EXPENSE', 'acc_hdfc', 'cat_food', 20448, 'Dinner', 0, 0, 0)",
            )
        }

        // Also validates the resulting schema against the v2 entities.
        val db = helper.runMigrationsAndValidate(DB, 2, true, SeedData.MIGRATION_1_2)

        fun category(id: String): Triple<String, String, Int> =
            db.query("SELECT name, kind, isArchived FROM categories WHERE id = ?", arrayOf(id)).use {
                it.moveToFirst()
                Triple(it.getString(0), it.getString(1), it.getInt(2))
            }

        assertEquals(Triple("Food & Dining", "EXPENSE", 0), category("cat_food"))
        assertEquals(Triple("Credit & Refunds", "INCOME", 0), category("cat_credit"))
        assertEquals("Onetime is archived, not deleted", 1, category("cat_onetime").third)
        assertEquals("User's own name is kept", "My Gym", category("cat_gym").first)
        assertEquals(Triple("Bills & Utilities", "EXPENSE", 0), category("cat_bills"))
        assertEquals(Triple("Salary", "INCOME", 0), category("cat_salary"))

        db.query("SELECT COUNT(*) FROM categories WHERE isArchived = 0").use {
            it.moveToFirst()
            assertEquals(26, it.getInt(0))
        }
        db.query("SELECT amountMinor, categoryId, note FROM transactions WHERE id = 't1'").use {
            it.moveToFirst()
            assertEquals(125050L, it.getLong(0))
            assertEquals("cat_food", it.getString(1))
            assertEquals("Dinner", it.getString(2))
        }
    }

    @Test
    fun migrate2To3_addsDetectedTransactions_andKeepsEntries() {
        helper.createDatabase(DB_V2, 2).use { db ->
            db.execSQL(
                "INSERT INTO accounts (id, name, type, emoji, lastFourDigits, isArchived, sortOrder, createdAt, updatedAt) " +
                    "VALUES ('acc_hdfc', 'HDFC', 'BANK', '🏦', '1234', 0, 0, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO categories (id, name, emoji, colorArgb, kind, isArchived, sortOrder, createdAt, updatedAt) " +
                    "VALUES ('cat_food', 'Food & Dining', '🍔', 0, 'EXPENSE', 0, 0, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO transactions (id, amountMinor, kind, accountId, categoryId, dateEpochDay, note, createdAt, updatedAt, isDeleted) " +
                    "VALUES ('t1', 25000, 'EXPENSE', 'acc_hdfc', 'cat_food', 20000, 'Lunch', 0, 0, 0)",
            )
        }

        // Room's auto-migration (declared on ExpenseDatabase) is picked up by the helper.
        val db = helper.runMigrationsAndValidate(DB_V2, 3, true)

        db.execSQL(
            "INSERT INTO detected_transactions (id, amountMinor, kind, merchant, bankName, accountHint, channel, " +
                "referenceNumber, availableBalanceMinor, sender, messageBody, receivedAt, suggestedAccountId, " +
                "suggestedCategoryId, possibleDuplicate, status, transactionId, createdAt, updatedAt) VALUES " +
                "('sms_1', 25000, 'EXPENSE', 'SWIGGY', 'HDFC', '1234', 'UPI', '4365', NULL, 'VM-HDFCBK', 'Sent Rs.250', " +
                "0, 'acc_hdfc', 'cat_food', 0, 'PENDING', NULL, 0, 0)",
        )
        db.query("SELECT COUNT(*) FROM detected_transactions WHERE status = 'PENDING'").use {
            it.moveToFirst(); assertEquals(1, it.getInt(0))
        }
        db.query("SELECT note FROM transactions WHERE id = 't1'").use {
            it.moveToFirst(); assertEquals("Lunch", it.getString(0))
        }
        db.close()
    }

    @Test
    fun migrate3To4_addsTransfersBudgetsBills_andTransferCategory() {
        helper.createDatabase(DB_V3, 3).use { db ->
            db.execSQL(
                "INSERT INTO accounts (id, name, type, emoji, lastFourDigits, isArchived, sortOrder, createdAt, updatedAt) " +
                    "VALUES ('acc_hdfc', 'HDFC', 'BANK', '🏦', NULL, 0, 0, 0, 0), ('acc_cc', 'Credit card', 'CREDIT_CARD', '💳', NULL, 0, 1, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO categories (id, name, emoji, colorArgb, kind, isArchived, sortOrder, createdAt, updatedAt) " +
                    "VALUES ('cat_food', 'Food & Dining', '🍔', 0, 'EXPENSE', 0, 0, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO transactions (id, amountMinor, kind, accountId, categoryId, dateEpochDay, note, createdAt, updatedAt, isDeleted) " +
                    "VALUES ('t1', 25000, 'EXPENSE', 'acc_hdfc', 'cat_food', 20000, 'Lunch', 0, 0, 0)",
            )
        }

        val db = helper.runMigrationsAndValidate(DB_V3, 4, true)

        db.query("SELECT kind FROM categories WHERE id = 'cat_transfer'").use {
            assertEquals(true, it.moveToFirst()); assertEquals("TRANSFER", it.getString(0))
        }
        // New columns exist and old rows keep their data with NULL in them.
        db.query("SELECT note, toAccountId, refundOfId FROM transactions WHERE id = 't1'").use {
            it.moveToFirst()
            assertEquals("Lunch", it.getString(0))
            assertEquals(true, it.isNull(1))
            assertEquals(true, it.isNull(2))
        }
        // A transfer can be stored.
        db.execSQL(
            "INSERT INTO transactions (id, amountMinor, kind, accountId, categoryId, dateEpochDay, note, createdAt, updatedAt, isDeleted, toAccountId) " +
                "VALUES ('t2', 1200000, 'TRANSFER', 'acc_hdfc', 'cat_transfer', 20001, 'Card bill', 0, 0, 0, 'acc_cc')",
        )
        db.execSQL("INSERT INTO budgets (categoryId, limitMinor, updatedAt) VALUES ('cat_food', 500000, 0)")
        db.query("SELECT COUNT(*) FROM bill_reminders").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.close()
    }

    private companion object {
        const val DB_V3 = "migration-test-v3"
        const val DB_V2 = "migration-test-v2"
        const val DB = "migration-test"
    }
}
