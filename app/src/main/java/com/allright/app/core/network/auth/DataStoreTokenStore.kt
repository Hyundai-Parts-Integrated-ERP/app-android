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

/**
 * [TokenStore]를 DataStore 파일(`datastore/auth.preferences_pb`)에 저장한다. 이 파일은 백업에서 뺐다.
 * 파일에 토큰이 있으면 "로그인 상태 유지"를 고른 것이다.
 */
@Singleton
class DataStoreTokenStore @Inject constructor(
    @param:AuthDataStore private val dataStore: DataStore<Preferences>,
) : TokenStore {

    private val _tokens = MutableStateFlow<AuthTokens?>(null)
    override val tokens: StateFlow<AuthTokens?> = _tokens.asStateFlow()

    @Volatile
    override var keepLoggedIn: Boolean = false
        private set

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
        keepLoggedIn = restored != null
        return restored
    }

    override suspend fun save(tokens: AuthTokens, keepLoggedIn: Boolean) {
        _tokens.value = tokens
        this.keepLoggedIn = keepLoggedIn
        dataStore.edit {
            if (keepLoggedIn) {
                it[ACCESS_TOKEN] = tokens.accessToken
                it[REFRESH_TOKEN] = tokens.refreshToken
            } else {
                it.clear()
            }
        }
    }

    override suspend fun clear() {
        _tokens.value = null
        keepLoggedIn = false
        dataStore.edit { it.clear() }
    }

    private companion object {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    }
}
