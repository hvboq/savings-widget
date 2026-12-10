package com.hvboq.savingswidget.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hvboq.savingswidget.model.Savings
import java.time.LocalDate

private sealed interface AppScreen {
    data object List : AppScreen
    data class New(val session: Int) : AppScreen
    data class Edit(val id: String, val session: Int) : AppScreen
}

@Composable
internal fun rememberCurrentLocalDate(): LocalDate {
    val context = LocalContext.current
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val action = intent.action
                if (action == Intent.ACTION_DATE_CHANGED ||
                    action == Intent.ACTION_TIME_CHANGED ||
                    action == Intent.ACTION_TIMEZONE_CHANGED
                ) {
                    today = LocalDate.now()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }
    return today
}

@Composable
internal fun SavingsApp(
    viewModel: SavingsViewModel = viewModel(),
    pendingDeepLink: DeepLinkRequest? = null,
    onConsumeDeepLink: (String) -> Unit = {},
) {
    val items by viewModel.savings.collectAsStateWithLifecycle()
    var isAddingNew by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var nextScreenSession by rememberSaveable { mutableIntStateOf(0) }
    var activeScreenSession by rememberSaveable { mutableIntStateOf(0) }
    var editingSnapshot by remember { mutableStateOf<Savings?>(null) }
    val listState = rememberSaveableStateHolder()

    fun navigateToNew() {
        nextScreenSession += 1
        activeScreenSession = nextScreenSession
        editingId = null
        isAddingNew = true
    }

    fun navigateToEdit(id: String) {
        nextScreenSession += 1
        activeScreenSession = nextScreenSession
        isAddingNew = false
        editingId = id
    }

    fun navigateToList() {
        isAddingNew = false
        editingId = null
    }

    // 앱을 켜 둔 채 날짜·시간대가 바뀌어도 D-day와 예상 금액이 맞도록 복귀 및 시스템 브로드캐스트마다 갱신한다.
    val syncedToday = rememberCurrentLocalDate()
    var today by remember { mutableStateOf(syncedToday) }
    LaunchedEffect(syncedToday) {
        today = syncedToday
    }

    LaunchedEffect(pendingDeepLink, items) {
        val request = pendingDeepLink ?: return@LaunchedEffect
        when (val action = resolveDeepLink(request.link, items)) {
            DeepLinkResolution.Defer -> return@LaunchedEffect
            DeepLinkResolution.Ignore -> Unit
            DeepLinkResolution.OpenAdd -> {
                today = LocalDate.now()
                navigateToNew()
            }
            is DeepLinkResolution.OpenEdit -> {
                today = LocalDate.now()
                navigateToEdit(action.savingsId)
            }
            DeepLinkResolution.OpenPortfolio -> {
                today = LocalDate.now()
                navigateToList()
            }
        }
        onConsumeDeepLink(request.id)
    }

    val currentEditId = if (isAddingNew) null else editingId
    val editing = currentEditId?.let { target -> items?.firstOrNull { it.id == target } }
    if (editing != null) editingSnapshot = editing
    LaunchedEffect(isAddingNew, editingId, items) {
        if (!isAddingNew && editingId != null && items != null && items?.none { it.id == editingId } == true) {
            editingId = null
        }
    }

    val screen: AppScreen = when {
        isAddingNew -> AppScreen.New(activeScreenSession)
        currentEditId != null && (editing != null || editingSnapshot?.id == currentEditId) ->
            AppScreen.Edit(currentEditId, activeScreenSession)
        else -> AppScreen.List
    }

    AnimatedContent(
        targetState = screen,
        contentKey = { target ->
            when (target) {
                AppScreen.List -> "list"
                is AppScreen.New -> "new:${target.session}"
                is AppScreen.Edit -> "edit:${target.id}:${target.session}"
            }
        },
        transitionSpec = {
            val motion = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.92f, stiffness = 420f)
            if (targetState == AppScreen.List) {
                (slideInHorizontally(motion) { -it / 3 } + fadeIn()).togetherWith(
                    slideOutHorizontally(motion) { it } + fadeOut(),
                )
            } else {
                (slideInHorizontally(motion) { it } + fadeIn()).togetherWith(
                    slideOutHorizontally(motion) { -it / 3 } + fadeOut(),
                )
            }
        },
        label = "화면 전환",
    ) { target ->
        when (target) {
            is AppScreen.New -> {
                BackHandler { navigateToList() }
                key(target.session) {
                    SavingsEditScreen(
                        initial = null,
                        today = today,
                        onSave = {
                            viewModel.save(it)
                            navigateToList()
                        },
                        onDelete = null,
                        onBack = { navigateToList() },
                    )
                }
            }
            is AppScreen.Edit -> {
                val targetEditing = items?.firstOrNull { it.id == target.id } ?: editingSnapshot?.takeIf { it.id == target.id }
                BackHandler { navigateToList() }
                key(target.id, target.session) {
                    SavingsEditScreen(
                        initial = targetEditing,
                        today = today,
                        onSave = {
                            viewModel.save(it)
                            navigateToList()
                        },
                        onDelete = {
                            viewModel.delete(target.id)
                            navigateToList()
                        },
                        onBack = { navigateToList() },
                    )
                }
            }
            AppScreen.List -> {
                listState.SaveableStateProvider("list") {
                    SavingsListScreen(
                        items = items,
                        today = today,
                        canPinWidget = viewModel.canPinWidget,
                        onAdd = { navigateToNew() },
                        onEdit = { navigateToEdit(it.id) },
                        onDelete = { viewModel.delete(it.id) },
                        onPinWidget = viewModel::requestPinWidget,
                        onPinPortfolioWidget = viewModel::requestPinPortfolioWidget,
                    )
                }
            }
        }
    }
}
