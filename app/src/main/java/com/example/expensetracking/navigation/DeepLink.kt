package com.example.expensetracking.navigation

import android.content.Intent
import com.example.expensetracking.core.automation.AppDeepLinks

/** A screen a notification asked to open. */
sealed interface DeepLink {
    data object Review : DeepLink
    data class AddDetected(val detectedId: String) : DeepLink
    data object NewEntry : DeepLink
    data class CopyTransaction(val transactionId: String) : DeepLink
    data object Overview : DeepLink
    data object Budgets : DeepLink

    companion object {
        fun from(intent: Intent?): DeepLink? = when (intent?.getStringExtra(AppDeepLinks.EXTRA_TARGET)) {
            AppDeepLinks.TARGET_REVIEW -> Review
            AppDeepLinks.TARGET_ADD_DETECTED ->
                intent.getStringExtra(AppDeepLinks.EXTRA_DETECTED_ID)?.let(::AddDetected) ?: Review
            AppDeepLinks.TARGET_NEW_ENTRY -> NewEntry
            AppDeepLinks.TARGET_COPY_TRANSACTION ->
                intent.getStringExtra(AppDeepLinks.EXTRA_TRANSACTION_ID)?.let(::CopyTransaction) ?: NewEntry
            AppDeepLinks.TARGET_OVERVIEW -> Overview
            AppDeepLinks.TARGET_BUDGETS -> Budgets
            else -> null
        }
    }
}
