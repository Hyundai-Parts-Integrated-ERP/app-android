package com.allright.app.data.user

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.auth.AuthTokens
import com.allright.app.core.network.auth.RefreshRequest
import com.allright.app.core.network.auth.TokenStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 서버로 로그인하는 [AuthRepository]. 토큰은 [TokenStore]에 두고 화면에는 사용자만 보여 준다. */
@Singleton
class RemoteAuthRepository @Inject constructor(
    private val api: AuthApi,
    private val tokenStore: TokenStore,
) : AuthRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    /**
     * 토큰을 저장한 뒤 내 정보를 불러와 근무 환경까지 채운다.
     * 내 정보를 못 받으면 로그인을 끝까지 하지 못한 것이라 토큰을 지운다.
     */
    override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult {
        val response = apiCall { api.login(LoginRequest(employeeNumber, password)) }
        tokenStore.save(AuthTokens(response.accessToken, response.refreshToken), keepLoggedIn)
        val user = try {
            apiCall { api.me() }.toUser()
        } catch (e: ApiException) {
            tokenStore.clear()
            throw e
        }
        _currentUser.value = user
        return LoginResult(user = user, passwordChangeRequired = response.passwordChangeRequired)
    }

    /**
     * 서버는 비밀번호를 바꾸면 이 사용자의 refresh 토큰을 모두 폐기한다.
     * 지금 access 토큰이 만료되면 재발급이 안 되므로 새 비밀번호로 바로 다시 로그인해 새 토큰을 받는다.
     * 다시 로그인하지 못하면 비밀번호는 이미 바뀐 것이라, 토큰을 지우고 로그인 화면에서 새 비밀번호로 들어오게 한다.
     */
    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        val employeeNumber = _currentUser.value?.employeeNumber ?: throw unauthenticated()
        apiCall { api.changePassword(ChangePasswordRequest(currentPassword, newPassword)) }
        try {
            login(employeeNumber, newPassword, tokenStore.keepLoggedIn)
        } catch (e: ApiException) {
            tokenStore.clear()
            _currentUser.value = null
            throw unauthenticated()
        }
    }

    /** 서버 로그아웃이 실패해도(네트워크, 이미 만료된 토큰) 기기에서는 토큰과 사용자를 지운다. */
    override suspend fun logout() {
        val refreshToken = tokenStore.tokens.value?.refreshToken
        try {
            if (refreshToken != null) apiCall { api.logout(RefreshRequest(refreshToken)) }
        } finally {
            tokenStore.clear()
            _currentUser.value = null
        }
    }
}

private fun unauthenticated() = ApiException(401, ErrorCode.UNAUTHENTICATED, "인증이 필요합니다.")

private fun MyInfoResponse.toUser() = User(
    employeeNumber = employeeNumber,
    name = name,
    role = role,
    tenancyType = tenancyType,
    tenancyCode = tenancyCode,
    tenancyName = tenancyName.orEmpty(),
    workContext = workContext,
    status = status,
)
