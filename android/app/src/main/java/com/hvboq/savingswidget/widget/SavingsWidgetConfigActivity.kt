package com.hvboq.savingswidget.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.model.isValidSavingsId
import com.hvboq.savingswidget.ui.CupertinoBar
import com.hvboq.savingswidget.ui.CupertinoNavTextButton
import com.hvboq.savingswidget.ui.CupertinoTheme
import com.hvboq.savingswidget.ui.DarkColors
import com.hvboq.savingswidget.ui.Hairline
import com.hvboq.savingswidget.ui.SavingsTheme
import com.hvboq.savingswidget.ui.SectionTitle
import com.hvboq.savingswidget.ui.rememberCurrentLocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 외부 앱의 임의 인텐트 호출을 차단하기 위해 `APPWIDGET_CONFIGURE` 액션,
 * 양수 위젯 ID, 단일 적금 위젯 프로바이더 소유권을 모두 확인한다.
 */
internal fun <P : Any> isValidWidgetConfigRequest(
    action: String?,
    appWidgetId: Int,
    provider: P?,
    expectedProvider: P,
): Boolean =
    action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE &&
        appWidgetId > AppWidgetManager.INVALID_APPWIDGET_ID &&
        provider == expectedProvider

/** 위젯을 추가하거나 길게 눌러 재설정할 때 표시할 적금을 고르는 화면 */
class SavingsWidgetConfigActivity : ComponentActivity() {

    private var confirming = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val isDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        applySystemBars(isDark)
        super.onCreate(savedInstanceState)

        val appWidgetId = runCatching {
            intent?.extras?.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        // 사용자가 그냥 나가면 위젯이 추가되지 않도록 기본값은 취소
        setResult(RESULT_CANCELED, resultIntent)

        val expectedProvider = ComponentName(this, SavingsWidgetReceiver::class.java)
        val provider = if (appWidgetId > AppWidgetManager.INVALID_APPWIDGET_ID) {
            AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider
        } else {
            null
        }
        val glanceId = if (isValidWidgetConfigRequest(intent?.action, appWidgetId, provider, expectedProvider)) {
            runCatching { GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId) }.getOrNull()
        } else {
            null
        }
        if (glanceId == null) {
            finish()
            return
        }

        val repository = SavingsRepository(this)
        setContent {
            val darkTheme = isSystemInDarkTheme()
            DisposableEffect(darkTheme) {
                applySystemBars(darkTheme)
                onDispose {}
            }
            SavingsTheme(darkTheme = darkTheme) {
                val items by repository.savings.collectAsStateWithLifecycle(initialValue = null)
                val today = rememberCurrentLocalDate()
                var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
                var initialSelectionLoaded by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(glanceId) {
                    if (!initialSelectionLoaded) {
                        val savedSelection = try {
                            getAppWidgetState(
                                this@SavingsWidgetConfigActivity,
                                PreferencesGlanceStateDefinition,
                                glanceId,
                            )[SavingsAppWidget.SAVINGS_ID_KEY]
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        selectedId = savedSelection
                        initialSelectionLoaded = true
                    }
                }

                WidgetConfigScreen(
                    items = widgetConfigItems(items, initialSelectionLoaded),
                    selectedId = selectedId,
                    today = today,
                    onCancel = { finish() },
                    onSelect = { selectedId = it },
                    onConfirm = { id -> confirm(glanceId, id, resultIntent, openApp = false) },
                    onOpenApp = { confirm(glanceId, null, resultIntent, openApp = true) },
                )
            }
        }
    }

