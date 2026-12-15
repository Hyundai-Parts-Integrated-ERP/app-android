package com.allright.app.data.inventory

import com.allright.app.core.model.MovementSource
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.UsageReason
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
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

class RemoteWorkLogRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: RemoteWorkLogRepository

    /** 서버가 받은 요청 */
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    /** 서버가 돌려줄 응답 */
    private var response: MockResponse = MockResponse.Builder().code(404).build()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                return response
            }
        }
        server.start()
        val json = NetworkModule.provideJson()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient(), json)
        repository = RemoteWorkLogRepository(retrofit.create(InventoryApi::class.java))
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `부품 코드와 종류 여러 개와 기간으로 거른다`() = runTest {
        response = ok("""{"content":[$OUTBOUND_BODY],"page":0,"size":20,"totalElements":1,"totalPages":1}""")

        repository.getMyWorkLogs(
            keyword = " BRK ",
            types = setOf(StockMovementType.OUTBOUND, StockMovementType.INBOUND),
            from = LocalDate.of(2026, 11, 16),
            to = LocalDate.of(2026, 12, 15),
            page = 0,
            size = 20,
        )

        val url = requests.single().url
        assertEquals(PATH, url.encodedPath)
        assertEquals("BRK", url.queryParameter("keyword"))
        assertEquals(listOf("INBOUND", "OUTBOUND"), url.queryParameterValues("types"))
        assertEquals("2026-11-16", url.queryParameter("from"))
        assertEquals("2026-12-15", url.queryParameter("to"))
        assertEquals("0", url.queryParameter("page"))
        assertEquals("20", url.queryParameter("size"))
    }

    @Test
    fun `검색어와 종류가 없으면 보내지 않는다`() = runTest {
        response = ok("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")

        repository.getMyWorkLogs("  ", emptySet(), LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 15), 0, 20)

        val names = requests.single().url.queryParameterNames
        assertTrue("keyword" !in names && "types" !in names)
    }

    @Test
    fun `현장 출고는 사용 사유를 읽고 부품명이 없으면 부품 코드로 쓴다`() = runTest {
        response = ok("""{"content":[$OUTBOUND_BODY,$RECEIPT_BODY],"page":0,"size":20,"totalElements":2,"totalPages":1}""")

        val page = repository.getMyWorkLogs("", emptySet(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), 0, 20)

        val outbound = page.content[0]
        assertEquals(StockMovementType.OUTBOUND, outbound.type)
        assertEquals(-1, outbound.quantity)
        assertEquals(MovementSource.FIELD_OUTBOUND, outbound.source)
        assertEquals("FO-2026-0001", outbound.sourceNo)
        assertEquals(UsageReason.REPLACEMENT, outbound.usageReason)
        assertEquals("서울 강남지점", outbound.warehouseName)

        val receipt = page.content[1]
        assertEquals("BAT-12V-60", receipt.itemName)
        assertNull(receipt.unit)
        assertEquals(MovementSource.SALES_ORDER, receipt.source)
        assertNull(receipt.usageReason)
    }

    @Test
    fun `기간이 365일을 넘으면 PERIOD_TOO_LONG을 던진다`() = runTest {
        response = MockResponse.Builder().code(400)
            .body("""{"code":"PERIOD_TOO_LONG","message":"조회 기간은 최대 365일입니다.","traceId":"t-1"}""")
            .build()

        val e = try {
            repository.getMyWorkLogs("", emptySet(), LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 15), 0, 20)
            throw AssertionError("ApiException이 나야 합니다")
        } catch (e: ApiException) {
            e
        }

        assertEquals(ErrorCode.PERIOD_TOO_LONG, e.code)
    }

    private companion object {
        const val PATH = "/api/v1/inventory/stock-movements/me"

        /** 12/13 로컬 서버(BR002)가 실제로 준 응답 */
        const val OUTBOUND_BODY =
            """{"id":1,"occurredAt":"2026-12-13T15:27:17.126361+09:00","recordedAt":"2026-12-13T15:27:17.126361+09:00",""" +
                """"sku":"BRK-PAD-RR-001","itemName":"브레이크 패드 (후륜)","unit":"SET","warehouseCode":"WH-BR-001",""" +
                """"warehouseName":"서울 강남지점","type":"OUTBOUND","quantity":-1,"balanceAfter":11,""" +
                """"sourceType":"FIELD_OUTBOUND","sourceNo":"FO-2026-0001","reasonCode":"REPLACEMENT","memo":null,""" +
                """"performedBy":"BR002","performedByName":null}"""

        /** 부품 서비스에서 부품을 찾지 못한 발주 입고 */
        const val RECEIPT_BODY =
            """{"id":2,"occurredAt":"2026-12-14T09:40:00+09:00","sku":"BAT-12V-60","itemName":null,"unit":null,""" +
                """"warehouseCode":"WH-BR-001","warehouseName":"서울 강남지점","type":"INBOUND","quantity":10,""" +
                """"balanceAfter":15,"sourceType":"SALES_ORDER","sourceNo":"SO-2026-0002","reasonCode":null,""" +
                """"performedBy":"BR002"}"""

        fun ok(body: String) = MockResponse.Builder().body(body).build()
    }
}
