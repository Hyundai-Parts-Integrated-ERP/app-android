package com.allright.app.data.user

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.TenancyType
import com.allright.app.core.model.User
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.UserStatus
import com.allright.app.core.model.WorkContext
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.FieldError
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 계정 3개를 메모리에 둔다.
 *
 * | 사번 | 비밀번호 | 상태 |
 * |---|---|---|
 * | BR002 | Allright1 | ACTIVE |
 * | BR004 | [TEMPORARY_PASSWORD] | PENDING (첫 로그인) |
 * | BR003 | Allright1 | SUSPENDED |
 */
@Singleton
class FakeAuthRepository @Inject constructor() : AuthRepository {

    private val accounts = mutableMapOf(
        "BR002" to FakeAccount(
            user = branchUser("BR002", "정민수", WorkContext.MOBILE, UserStatus.ACTIVE),
            password = "Allright1",
        ),
        "BR004" to FakeAccount(
            user = branchUser("BR004", "최수연", WorkContext.DESK, UserStatus.PENDING),
            password = TEMPORARY_PASSWORD,
        ),
        "BR003" to FakeAccount(
            user = branchUser("BR003", "한지훈", WorkContext.DESK, UserStatus.SUSPENDED),
            password = "Allright1",
        ),
    )

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult {
        delay(FAKE_DELAY_MILLIS)
        val account = accounts[employeeNumber.trim()]
        if (account == null || account.password != password) {
            throw ApiException(401, ErrorCode.INVALID_CREDENTIALS, "사번 또는 비밀번호가 올바르지 않습니다.")
        }
        if (account.user.status == UserStatus.SUSPENDED) {
            throw ApiException(403, ErrorCode.ACCOUNT_SUSPENDED, "정지된 계정입니다.")
        }
        _currentUser.value = account.user
        return LoginResult(
            user = account.user,
            passwordChangeRequired = account.user.status == UserStatus.PENDING,
        )
    }

    /** 목업은 앱을 다시 켜면 처음부터라 되살릴 세션이 없다. */
    override suspend fun restoreSession(): LoginResult? = null

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        delay(FAKE_DELAY_MILLIS)
        val user = _currentUser.value
            ?: throw ApiException(401, ErrorCode.UNAUTHENTICATED, "인증이 필요합니다.")
        val account = accounts.getValue(user.employeeNumber)
        if (account.password != currentPassword) {
            // 서버처럼 첫 로그인(초기 비밀번호 API)과 로그인한 사용자의 변경을 다른 코드로 답한다.
            throw if (user.status == UserStatus.PENDING) {
                ApiException(401, ErrorCode.INVALID_CREDENTIALS, "사번 또는 비밀번호가 올바르지 않습니다.")
            } else {
                ApiException(400, ErrorCode.INVALID_CURRENT_PASSWORD, "현재 비밀번호가 올바르지 않습니다.")
            }
        }
        if (newPassword.length !in 8..64) {
            throw ApiException(
                status = 400,
                code = ErrorCode.VALIDATION_ERROR,
                message = "입력값을 확인해 주세요.",
                errors = listOf(FieldError(field = "newPassword", reason = "크기가 8에서 64 사이여야 합니다")),
            )
        }
        if (newPassword == currentPassword) {
            throw ApiException(400, ErrorCode.SAME_AS_CURRENT_PASSWORD, "새 비밀번호가 현재 비밀번호와 같습니다.")
        }
        val activeUser = user.copy(status = UserStatus.ACTIVE)
        accounts[user.employeeNumber] = account.copy(user = activeUser, password = newPassword)
        _currentUser.value = activeUser
    }

    override suspend fun logout() {
        delay(FAKE_DELAY_MILLIS)
        _currentUser.value = null
    }

    private data class FakeAccount(
        val user: User,
        val password: String,
    )

    companion object {
        /** 관리자가 사용자를 등록할 때 정한 임시 비밀번호. 사원은 관리자에게 직접 받는다. */
        const val TEMPORARY_PASSWORD = "Temp1234!"

        /** 로딩 표시를 확인할 수 있게 넣은 응답 지연. */
        private const val FAKE_DELAY_MILLIS = 500L

        private fun branchUser(
            employeeNumber: String,
            name: String,
            workContext: WorkContext,
            status: UserStatus,
        ) = User(
            employeeNumber = employeeNumber,
            name = name,
            role = UserRole.BRANCH_STAFF,
            tenancyType = TenancyType.BRANCH,
            tenancyCode = "WH-BR-001",
            tenancyName = "서울 강남지점",
            workContext = workContext,
            status = status,
        )
    }
}
