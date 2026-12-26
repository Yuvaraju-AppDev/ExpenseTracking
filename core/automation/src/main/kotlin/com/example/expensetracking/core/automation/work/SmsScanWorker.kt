package com.example.expensetracking.core.automation.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.expensetracking.core.automation.SmsImporter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SmsScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val importer: SmsImporter,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        importer.scanNow()
        Result.success()
    } catch (_: Exception) {
        // E.g. the database couldn't be opened right now; WorkManager retries with backoff.
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}
