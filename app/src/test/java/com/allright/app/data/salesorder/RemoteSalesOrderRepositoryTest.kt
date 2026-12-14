package com.allright.app.data.salesorder

import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrderCreateLine
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteSalesOrderRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteSalesOrderRepository

    /** 서버가 받은 요청 */
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    /** 요청을 보고 답을 고른다. 기본은 빈 목록이다. */
    private var answer: (RecordedRequest) -> MockResponse = { ok(page(totalElements = 0)) }

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                return answer(request)
            }
        }
        server.start()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), NetworkModule.provideJson())
        repository = RemoteSalesOrderRepository(retrofit.create(SalesOrderApi::class.java))
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `발주 목록은 검색어와 상태 여러 개와 부품 코드로 거르고 서버 목록 항목을 그대로 담는다`() = runTest {
        answer = { ok(page(totalElements = 21, items = listOf(SUMMARY_BODY))) }

        val page = repository.getOrders(
            keyword = " 0012 ",
            statuses = setOf(SalesOrderStatus.REQUESTED, SalesOrderStatus.APPROVED),
            sku = "BAT-12V-60",
            page = 1,
            size = 20,
        )

        val url = requests.single().url
        assertEquals("/api/v1/sales/sales-orders", url.encodedPath)
        assertEquals("0012", url.queryParameter("keyword"))
        assertEquals(listOf("REQUESTED", "APPROVED"), url.queryParameterValues("statuses"))
        assertEquals("BAT-12V-60", url.queryParameter("sku"))
        assertEquals("1" to "20", url.queryParameter("page") to url.queryParameter("size"))
        assertNull(url.queryParameter("sort"))
        val summary = page.content.single()
        assertEquals(SalesOrderPriority.URGENT, summary.priority)
        assertEquals(LocalDate.of(2026, 12, 13) to LocalDate.of(2026, 12, 20), summary.requestedAt to summary.desiredDate)
        assertTrue(summary.delayed)
        assertEquals(2 to 15, summary.lineCount to summary.totalQuantity)
    }

    @Test
    fun `검색어가 비어 있으면 보내지 않는다`() = runTest {
        repository.getOrders(keyword = "  ", statuses = setOf(SalesOrderStatus.RECEIVED), page = 0, size = 20)

        assertFalse("keyword" in requests.single().url.queryParameterNames)
    }

    @Test
    fun `입고 대기 발주는 그 부품이 든 승인 발주를 오래된 순으로 찾는다`() = runTest {
        answer = { ok(page(totalElements = 1, items = listOf(SUMMARY_BODY))) }

        val orders = repository.getArrivalWaitingOrders("BAT-12V-60")

        val url = requests.single().url
        assertEquals(listOf("APPROVED"), url.queryParameterValues("statuses"))
        assertEquals("BAT-12V-60", url.queryParameter("sku"))
        assertEquals("requestedAt,asc", url.queryParameter("sort"))
        assertEquals("SO-2026-0012", orders.single().soNumber)
    }

    @Test
    fun `탭 건수는 상태별 목록을 한 건씩 불러 전체 건수로 채운다`() = runTest {
        answer = { request ->
            val total = when (request.url.queryParameterValues("statuses")) {
                listOf("REQUESTED", "APPROVED") -> 3L
                listOf("RECEIVED") -> 1L
                listOf("CANCELED", "REJECTED") -> 2L
                else -> 6L
            }
            ok(page(totalElements = total))
        }

        val counts = repository.getOrderCounts()

        assertEquals(listOf(6, 3, 1, 2), listOf(counts.totalCount, counts.activeCount, counts.receivedCount, counts.closedCount))
        assertEquals(4, requests.size)
        assertTrue(requests.all { it.url.queryParameter("size") == "1" })
    }

    @Test
    fun `발주 상세는 서버에 없는 단위와 도착 수량을 비우고 승인 정보는 오면 받는다`() = runTest {
        answer = { ok(ORDER_BODY) }

        val order = repository.getOrder("SO-2026-0012")

        assertEquals("/api/v1/sales/sales-orders/SO-2026-0012", requests.single().url.encodedPath)
        assertEquals(SalesOrderStatus.APPROVED, order.status)
        assertEquals("HQ002" to LocalDate.of(2026, 12, 14), order.approvedBy to order.approvedAt)
        assertEquals(LocalDate.of(2026, 12, 20), order.desiredDate)
        assertEquals("" to null, order.lines.first().unit to order.lines.first().receivedQuantity)
        assertEquals(1_258_000L, order.totalAmount)
    }

    @Test
    fun `승인 정보가 없는 응답도 읽는다`() = runTest {
        answer = { ok(ORDER_BODY.replace(""","approvedBy":"HQ002","approvedAt":"2026-12-14"""", "")) }

        val order = repository.getOrder("SO-2026-0012")

        assertNull(order.approvedBy)
        assertNull(order.approvedAt)
    }

    @Test
    fun `발주를 요청하면 작업 키를 머리글로 보내고 발주가 바뀌었다고 알린다`() = runTest {
        answer = { ok(ORDER_BODY) }
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.orderChanges.collect { changes += it } }

        repository.createOrder(
            SalesOrderCreateRequest(
                note = null,
                desiredDate = LocalDate.of(2026, 12, 20),
                priority = SalesOrderPriority.URGENT,
                lines = listOf(SalesOrderCreateLine("BAT-12V-60", 10)),
            ),
            idempotencyKey = KEY,
        )
        runCurrent()

        val request = requests.single()
        assertEquals("POST", request.method)
        assertEquals(KEY, request.headers["Idempotency-Key"])
        assertEquals(
            """{"desiredDate":"2026-12-20","priority":"URGENT","lines":[{"sku":"BAT-12V-60","quantity":10}]}""",
            request.body?.utf8(),
        )
        assertEquals(1, changes.size)
    }

    @Test
    fun `다른 지점 발주를 열면 SALES_ORDER_NOT_FOUND를 던진다`() = runTest {
        answer = {
            MockResponse.Builder().code(404)
                .body("""{"code":"SALES_ORDER_NOT_FOUND","message":"발주 요청을 찾을 수 없습니다.","traceId":"t-1"}""").build()
        }

        val e = failure { repository.getOrder("SO-2026-0001") }

        assertEquals(ErrorCode.SALES_ORDER_NOT_FOUND, e.code)
    }

    @Test
    fun `발주를 취소하면 빈 본문으로 취소를 보내고 발주가 바뀌었다고 알린다`() = runTest {
        answer = { ok(ORDER_BODY.replace("\"status\":\"APPROVED\"", "\"status\":\"CANCELED\"")) }
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.orderChanges.collect { changes += it } }

        val canceled = repository.cancelOrder("SO-2026-0012", idempotencyKey = KEY)
        runCurrent()

        val request = requests.single()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/sales/sales-orders/SO-2026-0012/cancel", request.url.encodedPath)
        assertEquals("{}", request.body?.utf8())
        assertEquals(SalesOrderStatus.CANCELED, canceled.status)
        assertEquals(1, changes.size)
    }

    @Test
    fun `이미 처리된 발주를 취소하면 INVALID_STATUS_TRANSITION을 던진다`() = runTest {
        answer = {
            MockResponse.Builder().code(409)
                .body("""{"code":"INVALID_STATUS_TRANSITION","message":"상태를 바꿀 수 없습니다.","traceId":"t-1"}""").build()
        }

        val e = failure { repository.cancelOrder("SO-2026-0012", idempotencyKey = KEY) }

        assertEquals(ErrorCode.INVALID_STATUS_TRANSITION, e.code)
    }

    @Test
    fun `입고 확인은 서버 main에 API가 없어 묻지 않고 막는다`() = runTest {
        assertTrue(repository.supportsCancel)
        assertFalse(repository.supportsReceive)

        failure {
            repository.receive(
                "SO-2026-0012",
                ReceiveRequest(LocalDate.of(2026, 12, 15), discrepancyReason = null, memo = null, lines = emptyList()),
                idempotencyKey = KEY,
            )
        }

        assertTrue(requests.isEmpty())
    }

    private suspend fun failure(block: suspend () -> Unit): ApiException =
        try {
            block()
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

    private companion object {
        const val KEY = "6f1c2a1e-3b0a-4c55-9d2e-0a8f1b7c9d10"

        /** 서버 목록 항목 모양 */
        const val SUMMARY_BODY =
            """{"soNumber":"SO-2026-0012","toWarehouseCode":"WH-BR-001","requestedBy":"BR002","status":"APPROVED",""" +
                """"priority":"URGENT","requestedAt":"2026-12-13","desiredDate":"2026-12-20","delayed":true,""" +
                """"lineCount":2,"totalQuantity":15}"""

        /** 서버 상세 모양(dev의 승인자·승인일 포함) */
        const val ORDER_BODY =
            """{"soNumber":"SO-2026-0012","status":"APPROVED","priority":"URGENT","requestedBy":"BR002",""" +
                """"desiredDate":"2026-12-20","fromWarehouseCode":"WH-HQ-001","toWarehouseCode":"WH-BR-001",""" +
                """"requestedAt":"2026-12-13","totalAmount":1258000,"note":null,""" +
                """"lines":[{"lineNo":1,"sku":"BAT-12V-60","name":"배터리 12V 60Ah","unitPrice":95000,"quantity":10},""" +
                """{"lineNo":2,"sku":"BRK-PAD-FR-001","name":"브레이크 패드 (전륜)","unitPrice":38500,"quantity":8}],""" +
                """"approvedBy":"HQ002","approvedAt":"2026-12-14"}"""

        fun ok(body: String) = MockResponse.Builder().body(body).build()

        fun page(totalElements: Long, items: List<String> = emptyList()) =
            """{"content":[${items.joinToString(",")}],"page":0,"size":20,"totalElements":$totalElements,""" +
                """"totalPages":${if (totalElements == 0L) 0 else 1}}"""
    }
}
