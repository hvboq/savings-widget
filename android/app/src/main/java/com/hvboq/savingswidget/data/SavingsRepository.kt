package com.hvboq.savingswidget.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsJson
import com.hvboq.savingswidget.model.isValidSavingsId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.savingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "savings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** 앱과 위젯이 함께 쓰는 적금 저장소 (같은 프로세스의 DataStore 하나를 공유). */
class SavingsRepository(context: Context) {
    private val dataStore = context.applicationContext.savingsDataStore

    val savings: Flow<List<Savings>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> SavingsJson.decode(prefs[KEY]) }
        .distinctUntilChanged()

    suspend fun getAll(): List<Savings> = savings.first()

    suspend fun upsert(item: Savings) {
        if (!item.interestRate.isFinite() || !isValidSavingsId(item.id)) return
        dataStore.edit { prefs ->
            val items = SavingsJson.decode(prefs[KEY]).toMutableList()
            val index = items.indexOfFirst { it.id == item.id }
            if (index >= 0) items[index] = item else items += item
            prefs[KEY] = SavingsJson.encode(items)
        }
    }

    suspend fun delete(id: String) {
        dataStore.edit { prefs ->
            prefs[KEY] = SavingsJson.encode(SavingsJson.decode(prefs[KEY]).filterNot { it.id == id })
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("savings_json")
    }
}
