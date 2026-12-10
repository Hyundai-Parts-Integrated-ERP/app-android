package com.allright.app.testing

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.TenancyType
import com.allright.app.core.model.User
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.UserStatus
import com.allright.app.core.model.WorkContext
import com.allright.app.data.user.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 처음부터 [user]로 로그인된 상태. 로그인·비밀번호 변경은 쓰지 않는다. */
class StubAuthRepository(user: User? = branchUser()) : AuthRepository {
    override val currentUser: StateFlow<User?> = MutableStateFlow(user)

    override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult =
        error("쓰지 않는다")

    override suspend fun restoreSession(): LoginResult? = error("쓰지 않는다")

    override suspend fun changePassword(currentPassword: String, newPassword: String) = error("쓰지 않는다")

    override suspend fun logout() = error("쓰지 않는다")
}

/** 서울 강남지점 사용자. 기본은 시드의 정민수(BR002, 지점 직원)다. */
fun branchUser(
    employeeNumber: String = "BR002",
    name: String = "정민수",
    role: UserRole = UserRole.BRANCH_STAFF,
) = User(
    employeeNumber = employeeNumber,
    name = name,
    role = role,
    tenancyType = TenancyType.BRANCH,
    tenancyCode = "WH-BR-001",
    tenancyName = "서울 강남지점",
    workContext = WorkContext.MOBILE,
    status = UserStatus.ACTIVE,
)
