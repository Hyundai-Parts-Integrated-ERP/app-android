package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.UsageReason
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.testing.FakeStockAndOrders
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FakeInventoryRepositoryTest {

    private val repository = FakeStockAndOrders().inventory

    private fun request(quantity: Int, reason: UsageReason = UsageReason.REPAIR, memo: String? = null) =
        FieldOutboundRequest(
            sku = "BRK-PAD-RR-001",
            warehouseCode = "WH-BR-001",
            quantity = quantity,
            usageReason = reason,
            workOrderNo = null,
            memo = memo,
        )

    @Test
    fun `출고하면 재고가 줄고 최근 활동 맨 앞에 출고가 쌓인다`() = runTest {
        val result = repository.fieldOutbound(request(quantity = 2), idempotencyKey = "key-1")

        assertEquals(10, result.stock.currentQuantity)
        assertEquals(10, repository.getStock("BRK-PAD-RR-001", "WH-BR-001").currentQuantity)
        val latest = repository.getMobileSummary().recentMovements.first()
        assertEquals(-2, latest.quantity)
        assertEquals("BRK-PAD-RR-001", latest.sku)
    }

    @Test
    fun `같은 키로 다시 보내면 한 번만 빠진다`() = runTest {
        repository.fieldOutbound(request(quantity = 2), idempotencyKey = "key-1")
        repository.fieldOutbound(request(quantity = 2), idempotencyKey = "key-1")

        assertEquals(10, repository.getStock("BRK-PAD-RR-001", "WH-BR-001").currentQuantity)
    }

    @Test
    fun `현재고보다 많이 출고하면 INSUFFICIENT_STOCK을 던진다`() = runTest {
        try {
            repository.fieldOutbound(request(quantity = 13), idempotencyKey = "key-1")
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(ErrorCode.INSUFFICIENT_STOCK, e.code)
        }
    }

    @Test
    fun `사유가 기타인데 메모가 없으면 VALIDATION_ERROR를 던진다`() = runTest {
        try {
            repository.fieldOutbound(request(quantity = 1, reason = UsageReason.OTHER), idempotencyKey = "key-1")
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(ErrorCode.VALIDATION_ERROR, e.code)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `출고에 성공하면 재고가 바뀌었다고 알린다`() = runTest {
        var notified = false
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.stockChanges.first()
            notified = true
        }

        repository.fieldOutbound(request(quantity = 1), idempotencyKey = "key-1")

        assertTrue(notified)
        job.cancel()
    }
}
