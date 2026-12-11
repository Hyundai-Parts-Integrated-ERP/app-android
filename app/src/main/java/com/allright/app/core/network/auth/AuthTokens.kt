package com.allright.app.core.network.auth

/** 서버가 준 토큰 한 쌍. 재발급하면 access와 refresh가 둘 다 새로 바뀐다. */
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
)
