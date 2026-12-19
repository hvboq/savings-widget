package com.hvboq.savingswidget.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class SavingsPortfolioWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SavingsPortfolioAppWidget()

    override fun onReceive(context: Context, intent: Intent) {
        val sanitizedIntent = sanitizeWidgetBroadcastIntent(intent, includeSystemRefresh = false) ?: return
        super.onReceive(context, sanitizedIntent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val ownedIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
        val validIds = filterOwnedAppWidgetIds(appWidgetIds, ownedIds)
        if (validIds.isEmpty()) return
        super.onUpdate(context, appWidgetManager, validIds)
        MidnightRefreshWorker.schedule(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val ownedIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
        if (filterOwnedAppWidgetIds(intArrayOf(appWidgetId), ownedIds).isEmpty()) return
        val authoritativeOptions = appWidgetManager.getAppWidgetOptions(appWidgetId) ?: Bundle()
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, authoritativeOptions)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val deletedIds = filterDeletedAppWidgetIds(appWidgetIds, allOwnedAppWidgetIds(context))
        if (deletedIds.isEmpty()) return
        super.onDeleted(context, deletedIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!WidgetUpdater.hasAnyWidgetsSync(context)) {
            MidnightRefreshWorker.cancel(context)
        }
    }
}
