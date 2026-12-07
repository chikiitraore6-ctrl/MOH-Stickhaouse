package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "moh_settings")

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    FR("fr"),
    EN("en");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val autoBackupEnabled: Boolean = true,
    val lastAutoBackupAt: Long = 0L,
)

class SettingsRepository(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("app_language")
    private val keyAutoBackup = booleanPreferencesKey("auto_backup_enabled")
    private val keyLastAutoBackup = longPreferencesKey("last_auto_backup_at")

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            language = AppLanguage.fromCode(prefs[keyLanguage]),
            autoBackupEnabled = prefs[keyAutoBackup] ?: true,
            lastAutoBackupAt = prefs[keyLastAutoBackup] ?: 0L,
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[keyLanguage] = language.code }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[keyAutoBackup] = enabled }
    }

    suspend fun updateLastAutoBackup(timestamp: Long) {
        context.dataStore.edit { it[keyLastAutoBackup] = timestamp }
    }
}
