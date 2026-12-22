package com.allright.app.data.user

import com.allright.app.core.model.UserStatus
import com.allright.app.core.model.WorkContext
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.NetworkModule
import com.allright.app.core.network.auth.AuthTokens
import com.allright.app.testing.FakeTokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RemoteAuthRepositoryTest {

    private val server = MockWebServer()
    private val tokenStore = FakeTokenStore()
    private lateinit var repository: RemoteAuthRepository

    /** 서버가 받은 요청: "메서드 경로 본문" */
    private val requests = CopyOnWriteArrayList<String>()

    /** 경로별로 돌려줄 응답. 요청을 보고 답을 고를 수 있다. 없으면 404다. */
    private val responses = ConcurrentHashMap<String, (RecordedRequest) -> MockResponse>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath.removePrefix("/")
                requests += "${request.method} /$path ${request.body?.utf8().orEmpty()}".trim()
                return responses[path]?.invoke(request) ?: MockResponse.Builder().code(404).build()
            }
        }
        server.start()
        val json = NetworkModule.provideJson()
        val baseUrl = server.url("/").toString()
        val client = NetworkModule.createAuthenticatedClient(baseUrl, tokenStore, json)
        repository = RemoteAuthRepository(
            NetworkModule.createRetrofit(baseUrl, client, json).create(AuthApi::class.java),
            tokenStore,
            CoroutineScope(Dispatchers.Unconfined),
        )
        responses[LOGIN] = { ok(loginBody("access-1", "refresh-1", passwordChangeRequired = false)) }
        responses[ME] = { ok(ME_BODY) }
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `로그인하면 토큰을 저장하고 내 정보로 근무 환경까지 채운다`() = runTest {
        val result = repository.login("BR002", "password-1", keepLoggedIn = true)

        assertFalse(result.passwordChangeRequired)
        assertEquals(AuthTokens("access-1", "refresh-1"), tokenStore.tokens.value)
        assertTrue(tokenStore.keepLoggedIn)
        assertEquals(WorkContext.MOBILE, repository.currentUser.value?.workContext)
        assertEquals("서울 강남지점", repository.currentUser.value?.tenancyName)
        assertEquals(
            listOf(
                """POST /$LOGIN {"employeeNumber":"BR002","password":"password-1"}""",
                "GET /$ME",
            ),
            requests,
        )
    }

    @Test
    fun `비밀번호가 틀리면 서버 코드를 그대로 던지고 토큰을 저장하지 않는다`() = runTest {
        responses[LOGIN] = { error(401, "INVALID_CREDENTIALS") }

        val e = failure { repository.login("BR002", "wrong") }

        assertEquals(ErrorCode.INVALID_CREDENTIALS, e.code)
        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `내 정보를 못 받으면 로그인을 끝내지 않고 토큰을 지운다`() = runTest {
        responses[ME] = { MockResponse.Builder().code(503).build() }

        failure { repository.login("BR002", "password-1") }

        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `본사 계정은 앱을 쓸 수 없어 토큰을 지우고 알린다`() = runTest {
        responses[ME] = { ok(HQ_ME_BODY) }

        val e = failure { repository.login("HQ001", "password-1", keepLoggedIn = true) }

        assertEquals(ErrorCode.MOBILE_NOT_ALLOWED, e.code)
        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `지점 카운터 직원(DESK)도 앱을 쓸 수 없다`() = runTest {
        responses[ME] = { ok(ME_BODY.replace("\"workContext\":\"MOBILE\"", "\"workContext\":\"DESK\"")) }

        val e = failure { repository.login("BR003", "password-1") }

        assertEquals(ErrorCode.MOBILE_NOT_ALLOWED, e.code)
        assertNull(tokenStore.tokens.value)
    }

    @Test
    fun `임시 비밀번호 본사 계정은 비밀번호 변경으로 넘어가지 않는다`() = runTest {
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY.replace("\"tenancyType\":\"BRANCH\"", "\"tenancyType\":\"HQ\"")) }

        val e = failure { repository.login("HQ004", "temp-1") }

        assertEquals(ErrorCode.MOBILE_NOT_ALLOWED, e.code)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `비밀번호를 바꾸면 새 비밀번호로 다시 로그인해 새 토큰을 받는다`() = runTest {
        repository.login("BR002", "password-1", keepLoggedIn = true)
        responses[PASSWORD] = { MockResponse.Builder().code(204).build() }
        responses[LOGIN] = { ok(loginBody("access-2", "refresh-2", passwordChangeRequired = false)) }

        repository.changePassword("password-1", "password-2")

        assertEquals(AuthTokens("access-2", "refresh-2"), tokenStore.tokens.value)
        assertTrue(tokenStore.keepLoggedIn)
        assertEquals(
            listOf(
                """PATCH /$PASSWORD {"currentPassword":"password-1","newPassword":"password-2"}""",
                """POST /$LOGIN {"employeeNumber":"BR002","password":"password-2"}""",
                "GET /$ME",
            ),
            requests.drop(2),
        )
    }

    @Test
    fun `바꾼 뒤 다시 로그인하는 중에 화면이 닫혀도 새 비밀번호로 받은 토큰을 저장한다`() = runBlocking {
        repository.login("BR002", "password-1", keepLoggedIn = true)
        val reloginArrived = CountDownLatch(1)
        val allowRelogin = CountDownLatch(1)
        responses[PASSWORD] = { MockResponse.Builder().code(204).build() }
        responses[LOGIN] = {
            reloginArrived.countDown()
            allowRelogin.await(5, TimeUnit.SECONDS)
            ok(loginBody("access-2", "refresh-2", passwordChangeRequired = false))
        }

        // 화면(viewModelScope)이 닫히는 것처럼 요청 중인 작업을 취소한다.
        val screen = CoroutineScope(Dispatchers.IO).launch { repository.changePassword("password-1", "password-2") }
        withContext(Dispatchers.IO) { reloginArrived.await(5, TimeUnit.SECONDS) }
        screen.cancel()
        allowRelogin.countDown()
        screen.join()

        assertEquals(AuthTokens("access-2", "refresh-2"), tokenStore.tokens.value)
    }

    @Test
    fun `다시 로그인하는 중에 로그아웃하면 재로그인이 끝난 뒤 그 세션을 로그아웃한다`() = runBlocking {
        val relogin = gateRelogin()
        responses[LOGOUT] = { MockResponse.Builder().code(204).build() }

        val change = CoroutineScope(Dispatchers.IO).async { runCatching { repository.changePassword("password-1", "password-2") } }
        val logout = try {
            assertTrue(withContext(Dispatchers.IO) { relogin.arrived.await(5, TimeUnit.SECONDS) })
            CoroutineScope(Dispatchers.IO).async { runCatching { repository.logout() } }.also { letItStart() }
        } finally {
            relogin.allow.countDown()
        }

        assertTrue(change.await().isSuccess)
        assertTrue(logout.await().isSuccess)
        // 재로그인으로 받은 refresh 토큰을 서버에서도 폐기한다.
        assertEquals("""POST /$LOGOUT {"refreshToken":"refresh-2"}""", requests.last())
        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `다시 로그인하는 중에 다른 계정으로 로그인하면 재로그인이 끝난 뒤 그 계정으로 로그인한다`() = runBlocking {
        val relogin = gateRelogin()

        val change = CoroutineScope(Dispatchers.IO).async { runCatching { repository.changePassword("password-1", "password-2") } }
        val other = try {
            assertTrue(withContext(Dispatchers.IO) { relogin.arrived.await(5, TimeUnit.SECONDS) })
            CoroutineScope(Dispatchers.IO).async { runCatching { repository.login("BR005", "password-5") } }.also { letItStart() }
        } finally {
            relogin.allow.countDown()
        }

        assertTrue(change.await().isSuccess)
        assertTrue(other.await().isSuccess)
        assertEquals(OTHER_TOKENS, tokenStore.tokens.value)
        assertEquals("BR005", repository.currentUser.value?.employeeNumber)
    }

    @Test
    fun `로그아웃을 기다리는 동안 다른 계정으로 로그인하면 로그아웃이 끝난 뒤 그 계정으로 로그인한다`() = runBlocking {
        repository.login("BR002", "password-1", keepLoggedIn = true)
        val gate = Gate()
        responses[LOGOUT] = {
            gate.arrived.countDown()
            gate.allow.await(5, TimeUnit.SECONDS)
            MockResponse.Builder().code(204).build()
        }
        answerOtherAccount { ok(loginBody("access-1", "refresh-1", passwordChangeRequired = false)) }

        val logout = CoroutineScope(Dispatchers.IO).async { runCatching { repository.logout() } }
        val other = try {
            assertTrue(withContext(Dispatchers.IO) { gate.arrived.await(5, TimeUnit.SECONDS) })
            CoroutineScope(Dispatchers.IO).async { runCatching { repository.login("BR005", "password-5") } }.also { letItStart() }
        } finally {
            gate.allow.countDown()
        }

        assertTrue(logout.await().isSuccess)
        assertTrue(other.await().isSuccess)
        assertEquals(OTHER_TOKENS, tokenStore.tokens.value)
        assertEquals("BR005", repository.currentUser.value?.employeeNumber)
    }

    private class Gate(val arrived: CountDownLatch = CountDownLatch(1), val allow: CountDownLatch = CountDownLatch(1))

    /** 방금 시작한 요청이 서버에 닿을 시간을 준다. 차례를 지키지 않으면 이 사이에 먼저 처리된다. */
    private suspend fun letItStart() = withContext(Dispatchers.IO) { Thread.sleep(200) }

    /**
     * BR002로 로그인해 두고, 비밀번호 변경 뒤의 재로그인 응답을 [Gate.allow]가 열릴 때까지 붙잡아 둔다.
     * 다른 계정(BR005)의 로그인은 붙잡지 않고 바로 답한다.
     */
    private suspend fun gateRelogin(): Gate {
        repository.login("BR002", "password-1", keepLoggedIn = true)
        val gate = Gate()
        responses[PASSWORD] = { MockResponse.Builder().code(204).build() }
        answerOtherAccount {
            gate.arrived.countDown()
            gate.allow.await(5, TimeUnit.SECONDS)
            ok(loginBody("access-2", "refresh-2", passwordChangeRequired = false))
        }
        return gate
    }

    /** 로그인과 내 정보 요청 중 다른 계정(BR005)의 것은 그 계정으로 답하고, 나머지는 [forBr002]로 답한다. */
    private fun answerOtherAccount(forBr002: () -> MockResponse) {
        responses[LOGIN] = { request ->
            if (request.body?.utf8().orEmpty().contains("BR005")) {
                ok(loginBody(OTHER_TOKENS.accessToken, OTHER_TOKENS.refreshToken, passwordChangeRequired = false))
            } else {
                forBr002()
            }
        }
        responses[ME] = { request ->
            if (request.headers["Authorization"] == "Bearer ${OTHER_TOKENS.accessToken}") {
                ok(ME_BODY.replace("BR002", "BR005").replace("정민수", "윤서연"))
            } else {
                ok(ME_BODY)
            }
        }
    }

    @Test
    fun `현재 비밀번호가 틀리면 서버 코드를 그대로 던지고 로그인은 유지한다`() = runTest {
        repository.login("BR002", "password-1")
        responses[PASSWORD] = { error(400, "INVALID_CURRENT_PASSWORD") }

        val e = failure { repository.changePassword("wrong", "password-2") }

        assertEquals(ErrorCode.INVALID_CURRENT_PASSWORD, e.code)
        assertEquals(AuthTokens("access-1", "refresh-1"), tokenStore.tokens.value)
    }

    @Test
    fun `바꾼 뒤 다시 로그인하지 못하면 토큰을 지우고 인증 필요로 알린다`() = runTest {
        repository.login("BR002", "password-1")
        responses[PASSWORD] = { MockResponse.Builder().code(204).build() }
        responses[LOGIN] = { MockResponse.Builder().code(503).build() }

        val e = failure { repository.changePassword("password-1", "password-2") }

        assertEquals(ErrorCode.UNAUTHENTICATED, e.code)
        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `로그아웃은 refresh 토큰을 보내고 서버가 실패해도 기기에서 지운다`() = runTest {
        repository.login("BR002", "password-1")
        responses[LOGOUT] = { MockResponse.Builder().code(503).build() }

        failure { repository.logout() }

        assertEquals("""POST /$LOGOUT {"refreshToken":"refresh-1"}""", requests.last())
        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `저장해 둔 토큰이 있으면 내 정보를 받아 로그인 상태를 되살린다`() = runTest {
        tokenStore.save(AuthTokens("access-1", "refresh-1"), keepLoggedIn = true)

        val result = repository.restoreSession()

        assertEquals(false, result?.passwordChangeRequired)
        assertEquals("BR002", repository.currentUser.value?.employeeNumber)
        assertEquals(listOf("GET /$ME"), requests)
    }

    @Test
    fun `저장해 둔 토큰이 없으면 서버를 부르지 않고 되살리지 않는다`() = runTest {
        assertNull(repository.restoreSession())

        assertEquals(emptyList<String>(), requests)
    }

    @Test
    fun `되살릴 때 서버에 닿지 못하면 토큰은 두고 되살리지 않는다`() = runTest {
        tokenStore.save(AuthTokens("access-1", "refresh-1"), keepLoggedIn = true)
        responses[ME] = { MockResponse.Builder().code(503).build() }

        assertNull(repository.restoreSession())

        assertEquals(AuthTokens("access-1", "refresh-1"), tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `되살릴 때 앱을 쓸 수 없는 계정이면 토큰을 지우고 되살리지 않는다`() = runTest {
        tokenStore.save(AuthTokens("access-1", "refresh-1"), keepLoggedIn = true)
        responses[ME] = { ok(HQ_ME_BODY) }

        assertNull(repository.restoreSession())

        assertNull(tokenStore.tokens.value)
        assertNull(repository.currentUser.value)
    }

    @Test
    fun `토큰이 지워지면 세션이 끝난 것이라 사용자도 지운다`() = runTest {
        repository.login("BR002", "password-1")

        tokenStore.clear()

        assertNull(repository.currentUser.value)
    }

    @Test
    fun `첫 로그인 계정은 비밀번호 변경이 필요하다`() = runTest {
        responses[LOGIN] = { ok(loginBody("access-1", "refresh-1", passwordChangeRequired = true)) }
        responses[ME] = { ok(ME_BODY.replace("ACTIVE", "PENDING")) }

        val result = repository.login("BR004", "temporary-1")

        assertEquals(true, result.passwordChangeRequired)
        assertEquals(UserStatus.PENDING, repository.currentUser.value?.status)
    }

    @Test
    fun `임시 비밀번호 계정은 토큰 없이 로그인하고 비밀번호 변경이 필요하다`() = runTest {
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }

        val result = repository.login("BR004", "temporary-1")

        assertTrue(result.passwordChangeRequired)
        assertEquals("BR004", repository.currentUser.value?.employeeNumber)
        assertEquals(UserStatus.PENDING, repository.currentUser.value?.status)
        assertNull(tokenStore.tokens.value)
        // 토큰이 없어 내 정보는 부르지 않는다.
        assertEquals(listOf("""POST /$LOGIN {"employeeNumber":"BR004","password":"temporary-1"}"""), requests)
    }

    @Test
    fun `토큰 없이 로그인한 계정은 초기 비밀번호 API로 바꾸고 새 비밀번호로 다시 로그인한다`() = runTest {
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }
        repository.login("BR004", "temporary-1", keepLoggedIn = true)
        var authorization: String? = "not checked"
        responses[INITIAL_PASSWORD] = {
            authorization = it.headers["Authorization"]
            MockResponse.Builder().code(204).build()
        }
        responses[LOGIN] = { ok(loginBody("access-2", "refresh-2", passwordChangeRequired = false)) }

        repository.changePassword("temporary-1", "password-2")

        assertNull(authorization)
        assertEquals(AuthTokens("access-2", "refresh-2"), tokenStore.tokens.value)
        assertTrue(tokenStore.keepLoggedIn)
        assertEquals(UserStatus.ACTIVE, repository.currentUser.value?.status)
        assertEquals(
            listOf(
                """POST /$INITIAL_PASSWORD {"employeeNumber":"BR004","currentPassword":"temporary-1","newPassword":"password-2"}""",
                """POST /$LOGIN {"employeeNumber":"BR004","password":"password-2"}""",
                "GET /$ME",
            ),
            requests.drop(1),
        )
    }

    @Test
    fun `이전 세션의 토큰이 남아 있어도 초기 비밀번호 변경에는 토큰을 붙이지 않는다`() = runTest {
        tokenStore.save(OTHER_TOKENS, keepLoggedIn = false)
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }
        repository.login("BR004", "temporary-1")
        var authorization: String? = "not checked"
        responses[INITIAL_PASSWORD] = {
            authorization = it.headers["Authorization"]
            MockResponse.Builder().code(204).build()
        }
        responses[LOGIN] = { ok(loginBody("access-2", "refresh-2", passwordChangeRequired = false)) }

        repository.changePassword("temporary-1", "password-2")

        assertNull(authorization)
        assertEquals(AuthTokens("access-2", "refresh-2"), tokenStore.tokens.value)
    }

    @Test
    fun `토큰 없이 로그인하면 남아 있던 이전 세션을 지워 다음 실행에 그 계정으로 들어가지 않는다`() = runTest {
        // 앱을 켤 때 서버에 닿지 못해 이전 사용자의 저장된 토큰이 남은 상태
        tokenStore.save(OTHER_TOKENS, keepLoggedIn = true)
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }

        repository.login("BR004", "temporary-1", keepLoggedIn = false)

        assertNull(tokenStore.tokens.value)
        assertNull(tokenStore.restore())
        assertEquals("BR004", repository.currentUser.value?.employeeNumber)
    }

    @Test
    fun `이전 세션을 지운 알림이 늦게 와도 토큰 없이 로그인한 사용자는 남는다`() = runTest {
        tokenStore.save(OTHER_TOKENS, keepLoggedIn = true)
        val json = NetworkModule.provideJson()
        val baseUrl = server.url("/").toString()
        val client = NetworkModule.createAuthenticatedClient(baseUrl, tokenStore, json)
        // 토큰 알림을 받는 쪽이 로그인이 끝난 뒤에야 돈다.
        val lateRepository = RemoteAuthRepository(
            NetworkModule.createRetrofit(baseUrl, client, json).create(AuthApi::class.java),
            tokenStore,
            CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }

        lateRepository.login("BR004", "temporary-1")
        advanceUntilIdle()

        assertEquals("BR004", lateRepository.currentUser.value?.employeeNumber)
    }

    @Test
    fun `임시 비밀번호가 틀리면 서버 코드를 그대로 던지고 변경 화면에 머문다`() = runTest {
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }
        repository.login("BR004", "temporary-1")
        responses[INITIAL_PASSWORD] = { error(401, "INVALID_CREDENTIALS") }

        val e = failure { repository.changePassword("wrong", "password-2") }

        assertEquals(ErrorCode.INVALID_CREDENTIALS, e.code)
        assertEquals(UserStatus.PENDING, repository.currentUser.value?.status)
    }

    @Test
    fun `토큰 없이 로그인한 계정의 로그아웃은 서버를 부르지 않는다`() = runTest {
        responses[LOGIN] = { ok(PENDING_LOGIN_BODY) }
        repository.login("BR004", "temporary-1")

        repository.logout()

        assertNull(repository.currentUser.value)
        assertEquals(1, requests.size)
    }

    private suspend fun failure(block: suspend () -> Unit): ApiException =
        try {
            block()
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

    private companion object {
        const val LOGIN = "api/v1/user/auth/app/login"
        const val ME = "api/v1/user/users/me"
        const val PASSWORD = "api/v1/user/users/me/password"
        const val LOGOUT = "api/v1/user/auth/app/logout"
        const val INITIAL_PASSWORD = "api/v1/user/auth/initial-password"

        /** server-user dev(12/16) 문서의 PENDING 예시. 토큰 없이 200으로 온다. */
        const val PENDING_LOGIN_BODY =
            """{"accessToken":null,"refreshToken":null,"tokenType":null,"expiresIn":0,"refreshExpiresIn":0,""" +
            """"passwordChangeRequired":true,"user":{"employeeNumber":"BR004","name":"최수연","role":"BRANCH_STAFF",""" +
            """"tenancyType":"BRANCH","tenancyCode":"WH-BR-001","tenancyName":"서울 강남지점","status":"PENDING"}}"""

        val OTHER_TOKENS = AuthTokens("other-access", "other-refresh")

        /** 실제 서버 응답처럼 앱이 쓰지 않는 필드(email, position 등)도 넣는다. */
        const val ME_BODY = """{"employeeNumber":"BR002","name":"정민수","email":"br002@example.com",""" +
            """"role":"BRANCH_STAFF","tenancyType":"BRANCH","tenancyCode":"WH-BR-001","tenancyName":"서울 강남지점",""" +
            """"position":"정비사","workContext":"MOBILE","status":"ACTIVE","createdAt":"2026-04-09T15:00:00Z",""" +
            """"lastLoginAt":null,"passwordChangedAt":null}"""

        /** 본사 직원. 웹에서 쓰는 계정이라 근무 환경이 DESK다. */
        const val HQ_ME_BODY = """{"employeeNumber":"HQ001","name":"김영희","email":"hq001@example.com",""" +
            """"role":"HQ_MANAGER","tenancyType":"HQ","tenancyCode":"HQ","tenancyName":"HQ",""" +
            """"position":"부장","workContext":"DESK","status":"ACTIVE","createdAt":"2026-01-01T00:00:00Z",""" +
            """"lastLoginAt":null,"passwordChangedAt":null}"""

        fun loginBody(accessToken: String, refreshToken: String, passwordChangeRequired: Boolean) =
            """{"accessToken":"$accessToken","refreshToken":"$refreshToken","tokenType":"Bearer",""" +
            """"expiresIn":1800,"refreshExpiresIn":604800,"passwordChangeRequired":$passwordChangeRequired,""" +
            """"user":{"employeeNumber":"BR002","name":"정민수","role":"BRANCH_STAFF","tenancyType":"BRANCH",""" +
            """"tenancyCode":"WH-BR-001","tenancyName":"서울 강남지점","status":"ACTIVE"}}"""

        fun ok(body: String) = MockResponse.Builder().body(body).build()

        fun error(status: Int, code: String) =
            MockResponse.Builder().code(status).body("""{"code":"$code","message":"오류","traceId":"t-1"}""").build()
    }
}
