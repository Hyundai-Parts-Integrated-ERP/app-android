package com.allright.app.data.salesorder

import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveLine
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class FakeSalesOrderRepositoryTest {

    private val repository = FakeSalesOrderRepository()

    /** SO-2026-0003: 배터리(3001) 10 EA, 브레이크 패드 전륜(3002) 8 SET */
    private fun request(
        battery: Int = 10,
        brakePad: Int = 8,
        reason: DiscrepancyReason? = null,
        memo: String? = null,
    ) = ReceiveRequest(
        receivingWarehouseCode = "WH-BR-001",
        receivedDate = LocalDate.of(2026, 12, 6),
        discrepancyReason = reason,
        memo = memo,
        lines = listOf(ReceiveLine(3001, battery), ReceiveLine(3002, brakePad)),
        version = 2,
    )

    private suspend fun assertError(code: String, block: suspend () -> Unit) {
        try {
            block()
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(code, e.code)
        }
    }

    @Test
    fun `부품이 든 입고 대기 발주만 돌려준다`() = runTest {
        assertEquals(listOf("SO-2026-0003"), repository.getArrivalWaitingOrders("BRK-PAD-FR-001").map { it.soNo })
        // 입고 완료(SO-0001)와 요청(SO-0004) 발주의 부품은 나오지 않는다.
        assertTrue(repository.getArrivalWaitingOrders("OIL-FLT-001").isEmpty())
        assertTrue(repository.getArrivalWaitingOrders("ENG-OIL-5W30-1L").isEmpty())
    }

    @Test
    fun `도착을 확정하면 입고 완료가 되고 줄별 도착 수량이 남는다`() = runTest {
        val result = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertEquals(SalesOrderStatus.RECEIVED, result.status)
        assertEquals(listOf(10, 8), result.lines.map { it.receivedQuantity })
        assertEquals(SalesOrderStatus.RECEIVED, repository.getOrder("SO-2026-0003").status)
        assertTrue(repository.getArrivalWaitingOrders("BRK-PAD-FR-001").isEmpty())
    }

    @Test
    fun `같은 키로 다시 보내면 처음 결과를 돌려준다`() = runTest {
        val first = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")
        val second = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertEquals(first, second)
    }

    @Test
    fun `이미 입고된 발주를 다른 키로 보내면 ALREADY_RECEIVED를 던진다`() = runTest {
        repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertError(ErrorCode.ALREADY_RECEIVED) {
            repository.receive("SO-2026-0003", request(), idempotencyKey = "key-2")
        }
    }

    @Test
    fun `도착 수량이 다른데 사유가 없으면 DISCREPANCY_REASON_REQUIRED를 던진다`() = runTest {
        assertError(ErrorCode.DISCREPANCY_REASON_REQUIRED) {
            repository.receive("SO-2026-0003", request(brakePad = 6), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `사유가 있으면 도착 수량이 달라도 확정된다`() = runTest {
        val result = repository.receive(
            "SO-2026-0003",
            request(brakePad = 6, reason = DiscrepancyReason.DAMAGED),
            idempotencyKey = "key-1",
        )

        assertEquals(6, result.lines.last().receivedQuantity)
    }

    @Test
    fun `승인 수량보다 많으면 QUANTITY_EXCEEDS_SHIPPED를 던진다`() = runTest {
        assertError(ErrorCode.QUANTITY_EXCEEDS_SHIPPED) {
            repository.receive("SO-2026-0003", request(brakePad = 9), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `없는 발주면 SALES_ORDER_NOT_FOUND를 던진다`() = runTest {
        assertError(ErrorCode.SALES_ORDER_NOT_FOUND) {
            repository.getOrder("SO-2026-9999")
        }
    }
}