    private fun confirm(glanceId: GlanceId, savingsId: String?, resultIntent: Intent, openApp: Boolean) {
        if (confirming) return
        confirming = true
        lifecycleScope.launch {
            try {
                updateAppWidgetState(this@SavingsWidgetConfigActivity, glanceId) { prefs ->
                    val validSavingsId = savingsId?.takeIf(::isValidSavingsId)
                    if (validSavingsId != null) {
                        prefs[SavingsAppWidget.SAVINGS_ID_KEY] = validSavingsId
                    } else {
                        prefs.remove(SavingsAppWidget.SAVINGS_ID_KEY)
                    }
                }
                SavingsAppWidget().update(this@SavingsWidgetConfigActivity, glanceId)
                MidnightRefreshWorker.schedule(this@SavingsWidgetConfigActivity)
                setResult(RESULT_OK, resultIntent)
                if (openApp) {
                    try {
                        startActivity(widgetDeepLinkIntent(this@SavingsWidgetConfigActivity, savingsDeepLinkUri(null)))
                    } catch (_: Exception) {
                    }
                }
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                confirming = false
            }
        }
    }

    private fun applySystemBars(darkTheme: Boolean) {
        val barStyle = if (darkTheme) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, DarkColors.background.toArgb())
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    }
}

internal fun widgetConfigItems(items: List<Savings>?, initialSelectionLoaded: Boolean): List<Savings>? =
    if (initialSelectionLoaded) items else null

@Composable
private fun WidgetConfigScreen(
    items: List<Savings>?,
    selectedId: String?,
    today: LocalDate,
    onCancel: () -> Unit,
    onSelect: (String) -> Unit,
    onConfirm: (String?) -> Unit,
    onOpenApp: () -> Unit,
) {
    // 선택값이 없거나 삭제된 적금이면 위젯과 같은 규칙으로 첫 번째 적금을 선택한다.
    val effectiveId = items?.let { list -> resolveWidgetSavings(selectedId, list)?.id }
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            CupertinoBar(
                title = "위젯 적금 선택",
                showDivider = false,
                navigation = { CupertinoNavTextButton("취소", onClick = onCancel) },
                actions = {
                    if (!items.isNullOrEmpty()) {
                        CupertinoNavTextButton(
                            text = "완료",
                            onClick = { onConfirm(effectiveId) },
                            bold = true,
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            items == null -> Unit
            items.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    shape = CupertinoTheme.cardShape,
                    color = colors.surface,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("등록된 적금이 없어요", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "앱에서 적금을 추가하면 이 위젯에 표시돼요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = onOpenApp,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        ) { Text("앱에서 적금 추가") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onConfirm(null) },
                            shape = CircleShape,
                            border = BorderStroke(CupertinoTheme.hairline, colors.outlineVariant),
                        ) { Text("위젯만 추가", color = colors.primary) }
                    }
                }
            }
            else -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { SectionTitle("표시할 적금") }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CupertinoTheme.groupShape)
                                .background(colors.surface)
                                .selectableGroup(),
                        ) {
                            items.forEachIndexed { index, savings ->
                                val status = SavingsCalculator.status(savings, today)
                                val selected = savings.id == effectiveId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = selected,
                                            onClick = { onSelect(savings.id) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = widgetDisplayName(savings.name),
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        val subtitle = when {
                                            savings.type == SavingsType.FIXED_DEPOSIT ->
                                                if (status.isMatured) {
                                                    "만기 ${Format.won(status.displayAmount)} · 100%"
                                                } else {
                                                    "예치 ${Format.won(status.displayAmount)} · ${Format.remainingPeriod(today, savings.maturityDate)} 남음"
                                                }
                                            savings.isOpenEnded ->
                                                "청약 ${Format.won(status.displayAmount)} · ${status.paidCount}회 납입"
                                            else ->
                                                "${if (status.isMatured) "만기" else "현재"} ${Format.won(status.displayAmount)} · ${Format.percent(status.progress)}"
                                        }
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = widgetBadgeText(savings, status),
                                        modifier = Modifier
                                            .background(colors.primaryContainer, RoundedCornerShape(50))
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                        color = colors.onPrimaryContainer,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                        if (selected) {
                                            Icon(
                                                painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = colors.primary,
                                            )
                                        }
                                    }
                                }
                                if (index < items.lastIndex) {
                                    Hairline()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
