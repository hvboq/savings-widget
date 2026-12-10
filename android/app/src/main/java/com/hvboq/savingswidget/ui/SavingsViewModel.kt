package com.hvboq.savingswidget.ui

import android.app.Application
import android.appwidget.AppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.widget.SavingsPortfolioWidgetReceiver
import com.hvboq.savingswidget.widget.SavingsWidgetReceiver
import com.hvboq.savingswidget.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class SavingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SavingsRepository(application)
    private val mutationMutex = Mutex()

    /** null이면 아직 불러오는 중 */
    val savings: StateFlow<List<Savings>?> = repository.savings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val canPinWidget: Boolean =
        AppWidgetManager.getInstance(application).isRequestPinAppWidgetSupported

    fun save(item: Savings) {
        viewModelScope.launch {
            mutationMutex.withLock {
                withContext(NonCancellable) {
                    repository.upsert(item)
                    refreshWidgetsSafely()
                }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                withContext(NonCancellable) {
                    repository.delete(id)
                    refreshWidgetsSafely()
                }
            }
        }
    }

    private suspend fun refreshWidgetsSafely() {
        try {
            withTimeoutOrNull(10_000L) {
                WidgetUpdater.refresh(getApplication())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
    }

    fun requestPinWidget() = requestPin(SavingsWidgetReceiver::class.java)

    fun requestPinPortfolioWidget() = requestPin(SavingsPortfolioWidgetReceiver::class.java)

    private fun <T : GlanceAppWidgetReceiver> requestPin(receiver: Class<T>) {
        viewModelScope.launch {
            try {
                GlanceAppWidgetManager(getApplication())
                    .requestPinGlanceAppWidget(receiver)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
    }
}
