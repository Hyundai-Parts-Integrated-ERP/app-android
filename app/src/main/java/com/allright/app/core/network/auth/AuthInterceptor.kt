package com.allright.app.core.network.auth

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * 요청마다 `Authorization: Bearer <access 토큰>`을 붙이고, 어느 세션의 토큰인지 요청에 달아 둔다([TokenSession]).
 * 로그인·재발급 요청과 로그인 전 요청에는 붙이지 않는다.
 */
class AuthInterceptor(
    private val tokenStore: TokenStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = tokenStore.session
        if (session == null || request.isTokenFree()) return chain.proceed(request)
        return chain.proceed(request.withSession(session))
    }
}

/**
 * 토큰 없이 보내는 요청. 만료된 토큰을 붙이면 Gateway가 로그인 요청까지 거절한다.
 * 초기 비밀번호 변경은 토큰을 받기 전에 부르므로 이전 세션의 토큰이 남아 있어도 붙이지 않는다.
 */
internal fun Request.isTokenFree(): Boolean =
    url.encodedPath.let { it.endsWith(LOGIN_PATH) || it.endsWith(REFRESH_PATH) || it.endsWith(INITIAL_PASSWORD_PATH) }

internal fun Request.withSession(session: TokenSession): Request =
    newBuilder()
        .header(AUTHORIZATION, "$BEARER${session.tokens.accessToken}")
        .tag(TokenSession::class.java, session)
        .build()

private const val AUTHORIZATION = "Authorization"
private const val BEARER = "Bearer "
