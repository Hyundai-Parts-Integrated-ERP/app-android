package com.allright.app.feature.auth

import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.user.FakeAuthRepository
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.ScriptedAuthRepository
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

    @Test
    fun `로그인 상태 유지 값을 저장소에 그대로 넘긴다`() = runTest {
        val scripted = ScriptedAuthRepository(user = null)
        val viewModel = LoginViewModel(scripted)
        viewModel.onEmployeeNumberChange("BR002")
        viewModel.onPasswordChange("password-1")

        viewModel.login()
        advanceUntilIdle()
        viewModel.onKeepLoggedInChange(true)
        viewModel.login()
        advanceUntilIdle()

        assertEquals(listOf(false, true), scripted.keepLoggedInArgs)
    }

    @Test
    fun `앱을 쓸 수 없는 계정이면 웹을 쓰라고 안내한다`() = runTest {
        val scripted = ScriptedAuthRepository(user = null).apply {
            error = ApiException(403, ErrorCode.MOBILE_NOT_ALLOWED, "모바일 앱을 쓸 수 없는 계정입니다.")
        }
        val viewModel = LoginViewModel(scripted)
        viewModel.onEmployeeNumberChange("HQ001")
        viewModel.onPasswordChange("password-1")

        viewModel.login()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoggingIn)
        assertEquals("지점 현장 정비사만 사용할 수 있습니다.\n웹에서 로그인해 주세요.", state.snackbarMessage)
        assertNull(state.destination)
    }

    @Test
    fun `서버에 닿지 못하면 로딩을 멈추고 연결 안내를 보여 준다`() = runTest {
        val scripted = ScriptedAuthRepository(user = null).apply {
            error = ApiException(0, ErrorCode.NETWORK_ERROR, "서버에 연결할 수 없습니다.")
        }
        val viewModel = LoginViewModel(scripted)
        viewModel.onEmployeeNumberChange("BR002")
        viewModel.onPasswordChange("password-1")

        viewModel.login()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoggingIn)
        assertEquals("서버에 연결할 수 없습니다. 네트워크를 확인해 주세요.", state.snackbarMessage)
        assertNull(state.destination)
    }

    private fun typeCredentials(employeeNumber: String, password: String) {
        viewModel.onEmployeeNumberChange(employeeNumber)
        viewModel.onPasswordChange(password)
    }
}
