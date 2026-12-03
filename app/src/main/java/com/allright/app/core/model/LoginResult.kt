package com.allright.app.core.model

/**
 * 로그인 결과. 토큰은 저장소가 보관하고 화면에는 넘기지 않는다.
 *
 * @property passwordChangeRequired true면 비밀번호 변경 화면(강제)으로 보낸다.
 */
data class LoginResult(
    val user: User,
    val passwordChangeRequired: Boolean,
)
