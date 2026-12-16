package com.allright.app.core.network.auth

import kotlinx.serialization.Serializable
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * `POST /api/v1/user/auth/app/refresh`. [TokenAuthenticator]가 OkHttp 스레드에서 바로 부르므로
 * suspend가 아니라 [Call]을 돌려준다. 토큰을 붙이지 않는 별도 클라이언트로 만든다.
 */
interface TokenRefreshApi {

    @POST(REFRESH_PATH)
    fun refresh(@Body body: RefreshRequest): Call<TokenResponse>
}

@Serializable
data class RefreshRequest(
    val refreshToken: String,
)

/** 로그인·재발급 응답의 토큰 부분. `expiresIn`은 초 단위(access 30분, refresh 7일). */
@Serializable
data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val refreshExpiresIn: Long,
)

internal const val LOGIN_PATH = "api/v1/user/auth/app/login"
internal const val REFRESH_PATH = "api/v1/user/auth/app/refresh"
internal const val INITIAL_PASSWORD_PATH = "api/v1/user/auth/initial-password"
