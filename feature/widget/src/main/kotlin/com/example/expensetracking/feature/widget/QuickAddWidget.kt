package com.example.expensetracking.feature.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.expensetracking.core.domain.widget.HomeWidgetController
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

/**
 * Add-only home-screen widget. It reads nothing from the database — no totals, no history —
 * so nothing about your money is ever drawn on the home screen. Tapping it opens [QuickAddActivity].
 */
class QuickAddWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme { Content() } }
    }
}

@Composable
private fun Content() {
    val open = openQuickAdd(LocalContext.current)
    val tall = LocalSize.current.height >= 100.dp
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .padding(10.dp)
            .clickable(open),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tall) {
            Text(
                "Add an expense",
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.padding(start = 6.dp, bottom = 8.dp),
            )
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Looks like an input field; widgets can't host real text fields, so it opens the popup.
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .height(44.dp)
                    .cornerRadius(22.dp)
                    .background(GlanceTheme.colors.secondaryContainer)
                    .padding(horizontal = 16.dp)
                    .clickable(open),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    "₹  Enter amount",
                    style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 16.sp),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .height(44.dp)
                    .cornerRadius(22.dp)
                    .background(GlanceTheme.colors.primary)
                    .padding(horizontal = 18.dp)
                    .clickable(open),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+ Add",
                    style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun openQuickAdd(context: Context): Action =
    actionStartActivity(
        Intent(context, QuickAddActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

internal class AndroidHomeWidgetController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : HomeWidgetController {

    override fun canRequestPin(): Boolean =
        AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true

    override fun requestPin(): Boolean =
        AppWidgetManager.getInstance(context)
            ?.requestPinAppWidget(ComponentName(context, QuickAddWidgetReceiver::class.java), null, null)
            ?: false
}
