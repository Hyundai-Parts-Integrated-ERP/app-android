package com.allright.app.core.network.auth

import kotlinx.coroutines.flow.StateFlow

/**
 * 로그인 토큰 보관. 메모리 값([tokens])을 먼저 바꾸고, "로그인 상태 유지"를 골랐으면 기기에도 저장해
 * 앱을 다시 켜도 남게 한다.
 */
interface TokenStore {

    /** 지금 토큰. 로그인 전이거나 세션이 끝났으면 null. 요청마다 읽으므로 기기 저장소가 아니라 메모리 값이다. */
    val tokens: StateFlow<AuthTokens?>

    /** 지금 토큰을 기기에도 저장하고 있으면 true(로그인 상태 유지). 재발급한 토큰도 같은 방식으로 저장한다. */
    val keepLoggedIn: Boolean

    /** 앱을 다시 켰을 때 기기에 저장해 둔 토큰을 [tokens]로 올린다. 없으면 null. */
    suspend fun restore(): AuthTokens?

    /** [keepLoggedIn]이 false면 메모리에만 두고 기기의 토큰은 지운다. 그러면 앱을 다시 켤 때 로그인부터 한다. */
    suspend fun save(tokens: AuthTokens, keepLoggedIn: Boolean)

    suspend fun clear()
}
