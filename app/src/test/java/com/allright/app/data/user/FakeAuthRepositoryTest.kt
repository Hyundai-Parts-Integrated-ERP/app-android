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
    fun `첫 로그인은 임시 비밀번호를 받고 변경하면 활성 계정이 된다`() = runTest {
        val maskedEmail = repository.requestTemporaryPassword("BR004")
        assertEquals("s***@hdparts.co.kr", maskedEmail)

        val result = repository.login("BR004", FakeAuthRepository.TEMPORARY_PASSWORD)
        assertTrue(result.passwordChangeRequired)

        repository.changePassword(FakeAuthRepository.TEMPORARY_PASSWORD, "Newpass99")
        assertEquals(UserStatus.ACTIVE, repository.currentUser.value?.status)

        repository.logout()
        assertFalse(repository.login("BR004", "Newpass99").passwordChangeRequired)
    }

    @Test
    fun `임시 비밀번호를 받기 전에는 로그인할 수 없다`() = runTest {
        val error = captureApiException { repository.login("BR004", FakeAuthRepository.TEMPORARY_PASSWORD) }

        assertEquals(ErrorCode.INVALID_CREDENTIALS, error.code)
    }

    @Test
    fun `활성 계정은 임시 비밀번호를 받을 수 없다`() = runTest {
        val error = captureApiException { repository.requestTemporaryPassword("BR002") }

        assertEquals(ErrorCode.ALREADY_ACTIVE, error.code)
    }

    @Test
    fun `규칙에 맞지 않는 새 비밀번호는 이유를 모두 알려 준다`() = runTest {
        repository.login("BR002", "Allright1")

        val error = captureApiException { repository.changePassword("Allright1", "short") }

        assertEquals(ErrorCode.PASSWORD_POLICY_VIOLATION, error.code)
        assertEquals(listOf("LENGTH", "DIGIT"), error.errors.map { it.reason })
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
