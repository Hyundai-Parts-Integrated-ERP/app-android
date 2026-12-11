package com.allright.app.testing

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.network.ApiException
import com.allright.app.data.user.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 화면 테스트용 저장소. [error]를 정하면 로그인·비밀번호 변경이 그 에러를 던진다. 받은 값을 기록한다. */
class ScriptedAuthRepository(user: User? = branchUser()) : AuthRepository {
    private val _currentUser = MutableStateFlow(user)
    override val currentUser: StateFlow<User?> = _currentUser

    var error: ApiException? = null

    /** 로그인할 때 받은 "로그인 상태 유지" 값 */
    val keepLoggedInArgs = mutableListOf<Boolean>()

    override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult {
        keepLoggedInArgs += keepLoggedIn
        error?.let { throw it }
        return LoginResult(branchUser(), passwordChangeRequired = false)
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        error?.let { throw it }
    }

    override suspend fun restoreSession(): LoginResult? = null

    override suspend fun logout() {
        _currentUser.value = null
    }
}
