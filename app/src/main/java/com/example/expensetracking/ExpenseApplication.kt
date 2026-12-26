package com.example.expensetracking

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.expensetracking.core.automation.AutomationCoordinator
import com.example.expensetracking.feature.lock.AppLockManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ExpenseApplication : Application(), Configuration.Provider {

    @Inject lateinit var appLockManager: AppLockManager

    @Inject lateinit var automationCoordinator: AutomationCoordinator

    @Inject lateinit var workerFactory: HiltWorkerFactory

    /** Lets WorkManager create workers with Hilt-injected dependencies. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        appLockManager.start()
        automationCoordinator.start()
    }
}
