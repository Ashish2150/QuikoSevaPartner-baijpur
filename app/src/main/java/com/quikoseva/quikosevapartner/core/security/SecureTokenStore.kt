package com.quikoseva.quikosevapartner.core.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.secureStore: DataStore<Preferences> by preferencesDataStore(name = "partner_secure")

data class Tokens(val access: String, val refresh: String, val accessExpiresAtMillis: Long) {
    // Never print token values.
    override fun toString() = "Tokens(redacted)"
}

/** The part of the token store the networking layer needs (lets the HTTP stack be tested without Android). */
interface SessionTokens {
    suspend fun load(): Tokens?
    suspend fun save(tokens: Tokens)
    suspend fun clear()
}

/**
 * Stores session tokens encrypted with an Android Keystore-backed AES-GCM key. The access token is
 * short-lived (server decides); the refresh token is rotated by the server on every refresh.
 * This file is excluded from backups (see backup_rules / data_extraction_rules).
 */
@Singleton
class SecureTokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val crypto: Crypto,
) : SessionTokens {
    private val store get() = context.secureStore

    override suspend fun save(tokens: Tokens) {
        store.edit {
            it[ACCESS] = crypto.encrypt(tokens.access)
            it[REFRESH] = crypto.encrypt(tokens.refresh)
            it[EXPIRY] = crypto.encrypt(tokens.accessExpiresAtMillis.toString())
        }
    }

    override suspend fun load(): Tokens? {
        val p = store.data.first()
        val access = p[ACCESS]?.let(crypto::decrypt) ?: return null
        val refresh = p[REFRESH]?.let(crypto::decrypt) ?: return null
        val expiry = p[EXPIRY]?.let(crypto::decrypt)?.toLongOrNull() ?: return null
        return Tokens(access, refresh, expiry)
    }

    /** Secure logout: remove ciphertext and destroy the key. */
    override suspend fun clear() {
        store.edit { it.clear() }
        (crypto as? KeystoreCrypto)?.reset()
    }

    private companion object {
        val ACCESS = stringPreferencesKey("a")
        val REFRESH = stringPreferencesKey("r")
        val EXPIRY = stringPreferencesKey("e")
    }
}
