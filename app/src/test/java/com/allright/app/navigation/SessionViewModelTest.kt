package com.allright.app.navigation

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.core.network.ApiException
import com.allright.app.data.user.AuthRepository
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.branchUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = LoggedInAuthRepository()
    /** 메인 디스패처를 테스트용으로 바꾼 뒤에 만들어야 해서 처음 쓸 때 만든다. */
    private val viewModel by lazy { SessionViewModel(repository) }

    @Test
    fun `로그아웃하면 로그인 상태가 풀린다`() = runTest {
        assertTrue(viewModel.isLoggedIn.value)

        viewModel.logout()
        advanceUntilIdle()

        assertFalse(viewModel.isLoggedIn.value)
    }

    @Test
    fun `서버 로그아웃이 실패해도 앱은 멈추지 않고 로그인 상태가 풀린다`() = runTest {
        repository.failLogout = true

        viewModel.logout()
        advanceUntilIdle()

        assertFalse(viewModel.isLoggedIn.value)
    }

    @Test
    fun `로그아웃이 끝나기 전에 다시 눌러도 한 번만 로그아웃한다`() = runTest {
        repository.logoutGate = CompletableDeferred()

        viewModel.logout()
        viewModel.logout()
        advanceUntilIdle()
        repository.logoutGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.logoutCalls)
    }

    @Test
    fun `세션이 끝나 사용자가 없어지면 로그인 상태가 풀린다`() = runTest {
        assertTrue(viewModel.isLoggedIn.value)

        repository.user.value = null
        advanceUntilIdle()

        assertFalse(viewModel.isLoggedIn.value)
    }

    /** 로그인된 상태로 시작한다. 로그아웃은 실제 저장소처럼 실패해도 사용자를 지운다. */
    private class LoggedInAuthRepository : AuthRepository {
        val user = MutableStateFlow<User?>(branchUser())
        override val currentUser: StateFlow<User?> = user
        var failLogout = false
        var logoutCalls = 0

        /** 정하면 로그아웃이 이 값이 끝날 때까지 기다린다(서버 응답이 늦은 상황). */
        var logoutGate: CompletableDeferred<Unit>? = null

        override suspend fun logout() {
            logoutCalls++
            logoutGate?.await()
            user.value = null
            if (failLogout) throw ApiException(0, "NETWORK_ERROR", "서버에 연결할 수 없습니다.")
        }

        override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean): LoginResult =
            error("쓰지 않는다")

        override suspend fun restoreSession(): LoginResult? = error("쓰지 않는다")

        override suspend fun changePassword(currentPassword: String, newPassword: String) = error("쓰지 않는다")
    }
}
