package com.hvboq.savingswidget.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal val ALLOWED_APP_WIDGET_ACTIONS = setOf(
    AppWidgetManager.ACTION_APPWIDGET_UPDATE,
    AppWidgetManager.ACTION_APPWIDGET_DELETED,
    AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
    AppWidgetManager.ACTION_APPWIDGET_ENABLED,
    AppWidgetManager.ACTION_APPWIDGET_DISABLED,
    AppWidgetManager.ACTION_APPWIDGET_RESTORED,
    Intent.ACTION_LOCALE_CHANGED,
)

/**
 * 외부 앱이 exported 위젯 리시버에 `DEBUG_UPDATE`, `ACTION_TRIGGER_LAMBDA`, 임의 액션을
 * 직접 전송하는 것을 차단하고 표준 AppWidget 및 허용된 시스템 갱신 액션만 통과시킨다.
 */
internal fun isAllowedWidgetBroadcastAction(
    action: String?,
    includeSystemRefresh: Boolean,
): Boolean =
    action != null && (
        action in ALLOWED_APP_WIDGET_ACTIONS ||
            (includeSystemRefresh && action in SavingsWidgetReceiver.SYSTEM_REFRESH_ACTIONS)
        )

internal const val MAX_BROADCAST_WIDGET_IDS = 128
internal const val MAX_DELETED_WIDGET_IDS = 128

internal data class SanitizedWidgetBroadcast(
    val action: String,
    val appWidgetId: Int? = null,
    val appWidgetIds: IntArray? = null,
    val oldAppWidgetIds: IntArray? = null,
    val includeEmptyOptions: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SanitizedWidgetBroadcast) return false
        return action == other.action &&
            appWidgetId == other.appWidgetId &&
            appWidgetIds.contentEquals(other.appWidgetIds) &&
            oldAppWidgetIds.contentEquals(other.oldAppWidgetIds) &&
            includeEmptyOptions == other.includeEmptyOptions
    }

    override fun hashCode(): Int {
        var result = action.hashCode()
        result = 31 * result + (appWidgetId ?: 0)
        result = 31 * result + (appWidgetIds?.contentHashCode() ?: 0)
        result = 31 * result + (oldAppWidgetIds?.contentHashCode() ?: 0)
        result = 31 * result + includeEmptyOptions.hashCode()
        return result
    }
}

/**
 * exported 위젯 리시버가 `GlanceAppWidgetReceiver.onReceive` 및 `AppWidgetProvider.onReceive`로
 * 전달하기 전에 액션별 필수 extra 타입·존재 여부를 검증한다.
 */
internal fun sanitizeWidgetBroadcastSpec(
    action: String?,
    includeSystemRefresh: Boolean,
    hasAppWidgetIdsExtra: Boolean = false,
    appWidgetIds: IntArray? = null,
    appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    oldAppWidgetIds: IntArray? = null,
): SanitizedWidgetBroadcast? {
    if (!isAllowedWidgetBroadcastAction(action, includeSystemRefresh)) return null
    val safeAction = action!!
    return when {
        includeSystemRefresh && safeAction in SavingsWidgetReceiver.SYSTEM_REFRESH_ACTIONS ->
            SanitizedWidgetBroadcast(action = safeAction)
        safeAction == AppWidgetManager.ACTION_APPWIDGET_ENABLED ||
            safeAction == AppWidgetManager.ACTION_APPWIDGET_DISABLED ->
            SanitizedWidgetBroadcast(action = safeAction)
        safeAction == AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
            if (appWidgetIds == null || appWidgetIds.isEmpty() || appWidgetIds.size > MAX_BROADCAST_WIDGET_IDS) return null
            SanitizedWidgetBroadcast(action = safeAction, appWidgetIds = appWidgetIds)
        }
        safeAction == AppWidgetManager.ACTION_APPWIDGET_DELETED -> {
            if (appWidgetId <= AppWidgetManager.INVALID_APPWIDGET_ID) return null
            SanitizedWidgetBroadcast(action = safeAction, appWidgetId = appWidgetId)
        }
        safeAction == AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED -> {
            if (appWidgetId <= AppWidgetManager.INVALID_APPWIDGET_ID) return null
            SanitizedWidgetBroadcast(
                action = safeAction,
                appWidgetId = appWidgetId,
                includeEmptyOptions = true,
            )
        }
        safeAction == AppWidgetManager.ACTION_APPWIDGET_RESTORED -> {
            if (oldAppWidgetIds == null || oldAppWidgetIds.isEmpty() || oldAppWidgetIds.size > MAX_BROADCAST_WIDGET_IDS) return null
            if (appWidgetIds == null || appWidgetIds.isEmpty() || appWidgetIds.size > MAX_BROADCAST_WIDGET_IDS) return null
            SanitizedWidgetBroadcast(
                action = safeAction,
                appWidgetIds = appWidgetIds,
                oldAppWidgetIds = oldAppWidgetIds,
            )
        }
        safeAction == Intent.ACTION_LOCALE_CHANGED -> {
            if (hasAppWidgetIdsExtra) {
                if (appWidgetIds == null || appWidgetIds.isEmpty() || appWidgetIds.size > MAX_BROADCAST_WIDGET_IDS) return null
                SanitizedWidgetBroadcast(action = safeAction, appWidgetIds = appWidgetIds)
            } else {
                SanitizedWidgetBroadcast(action = safeAction)
            }
        }
        else -> null
    }
}

