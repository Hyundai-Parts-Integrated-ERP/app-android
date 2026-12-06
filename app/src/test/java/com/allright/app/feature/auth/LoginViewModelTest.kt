package com.allright.app.feature.auth

import com.allright.app.data.user.FakeAuthRepository
import com.allright.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAuthRepository()
    private val viewModel = LoginViewModel(repository)

    private val state get() = viewModel.uiState.value

    @Test
    fun `사번과 비밀번호가 모두 있어야 로그인 버튼이 켜진다`() {
        assertFalse(state.isLoginEnabled)

        viewModel.onEmployeeNumberChange("BR002")
        assertFalse(state.isLoginEnabled)

        viewModel.onPasswordChange("Allright1")
        assertTrue(state.isLoginEnabled)
    }

    @Test
    fun `로그인 상태 유지는 처음에 꺼져 있고 누르면 켜진다`() {
        assertFalse(state.isKeepLoggedIn)

        viewModel.onKeepLoggedInChange(true)

        assertTrue(state.isKeepLoggedIn)
    }

    @Test
    fun `로그인하는 동안 로딩 상태가 되고 끝나면 홈으로 간다`() = runTest {
        typeCredentials("BR002", "Allright1")

        viewModel.login()
        assertTrue(state.isLoggingIn)

        advanceUntilIdle()
        assertFalse(state.isLoggingIn)
        assertEquals(LoginDestination.Home, state.destination)
    }

    @Test
    fun `첫 로그인 계정은 비밀번호 변경으로 간다`() = runTest {
        typeCredentials("BR004", FakeAuthRepository.TEMPORARY_PASSWORD)

        viewModel.login()
        advanceUntilIdle()

        assertEquals(LoginDestination.PasswordChange, state.destination)
    }

    @Test
    fun `비밀번호가 틀리면 비밀번호 칸에 오류 문구를 보여 준다`() = runTest {
        typeCredentials("BR002", "wrong")

        viewModel.login()
        advanceUntilIdle()

        assertNotNull(state.passwordError)
        assertNull(state.destination)
    }

    @Test
    fun `정지 계정은 다이얼로그로 알린다`() = runTest {
        typeCredentials("BR003", "Allright1")

        viewModel.login()
        advanceUntilIdle()

        assertEquals(LoginDialog.AccountSuspended, state.dialog)
    }

    private fun typeCredentials(employeeNumber: String, password: String) {
        viewModel.onEmployeeNumberChange(employeeNumber)
        viewModel.onPasswordChange(password)
    }
}
