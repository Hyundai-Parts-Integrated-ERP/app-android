package com.allright.app.core.network

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET

class ApiCallTest {

    private val server = MockWebServer()
    private lateinit var api: TestApi

    @Before
    fun setUp() {
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TestApi::class.java)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `성공하면 응답을 그대로 돌려준다`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"name":"정민수"}""").build())

        assertEquals("정민수", apiCall { api.get() }.name)
    }

    @Test
    fun `서버 에러 본문의 코드와 메시지와 필드 에러를 옮긴다`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(400)
                .body(
                    """{"code":"VALIDATION_ERROR","message":"입력값을 확인해 주세요.","traceId":"t-1",""" +
                        """"errors":[{"field":"newPassword","reason":"크기가 8에서 64 사이여야 합니다"}]}""",
                )
                .build(),
        )

        val e = failure { api.get() }

        assertEquals(400, e.status)
        assertEquals(ErrorCode.VALIDATION_ERROR, e.code)
        assertEquals("입력값을 확인해 주세요.", e.message)
        assertEquals(listOf(FieldError("newPassword", "크기가 8에서 64 사이여야 합니다")), e.errors)
    }

    @Test
    fun `본문 없는 401은 인증 필요로 바꾼다`() = runTest {
        server.enqueue(MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Bearer").build())

        val e = failure { api.get() }

        assertEquals(401, e.status)
        assertEquals(ErrorCode.UNAUTHENTICATED, e.code)
    }

    @Test
    fun `읽을 수 없는 본문은 상태로 코드를 정한다`() = runTest {
        server.enqueue(MockResponse.Builder().code(500).body("<html>Bad Gateway</html>").build())

        assertEquals(ErrorCode.UNKNOWN, failure { api.get() }.code)
    }

    @Test
    fun `성공 응답을 읽지 못하면 알 수 없는 오류로 바꾼다`() = runTest {
        server.enqueue(MockResponse.Builder().body("{}").build())

        val e = failure { api.get() }

        assertEquals(ErrorCode.UNKNOWN, e.code)
    }

    @Test
    fun `서버에 닿지 못하면 네트워크 오류다`() = runTest {
        server.close()

        val e = failure { api.get() }

        assertEquals(0, e.status)
        assertEquals(ErrorCode.NETWORK_ERROR, e.code)
    }

    /** [block]이 [ApiException]으로 실패해야 한다. 성공하면 테스트를 실패시킨다. */
    private suspend fun failure(block: suspend () -> Any): ApiException =
        try {
            apiCall(block)
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

    private interface TestApi {
        @GET("me")
        suspend fun get(): TestUser
    }

    @Serializable
    private data class TestUser(val name: String)
}
