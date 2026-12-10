package com.allright.app.core.network.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreTokenStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "auth.preferences_pb")

    /** 앱을 켤 때처럼 같은 파일로 저장소를 새로 만든다. 끝나면 scope를 취소해야 같은 파일을 다시 열 수 있다. */
    private fun open(): Pair<DataStoreTokenStore, CoroutineScope> {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        return DataStoreTokenStore(dataStore) to scope
    }

    @Test
    fun `저장한 토큰은 바로 쓰이고 앱을 다시 켜도 남는다`() = runTest {
        val (store, scope) = open()
        store.save(TOKENS, keepLoggedIn = true)
        assertEquals(TOKENS, store.tokens.value)
        scope.cancel()

        val (reopened, scope2) = open()
        assertNull(reopened.tokens.value)
        assertEquals(TOKENS, reopened.restore())
        assertEquals(TOKENS, reopened.tokens.value)
        assertTrue(reopened.keepLoggedIn)
        scope2.cancel()
    }

    @Test
    fun `지우면 메모리와 기기에서 모두 없어진다`() = runTest {
        val (store, scope) = open()
        store.save(TOKENS, keepLoggedIn = true)
        store.clear()
        assertNull(store.tokens.value)
        scope.cancel()

        val (reopened, scope2) = open()
        assertNull(reopened.restore())
        scope2.cancel()
    }

    @Test
    fun `로그인 상태 유지를 고르지 않으면 메모리에만 두고 다시 켜면 토큰이 없다`() = runTest {
        val (store, scope) = open()
        store.save(TOKENS, keepLoggedIn = true)
        store.save(TOKENS, keepLoggedIn = false)
        assertEquals(TOKENS, store.tokens.value)
        assertFalse(store.keepLoggedIn)
        scope.cancel()

        val (reopened, scope2) = open()
        assertNull(reopened.restore())
        scope2.cancel()
    }

    @Test
    fun `처음 켜면 토큰이 없다`() = runTest {
        val (store, scope) = open()
        assertNull(store.restore())
        scope.cancel()
    }

    private companion object {
        val TOKENS = AuthTokens(accessToken = "access-1", refreshToken = "refresh-1")
    }
}
