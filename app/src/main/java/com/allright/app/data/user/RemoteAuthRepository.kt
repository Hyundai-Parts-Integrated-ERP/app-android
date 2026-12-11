package com.allright.app.data.user

import com.allright.app.core.coroutine.ApplicationScope
import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.model.UserStatus
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.auth.AuthTokens
import com.allright.app.core.network.auth.RefreshRequest
import com.allright.app.core.network.auth.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** 서버로 로그인하는 [AuthRepository]. 토큰은 [TokenStore]에 두고 화면에는 사용자만 보여 준다. */
@Singleton
class RemoteAuthRepository @Inject constructor(
    private val api: AuthApi,
    private val tokenStore: TokenStore,
    @param:ApplicationScope scope: CoroutineScope,
) : AuthRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    /** 로그아웃의 "토큰 삭제 + 사용자 비움"과 재로그인의 "세션 확인 + 사용자 설정"이 섞이지 않게 한다. */
    private val userLock = Mutex()

    init {
        // refresh 토큰까지 만료돼 토큰이 지워지면 사용자도 지운다. 앱은 사용자가 없어진 것을 보고 처음 화면으로 간다.
        scope.launch {
            tokenStore.tokens.collect { if (it == null) _currentUser.value = null }
        }
    }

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
     * 내 정보를 받으면 로그인된 것이다. access 토큰이 만료됐으면 재발급부터 하고, refresh 토큰까지 만료됐으면
     * 토큰이 지워져 null이 된다. 서버에 닿지 못하면 토큰은 두고 null을 돌려준다(로그인 화면에서 다시 들어온다).
     */
    override suspend fun restoreSession(): LoginResult? {
        tokenStore.restore() ?: return null
        val user = try {
            apiCall { api.me() }.toUser()
        } catch (e: ApiException) {
            return null
        }
        _currentUser.value = user
        // 첫 로그인 계정(임시 비밀번호)은 PENDING이다. 서버 로그인 응답의 passwordChangeRequired와 같은 기준이다.
        return LoginResult(user = user, passwordChangeRequired = user.status == UserStatus.PENDING)
    }

    /**
     * 서버는 비밀번호를 바꾸면 이 사용자의 refresh 토큰을 모두 폐기한다.
     * 지금 access 토큰이 만료되면 재발급이 안 되므로 새 비밀번호로 바로 다시 로그인해 새 토큰을 받는다.
     * 다시 로그인하지 못하면 비밀번호는 이미 바뀐 것이라, 토큰을 지우고 로그인 화면에서 새 비밀번호로 들어오게 한다.
     *
     * 비밀번호가 바뀐 뒤에는 화면이 닫혀도(작업 취소) 재로그인과 정리를 끝까지 한다.
     * 중간에 멈추면 폐기된 refresh 토큰과 이전 사용자가 남는다.
     */
    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        val employeeNumber = _currentUser.value?.employeeNumber ?: throw unauthenticated()
        val session = tokenStore.session ?: throw unauthenticated()
        apiCall { api.changePassword(ChangePasswordRequest(currentPassword, newPassword)) }
        withContext(NonCancellable) { relogin(session.id, employeeNumber, newPassword) }
    }

    /**
     * 비밀번호를 바꾼 [sessionId] 세션에만 재로그인 결과를 반영한다.
     * 기다리는 동안 로그아웃했거나 다른 계정으로 로그인했으면, 늦게 온 결과로 그 상태를 덮거나 지우지 않는다.
     */
    private suspend fun relogin(sessionId: Long, employeeNumber: String, password: String) {
        val newSessionId = try {
            val response = apiCall { api.login(LoginRequest(employeeNumber, password)) }
            val tokens = AuthTokens(response.accessToken, response.refreshToken)
            tokenStore.saveIfSession(sessionId, tokens, tokenStore.keepLoggedIn) ?: return
        } catch (e: ApiException) {
            if (tokenStore.clearIfSession(sessionId)) _currentUser.value = null
            throw unauthenticated()
        }
        val user = try {
            apiCall { api.me() }.toUser()
        } catch (e: ApiException) {
            if (tokenStore.clearIfSession(newSessionId)) _currentUser.value = null
            throw unauthenticated()
        }
        userLock.withLock {
            if (tokenStore.session?.id == newSessionId) _currentUser.value = user
        }
    }

    /**
     * 서버 로그아웃이 실패해도(네트워크, 이미 만료된 토큰) 기기에서는 토큰과 사용자를 지운다.
     * 지우는 건 로그아웃을 시작한 세션뿐이다. 서버 응답을 기다리는 동안 다시 로그인했으면 그 세션은 둔다.
     */
    override suspend fun logout() {
        val session = tokenStore.session
        try {
            if (session != null) apiCall { api.logout(RefreshRequest(session.tokens.refreshToken)) }
        } finally {
            withContext(NonCancellable) {
                userLock.withLock {
                    if (session == null || tokenStore.clearIfSession(session.id)) _currentUser.value = null
                }
            }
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
