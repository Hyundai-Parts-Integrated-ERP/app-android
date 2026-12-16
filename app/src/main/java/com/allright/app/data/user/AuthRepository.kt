package com.allright.app.data.user

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.network.ApiException
import kotlinx.coroutines.flow.StateFlow

/** 로그인과 비밀번호. 실패하면 모두 [ApiException]을 던진다. */
interface AuthRepository {

    /** 로그인한 사용자. 로그인 전이면 null. */
    val currentUser: StateFlow<User?>

    /**
     * `POST /api/v1/user/auth/app/login` (트래커 #1). 첫 로그인이면 `passwordChangeRequired`가 true다.
     * 임시 비밀번호 계정은 서버가 토큰을 주지 않아, 로그인 응답의 사용자로만 비밀번호 변경 화면에 들어간다.
     *
     * @param keepLoggedIn "로그인 상태 유지". true면 앱을 다시 켜도 로그인된 채로 시작한다.
     */
    suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean = false): LoginResult

    /**
     * 앱을 켤 때 부른다. 저장해 둔 토큰으로 내 정보를 다시 받아 로그인 상태를 되살린다.
     * 되살릴 세션이 없거나(로그인 상태 유지를 안 골랐거나 만료됨) 서버에 닿지 못하면 null이다.
     */
    suspend fun restoreSession(): LoginResult?

    /**
     * 비밀번호를 바꾸고 새 비밀번호로 다시 로그인한다. 성공하면 계정이 ACTIVE다.
     * 토큰 없이 로그인한 임시 비밀번호 계정은 `POST /api/v1/user/auth/initial-password`,
     * 로그인한 사용자는 `PATCH /api/v1/user/users/me/password` (트래커 #2)를 쓴다.
     */
    suspend fun changePassword(currentPassword: String, newPassword: String)

    /** `POST /api/v1/user/auth/app/logout` (트래커 #12) */
    suspend fun logout()
}
