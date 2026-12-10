package com.allright.app.core.network.auth

import kotlinx.coroutines.flow.StateFlow

/** 로그인 토큰 보관. 메모리 값([tokens])을 먼저 바꾸고 기기에도 저장해 앱을 다시 켜도 남게 한다. */
interface TokenStore {

    /** 지금 토큰. 로그인 전이거나 세션이 끝났으면 null. 요청마다 읽으므로 기기 저장소가 아니라 메모리 값이다. */
    val tokens: StateFlow<AuthTokens?>

    /** 앱을 다시 켰을 때 기기에 저장해 둔 토큰을 [tokens]로 올린다. 없으면 null. */
    suspend fun restore(): AuthTokens?

    suspend fun save(tokens: AuthTokens)

    suspend fun clear()
}
