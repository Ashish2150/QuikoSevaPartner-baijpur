package com.quikoseva.quikosevapartner.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.quikoseva.quikosevapartner.domain.PartnerAccount
import com.quikoseva.quikosevapartner.domain.PartnerThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.partnerPreferencesStore: DataStore<Preferences> by preferencesDataStore(name = "partner_preferences")

@Singleton
class PartnerPreferencesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val store get() = context.partnerPreferencesStore

    /** Unreadable storage degrades to defaults (signed out, system theme) instead of crashing the app. */
    private val data: Flow<Preferences> = store.data.catch { error ->
        if (error is IOException) {
            Log.e(TAG, "Could not read stored preferences; using defaults", error)
            emit(emptyPreferences())
        } else {
            throw error
        }
    }

    val themeMode: Flow<PartnerThemeMode> = data.map { preferences ->
        preferences[THEME_MODE]?.let { saved ->
            PartnerThemeMode.entries.firstOrNull { it.name == saved }
        } ?: PartnerThemeMode.SYSTEM
    }

    /** The signed-in partner restored on app start, or null when signed out. */
    val account: Flow<PartnerAccount?> = data.map { preferences ->
        val id = preferences[ACCOUNT_ID]
        val email = preferences[ACCOUNT_EMAIL]
        if (id.isNullOrBlank() || email.isNullOrBlank()) {
            null
        } else {
            PartnerAccount(id = id, name = preferences[ACCOUNT_NAME].orEmpty(), email = email)
        }
    }

    suspend fun setThemeMode(mode: PartnerThemeMode) {
        store.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setAccount(account: PartnerAccount?) {
        store.edit { preferences ->
            if (account == null) {
                preferences.remove(ACCOUNT_ID)
                preferences.remove(ACCOUNT_NAME)
                preferences.remove(ACCOUNT_EMAIL)
            } else {
                preferences[ACCOUNT_ID] = account.id
                preferences[ACCOUNT_NAME] = account.name
                preferences[ACCOUNT_EMAIL] = account.email
            }
        }
    }

    private companion object {
        const val TAG = "PartnerPreferences"
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCOUNT_ID = stringPreferencesKey("account_id")
        val ACCOUNT_NAME = stringPreferencesKey("account_name")
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
    }
}
