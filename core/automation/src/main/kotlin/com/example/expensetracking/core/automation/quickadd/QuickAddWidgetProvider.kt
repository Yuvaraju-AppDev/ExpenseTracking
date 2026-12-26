package com.example.expensetracking.core.automation.quickadd

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.expensetracking.core.automation.AppDeepLinks
import com.example.expensetracking.core.automation.R
import com.example.expensetracking.core.common.ApplicationScope
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home-screen widget with "Add expense" and "Review (n)". It deliberately shows no amounts:
 * the home screen is visible to anyone holding the phone.
 */
@AndroidEntryPoint
class QuickAddWidgetProvider : AppWidgetProvider() {

    @Inject lateinit var detectedRepository: DetectedTransactionRepository

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                render(context, manager, ids, detectedRepository.observePendingCount().first())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Called whenever the number of items to review changes. */
        fun refresh(context: Context, pendingCount: Int) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, QuickAddWidgetProvider::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, pendingCount)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, pendingCount: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_add).apply {
                setOnClickPendingIntent(R.id.widget_add, open(context, AppDeepLinks.TARGET_NEW_ENTRY, 30))
                setOnClickPendingIntent(R.id.widget_review, open(context, AppDeepLinks.TARGET_REVIEW, 31))
                setTextViewText(R.id.widget_review, if (pendingCount > 0) "Review ($pendingCount)" else "Review")
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun open(context: Context, target: String, requestCode: Int): PendingIntent {
            val intent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AppDeepLinks.EXTRA_TARGET, target)
            }
            return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
