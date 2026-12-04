package com.hvboq.savingswidget.ui

import android.app.Application
import android.appwidget.AppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.widget.SavingsWidgetReceiver
import com.hvboq.savingswidget.widget.WidgetUpdater
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SavingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SavingsRepository(application)

    /** null이면 아직 불러오는 중 */
    val savings: StateFlow<List<Savings>?> = repository.savings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val canPinWidget: Boolean =
        AppWidgetManager.getInstance(application).isRequestPinAppWidgetSupported

    fun save(item: Savings) {
        viewModelScope.launch {
            repository.upsert(item)
            WidgetUpdater.refresh(getApplication())
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            repository.delete(id)
            WidgetUpdater.refresh(getApplication())
        }
    }

    fun requestPinWidget() {
        viewModelScope.launch {
            GlanceAppWidgetManager(getApplication())
                .requestPinGlanceAppWidget(SavingsWidgetReceiver::class.java)
        }
    }
}
