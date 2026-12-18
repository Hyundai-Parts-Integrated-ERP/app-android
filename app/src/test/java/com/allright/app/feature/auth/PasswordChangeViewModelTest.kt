package com.allright.app.feature.auth

import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.user.FakeAuthRepository
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.ScriptedAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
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
class PasswordChangeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAuthRepository()
    private val viewModel = PasswordChangeViewModel(repository)

    private val state get() = viewModel.uiState.value

    @Test
    fun `새 비밀번호를 입력하면 체크리스트가 바로 갱신된다`() {
        viewModel.onCurrentPasswordChange("Temp1234!")

        viewModel.onNewPasswordChange("abc")
        assertEquals(
            setOf(PasswordRule.Letter, PasswordRule.DifferentFromCurrent),
            state.satisfiedRules,
        )

        viewModel.onNewPasswordChange("abcd1234")
        assertEquals(PasswordRule.entries.toSet(), state.satisfiedRules)
    }

    @Test
    fun `현재 비밀번호와 같으면 규칙을 지키지 못한다`() {
        viewModel.onCurrentPasswordChange("Allright1")
        viewModel.onNewPasswordChange("Allright1")

        assertFalse(PasswordRule.DifferentFromCurrent in state.satisfiedRules)
        assertFalse(state.isSubmitEnabled)
    }

    @Test
    fun `확인 칸이 다르면 오류이고 변경 버튼이 꺼진다`() {
        typePasswords(current = "Temp1234!", new = "abcd1234", confirm = "abcd123")

        assertTrue(state.isConfirmMismatch)
        assertFalse(state.isSubmitEnabled)

        viewModel.onConfirmPasswordChange("abcd1234")
        assertFalse(state.isConfirmMismatch)
        assertTrue(state.isSubmitEnabled)
    }

    @Test
    fun `첫 로그인 계정이 변경하면 완료로 가고 계정이 활성이 된다`() = runTest {
        loginAsFirstTimeUser()
        typePasswords(current = FakeAuthRepository.TEMPORARY_PASSWORD, new = "abcd1234", confirm = "abcd1234")

        viewModel.changePassword()
        assertTrue(state.isSubmitting)

        advanceUntilIdle()
        assertFalse(state.isSubmitting)
        assertEquals(PasswordChangeDestination.Changed, state.destination)
        assertEquals("ACTIVE", repository.currentUser.value?.status?.name)
    }

    @Test
    fun `현재 비밀번호가 틀리면 현재 비밀번호 칸에 오류 문구를 보여 준다`() = runTest {
        loginAsFirstTimeUser()
        typePasswords(current = "Wrong1234", new = "abcd1234", confirm = "abcd1234")

        viewModel.changePassword()
        advanceUntilIdle()

        assertNotNull(state.currentPasswordError)
        assertNull(state.destination)
    }

    @Test
    fun `로그인이 풀린 상태면 로그인 화면으로 보낸다`() = runTest {
        typePasswords(current = "Temp1234!", new = "abcd1234", confirm = "abcd1234")

        viewModel.changePassword()
        advanceUntilIdle()

        assertEquals(PasswordChangeDestination.Login, state.destination)
    }

    @Test
    fun `로그아웃하면 로그인 화면으로 보낸다`() = runTest {
        loginAsFirstTimeUser()

        viewModel.logout()
        advanceUntilIdle()

        assertEquals(PasswordChangeDestination.Login, state.destination)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `서버가 현재와 같은 비밀번호라고 하면 그 규칙을 표시한다`() = runTest {
        val viewModel = changeWithServerError(ErrorCode.SAME_AS_CURRENT_PASSWORD)

        assertEquals(setOf(PasswordRule.DifferentFromCurrent), viewModel.uiState.value.violatedRules)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `서버가 입력값 오류라고 하면 규칙 안내를 보여 준다`() = runTest {
        val viewModel = changeWithServerError(ErrorCode.VALIDATION_ERROR)

        assertEquals("비밀번호 규칙에 맞지 않습니다. 조건을 확인해 주세요.", viewModel.uiState.value.snackbarMessage)
        assertNull(viewModel.uiState.value.destination)
    }

    @Test
    fun `서버에 닿지 못하면 연결 안내를 보여 주고 화면에 머문다`() = runTest {
        val viewModel = changeWithServerError(ErrorCode.NETWORK_ERROR)

        assertEquals("서버에 연결할 수 없습니다. 네트워크를 확인해 주세요.", viewModel.uiState.value.snackbarMessage)
        assertFalse(viewModel.uiState.value.isSubmitting)
        assertNull(viewModel.uiState.value.destination)
    }

    @Test
    fun `임시 비밀번호가 틀렸다고 하면 현재 비밀번호 칸에 오류 문구를 보여 준다`() = runTest {
        val viewModel = changeWithServerError(ErrorCode.INVALID_CREDENTIALS)

        assertEquals("현재 비밀번호가 일치하지 않습니다.", viewModel.uiState.value.currentPasswordError)
        assertNull(viewModel.uiState.value.destination)
    }

    @Test
    fun `이미 비밀번호를 바꾼 계정이면 새 비밀번호로 다시 로그인하라고 안내한다`() = runTest {
        val viewModel = changeWithServerError(ErrorCode.PASSWORD_CHANGE_NOT_REQUIRED)

        assertEquals(
            "이미 비밀번호를 바꾼 계정입니다. 로그아웃한 뒤 새 비밀번호로 로그인해 주세요.",
            viewModel.uiState.value.snackbarMessage,
        )
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `정지된 계정이면 관리자에게 문의하라고 안내한다`() = runTest {
        val viewModel = changeWithServerError(ErrorCode.ACCOUNT_SUSPENDED)

        assertEquals("정지된 계정입니다. 관리자에게 문의해 주세요.", viewModel.uiState.value.snackbarMessage)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    /** 규칙을 지킨 비밀번호로 변경을 누르고, 서버가 [code] 에러로 답한 뒤의 ViewModel */
    private fun TestScope.changeWithServerError(code: String): PasswordChangeViewModel {
        val scripted = ScriptedAuthRepository().apply { error = ApiException(400, code, "오류") }
        val viewModel = PasswordChangeViewModel(scripted)
        viewModel.onCurrentPasswordChange("current-1")
        viewModel.onNewPasswordChange("newpass99")
        viewModel.onConfirmPasswordChange("newpass99")
        viewModel.changePassword()
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun loginAsFirstTimeUser() {
        repository.login("BR004", FakeAuthRepository.TEMPORARY_PASSWORD)
    }

    private fun typePasswords(current: String, new: String, confirm: String) {
        viewModel.onCurrentPasswordChange(current)
        viewModel.onNewPasswordChange(new)
        viewModel.onConfirmPasswordChange(confirm)
    }
}
