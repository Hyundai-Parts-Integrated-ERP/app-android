package com.allright.app.data.notification

import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.NetworkModule
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class RemoteNotificationRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteNotificationRepository

    @Before
    fun setUp() {
        server.start()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), NetworkModule.provideJson())
        repository = RemoteNotificationRepository(retrofit.create(NotificationApi::class.java))
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `안 읽은 알림 수를 서버에서 받는다`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"unreadCount":4}""").build())

        val count = repository.getUnreadCount()

        assertEquals(4, count)
        assertEquals("/api/v1/notification/notifications/unread-count", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `서버에 닿지 못하면 NETWORK_ERROR를 던진다`() = runTest {
        server.close()

        val e = try {
            repository.getUnreadCount()
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

        assertEquals(ErrorCode.NETWORK_ERROR, e.code)
    }
}
