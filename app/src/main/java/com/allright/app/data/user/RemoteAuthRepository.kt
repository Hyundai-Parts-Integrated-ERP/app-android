package com.allright.app.data.user

import com.allright.app.core.coroutine.ApplicationScope
import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.model.UserStatus
import com.allright.app.core.model.canUseMobileApp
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

/**
 * 서버로 로그인하는 [AuthRepository]. 토큰은 [TokenStore]에 두고 화면에는 사용자만 보여 준다.
 *
 * 로그인·세션 복원·비밀번호 변경(재로그인까지)·로그아웃은 한 번에 하나씩 차례로 한다([authLock]).
 * 예를 들어 비밀번호를 바꾸고 다시 로그인하는 중에 로그아웃하면, 로그아웃은 재로그인이 끝난 뒤 그 세션을
 * 로그아웃한다. 서로 끼어들지 않으니 늦게 끝난 작업이 다른 작업의 결과를 덮지 않는다.
 */
@Singleton
class RemoteAuthRepository @Inject constructor(
    private val api: AuthApi,
    private val tokenStore: TokenStore,
    @param:ApplicationScope scope: CoroutineScope,
) : AuthRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val authLock = Mutex()

    /**
     * 토큰 없이 로그인한 임시 비밀번호 계정이면 고른 "로그인 상태 유지" 값, 아니면 null.
     * 비밀번호를 바꾼 뒤 다시 로그인할 때 이 값으로 토큰을 저장한다.
     * 토큰 알림을 받는 쪽은 다른 스레드에서 읽으므로 [Volatile]이다.
     */
    @Volatile
    private var pendingKeepLoggedIn: Boolean? = null

    init {
        // refresh 토큰까지 만료돼 토큰이 지워지면 사용자도 지운다. 앱은 사용자가 없어진 것을 보고 처음 화면으로 간다.
        // 토큰 없이 로그인한 임시 비밀번호 계정은 처음부터 토큰이 없어서, 이전 세션을 지운 알림이 늦게 와도 지우지 않는다.
        scope.launch {
            tokenStore.tokens.collect { if (it == null && pendingKeepLoggedIn == null) _currentUser.value = null }
        }
    }

    /**
     * 토큰을 저장한 뒤 내 정보를 불러와 근무 환경까지 채운다.
     * 내 정보를 못 받으면 로그인을 끝까지 하지 못한 것이라 토큰을 지운다.
     */
    override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult =
        authLock.withLock { signIn(employeeNumber, password, keepLoggedIn) }

    private suspend fun signIn(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult {
        val response = apiCall { api.login(LoginRequest(employeeNumber, password)) }
        val accessToken = response.accessToken
        val refreshToken = response.refreshToken
        if (accessToken == null || refreshToken == null) {
            // 임시 비밀번호 계정: 토큰이 없어 내 정보를 부를 수 없으니 로그인 응답의 사용자로 변경 화면에 들어간다.
            pendingKeepLoggedIn = keepLoggedIn
            // 남아 있던 이전 세션(앱을 켤 때 서버에 닿지 못해 남은 토큰 등)을 지운다. 남기면 다음 실행에 그 계정으로 들어간다.
            tokenStore.clear()
            val user = response.user.toUser()
            if (!user.canUseMobileApp()) throw mobileNotAllowed()
            _currentUser.value = user
            return LoginResult(user = user, passwordChangeRequired = true)
        }
        pendingKeepLoggedIn = null
        tokenStore.save(AuthTokens(accessToken, refreshToken), keepLoggedIn)
        val user = try {
            apiCall { api.me() }.toUser()
        } catch (e: ApiException) {
            tokenStore.clear()
            throw e
        }
        if (!user.canUseMobileApp()) {
            // 받은 토큰은 기기에서 지운다. 서버 세션은 refresh 토큰 만료로 끝난다.
            tokenStore.clear()
            throw mobileNotAllowed()
        }
        _currentUser.value = user
        return LoginResult(user = user, passwordChangeRequired = response.passwordChangeRequired)
    }

    /**
     * 내 정보를 받으면 로그인된 것이다.
     * access 토큰이 만료됐으면 재발급부터 하고, refresh 토큰까지 만료됐으면 토큰이 지워져 null이 된다.
     * 서버에 닿지 못하면 토큰은 두고 null을 돌려준다(로그인 화면에서 다시 들어온다).
     */
    override suspend fun restoreSession(): LoginResult? =
        authLock.withLock {
            tokenStore.restore() ?: return null
            val user = try {
                apiCall { api.me() }.toUser()
            } catch (e: ApiException) {
                return null
            }
            // 앱을 쓸 수 없는 계정의 토큰이 남아 있으면(이전 버전에서 로그인 등) 지우고 로그인 화면으로 보낸다.
            if (!user.canUseMobileApp()) {
                tokenStore.clear()
                return null
            }
            _currentUser.value = user
            // 첫 로그인 계정(임시 비밀번호)은 PENDING이다. 서버 로그인 응답의 passwordChangeRequired와 같은 기준이다.
            LoginResult(user = user, passwordChangeRequired = user.status == UserStatus.PENDING)
        }

    /**
     * 토큰 없이 로그인한 임시 비밀번호 계정은 초기 비밀번호 API로, 로그인한 사용자는 내 비밀번호 API로 바꾼다.
     * 서버는 비밀번호를 바꾸면 이 사용자의 refresh 토큰을 모두 폐기한다(임시 비밀번호 계정은 처음부터 토큰이 없다).
     * 지금 access 토큰이 만료되면 재발급이 안 되므로 새 비밀번호로 바로 다시 로그인해 새 토큰을 받는다.
     * 다시 로그인하지 못하면 비밀번호는 이미 바뀐 것이라, 토큰을 지우고 로그인 화면에서 새 비밀번호로 들어오게 한다.
     *
     * 비밀번호가 바뀐 뒤에는 화면이 닫혀도(작업 취소) 재로그인과 정리를 끝까지 한다.
     * 중간에 멈추면 폐기된 refresh 토큰과 이전 사용자가 남는다.
     */
    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        authLock.withLock {
            val employeeNumber = _currentUser.value?.employeeNumber ?: throw unauthenticated()
            val initialKeepLoggedIn = pendingKeepLoggedIn
            if (initialKeepLoggedIn != null) {
                apiCall { api.changeInitialPassword(InitialPasswordRequest(employeeNumber, currentPassword, newPassword)) }
            } else {
                apiCall { api.changePassword(ChangePasswordRequest(currentPassword, newPassword)) }
            }
            val keepLoggedIn = initialKeepLoggedIn ?: tokenStore.keepLoggedIn
            withContext(NonCancellable) {
                try {
                    signIn(employeeNumber, newPassword, keepLoggedIn)
                } catch (e: ApiException) {
                    pendingKeepLoggedIn = null
                    tokenStore.clear()
                    _currentUser.value = null
                    throw unauthenticated()
                }
            }
        }
    }

    /** 서버 로그아웃이 실패해도(네트워크, 이미 만료된 토큰) 기기에서는 토큰과 사용자를 지운다. */
    override suspend fun logout() {
        authLock.withLock {
            val refreshToken = tokenStore.tokens.value?.refreshToken
            try {
                if (refreshToken != null) apiCall { api.logout(RefreshRequest(refreshToken)) }
            } finally {
                withContext(NonCancellable) {
                    pendingKeepLoggedIn = null
                    tokenStore.clear()
                    _currentUser.value = null
                }
            }
        }
    }
}

private fun unauthenticated() = ApiException(401, ErrorCode.UNAUTHENTICATED, "인증이 필요합니다.")

private fun mobileNotAllowed() = ApiException(403, ErrorCode.MOBILE_NOT_ALLOWED, "모바일 앱을 쓸 수 없는 계정입니다.")

/** 로그인 응답에는 근무 환경이 없다. 토큰 없이 로그인한 임시 비밀번호 계정만 쓴다. */
private fun LoginUserResponse.toUser() = User(
    employeeNumber = employeeNumber,
    name = name,
    role = role,
    tenancyType = tenancyType,
    tenancyCode = tenancyCode,
    tenancyName = tenancyName.orEmpty(),
    workContext = null,
    status = status,
)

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
