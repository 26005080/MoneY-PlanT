package com.arafat.moneyplant.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.ReminderFrequency
import com.arafat.moneyplant.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "moneyplant_settings")

data class SyncMetadata(
    val lastSyncedAt: Long? = null,
    val guestDisplayUid: String? = null,
    val lastSyncError: String? = null,
    val needsReviewWarning: String? = null,
    val pendingSettingsUpload: Boolean = false
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONE_TAKA_NOTE_ENABLED = booleanPreferencesKey("one_taka_note_enabled")
        val COINS_ENABLED = booleanPreferencesKey("coins_enabled")
        val SAVINGS_GOAL_AMOUNT = longPreferencesKey("savings_goal_amount")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_FREQUENCY = stringPreferencesKey("reminder_frequency")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val SETTINGS_UPDATED_AT = longPreferencesKey("settings_updated_at")

        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val GUEST_DISPLAY_UID = stringPreferencesKey("guest_display_uid")
        val LAST_SYNC_ERROR = stringPreferencesKey("last_sync_error")
        val NEEDS_REVIEW_WARNING = stringPreferencesKey("needs_review_warning")
        val PENDING_SETTINGS_UPLOAD = booleanPreferencesKey("pending_settings_upload")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            language = prefs[Keys.LANGUAGE] ?: "bn",
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                enumValues<ThemeMode>().firstOrNull { it.name == raw }
            } ?: ThemeMode.SYSTEM,
            oneTakaNoteEnabled = prefs[Keys.ONE_TAKA_NOTE_ENABLED] ?: false,
            coinsEnabled = prefs[Keys.COINS_ENABLED] ?: false,
            savingsGoalAmount = prefs[Keys.SAVINGS_GOAL_AMOUNT] ?: 0L,
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
            reminderFrequency = prefs[Keys.REMINDER_FREQUENCY]?.let { raw ->
                enumValues<ReminderFrequency>().firstOrNull { it.name == raw }
            } ?: ReminderFrequency.OFF,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 20,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH],
            settingsUpdatedAt = prefs[Keys.SETTINGS_UPDATED_AT] ?: 1L
        )
    }

    val syncMetadataFlow: Flow<SyncMetadata> = context.dataStore.data.map { prefs ->
        SyncMetadata(
            lastSyncedAt = prefs[Keys.LAST_SYNCED_AT],
            guestDisplayUid = prefs[Keys.GUEST_DISPLAY_UID],
            lastSyncError = prefs[Keys.LAST_SYNC_ERROR],
            needsReviewWarning = prefs[Keys.NEEDS_REVIEW_WARNING],
            pendingSettingsUpload = prefs[Keys.PENDING_SETTINGS_UPLOAD] ?: false
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun getSyncMetadata(): SyncMetadata = syncMetadataFlow.first()

    suspend fun updateSettings(
        markPendingSync: Boolean = true,
        transform: (AppSettings) -> AppSettings
    ) {
        val current = getSettings()
        val updated = transform(current).copy(settingsUpdatedAt = System.currentTimeMillis())
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = updated.language
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.ONE_TAKA_NOTE_ENABLED] = updated.oneTakaNoteEnabled
            prefs[Keys.COINS_ENABLED] = updated.coinsEnabled
            prefs[Keys.SAVINGS_GOAL_AMOUNT] = updated.savingsGoalAmount
            prefs[Keys.REMINDER_ENABLED] = updated.reminderEnabled
            prefs[Keys.REMINDER_FREQUENCY] = updated.reminderFrequency.name
            prefs[Keys.REMINDER_HOUR] = updated.reminderHour
            prefs[Keys.REMINDER_MINUTE] = updated.reminderMinute
            prefs[Keys.APP_LOCK_ENABLED] = updated.appLockEnabled
            if (updated.pinHash != null) {
                prefs[Keys.PIN_HASH] = updated.pinHash
            } else {
                prefs.remove(Keys.PIN_HASH)
            }
            prefs[Keys.SETTINGS_UPDATED_AT] = updated.settingsUpdatedAt
            if (markPendingSync) {
                prefs[Keys.PENDING_SETTINGS_UPLOAD] = true
            }
        }
    }

    suspend fun applyRemoteSettings(remote: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = remote.language
            prefs[Keys.THEME_MODE] = remote.themeMode.name
            prefs[Keys.ONE_TAKA_NOTE_ENABLED] = remote.oneTakaNoteEnabled
            prefs[Keys.COINS_ENABLED] = remote.coinsEnabled
            prefs[Keys.SAVINGS_GOAL_AMOUNT] = remote.savingsGoalAmount
            prefs[Keys.REMINDER_ENABLED] = remote.reminderEnabled
            prefs[Keys.REMINDER_FREQUENCY] = remote.reminderFrequency.name
            prefs[Keys.REMINDER_HOUR] = remote.reminderHour
            prefs[Keys.REMINDER_MINUTE] = remote.reminderMinute
            prefs[Keys.APP_LOCK_ENABLED] = remote.appLockEnabled
            prefs[Keys.SETTINGS_UPDATED_AT] = remote.settingsUpdatedAt
            prefs[Keys.PENDING_SETTINGS_UPLOAD] = false
        }
    }

    suspend fun setSyncMetadata(transform: (SyncMetadata) -> SyncMetadata) {
        val current = getSyncMetadata()
        val next = transform(current)
        context.dataStore.edit { prefs ->
            if (next.lastSyncedAt != null) prefs[Keys.LAST_SYNCED_AT] = next.lastSyncedAt else prefs.remove(Keys.LAST_SYNCED_AT)
            if (next.guestDisplayUid != null) prefs[Keys.GUEST_DISPLAY_UID] = next.guestDisplayUid else prefs.remove(Keys.GUEST_DISPLAY_UID)
            if (next.lastSyncError != null) prefs[Keys.LAST_SYNC_ERROR] = next.lastSyncError else prefs.remove(Keys.LAST_SYNC_ERROR)
            if (next.needsReviewWarning != null) prefs[Keys.NEEDS_REVIEW_WARNING] = next.needsReviewWarning else prefs.remove(Keys.NEEDS_REVIEW_WARNING)
            prefs[Keys.PENDING_SETTINGS_UPLOAD] = next.pendingSettingsUpload
        }
    }

    companion object {
        fun hashPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest("moneyplant:$pin".toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
