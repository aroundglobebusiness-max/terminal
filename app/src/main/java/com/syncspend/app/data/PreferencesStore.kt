package com.syncspend.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(name = "syncspend_settings")

data class AppPreferences(
    val biometricEnabled: Boolean = true,
    val billReminderEnabled: Boolean = true,
    val hideBalances: Boolean = false,
    val localStorageEnabled: Boolean = true,
    val lastSyncedAt: Long? = null,
    val lastBackupAt: Long? = null
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val BiometricEnabled = booleanPreferencesKey("biometric_enabled")
        val BillReminderEnabled = booleanPreferencesKey("bill_reminder_enabled")
        val HideBalances = booleanPreferencesKey("hide_balances")
        val LocalStorageEnabled = booleanPreferencesKey("local_storage_enabled")
        val LastSyncedAt = longPreferencesKey("last_synced_at")
        val LastBackupAt = longPreferencesKey("last_backup_at")
    }

    val preferencesFlow: Flow<AppPreferences> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> prefs.toAppPreferences() }

    val isBiometricEnabled: Flow<Boolean> = preferencesFlow.map { it.biometricEnabled }

    suspend fun updateBiometric(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BiometricEnabled] = enabled }
    }

    suspend fun updateBillReminder(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BillReminderEnabled] = enabled }
    }

    suspend fun updateHideBalances(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HideBalances] = enabled }
    }

    suspend fun updateLocalStorage(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LocalStorageEnabled] = enabled }
    }

    suspend fun updateLastSyncedAt(timestamp: Long?) {
        context.settingsDataStore.edit {
            if (timestamp == null) it.remove(Keys.LastSyncedAt) else it[Keys.LastSyncedAt] = timestamp
        }
    }

    suspend fun updateLastBackupAt(timestamp: Long?) {
        context.settingsDataStore.edit {
            if (timestamp == null) it.remove(Keys.LastBackupAt) else it[Keys.LastBackupAt] = timestamp
        }
    }

    private fun Preferences.toAppPreferences(): AppPreferences = AppPreferences(
        biometricEnabled = this[Keys.BiometricEnabled] ?: true,
        billReminderEnabled = this[Keys.BillReminderEnabled] ?: true,
        hideBalances = this[Keys.HideBalances] ?: false,
        localStorageEnabled = this[Keys.LocalStorageEnabled] ?: true,
        lastSyncedAt = this[Keys.LastSyncedAt],
        lastBackupAt = this[Keys.LastBackupAt]
    )
}
