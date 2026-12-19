package com.hvboq.savingswidget.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsJson
import com.hvboq.savingswidget.model.isValidSavingsId
import com.hvboq.savingswidget.model.stripControlAndBidiChars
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
class SavingsRepository internal constructor(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.savingsDataStore)

    val savings: Flow<List<Savings>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> SavingsJson.decode(prefs[KEY]) }
        .distinctUntilChanged()

    suspend fun getAll(): List<Savings> = savings.first()

    suspend fun upsert(item: Savings) {
        if (!item.interestRate.isFinite() || item.interestRate < 0.0 || !isValidSavingsId(item.id)) return
        val sanitizedItem = item.copy(name = stripControlAndBidiChars(item.name))
        dataStore.edit { prefs ->
            val items = prefs.readForWrite().toMutableList()
            val index = items.indexOfFirst { it.id == sanitizedItem.id }
            if (index >= 0) items[index] = sanitizedItem else items += sanitizedItem
            val encoded = runCatching { SavingsJson.encode(items) }.getOrNull() ?: return@edit
            prefs[KEY] = encoded
        }
    }

    suspend fun delete(id: String) {
        dataStore.edit { prefs ->
            // 읽을 수 없는 데이터는 지울 항목도 알 수 없으므로 그대로 둔다.
            val items = SavingsJson.decodeOrNull(prefs[KEY]) ?: return@edit
            val filtered = items.filterNot { it.id == id }
            if (filtered.size == items.size) return@edit
            val encoded = runCatching { SavingsJson.encode(filtered) }.getOrNull() ?: return@edit
            prefs[KEY] = encoded
        }
    }

    /** 읽을 수 없는 기존 데이터는 덮어쓰기 전에 백업 키로 옮겨 복구할 수 있게 둔다. */
    private fun MutablePreferences.readForWrite(): List<Savings> {
        val raw = this[KEY]
        return SavingsJson.decodeOrNull(raw) ?: run {
            if (raw != null) this[BACKUP_KEY] = raw
            emptyList()
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("savings_json")
        val BACKUP_KEY = stringPreferencesKey("savings_json_unreadable_backup")
    }
}
