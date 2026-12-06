package com.hvboq.savingswidget.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate

private const val NEW_SAVINGS = "__new__"

@Composable
internal fun SavingsApp(
    viewModel: SavingsViewModel = viewModel(),
    pendingDeepLink: DeepLinkRequest? = null,
    onConsumeDeepLink: (String) -> Unit = {},
) {
    val items by viewModel.savings.collectAsStateWithLifecycle()
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberSaveableStateHolder()

    // 앱을 켜 둔 채 날짜가 바뀌어도 D-day와 예상 금액이 맞도록 화면에 돌아올 때마다 갱신한다.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }

    LaunchedEffect(pendingDeepLink, items) {
        val request = pendingDeepLink ?: return@LaunchedEffect
        when (val action = resolveDeepLink(request.link, items)) {
            DeepLinkResolution.Defer -> return@LaunchedEffect
            DeepLinkResolution.Ignore -> Unit
            DeepLinkResolution.OpenAdd -> {
                today = LocalDate.now()
                editingId = NEW_SAVINGS
            }
            is DeepLinkResolution.OpenEdit -> {
                today = LocalDate.now()
                editingId = action.savingsId
            }
            DeepLinkResolution.OpenPortfolio -> {
                today = LocalDate.now()
                editingId = null
            }
        }
        onConsumeDeepLink(request.id)
    }

    val id = editingId
    val editing = id?.let { target -> items?.firstOrNull { it.id == target } }
    LaunchedEffect(id, items) {
        if (id != null && id != NEW_SAVINGS && items != null && items?.none { it.id == id } == true) {
            editingId = null
        }
    }

    if (id != null && (id == NEW_SAVINGS || editing != null)) {
        BackHandler { editingId = null }
        key(id) {
            SavingsEditScreen(
                initial = editing,
                today = today,
                onSave = {
                    viewModel.save(it)
                    editingId = null
                },
                onDelete = editing?.let { target ->
                    {
                        viewModel.delete(target.id)
                        editingId = null
                    }
                },
                onBack = { editingId = null },
            )
        }
    } else {
        listState.SaveableStateProvider("list") {
            SavingsListScreen(
                items = items,
                today = today,
                canPinWidget = viewModel.canPinWidget,
                onAdd = { editingId = NEW_SAVINGS },
                onEdit = { editingId = it.id },
                onDelete = { viewModel.delete(it.id) },
                onPinWidget = viewModel::requestPinWidget,
            )
        }
    }
}
