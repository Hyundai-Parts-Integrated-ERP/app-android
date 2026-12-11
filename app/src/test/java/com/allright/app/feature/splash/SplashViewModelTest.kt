package com.allright.app.feature.splash

import com.allright.app.core.model.LoginResult
import com.allright.app.core.model.User
import com.allright.app.data.user.AuthRepository
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.branchUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `되살릴 세션이 없으면 로그인으로 간다`() = runTest {
        val viewModel = SplashViewModel(RestoringAuthRepository(session = null))
        advanceUntilIdle()

        assertEquals(SplashDestination.Login, viewModel.destination.value)
    }

    @Test
    fun `세션을 되살리면 홈으로 간다`() = runTest {
        val viewModel = SplashViewModel(RestoringAuthRepository(LoginResult(branchUser(), passwordChangeRequired = false)))
        advanceUntilIdle()

        assertEquals(SplashDestination.Home, viewModel.destination.value)
    }

    @Test
    fun `첫 로그인 계정이면 비밀번호 변경으로 간다`() = runTest {
        val viewModel = SplashViewModel(RestoringAuthRepository(LoginResult(branchUser(), passwordChangeRequired = true)))
        advanceUntilIdle()

        assertEquals(SplashDestination.PasswordChange, viewModel.destination.value)
    }

    /** [restoreSession]만 쓰는 저장소 */
    private class RestoringAuthRepository(private val session: LoginResult?) : AuthRepository {
        override val currentUser: StateFlow<User?> = MutableStateFlow(session?.user)

        override suspend fun restoreSession(): LoginResult? = session

        override suspend fun login(employeeNumber: String, password: String, keepLoggedIn: Boolean) = error("쓰지 않는다")

        override suspend fun changePassword(currentPassword: String, newPassword: String) = error("쓰지 않는다")

        override suspend fun logout() = error("쓰지 않는다")
    }
}
