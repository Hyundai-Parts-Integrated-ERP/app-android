package com.allright.app.core.network.auth

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/** 요청마다 `Authorization: Bearer <access 토큰>`을 붙인다. 로그인·재발급 요청과 로그인 전 요청에는 붙이지 않는다. */
class AuthInterceptor(
    private val tokenStore: TokenStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val accessToken = tokenStore.tokens.value?.accessToken
        if (accessToken == null || request.isTokenFree()) return chain.proceed(request)
        return chain.proceed(request.withBearer(accessToken))
    }
}

/** 토큰 없이 보내는 요청. 만료된 토큰을 붙이면 Gateway가 로그인 요청까지 거절한다. */
internal fun Request.isTokenFree(): Boolean =
    url.encodedPath.let { it.endsWith(LOGIN_PATH) || it.endsWith(REFRESH_PATH) }

internal fun Request.withBearer(accessToken: String): Request =
    newBuilder().header(AUTHORIZATION, "$BEARER$accessToken").build()

internal fun Request.bearerToken(): String? =
    header(AUTHORIZATION)?.removePrefix(BEARER)

private const val AUTHORIZATION = "Authorization"
private const val BEARER = "Bearer "
