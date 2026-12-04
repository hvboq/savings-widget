package com.hvboq.savingswidget.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.ZonedDateTime

object WidgetUpdater {
    /** 데이터가 바뀌었을 때 모든 위젯을 다시 그리고, 자정 갱신을 예약한다. */
    suspend fun refresh(context: Context) {
        SavingsAppWidget().updateAll(context)
        if (hasWidgets(context)) MidnightRefreshWorker.schedule(context)
    }

    suspend fun hasWidgets(context: Context): Boolean =
        GlanceAppWidgetManager(context).getGlanceIds(SavingsAppWidget::class.java).isNotEmpty()
}

/**
 * D-day, 납입 회차, 예상 금액은 날짜에 따라 바뀌므로 매일 자정 직후 위젯을 갱신한다.
 * 실행이 끝나면 다음 자정 작업을 체인으로 이어 붙인다.
 */
class MidnightRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val glanceIds = GlanceAppWidgetManager(applicationContext).getGlanceIds(SavingsAppWidget::class.java)
        if (glanceIds.isEmpty()) return Result.success()

        val now = System.currentTimeMillis()
        glanceIds.forEach { id ->
            // 세션이 살아 있어도 다시 그려지도록 위젯 상태를 바꾼다.
            updateAppWidgetState(applicationContext, id) { prefs -> prefs[SavingsAppWidget.REFRESH_KEY] = now }
        }
        SavingsAppWidget().updateAll(applicationContext)
        enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "savings_widget_midnight_refresh"

        fun schedule(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val now = ZonedDateTime.now()
            val nextRun = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(1)
            val request = OneTimeWorkRequestBuilder<MidnightRefreshWorker>()
                .setInitialDelay(Duration.between(now, nextRun))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
        }
    }
}
