package com.hvboq.savingswidget.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun configType(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = height.sp, fontWeight = weight, fontFeatureSettings = "tnum")

private val WidgetConfigTypography = Typography(
    titleLarge = configType(20, 26, FontWeight.Bold),
    titleMedium = configType(17, 22, FontWeight.SemiBold),
    bodyMedium = configType(15, 21),
    labelLarge = configType(15, 20, FontWeight.SemiBold),
    labelMedium = configType(13, 18, FontWeight.SemiBold),
)

/** 위젯을 추가하거나 길게 눌러 재설정할 때 표시할 적금을 고르는 화면 */
class SavingsWidgetConfigActivity : ComponentActivity() {

    private var confirming = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val barStyle = if (dark) {
            SystemBarStyle.dark(WidgetDarkColors.background.toArgb())
        } else {
            SystemBarStyle.light(WidgetLightColors.background.toArgb(), WidgetDarkColors.background.toArgb())
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        // 사용자가 그냥 나가면 위젯이 추가되지 않도록 기본값은 취소
        setResult(RESULT_CANCELED, resultIntent)

        val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(intent)
        if (glanceId == null) {
            finish()
            return
        }

        val repository = SavingsRepository(this)
        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) WidgetDarkColors else WidgetLightColors,
                typography = WidgetConfigTypography,
            ) {
                val items by repository.savings.collectAsStateWithLifecycle(initialValue = null)
                var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
                var initialSelectionLoaded by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(glanceId) {
                    if (!initialSelectionLoaded) {
                        val state = getAppWidgetState(
                            this@SavingsWidgetConfigActivity,
                            PreferencesGlanceStateDefinition,
                            glanceId,
                        )
                        if (!initialSelectionLoaded) {
                            selectedId = state[SavingsAppWidget.SAVINGS_ID_KEY]
                            initialSelectionLoaded = true
                        }
                    }
                }

                WidgetConfigScreen(
                    items = items,
                    selectedId = selectedId,
                    today = LocalDate.now(),
                    onSelect = {
                        selectedId = it
                        initialSelectionLoaded = true
                    },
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
            updateAppWidgetState(this@SavingsWidgetConfigActivity, glanceId) { prefs ->
                if (savingsId != null) {
                    prefs[SavingsAppWidget.SAVINGS_ID_KEY] = savingsId
                } else {
                    prefs.remove(SavingsAppWidget.SAVINGS_ID_KEY)
                }
            }
            SavingsAppWidget().update(this@SavingsWidgetConfigActivity, glanceId)
            MidnightRefreshWorker.schedule(this@SavingsWidgetConfigActivity)
            setResult(RESULT_OK, resultIntent)
            if (openApp) {
                startActivity(widgetDeepLinkIntent(this@SavingsWidgetConfigActivity, savingsDeepLinkUri(null)))
            }
            finish()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    items: List<Savings>?,
    selectedId: String?,
    today: LocalDate,
    onSelect: (String) -> Unit,
    onConfirm: (String?) -> Unit,
    onOpenApp: () -> Unit,
) {
    // 선택값이 없거나 삭제된 적금이면 위젯과 같은 규칙으로 첫 번째 적금을 선택한다.
    val effectiveId = items?.let { list -> resolveWidgetSavings(selectedId, list)?.id }

    val colors = MaterialTheme.colorScheme
    val groupShape = RoundedCornerShape(16.dp)
    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = { Text("위젯에 표시할 적금", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.outline)
            }
        },
        bottomBar = {
            if (!items.isNullOrEmpty()) {
                Button(
                    onClick = { onConfirm(effectiveId) },
                    shape = groupShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) { Text("완료") }
            }
        },
    ) { padding ->
        when {
            items == null -> Unit
            items.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().background(colors.surface, groupShape).padding(20.dp),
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
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = onOpenApp, shape = groupShape) { Text("앱에서 적금 추가") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onConfirm(null) },
                        shape = groupShape,
                        border = BorderStroke(1.dp, colors.outline),
                    ) { Text("위젯만 추가") }
                }
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).padding(16.dp).fillMaxWidth()
                    .clip(groupShape).background(colors.surface).selectableGroup(),
            ) {
                itemsIndexed(items, key = { _, savings -> savings.id }) { index, savings ->
                    val status = SavingsCalculator.status(savings, today)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = savings.id == effectiveId,
                                onClick = { onSelect(savings.id) },
                                role = Role.RadioButton,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = savings.id == effectiveId, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = savings.name.ifEmpty { "내 적금" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${if (status.isMatured) "만기" else "현재"} ${Format.won(status.displayAmount)} · ${Format.percent(status.progress)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = Format.dDay(status.daysToMaturity),
                            modifier = Modifier.background(colors.primaryContainer, RoundedCornerShape(50))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            color = colors.onPrimaryContainer,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    if (index < items.lastIndex) {
                        HorizontalDivider(Modifier.padding(start = 56.dp), thickness = 0.5.dp, color = colors.outline)
                    }
                }
            }
        }
    }
}
