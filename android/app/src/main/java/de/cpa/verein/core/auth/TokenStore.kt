package de.cpa.verein.core.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

data class Tokens(
    val accessToken: String,
    val refreshToken: String,
)

/** Persists the token pair encrypted; survives app restarts. */
class TokenStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: TokenCipher,
) {
    @Volatile
    private var cached: Tokens? = null

    @Volatile
    private var loaded = false

    suspend fun get(): Tokens? {
        if (!loaded) {
            val prefs = dataStore.data.first()
            val access = prefs[ACCESS]?.let(cipher::decrypt)
            val refresh = prefs[REFRESH]?.let(cipher::decrypt)
            cached = if (access != null && refresh != null) Tokens(access, refresh) else null
            loaded = true
        }
        return cached
    }

    suspend fun save(tokens: Tokens) {
        dataStore.edit {
            it[ACCESS] = cipher.encrypt(tokens.accessToken)
            it[REFRESH] = cipher.encrypt(tokens.refreshToken)
        }
        cached = tokens
        loaded = true
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
        cached = null
        loaded = true
    }

    private companion object {
        val ACCESS = stringPreferencesKey("access_token")
        val REFRESH = stringPreferencesKey("refresh_token")
    }
}
