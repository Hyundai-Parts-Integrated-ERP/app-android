package com.allright.app.core.network.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** [TokenStore]를 DataStore 파일(`datastore/auth.preferences_pb`)에 저장한다. 이 파일은 백업에서 뺐다. */
@Singleton
class DataStoreTokenStore @Inject constructor(
    @param:AuthDataStore private val dataStore: DataStore<Preferences>,
) : TokenStore {

    private val _tokens = MutableStateFlow<AuthTokens?>(null)
    override val tokens: StateFlow<AuthTokens?> = _tokens.asStateFlow()

    override suspend fun restore(): AuthTokens? {
        val preferences = try {
            dataStore.data.first()
        } catch (e: IOException) {
            return null
        }
        val accessToken = preferences[ACCESS_TOKEN]
        val refreshToken = preferences[REFRESH_TOKEN]
        val restored = if (accessToken != null && refreshToken != null) AuthTokens(accessToken, refreshToken) else null
        _tokens.value = restored
        return restored
    }

    override suspend fun save(tokens: AuthTokens) {
        _tokens.value = tokens
        dataStore.edit {
            it[ACCESS_TOKEN] = tokens.accessToken
            it[REFRESH_TOKEN] = tokens.refreshToken
        }
    }

    override suspend fun clear() {
        _tokens.value = null
        dataStore.edit { it.clear() }
    }

    private companion object {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    }
}
