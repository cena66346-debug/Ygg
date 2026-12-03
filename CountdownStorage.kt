package com.minimal.countdown.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "countdown_prefs")

data class StoredCountdown(
    val eventName: String = "",
    val targetEpochDay: Long? = null,
    val isActive: Boolean = false,
    val isFinished: Boolean = false
) {
    val targetDate: LocalDate?
        get() = targetEpochDay?.let(LocalDate::ofEpochDay)

    fun daysLeft(today: LocalDate = LocalDate.now()): Long {
        val target = targetDate ?: return 0L
        return ChronoUnit.DAYS.between(today, target)
    }
}

class CountdownStorage(private val context: Context) {

    private object Keys {
        val EVENT_NAME = stringPreferencesKey("event_name")
        val TARGET_EPOCH_DAY = longPreferencesKey("target_epoch_day")
        val IS_ACTIVE = booleanPreferencesKey("is_active")
        val IS_FINISHED = booleanPreferencesKey("is_finished")
    }

    val countdownFlow: Flow<StoredCountdown> = context.dataStore.data.map { prefs ->
        StoredCountdown(
            eventName = prefs[Keys.EVENT_NAME] ?: "",
            targetEpochDay = prefs[Keys.TARGET_EPOCH_DAY],
            isActive = prefs[Keys.IS_ACTIVE] ?: false,
            isFinished = prefs[Keys.IS_FINISHED] ?: false
        )
    }

    suspend fun getCountdown(): StoredCountdown = countdownFlow.first()

    suspend fun saveCountdown(eventName: String, targetDate: LocalDate) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EVENT_NAME] = eventName.trim()
            prefs[Keys.TARGET_EPOCH_DAY] = targetDate.toEpochDay()
            prefs[Keys.IS_ACTIVE] = true
            prefs[Keys.IS_FINISHED] = false
        }
    }

    suspend fun markFinished() {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_ACTIVE] = false
            prefs[Keys.IS_FINISHED] = true
        }
    }

    suspend fun clearCountdown() {
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
