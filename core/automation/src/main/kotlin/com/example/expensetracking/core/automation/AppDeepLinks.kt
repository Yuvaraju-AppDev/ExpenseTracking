package com.example.expensetracking.core.automation

/** Where a notification, tile or widget tap should land inside the app. Read by MainActivity. */
object AppDeepLinks {
    const val EXTRA_TARGET = "com.example.expensetracking.extra.TARGET"
    const val EXTRA_DETECTED_ID = "com.example.expensetracking.extra.DETECTED_ID"
    const val EXTRA_TRANSACTION_ID = "com.example.expensetracking.extra.TRANSACTION_ID"

    const val TARGET_REVIEW = "review"
    const val TARGET_ADD_DETECTED = "add_detected"
    const val TARGET_NEW_ENTRY = "new_entry"
    /** New entry pre-filled from an earlier one (recurring payment due). */
    const val TARGET_COPY_TRANSACTION = "copy_transaction"
    const val TARGET_OVERVIEW = "overview"
    const val TARGET_BUDGETS = "budgets"
}
