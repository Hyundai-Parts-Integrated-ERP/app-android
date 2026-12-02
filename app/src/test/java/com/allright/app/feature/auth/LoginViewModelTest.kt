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
        repository.requestTemporaryPassword("BR004")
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

    @Test
    fun `사번 없이 임시 비밀번호를 요청하면 사번 칸에 오류 문구를 보여 준다`() {
        viewModel.requestTemporaryPassword()

        assertNotNull(state.employeeNumberError)
        assertFalse(state.isRequestingTemporaryPassword)
    }

    @Test
    fun `임시 비밀번호를 받으면 가린 이메일을 다이얼로그로 보여 준다`() = runTest {
        viewModel.onEmployeeNumberChange("BR004")

        viewModel.requestTemporaryPassword()
        advanceUntilIdle()

        assertEquals(LoginDialog.TemporaryPasswordSent("s***@hdparts.co.kr"), state.dialog)
    }

    @Test
    fun `이미 활성인 계정이 임시 비밀번호를 요청하면 사번 칸에 오류 문구를 보여 준다`() = runTest {
        viewModel.onEmployeeNumberChange("BR002")

        viewModel.requestTemporaryPassword()
        advanceUntilIdle()

        assertNotNull(state.employeeNumberError)
        assertNull(state.dialog)
    }

    private fun typeCredentials(employeeNumber: String, password: String) {
        viewModel.onEmployeeNumberChange(employeeNumber)
        viewModel.onPasswordChange(password)
    }
}