/** 외부 앱이 보낸 악성 `Parcelable` extra와 잘못된 extra 타입을 제거한 새 `Intent`만 반환한다. */
internal fun sanitizeWidgetBroadcastIntent(
    intent: Intent,
    includeSystemRefresh: Boolean,
): Intent? {
    val action = intent.action
    if (!isAllowedWidgetBroadcastAction(action, includeSystemRefresh)) return null
    val spec = runCatching {
        when (action) {
            in SavingsWidgetReceiver.SYSTEM_REFRESH_ACTIONS ->
                sanitizeWidgetBroadcastSpec(action = action, includeSystemRefresh = includeSystemRefresh)
            AppWidgetManager.ACTION_APPWIDGET_ENABLED,
            AppWidgetManager.ACTION_APPWIDGET_DISABLED,
            -> sanitizeWidgetBroadcastSpec(action = action, includeSystemRefresh = includeSystemRefresh)
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> sanitizeWidgetBroadcastSpec(
                action = action,
                includeSystemRefresh = includeSystemRefresh,
                appWidgetIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS),
            )
            AppWidgetManager.ACTION_APPWIDGET_DELETED -> sanitizeWidgetBroadcastSpec(
                action = action,
                includeSystemRefresh = includeSystemRefresh,
                appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                ),
            )
            AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED -> sanitizeWidgetBroadcastSpec(
                action = action,
                includeSystemRefresh = includeSystemRefresh,
                appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                ),
            )
            AppWidgetManager.ACTION_APPWIDGET_RESTORED -> sanitizeWidgetBroadcastSpec(
                action = action,
                includeSystemRefresh = includeSystemRefresh,
                appWidgetIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS),
                oldAppWidgetIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS),
            )
            Intent.ACTION_LOCALE_CHANGED -> {
                val hasIds = intent.hasExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                val ids = if (hasIds) intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) else null
                sanitizeWidgetBroadcastSpec(
                    action = action,
                    includeSystemRefresh = includeSystemRefresh,
                    hasAppWidgetIdsExtra = hasIds,
                    appWidgetIds = ids,
                )
            }
            else -> null
        }
    }.getOrNull() ?: return null

    return Intent(spec.action).apply {
        spec.appWidgetId?.let { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, it) }
        spec.appWidgetIds?.let { putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, it) }
        spec.oldAppWidgetIds?.let { putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, it) }
        if (spec.includeEmptyOptions) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, Bundle())
        }
    }
}

/** 요청된 위젯 ID 중 이 리시버가 실제로 소유한 양수 ID만 중복 없이 유지한다. */
internal fun filterOwnedAppWidgetIds(
    requestedIds: IntArray,
    ownedIds: IntArray,
): IntArray {
    if (requestedIds.isEmpty() || ownedIds.isEmpty()) return IntArray(0)
    val ownedSet = ownedIds.asSequence()
        .filter { it > AppWidgetManager.INVALID_APPWIDGET_ID }
        .toHashSet()
    if (ownedSet.isEmpty()) return IntArray(0)
    val valid = LinkedHashSet<Int>(minOf(requestedIds.size, ownedSet.size))
    for (id in requestedIds) {
        if (id > AppWidgetManager.INVALID_APPWIDGET_ID && id in ownedSet) {
            valid += id
        }
    }
    return valid.toIntArray()
}

/**
 * Glance 공용 네임스페이스(`appWidget-<id>`)를 노린 동일·교차 리시버 위조 `ACTION_APPWIDGET_DELETED`를
 * 차단하기 위해 양수이면서 앱 전체 활성 소유 목록에 없는 ID만 중복 없이 제한된 개수만큼 통과시킨다.
 */
internal fun filterDeletedAppWidgetIds(
    requestedIds: IntArray,
    ownedIds: IntArray,
    maxCount: Int = MAX_DELETED_WIDGET_IDS,
): IntArray {
    if (requestedIds.isEmpty() || maxCount <= 0) return IntArray(0)
    val ownedSet = ownedIds.asSequence()
        .filter { it > AppWidgetManager.INVALID_APPWIDGET_ID }
        .toHashSet()
    val deleted = LinkedHashSet<Int>(minOf(requestedIds.size, maxCount))
    for (id in requestedIds) {
        if (id > AppWidgetManager.INVALID_APPWIDGET_ID && id !in ownedSet) {
            deleted += id
            if (deleted.size >= maxCount) break
        }
    }
    return deleted.toIntArray()
}

internal fun combineOwnedAppWidgetIds(vararg idGroups: IntArray): IntArray {
    val combined = LinkedHashSet<Int>()
    for (group in idGroups) {
        for (id in group) {
            if (id > AppWidgetManager.INVALID_APPWIDGET_ID) {
                combined += id
            }
        }
    }
    return combined.toIntArray()
}

internal fun allOwnedAppWidgetIds(context: Context): IntArray {
    val manager = AppWidgetManager.getInstance(context)
    return combineOwnedAppWidgetIds(
        manager.getAppWidgetIds(ComponentName(context, SavingsWidgetReceiver::class.java)),
        manager.getAppWidgetIds(ComponentName(context, SavingsPortfolioWidgetReceiver::class.java)),
    )
}

class SavingsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SavingsAppWidget()

    override fun onReceive(context: Context, intent: Intent) {
        val sanitizedIntent = sanitizeWidgetBroadcastIntent(intent, includeSystemRefresh = true) ?: return
        if (sanitizedIntent.action in SYSTEM_REFRESH_ACTIONS) {
            val pendingResult = goAsync() ?: return
            val appContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    withTimeoutOrNull(BROADCAST_REFRESH_TIMEOUT_MS) {
                        WidgetUpdater.refreshAllForDateChange(appContext, replaceSchedule = true)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                } finally {
                    try {
                        pendingResult.finish()
                    } catch (_: Exception) {
                    }
                }
            }
            return
        }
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

    companion object {
        private const val BROADCAST_REFRESH_TIMEOUT_MS = 8_000L

        internal val SYSTEM_REFRESH_ACTIONS = setOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
