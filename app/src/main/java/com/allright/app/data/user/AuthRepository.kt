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
     *
     * @param keepLoggedIn "로그인 상태 유지". true면 앱을 다시 켜도 로그인된 채로 시작한다.
     */
    suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean = false): LoginResult

    /** `PATCH /api/v1/user/users/me/password` (트래커 #2). 성공하면 계정이 ACTIVE가 된다. */
    suspend fun changePassword(currentPassword: String, newPassword: String)

    /** `POST /api/v1/user/auth/app/logout` (트래커 #12) */
    suspend fun logout()
}
