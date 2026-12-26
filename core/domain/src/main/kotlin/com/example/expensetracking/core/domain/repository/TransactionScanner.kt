package com.example.expensetracking.core.domain.repository

/** Looks for new bank transactions (SMS today, maybe notifications or email later). */
interface TransactionScanner {
    /** Whether the phone has granted what the scanner needs (e.g. SMS permission). */
    fun canScan(): Boolean

    /** Scans now and returns how many new transactions were found. */
    suspend fun scanNow(): ScanResult
}

sealed interface ScanResult {
    data class Success(val newCount: Int) : ScanResult
    data object Disabled : ScanResult
    data object PermissionMissing : ScanResult
}
