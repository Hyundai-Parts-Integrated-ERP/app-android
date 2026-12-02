package com.allright.app.data.user

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.network.ApiException
import kotlinx.coroutines.flow.StateFlow

/** 로그인과 비밀번호. 실패하면 모두 [ApiException]을 던진다. */
interface AuthRepository {

    /** 로그인한 사용자. 로그인 전이면 null. */
    val currentUser: StateFlow<User?>

    /** `POST /api/v1/user/auth/login` (트래커 #1) */
    suspend fun login(employeeNumber: String, password: String): LoginResult

    /**
     * 임시 비밀번호를 등록된 이메일로 보내고, 일부를 가린 이메일(예: `s***@hdparts.co.kr`)을 돌려준다.
     * API 명세가 아직 없다.
     */
    suspend fun requestTemporaryPassword(employeeNumber: String): String

    /** `PATCH /api/v1/user/users/me/password` (트래커 #2). 성공하면 계정이 ACTIVE가 된다. */
    suspend fun changePassword(currentPassword: String, newPassword: String)

    /** `POST /api/v1/user/auth/logout` (트래커 #12) */
    suspend fun logout()
}
