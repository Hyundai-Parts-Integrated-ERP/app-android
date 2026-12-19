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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RemoteItemRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteItemRepository

    @Before
    fun setUp() {
        server.start()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), NetworkModule.provideJson())
        repository = RemoteItemRepository(retrofit.create(ItemApi::class.java))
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
    fun `부품 검색은 검색어로 서버 부품 목록에서 사용 중인 부품만 찾는다`() = runTest {
        server.enqueue(ok(page(totalElements = 21, itemBody(sku = "BAT-12V-60", active = true))))

        val page = repository.searchItems(keyword = " 배터리 ", page = 1, size = 20)

        val url = server.takeRequest().url
        assertEquals("/api/v1/item/items", url.encodedPath)
        assertEquals("배터리", url.queryParameter("keyword"))
        assertEquals("true", url.queryParameter("active"))
        assertEquals("1" to "20", url.queryParameter("page") to url.queryParameter("size"))
        assertEquals("BAT-12V-60", page.content.single().sku)
        assertTrue(page.hasNext)
    }

    @Test
    fun `검색어가 비어 있으면 빼고 50자가 넘으면 앞 50자로 찾는다`() = runTest {
        server.enqueue(ok(page(totalElements = 0)))
        server.enqueue(ok(page(totalElements = 0)))

        repository.searchItems(keyword = "  ", page = 0, size = 20)
        repository.searchItems(keyword = "가".repeat(60), page = 0, size = 20)

        assertFalse("keyword" in server.takeRequest().url.queryParameterNames)
        assertEquals("가".repeat(50), server.takeRequest().url.queryParameter("keyword"))
    }

    private companion object {
        fun ok(body: String) = MockResponse.Builder().body(body).build()

        fun page(totalElements: Long, vararg items: String) =
            """{"content":[${items.joinToString(",")}],"page":0,"size":20,"totalElements":$totalElements,""" +
                """"totalPages":${(totalElements + 19) / 20}}"""

        /** 로컬 서버가 준 응답 모양. 앱이 쓰지 않는 설명·시각·버전도 들어 있다. */
        fun itemBody(sku: String, active: Boolean) =
            """{"sku":"$sku","name":"배터리 12V 60Ah","category":"전장","unit":"EA","unitPrice":95000,""" +
                """"safetyStock":15,"description":null,"barcode":null,"active":$active,""" +
                """"createdAt":"2026-12-01T00:00:00Z","updatedAt":"2026-12-01T00:00:00Z","version":0}"""
    }
}
