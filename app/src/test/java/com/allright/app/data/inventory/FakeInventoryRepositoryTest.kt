package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.StockStatus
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
import org.junit.Assert.assertFalse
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

    @Test
    fun `재고 목록은 현재고가 적은 순으로 페이지를 나눠 준다`() = runTest {
        val first = repository.getStocks(keyword = "", statuses = emptySet(), page = 0, size = 4)
        val last = repository.getStocks(keyword = "", statuses = emptySet(), page = 2, size = 4)

        assertEquals(listOf("ENG-OIL-5W30-1L", "OIL-FLT-OLD-01", "BAT-12V-60", "BRK-PAD-FR-001"), first.content.map { it.sku })
        assertEquals(11L, first.totalElements)
        assertEquals(3, first.totalPages)
        assertTrue(first.hasNext)
        assertEquals(3, last.content.size)
        assertFalse(last.hasNext)
    }

    @Test
    fun `부품명이나 부품 코드 일부로 찾는다`() = runTest {
        val byName = repository.getStocks(keyword = "브레이크", statuses = emptySet(), page = 0, size = 20)
        val byCode = repository.getStocks(keyword = " flt ", statuses = emptySet(), page = 0, size = 20)

        assertEquals(setOf("BRK-PAD-RR-001", "BRK-PAD-FR-001", "BRK-FLU-DOT4-1L"), byName.content.map { it.sku }.toSet())
        assertEquals(setOf("OIL-FLT-001", "AIR-FLT-002", "OIL-FLT-OLD-01"), byCode.content.map { it.sku }.toSet())
    }

    @Test
    fun `상태를 여러 개 고르면 그중 하나인 재고를 준다`() = runTest {
        val low = repository.getStocks(keyword = "", statuses = setOf(StockStatus.LOW), page = 0, size = 20)
        val out = repository.getStocks(keyword = "", statuses = setOf(StockStatus.OUT), page = 0, size = 20)
        val lowOrOut = repository.getStocks(
            keyword = "",
            statuses = setOf(StockStatus.LOW, StockStatus.OUT),
            page = 0,
            size = 20,
        )

        assertEquals(listOf("BAT-12V-60", "BRK-PAD-FR-001"), low.content.map { it.sku })
        assertEquals((low.content + out.content).map { it.sku }.toSet(), lowOrOut.content.map { it.sku }.toSet())
    }

    @Test
    fun `사용 중지 부품은 재고에도 사용 중지로 표시된다`() = runTest {
        val stocks = repository.getStocks(keyword = "OLD", statuses = emptySet(), page = 0, size = 20).content

        assertFalse(stocks.single().itemActive)
    }

    @Test
    fun `요약은 부족과 없음 부품 수를 센다`() = runTest {
        val summary = repository.getStockSummary()

        assertEquals(11, summary.totalSku)
        assertEquals(2, summary.lowStockCount)
        assertEquals(1, summary.outOfStockCount)
    }

    @Test
    fun `출고로 안전재고 아래가 되면 부족으로 바뀐다`() = runTest {
        repository.fieldOutbound(request(quantity = 3), idempotencyKey = "key-1")

        val low = repository.getStocks(keyword = "", statuses = setOf(StockStatus.LOW), page = 0, size = 20)
        assertTrue(low.content.any { it.sku == "BRK-PAD-RR-001" })
        assertEquals(3, repository.getStockSummary().lowStockCount)
    }

    @Test
    fun `부품 상세는 분류, 창고 재고, 최신순 이동을 준다`() = runTest {
        repository.fieldOutbound(request(quantity = 2), idempotencyKey = "key-1")

        val detail = repository.getStockItemDetail("BRK-PAD-RR-001")

        assertEquals("제동", detail.category)
        assertEquals(10, detail.warehouses.single().currentQuantity)
        assertEquals(listOf(-2, 30), detail.recentMovements.map { it.quantity })
    }

    @Test
    fun `없는 부품의 상세는 ITEM_NOT_FOUND를 던진다`() = runTest {
        try {
            repository.getStockItemDetail("NO-SUCH-SKU")
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(ErrorCode.ITEM_NOT_FOUND, e.code)
        }
    }

    @Test
    fun `사용 중지 부품은 출고하지 않고 INACTIVE_ITEM을 던진다`() = runTest {
        try {
            repository.fieldOutbound(request(quantity = 1).copy(sku = "OIL-FLT-OLD-01"), idempotencyKey = "key-1")
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(ErrorCode.INACTIVE_ITEM, e.code)
        }
        assertEquals(2, repository.getStock("OIL-FLT-OLD-01", "WH-BR-001").currentQuantity)
    }

    @Test
    fun `단건 재고도 사용 중지 부품이면 사용 중지로 표시된다`() = runTest {
        assertFalse(repository.getStock("OIL-FLT-OLD-01", "WH-BR-001").itemActive)
    }

    @Test
    fun `지점 재고 행이 없는 부품은 수량 0과 부품 안전재고로 준다`() = runTest {
        val stock = repository.getStock("BRK-DSC-FR-001", "WH-BR-001")

        assertEquals(0, stock.currentQuantity)
        assertEquals(10, stock.safetyStock)
        assertEquals("브레이크 디스크 (전륜)", stock.itemName)
    }

    @Test
    fun `창고 목록은 지점 창고와 담당 본사 창고를 준다`() = runTest {
        val warehouses = repository.getWarehouses()

        assertEquals(listOf("WH-BR-001", "WH-HQ-001"), warehouses.map { it.code })
        assertEquals("WH-HQ-001", warehouses.first().supplyWarehouseCode)
        assertEquals("서울 창고", warehouses.last().name)
    }
}
