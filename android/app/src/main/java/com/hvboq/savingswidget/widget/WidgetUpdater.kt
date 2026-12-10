package com.hvboq.savingswidget.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.ZonedDateTime

object WidgetUpdater {
    /** 데이터가 바뀌었을 때 단일·포트폴리오 위젯을 모두 다시 그리고 자정 갱신을 동기화한다. */
    suspend fun refresh(context: Context) {
        try {
            SavingsAppWidget().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        try {
            SavingsPortfolioAppWidget().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        if (hasWidgets(context)) {
            MidnightRefreshWorker.schedule(context)
        } else {
            MidnightRefreshWorker.cancel(context)
        }
    }

    /** 자정·시간·날짜·타임존 변경·앱 업데이트 시 REFRESH_KEY를 갱신하고 모든 위젯을 다시 그린다. */
    suspend fun refreshAllForDateChange(context: Context, replaceSchedule: Boolean) {
        val manager = GlanceAppWidgetManager(context)
        val singleIds = manager.getGlanceIds(SavingsAppWidget::class.java)
        val portfolioIds = manager.getGlanceIds(SavingsPortfolioAppWidget::class.java)
        if (singleIds.isEmpty() && portfolioIds.isEmpty()) {
            MidnightRefreshWorker.cancel(context)
            return
        }

        val now = System.currentTimeMillis()
        singleIds.forEach { id ->
            // 세션이 살아 있어도 다시 그려지도록 위젯 상태를 바꾼다.
            try {
                updateAppWidgetState(context, id) { prefs -> prefs[SavingsAppWidget.REFRESH_KEY] = now }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        portfolioIds.forEach { id ->
            try {
                updateAppWidgetState(context, id) { prefs -> prefs[SavingsPortfolioAppWidget.REFRESH_KEY] = now }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        if (singleIds.isNotEmpty()) {
            try {
                SavingsAppWidget().updateAll(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        if (portfolioIds.isNotEmpty()) {
            try {
                SavingsPortfolioAppWidget().updateAll(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

        if (replaceSchedule) {
            MidnightRefreshWorker.reschedule(context)
        } else {
            MidnightRefreshWorker.scheduleNext(context)
        }
    }

    suspend fun hasWidgets(context: Context): Boolean {
        val manager = GlanceAppWidgetManager(context)
        return manager.getGlanceIds(SavingsAppWidget::class.java).isNotEmpty() ||
            manager.getGlanceIds(SavingsPortfolioAppWidget::class.java).isNotEmpty()
    }

    internal fun hasAnyWidgetsSync(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val single = manager.getAppWidgetIds(ComponentName(context, SavingsWidgetReceiver::class.java))
        val portfolio = manager.getAppWidgetIds(ComponentName(context, SavingsPortfolioWidgetReceiver::class.java))
        return single.isNotEmpty() || portfolio.isNotEmpty()
    }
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
        return try {
            WidgetUpdater.refreshAllForDateChange(applicationContext, replaceSchedule = false)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (WidgetUpdater.hasAnyWidgetsSync(applicationContext)) {
                scheduleNext(applicationContext)
            }
            Result.success()
        }
    }

    companion object {
        private const val WORK_NAME = "savings_widget_midnight_refresh"

        fun schedule(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        /** 시간/타임존 변경·앱 업데이트 시 기존 지연을 새 기준으로 교체한다. */
        fun reschedule(context: Context) = enqueue(context, ExistingWorkPolicy.REPLACE)

        internal fun scheduleNext(context: Context) = enqueue(context, ExistingWorkPolicy.APPEND_OR_REPLACE)

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        internal fun delayUntilNextMidnight(now: ZonedDateTime): Duration {
            val nextRun = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(1)
            return Duration.between(now, nextRun).coerceAtLeast(Duration.ofSeconds(1))
        }

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<MidnightRefreshWorker>()
                .setInitialDelay(delayUntilNextMidnight(ZonedDateTime.now()))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
        }
    }
}
