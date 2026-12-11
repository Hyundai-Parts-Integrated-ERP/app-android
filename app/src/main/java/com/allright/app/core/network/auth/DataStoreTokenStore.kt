package com.allright.app.core.network.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
) : TokenStore() {

    override suspend fun read(): AuthTokens? {
        val preferences = try {
            dataStore.data.first()
        } catch (e: IOException) {
            return null
        }
        val accessToken = preferences[ACCESS_TOKEN] ?: return null
        val refreshToken = preferences[REFRESH_TOKEN] ?: return null
        return AuthTokens(accessToken, refreshToken)
    }

    override suspend fun write(tokens: AuthTokens?): Boolean =
        try {
            dataStore.edit {
                if (tokens == null) {
                    it.clear()
                } else {
                    it[ACCESS_TOKEN] = tokens.accessToken
                    it[REFRESH_TOKEN] = tokens.refreshToken
                }
            }
            true
        } catch (e: IOException) {
            false
        }

    private companion object {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    }
}
