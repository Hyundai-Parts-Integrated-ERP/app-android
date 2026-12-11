package com.allright.app.core.network.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DataStoreTokenStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "auth.preferences_pb")

    /** 앱을 켤 때처럼 같은 파일로 저장소를 새로 만든다. 끝나면 scope를 취소하고 끝날 때까지 기다려야 같은 파일을 다시 열 수 있다. */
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
        scope.coroutineContext.job.cancelAndJoin()

        val (reopened, scope2) = open()
        assertNull(reopened.tokens.value)
        assertEquals(TOKENS, reopened.restore())
        assertEquals(TOKENS, reopened.tokens.value)
        assertTrue(reopened.keepLoggedIn)
        scope2.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `지우면 메모리와 기기에서 모두 없어진다`() = runTest {
        val (store, scope) = open()
        store.save(TOKENS, keepLoggedIn = true)
        store.clear()
        assertNull(store.tokens.value)
        scope.coroutineContext.job.cancelAndJoin()

        val (reopened, scope2) = open()
        assertNull(reopened.restore())
        scope2.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `로그인 상태 유지를 고르지 않으면 메모리에만 두고 다시 켜면 토큰이 없다`() = runTest {
        val (store, scope) = open()
        store.save(TOKENS, keepLoggedIn = true)
        store.save(TOKENS, keepLoggedIn = false)
        assertEquals(TOKENS, store.tokens.value)
        assertFalse(store.keepLoggedIn)
        scope.coroutineContext.job.cancelAndJoin()

        val (reopened, scope2) = open()
        assertNull(reopened.restore())
        scope2.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `처음 켜면 토큰이 없다`() = runTest {
        val (store, scope) = open()
        assertNull(store.restore())
        scope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `파일에 쓰지 못해도 이번 실행에서는 토큰을 쓰고 다음 실행에서는 로그인부터 한다`() = runTest {
        val store = DataStoreTokenStore(BrokenDataStore())

        store.save(TOKENS, keepLoggedIn = true)

        assertEquals(TOKENS, store.tokens.value)
        assertFalse(store.keepLoggedIn)
    }

    @Test
    fun `파일을 지우지 못해도 메모리의 토큰은 지운다`() = runTest {
        val store = DataStoreTokenStore(BrokenDataStore())
        store.save(TOKENS, keepLoggedIn = false)

        store.clear()

        assertNull(store.tokens.value)
    }

    @Test
    fun `파일에서 지운 뒤에 메모리의 토큰을 비운다`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = DataStoreTokenStore(GatedDataStore(gate))
        store.save(TOKENS, keepLoggedIn = true)

        val clearing = launch { store.clear() }
        runCurrent()
        // 파일 삭제가 끝나기 전에 메모리를 비우면, 그 사이 세션 복원이 파일의 이전 토큰을 다시 읽는다.
        assertEquals(TOKENS, store.tokens.value)

        gate.complete(Unit)
        clearing.join()
        assertNull(store.tokens.value)
    }

    /** 쓰기마다 IOException을 던지는 저장소(저장 공간 부족 등). */
    private class BrokenDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flowOf(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            throw IOException("디스크가 가득 찼습니다")
    }

    /** [gate]가 열릴 때까지 쓰기를 끝내지 않는 저장소. 처음 쓰기(save)는 바로 통과시킨다. */
    private class GatedDataStore(private val gate: CompletableDeferred<Unit>) : DataStore<Preferences> {
        private var current: Preferences = emptyPreferences()
        private var writes = 0
        override val data: Flow<Preferences> get() = flowOf(current)
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            if (writes++ > 0) gate.await()
            return transform(current).also { current = it }
        }
    }

    private companion object {
        val TOKENS = AuthTokens(accessToken = "access-1", refreshToken = "refresh-1")
    }
}
