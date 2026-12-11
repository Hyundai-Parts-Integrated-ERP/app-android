package com.allright.app.testing

import com.allright.app.core.network.auth.AuthTokens
import com.allright.app.core.network.auth.TokenStore
import kotlinx.coroutines.runBlocking

/** 기기 대신 메모리에 저장하는 [TokenStore]. [initial]을 주면 "로그인 상태 유지"로 로그인된 채 시작한다. */
class FakeTokenStore(initial: AuthTokens? = null) : TokenStore() {

    private var stored: AuthTokens? = null

    init {
        if (initial != null) runBlocking { save(initial, keepLoggedIn = true) }
    }

    override suspend fun read(): AuthTokens? = stored

    override suspend fun write(tokens: AuthTokens?): Boolean {
        stored = tokens
        return true
    }
}
