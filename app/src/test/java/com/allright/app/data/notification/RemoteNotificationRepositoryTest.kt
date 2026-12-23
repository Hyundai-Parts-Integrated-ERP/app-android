package com.allright.app.data.notification

import com.allright.app.core.model.NotificationPriority
import com.allright.app.core.model.NotificationSource
import com.allright.app.core.model.NotificationType
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.NetworkModule
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.OffsetDateTime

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
    fun `알림 목록을 받아 앱 모델로 바꾼다`() = runTest {
        server.enqueue(
            MockResponse.Builder().body(
                """
                {"content":[
                  {"id":3301,"type":"SO_SHIPPED","priority":"HIGH","title":"발주 출고",
                   "body":"SO-2026-0012가 출고되었습니다.","sourceType":"SALES_ORDER","sourceNo":"SO-2026-0012",
                   "sourceId":null,"channels":["INAPP","PUSH"],"read":false,"readAt":null,
                   "createdAt":"2026-11-25T10:00:00+09:00"},
                  {"id":3300,"type":"STOCK_LOW","priority":"NORMAL","title":"재고 부족","body":"배터리",
                   "sourceType":"STOCK","sourceNo":null,"sourceId":12,"channels":["INAPP"],"read":true,
                   "readAt":"2026-11-25T09:00:00+09:00","createdAt":"2026-11-24T18:00:00+09:00"},
                  {"id":3299,"type":"NEW_TYPE","title":"새 종류","body":"본문","sourceType":"SHIPMENT",
                   "read":false,"createdAt":"2026-11-24T08:00:00+09:00"}
                ],"page":1,"size":3,"totalElements":7,"totalPages":3}
                """.trimIndent(),
            ).build(),
        )

        val page = repository.getNotifications(page = 1, size = 3)

        val request = server.takeRequest()
        assertEquals("/api/v1/notification/notifications", request.url.encodedPath)
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("3", request.url.queryParameter("size"))
        assertTrue(page.hasNext)
        val (shipped, stock, unknown) = page.content
        assertEquals(3301L, shipped.id)
        assertEquals(NotificationSource.SALES_ORDER, shipped.source)
        assertEquals("SO-2026-0012", shipped.sourceNo)
        assertFalse(shipped.isRead)
        assertEquals(OffsetDateTime.parse("2026-11-25T10:00:00+09:00"), shipped.createdAt)
        assertEquals(NotificationSource.STOCK, stock.source)
        assertNull(stock.sourceNo)
        assertTrue(stock.isRead)
        assertEquals(NotificationSource.UNKNOWN, unknown.source)
        assertEquals(NotificationType.SO_SHIPPED, shipped.type)
        assertEquals(NotificationPriority.HIGH, shipped.priority)
        assertEquals(NotificationType.STOCK_LOW, stock.type)
        assertEquals("모르는 종류와 빠진 중요도도 목록이 깨지지 않는다", NotificationType.UNKNOWN, unknown.type)
        assertEquals(NotificationPriority.NORMAL, unknown.priority)
    }

    @Test
    fun `한 건 읽음은 그 알림 번호로 PATCH를 보낸다`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"id":3301,"read":true}""").build())

        repository.markAsRead(3301)

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/v1/notification/notifications/3301/read", request.url.encodedPath)
    }

    @Test
    fun `없는 알림을 읽음 처리하면 NOTIFICATION_NOT_FOUND를 던진다`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(404)
                .body("""{"status":404,"code":"NOTIFICATION_NOT_FOUND","message":"알림을 찾을 수 없습니다.","errors":[]}""")
                .build(),
        )

        val e = try {
            repository.markAsRead(1)
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

        assertEquals(ErrorCode.NOTIFICATION_NOT_FOUND, e.code)
    }

    @Test
    fun `읽음 처리에 성공하면 readChanges로 알리고 실패하면 알리지 않는다`() = runTest {
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.readChanges.toList(changes) }
        server.enqueue(MockResponse.Builder().body("""{"id":3301,"read":true}""").build())
        server.enqueue(MockResponse.Builder().body("""{"updatedCount":3}""").build())
        server.enqueue(
            MockResponse.Builder()
                .code(404)
                .body("""{"status":404,"code":"NOTIFICATION_NOT_FOUND","message":"알림을 찾을 수 없습니다.","errors":[]}""")
                .build(),
        )

        repository.markAsRead(3301)
        repository.markAllAsRead()
        try {
            repository.markAsRead(1)
        } catch (e: ApiException) {
            // 실패는 알리지 않는다.
        }

        assertEquals(2, changes.size)
    }

    @Test
    fun `모두 읽음은 read-all로 PATCH를 보낸다`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"updatedCount":3}""").build())

        repository.markAllAsRead()

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/v1/notification/notifications/read-all", request.url.encodedPath)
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
