package com.allright.app.core.network.auth

import com.allright.app.core.network.NetworkModule
import com.allright.app.testing.FakeTokenStore
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class TokenAuthenticatorTest {

    private val server = MockWebServer()
    private val tokenStore = FakeTokenStore(OLD)
    private lateinit var client: OkHttpClient

    /** 서버가 받아 줄 access 토큰. 재발급하면 바뀐다. */
    @Volatile
    private var validAccessToken = NEW.accessToken

    /** 재발급 응답. null이면 refresh 토큰이 거절된 것(401)이다. */
    @Volatile
    private var refreshResponse: MockResponse? = tokenResponse(NEW)

    /** 정하면 재발급 요청이 서버에 닿은 뒤 [refreshArrived]를 알리고, [refreshGate]가 열릴 때까지 답하지 않는다. */
    @Volatile
    private var refreshGate: CountDownLatch? = null
    private val refreshArrived = CountDownLatch(1)

    private val refreshCount = AtomicInteger()
    private val sentTokens = CopyOnWriteArrayList<String?>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                sentTokens += request.headers["Authorization"]
                return when {
                    path.endsWith(REFRESH_PATH) -> {
                        refreshCount.incrementAndGet()
                        refreshArrived.countDown()
                        refreshGate?.await(5, TimeUnit.SECONDS) ?: Thread.sleep(100) // 다른 요청이 그동안 401을 받게 한다
                        refreshResponse ?: MockResponse.Builder().code(401).build()
                    }
                    path.endsWith(LOGIN_PATH) -> MockResponse.Builder().code(401).build()
                    request.headers["Authorization"] == "Bearer $validAccessToken" ->
                        MockResponse.Builder().body("{}").build()
                    else -> MockResponse.Builder().code(401).build()
                }
            }
        }
        server.start()
        client = NetworkModule.createAuthenticatedClient(
            server.url("/").toString(),
            tokenStore,
            NetworkModule.provideJson(),
        )
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `요청에 access 토큰을 붙이고 로그인 요청에는 붙이지 않는다`() {
        validAccessToken = OLD.accessToken

        assertEquals(200, get("api/v1/user/users/me"))
        assertEquals(401, post(LOGIN_PATH))

        assertEquals(listOf("Bearer old-access", null), sentTokens)
    }

    @Test
    fun `401이면 재발급한 토큰으로 다시 보내고 새 refresh 토큰을 저장한다`() {
        assertEquals(200, get("api/v1/user/users/me"))

        assertEquals(1, refreshCount.get())
        assertEquals(NEW, tokenStore.tokens.value)
        assertTrue(tokenStore.keepLoggedIn)
        assertEquals("Bearer new-access", sentTokens.last())
    }

    @Test
    fun `동시에 401이 나도 재발급은 한 번만 한다`() {
        val pool = Executors.newFixedThreadPool(4)
        val results = (1..4).map { pool.submit<Int> { get("api/v1/inventory/stocks") } }.map { it.get(5, TimeUnit.SECONDS) }
        pool.shutdown()

        assertEquals(listOf(200, 200, 200, 200), results)
        assertEquals(1, refreshCount.get())
    }

    @Test
    fun `refresh 토큰도 거절되면 토큰을 지우고 401을 돌려준다`() {
        refreshResponse = null

        assertEquals(401, get("api/v1/user/users/me"))

        assertNull(tokenStore.tokens.value)
    }

    @Test
    fun `재발급한 토큰도 거절되면 다시 재발급하지 않는다`() {
        validAccessToken = "nobody"

        assertEquals(401, get("api/v1/user/users/me"))

        assertEquals(1, refreshCount.get())
    }

    @Test
    fun `재발급이 서버 오류면 토큰을 그대로 둔다`() {
        refreshResponse = MockResponse.Builder().code(503).build()

        assertEquals(401, get("api/v1/user/users/me"))

        assertEquals(OLD, tokenStore.tokens.value)
    }

    @Test
    fun `재발급 응답을 읽지 못하면 토큰을 두고 401을 돌려준다`() {
        refreshResponse = MockResponse.Builder().body("{}").build()

        assertEquals(401, get("api/v1/user/users/me"))

        assertEquals(OLD, tokenStore.tokens.value)
    }

    @Test
    fun `재발급하는 동안 다른 계정으로 로그인하면 그 토큰을 덮어쓰지 않고 이전 요청은 다시 보내지 않는다`() {
        refreshGate = CountDownLatch(1)
        val pool = Executors.newSingleThreadExecutor()
        val oldRequest = pool.submit<Int> { get("api/v1/user/users/me") }
        refreshArrived.await(5, TimeUnit.SECONDS)

        runBlocking { tokenStore.save(OTHER, keepLoggedIn = true) }
        refreshGate?.countDown()

        assertEquals(401, oldRequest.get(5, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(OTHER.accessToken, tokenStore.tokens.value?.accessToken)
        // 이전 사용자의 요청을 새로 로그인한 사용자의 토큰으로 보내면 안 된다.
        assertTrue(sentTokens.none { it == "Bearer other-access" })
    }

    @Test
    fun `재발급하는 동안 다른 계정으로 로그인하면 이전 refresh 토큰이 거절돼도 새 토큰을 지우지 않는다`() {
        refreshGate = CountDownLatch(1)
        refreshResponse = null
        val pool = Executors.newSingleThreadExecutor()
        val oldRequest = pool.submit<Int> { get("api/v1/user/users/me") }
        refreshArrived.await(5, TimeUnit.SECONDS)

        runBlocking { tokenStore.save(OTHER, keepLoggedIn = true) }
        refreshGate?.countDown()

        assertEquals(401, oldRequest.get(5, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(OTHER.accessToken, tokenStore.tokens.value?.accessToken)
    }

    private fun get(path: String): Int =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute().use { it.code }

    private fun post(path: String): Int =
        client.newCall(Request.Builder().url(server.url(path)).post("{}".toRequestBody(JSON)).build())
            .execute().use { it.code }

    private companion object {
        val OLD = AuthTokens("old-access", "old-refresh")
        val NEW = AuthTokens("new-access", "new-refresh")
        val OTHER = AuthTokens("other-access", "other-refresh")
        val JSON = "application/json".toMediaType()

        fun tokenResponse(tokens: AuthTokens) = MockResponse.Builder()
            .body(
                """{"accessToken":"${tokens.accessToken}","refreshToken":"${tokens.refreshToken}",""" +
                    """"tokenType":"Bearer","expiresIn":1800,"refreshExpiresIn":604800}""",
            )
            .build()
    }
}
