package com.allright.app.data.user

import com.allright.app.core.model.ClientType
import com.allright.app.core.model.UserRole
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.NetworkModule
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap

class RemoteProfileRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteProfileRepository

    /** 경로별로 돌려줄 응답. 없으면 404다. */
    private val responses = ConcurrentHashMap<String, MockResponse>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                responses[request.url.encodedPath] ?: MockResponse.Builder().code(404).build()
        }
        server.start()
        val json = NetworkModule.provideJson()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), json)
        repository = RemoteProfileRepository(retrofit.create(AuthApi::class.java))
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `내 정보에서 직책과 비밀번호를 바꾼 시각을 읽는다`() = runTest {
        responses[ME] = ok(ME_BODY)

        val profile = repository.getMyProfile()

        assertEquals("정민수", profile.name)
        assertEquals(UserRole.BRANCH_STAFF, profile.role)
        assertEquals("서울 강남지점", profile.tenancyName)
        assertEquals("정비사", profile.position)
        assertEquals(OffsetDateTime.parse("2026-12-10T13:53:46.129715Z"), profile.passwordChangedAt)
    }

    @Test
    fun `직책과 비밀번호를 바꾼 시각이 없으면 비워 둔다`() = runTest {
        responses[ME] = ok(ME_BODY.replace(""""position":"정비사"""", """"position":null""")
            .replace(""""passwordChangedAt":"2026-12-10T13:53:46.129715Z"""", """"passwordChangedAt":null"""))

        val profile = repository.getMyProfile()

        assertNull(profile.position)
        assertNull(profile.passwordChangedAt)
    }

    @Test
    fun `로그인 기록을 최신순 그대로 읽는다`() = runTest {
        responses[HISTORIES] = ok("[$HISTORY_APP,$HISTORY_WEB]")

        val histories = repository.getLoginHistories()

        assertEquals(listOf(ClientType.APP, ClientType.WEB), histories.map { it.clientType })
        assertEquals("모바일 앱", histories[0].device)
        assertEquals("Chrome / macOS", histories[1].device)
        assertEquals("서울 강남지점", histories[0].tenancyName)
    }

    @Test
    fun `로그인 기록이 없으면 빈 목록이다`() = runTest {
        responses[HISTORIES] = ok("[]")

        assertTrue(repository.getLoginHistories().isEmpty())
    }

    @Test
    fun `시각을 읽을 수 없으면 알 수 없는 오류로 던진다`() = runTest {
        responses[HISTORIES] = ok("[${HISTORY_APP.replace("2026-12-16T09:14:39.945816Z", "invalid")}]")

        val e = try {
            repository.getLoginHistories()
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

        assertEquals(ErrorCode.UNKNOWN, e.code)
    }

    private companion object {
        const val ME = "/api/v1/user/users/me"
        const val HISTORIES = "/api/v1/user/users/me/login-histories"

        /** 12/16 로컬 서버(main)가 BR002에 준 응답. 이메일은 예시 값으로 바꿨다. */
        const val ME_BODY =
            """{"employeeNumber":"BR002","name":"정민수","email":"br002@example.com","role":"BRANCH_STAFF",""" +
                """"tenancyType":"BRANCH","tenancyCode":"WH-BR-001","tenancyName":"서울 강남지점","position":"정비사",""" +
                """"workContext":"MOBILE","status":"ACTIVE","createdAt":"2026-04-09T15:00:00Z",""" +
                """"lastLoginAt":"2026-12-16T09:14:39.945816Z","passwordChangedAt":"2026-12-10T13:53:46.129715Z"}"""

        const val HISTORY_APP =
            """{"tenancyCode":"WH-BR-001","tenancyName":"서울 강남지점","clientType":"APP","device":"모바일 앱",""" +
                """"loggedInAt":"2026-12-16T09:14:39.945816Z"}"""

        const val HISTORY_WEB =
            """{"tenancyCode":"WH-BR-001","tenancyName":"서울 강남지점","clientType":"WEB","device":"Chrome / macOS",""" +
                """"loggedInAt":"2026-12-15T09:02:00Z"}"""

        fun ok(body: String) = MockResponse.Builder().body(body).build()
    }
}
