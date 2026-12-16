package com.allright.app.data.user

import com.allright.app.core.model.UserStatus
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeAuthRepositoryTest {

    private val repository = FakeAuthRepository()

    @Test
    fun `활성 계정은 로그인되고 비밀번호 변경이 필요 없다`() = runTest {
        val result = repository.login("BR002", "Allright1")

        assertFalse(result.passwordChangeRequired)
        assertEquals("BR002", repository.currentUser.value?.employeeNumber)
    }

    @Test
    fun `비밀번호가 틀리면 INVALID_CREDENTIALS`() = runTest {
        val error = captureApiException { repository.login("BR002", "wrong") }

        assertEquals(ErrorCode.INVALID_CREDENTIALS, error.code)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `정지 계정은 ACCOUNT_SUSPENDED`() = runTest {
        val error = captureApiException { repository.login("BR003", "Allright1") }

        assertEquals(ErrorCode.ACCOUNT_SUSPENDED, error.code)
    }

    @Test
    fun `첫 로그인 계정은 임시 비밀번호로 로그인하고 변경하면 활성 계정이 된다`() = runTest {
        val result = repository.login("BR004", FakeAuthRepository.TEMPORARY_PASSWORD)
        assertTrue(result.passwordChangeRequired)

        repository.changePassword(FakeAuthRepository.TEMPORARY_PASSWORD, "Newpass99")
        assertEquals(UserStatus.ACTIVE, repository.currentUser.value?.status)

        repository.logout()
        assertFalse(repository.login("BR004", "Newpass99").passwordChangeRequired)
    }

    @Test
    fun `첫 로그인 계정의 임시 비밀번호가 틀리면 서버처럼 INVALID_CREDENTIALS`() = runTest {
        repository.login("BR004", FakeAuthRepository.TEMPORARY_PASSWORD)

        val error = captureApiException { repository.changePassword("Wrong1234", "Newpass99") }

        assertEquals(ErrorCode.INVALID_CREDENTIALS, error.code)
    }

    @Test
    fun `활성 계정의 현재 비밀번호가 틀리면 INVALID_CURRENT_PASSWORD`() = runTest {
        repository.login("BR002", "Allright1")

        val error = captureApiException { repository.changePassword("Wrong1234", "Newpass99") }

        assertEquals(ErrorCode.INVALID_CURRENT_PASSWORD, error.code)
    }

    @Test
    fun `새 비밀번호가 8자보다 짧으면 VALIDATION_ERROR`() = runTest {
        repository.login("BR002", "Allright1")

        val error = captureApiException { repository.changePassword("Allright1", "short") }

        assertEquals(ErrorCode.VALIDATION_ERROR, error.code)
        assertEquals(listOf("newPassword"), error.errors.map { it.field })
    }

    @Test
    fun `새 비밀번호가 현재와 같으면 SAME_AS_CURRENT_PASSWORD`() = runTest {
        repository.login("BR002", "Allright1")

        val error = captureApiException { repository.changePassword("Allright1", "Allright1") }

        assertEquals(ErrorCode.SAME_AS_CURRENT_PASSWORD, error.code)
    }

    private suspend fun captureApiException(block: suspend () -> Unit): ApiException {
        try {
            block()
        } catch (e: ApiException) {
            return e
        }
        throw AssertionError("ApiException이 발생하지 않았다")
    }
}
