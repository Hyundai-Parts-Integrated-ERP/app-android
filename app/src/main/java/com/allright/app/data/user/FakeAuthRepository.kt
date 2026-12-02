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
 * | BR004 | 임시 비밀번호 받기 후 [TEMPORARY_PASSWORD] | PENDING (첫 로그인) |
 * | BR003 | Allright1 | SUSPENDED |
 */
@Singleton
class FakeAuthRepository @Inject constructor() : AuthRepository {

    private val accounts = mutableMapOf(
        "BR002" to FakeAccount(
            user = branchUser("BR002", "정민수", WorkContext.FIELD, UserStatus.ACTIVE),
            email = "ms.jung@hdparts.co.kr",
            password = "Allright1",
        ),
        "BR004" to FakeAccount(
            user = branchUser("BR004", "최수연", WorkContext.COUNTER, UserStatus.PENDING),
            email = "sy.choi@hdparts.co.kr",
            password = null,
        ),
        "BR003" to FakeAccount(
            user = branchUser("BR003", "한지훈", WorkContext.COUNTER, UserStatus.SUSPENDED),
            email = "jh.han@hdparts.co.kr",
            password = "Allright1",
        ),
    )

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    override suspend fun login(employeeNumber: String, password: String): LoginResult {
        delay(FAKE_DELAY_MILLIS)
        val account = accounts[employeeNumber.trim()]
        if (account == null || account.password == null || account.password != password) {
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

    override suspend fun requestTemporaryPassword(employeeNumber: String): String {
        delay(FAKE_DELAY_MILLIS)
        val key = employeeNumber.trim()
        val account = accounts[key]
            ?: throw ApiException(404, ErrorCode.USER_NOT_FOUND, "등록되지 않은 사번입니다.")
        when (account.user.status) {
            UserStatus.SUSPENDED ->
                throw ApiException(403, ErrorCode.ACCOUNT_SUSPENDED, "정지된 계정입니다.")
            UserStatus.ACTIVE ->
                throw ApiException(409, ErrorCode.ALREADY_ACTIVE, "이미 비밀번호를 변경한 계정입니다.")
            UserStatus.PENDING -> Unit
        }
        // 실제 서버는 이메일로 보낸다. 목업은 정해진 임시 비밀번호를 저장만 한다.
        accounts[key] = account.copy(password = TEMPORARY_PASSWORD)
        return account.email.maskEmail()
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        delay(FAKE_DELAY_MILLIS)
        val user = _currentUser.value
            ?: throw ApiException(401, ErrorCode.UNAUTHORIZED, "로그인이 필요합니다.")
        val account = accounts.getValue(user.employeeNumber)
        if (account.password != currentPassword) {
            throw ApiException(400, ErrorCode.CURRENT_PASSWORD_MISMATCH, "현재 비밀번호가 올바르지 않습니다.")
        }
        val violations = passwordViolations(currentPassword, newPassword)
        if (violations.isNotEmpty()) {
            throw ApiException(
                status = 400,
                code = ErrorCode.PASSWORD_POLICY_VIOLATION,
                message = "비밀번호 규칙에 맞지 않습니다.",
                errors = violations.map { FieldError(field = "newPassword", reason = it) },
            )
        }
        val activeUser = user.copy(status = UserStatus.ACTIVE)
        accounts[user.employeeNumber] = account.copy(user = activeUser, password = newPassword)
        _currentUser.value = activeUser
    }

    override suspend fun logout() {
        delay(FAKE_DELAY_MILLIS)
        _currentUser.value = null
    }

    /** 서버 규칙이 정해지기 전의 임시 규칙: 8~64자, 영문과 숫자 포함, 현재 비밀번호와 다름. */
    private fun passwordViolations(currentPassword: String, newPassword: String): List<String> =
        buildList {
            if (newPassword.length !in 8..64) add("LENGTH")
            if (newPassword.none { it.isLetter() }) add("LETTER")
            if (newPassword.none { it.isDigit() }) add("DIGIT")
            if (newPassword == currentPassword) add("SAME_AS_CURRENT")
        }

    private data class FakeAccount(
        val user: User,
        val email: String,
        val password: String?,
    )

    companion object {
        /** 목업에서 발급되는 임시 비밀번호. 실제로는 이메일로 받는다. */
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
            tenancyCode = "BR-GN01",
            tenancyName = "강남 1지점",
            workContext = workContext,
            status = status,
        )

        /** `sy.choi@hdparts.co.kr` → `s***@hdparts.co.kr` */
        private fun String.maskEmail(): String {
            val at = indexOf('@')
            if (at <= 0) return this
            return "${first()}***${substring(at)}"
        }
    }
}
