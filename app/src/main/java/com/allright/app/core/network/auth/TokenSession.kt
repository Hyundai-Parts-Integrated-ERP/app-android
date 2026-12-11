package com.allright.app.core.network.auth

/**
 * 로그인 한 번이 세션 하나다. 로그인할 때마다 [id]가 바뀌고, 재발급은 같은 세션의 [tokens]만 바꾼다.
 * 요청에 이 값을 달아 두면 401을 받았을 때 그 요청이 지금 세션의 것인지 알 수 있다.
 */
data class TokenSession(
    val id: Long,
    val tokens: AuthTokens,
)
