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

    private suspend fun loginAsFirstTimeUser() {
        repository.requestTemporaryPassword("BR004")
        repository.login("BR004", FakeAuthRepository.TEMPORARY_PASSWORD)
    }

    private fun typePasswords(current: String, new: String, confirm: String) {
        viewModel.onCurrentPasswordChange(current)
        viewModel.onNewPasswordChange(new)
        viewModel.onConfirmPasswordChange(confirm)
    }
}
