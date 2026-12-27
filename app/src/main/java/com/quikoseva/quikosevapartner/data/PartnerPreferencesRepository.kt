package com.quikoseva.quikosevapartner.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.quikoseva.quikosevapartner.domain.PartnerThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.partnerPreferencesStore: DataStore<Preferences> by preferencesDataStore(name = "partner_preferences")

@Singleton
class PartnerPreferencesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val store get() = context.partnerPreferencesStore

    val themeMode: Flow<PartnerThemeMode> = store.data.map { preferences ->
        preferences[THEME_MODE]?.let { saved ->
            PartnerThemeMode.entries.firstOrNull { it.name == saved }
        } ?: PartnerThemeMode.SYSTEM
    }

    suspend fun setThemeMode(mode: PartnerThemeMode) {
        store.edit { it[THEME_MODE] = mode.name }
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
