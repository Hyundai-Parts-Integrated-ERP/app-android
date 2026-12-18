package com.allright.app.data.user

import com.allright.app.core.model.TenancyType
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.UserStatus
import com.allright.app.core.model.WorkContext
import com.allright.app.core.network.auth.INITIAL_PASSWORD_PATH
import com.allright.app.core.network.auth.RefreshRequest
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST

/** server-user의 앱 인증·내 정보 API. 재발급은 토큰 없는 클라이언트가 따로 부른다([com.allright.app.core.network.auth.TokenRefreshApi]). */
interface AuthApi {

    /** 트래커 #1. 토큰 없이 보낸다. */
    @POST("api/v1/user/auth/app/login")
    suspend fun login(@Body body: LoginRequest): AppLoginResponse

    /** 로그인 응답에는 근무 환경이 없어서 로그인 직후 한 번 더 부른다. */
    @GET("api/v1/user/users/me")
    suspend fun me(): MyInfoResponse

    /**
     * 임시 비밀번호 계정(PENDING)의 첫 비밀번호 변경. 토큰 없이 보내고 204다.
     * 성공하면 계정이 ACTIVE가 되지만 토큰은 주지 않아 새 비밀번호로 다시 로그인해야 한다.
     */
    @POST(INITIAL_PASSWORD_PATH)
    suspend fun changeInitialPassword(@Body body: InitialPasswordRequest)

    /** 트래커 #2. 로그인한(ACTIVE) 사용자용. 성공하면 204이고, 서버가 이 사용자의 refresh 토큰을 모두 폐기한다. */
    @PATCH("api/v1/user/users/me/password")
    suspend fun changePassword(@Body body: ChangePasswordRequest)

    /** 마이 화면의 최근 로그인 5건. 최신순이고 페이지 없이 배열로 온다. */
    @GET("api/v1/user/users/me/login-histories")
    suspend fun loginHistories(): List<LoginHistoryResponse>

    /** 트래커 #12. 204. Gateway가 토큰을 검사하므로 access 토큰이 살아 있어야 한다. */
    @POST("api/v1/user/auth/app/logout")
    suspend fun logout(@Body body: RefreshRequest)
}

@Serializable
data class LoginRequest(
    val employeeNumber: String,
    val password: String,
)

/**
 * 앱 로그인 응답.
 * 임시 비밀번호 계정(PENDING)이면 서버가 토큰을 주지 않아 둘 다 null이고 `passwordChangeRequired`가 true다.
 * 그 전 서버는 PENDING에도 토큰을 준다.
 */
@Serializable
data class AppLoginResponse(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val passwordChangeRequired: Boolean,
    val user: LoginUserResponse,
)

/** 로그인 응답의 사용자. [MyInfoResponse]와 달리 근무 환경이 없다. */
@Serializable
data class LoginUserResponse(
    val employeeNumber: String,
    val name: String,
    val role: UserRole,
    val tenancyType: TenancyType,
    val tenancyCode: String? = null,
    val tenancyName: String? = null,
    val status: UserStatus,
)

/**
 * `GET /users/me`. 이메일·마지막 로그인 시각 등도 오지만 앱이 쓰는 것만 받는다.
 * [position]·[passwordChangedAt]은 마이 화면만 쓴다([toProfile]).
 */
@Serializable
data class MyInfoResponse(
    val employeeNumber: String,
    val name: String,
    val role: UserRole,
    val tenancyType: TenancyType,
    val tenancyCode: String? = null,
    val tenancyName: String? = null,
    val workContext: WorkContext? = null,
    val status: UserStatus,
    val position: String? = null,
    val passwordChangedAt: String? = null,
)

/** `currentPassword`에는 관리자에게 받은 임시 비밀번호를 보낸다. */
@Serializable
data class InitialPasswordRequest(
    val employeeNumber: String,
    val currentPassword: String,
    val newPassword: String,
)

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)
