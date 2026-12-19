package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.UsageReason
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.NetworkModule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteInventoryRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteInventoryRepository

    /** 서버가 받은 요청 */
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    /** 경로별로 돌려줄 응답. 없으면 404다. */
    private val responses = ConcurrentHashMap<String, MockResponse>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                return responses[request.url.encodedPath] ?: MockResponse.Builder().code(404).build()
            }
        }
        server.start()
        val json = NetworkModule.provideJson()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), json)
        repository = RemoteInventoryRepository(retrofit.create(InventoryApi::class.java))
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `재고 목록은 검색어와 상태 하나로 거르고 현재고가 적은 순으로 받는다`() = runTest {
        responses[STOCKS] = ok("""{"content":[$STOCK_BODY],"page":1,"size":20,"totalElements":21,"totalPages":2}""")

        val page = repository.getStocks(keyword = " BAT ", statuses = setOf(StockStatus.OUT), page = 1, size = 20)

        val url = requests.single().url
        assertEquals("BAT", url.queryParameter("keyword"))
        assertEquals("OUT", url.queryParameter("status"))
        assertEquals("1", url.queryParameter("page"))
        assertEquals("20", url.queryParameter("size"))
        assertEquals("currentQuantity,asc", url.queryParameter("sort"))
        assertEquals("BAT-12V-60", page.content.single().sku)
        assertFalse(page.hasNext)
    }

    @Test
    fun `부품명 검색어도 그대로 보낸다`() = runTest {
        responses[STOCKS] = ok("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")

        repository.getStocks(keyword = "브레이크 패드", statuses = emptySet(), page = 0, size = 20)

        assertEquals("브레이크 패드", requests.single().url.queryParameter("keyword"))
    }

    @Test
    fun `검색어와 상태가 없으면 거르는 값을 보내지 않는다`() = runTest {
        responses[STOCKS] = ok("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")

        repository.getStocks(keyword = "  ", statuses = emptySet(), page = 0, size = 20)

        val names = requests.single().url.queryParameterNames
        assertTrue("keyword" !in names && "status" !in names)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `상태를 둘 이상 거르려 하면 서버에 묻지 않고 막는다`() = runTest {
        try {
            repository.getStocks(keyword = "", statuses = setOf(StockStatus.NORMAL, StockStatus.EXCESS), page = 0, size = 20)
        } finally {
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun `출고하면 같은 작업 키를 머리글로 보내고 재고가 바뀌었다고 알린다`() = runTest {
        responses[OUTBOUND] = ok("""{"stock":$STOCK_BODY,"movement":$MOVEMENT_BODY}""")
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.stockChanges.collect { changes += it }
        }

        val result = repository.fieldOutbound(OUTBOUND_REQUEST, idempotencyKey = KEY)
        runCurrent()

        val request = requests.single()
        assertEquals(KEY, request.headers["Idempotency-Key"])
        assertEquals(
            """{"sku":"BAT-12V-60","warehouseCode":"WH-BR-001","quantity":2,"usageReason":"REPAIR","memo":"교체"}""",
            request.body?.utf8(),
        )
        assertEquals(-2, result.movement.quantity)
        assertEquals(1, changes.size)
    }

    @Test
    fun `출고에 실패하면 서버 코드를 그대로 던지고 재고 변경을 알리지 않는다`() = runTest {
        responses[OUTBOUND] = error(409, ErrorCode.INSUFFICIENT_STOCK)
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.stockChanges.collect { changes += it }
        }

        val e = failure { repository.fieldOutbound(OUTBOUND_REQUEST, idempotencyKey = KEY) }
        runCurrent()

        assertEquals(ErrorCode.INSUFFICIENT_STOCK, e.code)
        assertTrue(changes.isEmpty())
    }

    @Test
    fun `없는 부품의 상세를 열면 ITEM_NOT_FOUND를 던진다`() = runTest {
        responses["/api/v1/inventory/stocks/items/NO-SUCH"] = error(404, ErrorCode.ITEM_NOT_FOUND)

        val e = failure { repository.getStockItemDetail("NO-SUCH") }

        assertEquals(ErrorCode.ITEM_NOT_FOUND, e.code)
    }

    @Test
    fun `이동 시각을 읽을 수 없으면 알 수 없는 오류로 던진다`() = runTest {
        responses[SUMMARY] = ok(
            """{"lowStockSkuCount":0,"recentMovements":[{"id":1,"occurredAt":"invalid","type":"OUTBOUND",""" +
                """"quantity":-1,"sku":"BAT-12V-60"}]}""",
        )

        val e = failure { repository.getMobileSummary() }

        assertEquals(ErrorCode.UNKNOWN, e.code)
    }

    private suspend fun failure(block: suspend () -> Unit): ApiException =
        try {
            block()
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

    private companion object {
        const val SUMMARY = "/api/v1/inventory/mobile/summary"
        const val STOCKS = "/api/v1/inventory/stocks"
        const val OUTBOUND = "/api/v1/inventory/field/outbound"
        const val KEY = "6f1c2a1e-3b0a-4c55-9d2e-0a8f1b7c9d10"

        val OUTBOUND_REQUEST = FieldOutboundRequest(
            sku = "BAT-12V-60",
            warehouseCode = "WH-BR-001",
            quantity = 2,
            usageReason = UsageReason.REPAIR,
            workOrderNo = null,
            memo = "교체",
        )

        const val STOCK_BODY =
            """{"sku":"BAT-12V-60","itemName":"배터리 12V 60Ah","unit":"EA","itemActive":true,""" +
                """"warehouseCode":"WH-BR-001","warehouseName":"서울 강남지점","currentQuantity":3,""" +
                """"availableQuantity":3,"safetyStock":15,"version":4}"""

        const val MOVEMENT_BODY =
            """{"id":21,"occurredAt":"2026-12-11T02:00:00Z","type":"OUTBOUND","quantity":-2,""" +
                """"sku":"BAT-12V-60","itemName":"배터리 12V 60Ah","unit":"EA"}"""

        fun ok(body: String) = MockResponse.Builder().body(body).build()

        fun error(status: Int, code: String) =
            MockResponse.Builder().code(status).body("""{"code":"$code","message":"오류","traceId":"t-1"}""").build()
    }
}
