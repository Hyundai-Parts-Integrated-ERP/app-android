package com.allright.app.testing

import com.allright.app.core.network.auth.AuthTokens
import com.allright.app.core.network.auth.TokenStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 기기에 저장하지 않고 메모리에만 두는 [TokenStore]. */
class FakeTokenStore(initial: AuthTokens? = null) : TokenStore {

    private val _tokens = MutableStateFlow(initial)
    override val tokens: StateFlow<AuthTokens?> = _tokens

    override var keepLoggedIn: Boolean = initial != null

    override suspend fun restore(): AuthTokens? = _tokens.value

    override suspend fun save(tokens: AuthTokens, keepLoggedIn: Boolean) {
        _tokens.value = tokens
        this.keepLoggedIn = keepLoggedIn
    }

    override suspend fun clear() {
        _tokens.value = null
        keepLoggedIn = false
    }
}
