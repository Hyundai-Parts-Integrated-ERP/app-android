package com.allright.app.data.item

import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.NetworkModule
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class RemoteItemRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteItemRepository

    @Before
    fun setUp() {
        server.start()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), NetworkModule.provideJson())
        repository = RemoteItemRepository(retrofit.create(ItemApi::class.java), FakeItemRepository())
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `입력한 코드로 서버에서 부품을 찾는다`() = runTest {
        server.enqueue(ok(itemBody(sku = "BAT-12V-60", active = true)))

        val item = repository.lookup("BAT-12V-60")

        val url = server.takeRequest().url
        assertEquals("/api/v1/item/items/lookup", url.encodedPath)
        assertEquals("BAT-12V-60", url.queryParameter("code"))
        assertEquals("배터리 12V 60Ah", item.name)
        assertEquals("전장", item.category)
        assertEquals(95000L, item.unitPrice)
        assertEquals(15, item.safetyStock)
        assertNull(item.barcode)
    }

    @Test
    fun `사용 중지 부품도 찾아서 사용 여부를 그대로 넘긴다`() = runTest {
        server.enqueue(ok(itemBody(sku = "WPR-BLD-22", active = false)))

        val item = repository.lookup("WPR-BLD-22")

        assertFalse(item.active)
    }

    @Test
    fun `없는 코드면 ITEM_NOT_FOUND를 던진다`() = runTest {
        server.enqueue(
            MockResponse.Builder().code(404)
                .body("""{"code":"ITEM_NOT_FOUND","message":"부품을 찾을 수 없습니다.","traceId":"t-1"}""").build(),
        )

        val e = try {
            repository.lookup("NO-SUCH")
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

        assertEquals(ErrorCode.ITEM_NOT_FOUND, e.code)
    }

    @Test
    fun `부품 검색은 서버에 묻지 않고 목업 부품에서 찾는다`() = runTest {
        val page = repository.searchItems(keyword = "브레이크", page = 0, size = 20)

        assertEquals(0, server.requestCount)
        assertEquals(4, page.content.size)
    }

    private companion object {
        fun ok(body: String) = MockResponse.Builder().body(body).build()

        /** 로컬 서버가 준 응답 모양. 앱이 쓰지 않는 설명·시각·버전도 들어 있다. */
        fun itemBody(sku: String, active: Boolean) =
            """{"sku":"$sku","name":"배터리 12V 60Ah","category":"전장","unit":"EA","unitPrice":95000,""" +
                """"safetyStock":15,"description":null,"barcode":null,"active":$active,""" +
                """"createdAt":"2026-12-01T00:00:00Z","updatedAt":"2026-12-01T00:00:00Z","version":0}"""
    }
}
