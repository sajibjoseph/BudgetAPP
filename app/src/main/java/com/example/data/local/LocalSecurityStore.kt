package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.securityDataStore by preferencesDataStore(name = "clearledger_local_prefs")

data class LocalSecurityPrefs(
    val biometricLockEnabled: Boolean = false,
    val privacyMaskEnabled: Boolean = false,
    val themeMode: String = "SYSTEM",
    val gmailDisconnectedLocally: Boolean = false
)

class LocalSecurityStore(private val context: Context) {

    private object Keys {
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val PRIVACY_MASK = booleanPreferencesKey("privacy_mask_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GMAIL_DISCONNECTED = booleanPreferencesKey("gmail_disconnected_locally")
    }

    val prefsFlow: Flow<LocalSecurityPrefs> = context.securityDataStore.data.map { prefs ->
        LocalSecurityPrefs(
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            privacyMaskEnabled = prefs[Keys.PRIVACY_MASK] ?: false,
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            gmailDisconnectedLocally = prefs[Keys.GMAIL_DISCONNECTED] ?: false
        )
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setPrivacyMask(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.PRIVACY_MASK] = enabled }
    }

    suspend fun setThemeMode(mode: String) {
        context.securityDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setGmailDisconnectedLocally(disconnected: Boolean) {
        context.securityDataStore.edit { it[Keys.GMAIL_DISCONNECTED] = disconnected }
    }
}
