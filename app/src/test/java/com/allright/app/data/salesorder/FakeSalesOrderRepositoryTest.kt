package com.allright.app.data.salesorder

import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveLine
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateLine
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.UserRole
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.StubAuthRepository
import com.allright.app.testing.branchUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class FakeSalesOrderRepositoryTest {

    private val fakes = FakeStockAndOrders(clock = FIXED_CLOCK)
    private val repository = fakes.salesOrders
    private val inventory = fakes.inventory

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
    fun `도착을 확정하면 지점 재고가 늘고 최근 활동에 입고가 쌓인다`() = runTest {
        repository.receive("SO-2026-0003", request(brakePad = 6, reason = DiscrepancyReason.DAMAGED), idempotencyKey = "key-1")

        assertEquals(15, inventory.getStock("BAT-12V-60", "WH-BR-001").currentQuantity)
        assertEquals(14, inventory.getStock("BRK-PAD-FR-001", "WH-BR-001").currentQuantity)
        val latest = inventory.getMobileSummary().recentMovements.take(2)
        assertEquals(listOf("BAT-12V-60" to 10, "BRK-PAD-FR-001" to 6), latest.map { it.sku to it.quantity })
    }

    @Test
    fun `도착을 확정하면 홈의 도착 대기 건수가 준다`() = runTest {
        assertEquals(2, inventory.getMobileSummary().awaitingReceiptCount)

        repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertEquals(1, inventory.getMobileSummary().awaitingReceiptCount)
    }

    @Test
    fun `같은 키로 다시 보내면 처음 결과를 돌려주고 재고는 한 번만 는다`() = runTest {
        val first = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")
        val second = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertEquals(first, second)
        assertEquals(15, inventory.getStock("BAT-12V-60", "WH-BR-001").currentQuantity)
    }

    @Test
    fun `이미 입고된 발주를 다른 키로 보내면 INVALID_STATE_TRANSITION을 던진다`() = runTest {
        repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertError(ErrorCode.INVALID_STATE_TRANSITION) {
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
    fun `승인 수량보다 많으면 QUANTITY_EXCEEDS_APPROVED를 던진다`() = runTest {
        assertError(ErrorCode.QUANTITY_EXCEEDS_APPROVED) {
            repository.receive("SO-2026-0003", request(brakePad = 9), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `없는 발주면 SALES_ORDER_NOT_FOUND를 던진다`() = runTest {
        assertError(ErrorCode.SALES_ORDER_NOT_FOUND) {
            repository.getOrder("SO-2026-9999")
        }
    }

    // 발주 목록·건수·요청·취소

    private val allStatuses = SalesOrderStatus.entries.toSet()

    private fun createRequest(
        lines: List<Pair<String, Int>> = listOf("ENG-OIL-5W30-1L" to 20, "BAT-12V-60" to 3),
        warehouseCode: String = "WH-BR-001",
    ) = SalesOrderCreateRequest(
        receivingWarehouseCode = warehouseCode,
        desiredDate = LocalDate.of(2026, 5, 30),
        priority = SalesOrderPriority.NORMAL,
        memo = "정비 예약이 몰려 있습니다",
        lines = lines.map { (sku, quantity) -> SalesOrderCreateLine(sku, quantity) },
    )

    @Test
    fun `목록은 요청일 최신순이고 고른 상태만 준다`() = runTest {
        val all = repository.getOrders(keyword = "", statuses = allStatuses, page = 0, size = 20)
        val active = repository.getOrders(
            keyword = "",
            statuses = setOf(SalesOrderStatus.REQUESTED, SalesOrderStatus.APPROVED),
            page = 0,
            size = 20,
        )

        assertEquals(
            listOf("SO-2026-0004", "SO-2026-0003", "SO-2026-0008", "SO-2026-0007", "SO-2026-0002", "SO-2026-0001"),
            all.content.map { it.soNo },
        )
        assertEquals(listOf("SO-2026-0004", "SO-2026-0003", "SO-2026-0002"), active.content.map { it.soNo })
    }

    @Test
    fun `검색어는 발주 번호와 부품명에서 찾는다`() = runTest {
        val byItemName = repository.getOrders(keyword = "브레이크", statuses = allStatuses, page = 0, size = 20)
        val bySoNo = repository.getOrders(keyword = "0004", statuses = allStatuses, page = 0, size = 20)

        assertEquals(listOf("SO-2026-0003", "SO-2026-0007", "SO-2026-0002"), byItemName.content.map { it.soNo })
        assertEquals(listOf("SO-2026-0004"), bySoNo.content.map { it.soNo })
    }

    @Test
    fun `부품 코드를 주면 그 부품이 든 발주만 준다`() = runTest {
        val result = repository.getOrders(
            keyword = "",
            statuses = setOf(SalesOrderStatus.REQUESTED, SalesOrderStatus.APPROVED),
            sku = "ENG-OIL-5W30-1L",
            page = 0,
            size = 20,
        )

        assertEquals(listOf("SO-2026-0004"), result.content.map { it.soNo })
    }

    @Test
    fun `목록은 페이지로 나눠 준다`() = runTest {
        val second = repository.getOrders(keyword = "", statuses = allStatuses, page = 1, size = 4)

        assertEquals(listOf("SO-2026-0002", "SO-2026-0001"), second.content.map { it.soNo })
        assertEquals(6L, second.totalElements)
        assertFalse(second.hasNext)
    }

    @Test
    fun `목록 한 줄에 대표 부품과 상태가 바뀐 날을 담는다`() = runTest {
        val summary = repository.getOrders(keyword = "0003", statuses = allStatuses, page = 0, size = 20).content.single()

        assertEquals("배터리 12V 60Ah", summary.representativeItemName)
        assertEquals(2, summary.lineCount)
        assertEquals("정민수", summary.requestedByName)
        assertEquals(LocalDate.of(2026, 5, 23), summary.statusChangedAt?.toLocalDate())
    }

    @Test
    fun `상태별 발주 수를 준다`() = runTest {
        assertEquals(
            SalesOrderCounts(totalCount = 6, activeCount = 3, receivedCount = 1, closedCount = 2),
            repository.getOrderCounts(),
        )
    }

    @Test
    fun `발주를 요청하면 승인 대기로 맨 앞에 생기고 변경을 알린다`() = runTest {
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.orderChanges.toList(changes) }

        val created = repository.createOrder(createRequest(), idempotencyKey = "key-1")

        assertEquals("SO-2026-0009", created.soNo)
        assertEquals(SalesOrderStatus.REQUESTED, created.status)
        assertEquals("BR002" to "정민수", created.requestedBy to created.requestedByName)
        assertEquals(OffsetDateTime.now(FIXED_CLOCK), created.requestedAt)
        assertEquals(listOf("엔진오일 5W-30 1L" to "EA", "배터리 12V 60Ah" to "EA"), created.lines.map { it.itemName to it.unit })
        assertEquals(null, created.shippingWarehouseCode)
        val first = repository.getOrders(keyword = "", statuses = allStatuses, page = 0, size = 20).content.first()
        assertEquals("SO-2026-0009", first.soNo)
        assertEquals(4, repository.getOrderCounts().activeCount)
        assertEquals(1, changes.size)
    }

    @Test
    fun `같은 키로 다시 요청하면 처음 발주를 돌려주고 하나만 생긴다`() = runTest {
        val first = repository.createOrder(createRequest(), idempotencyKey = "key-1")
        val second = repository.createOrder(createRequest(), idempotencyKey = "key-1")

        assertEquals(first, second)
        assertEquals(7, repository.getOrderCounts().totalCount)
    }

    @Test
    fun `같은 부품이 두 줄이면 DUPLICATE_LINE_ITEM을 던진다`() = runTest {
        assertError(ErrorCode.DUPLICATE_LINE_ITEM) {
            repository.createOrder(createRequest(listOf("BAT-12V-60" to 1, "BAT-12V-60" to 2)), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `사용 중지 부품이 있으면 INACTIVE_ITEM을 던진다`() = runTest {
        assertError(ErrorCode.INACTIVE_ITEM) {
            repository.createOrder(createRequest(listOf("OIL-FLT-OLD-01" to 1)), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `부품이 없거나 수량이 0이면 VALIDATION_ERROR를 던진다`() = runTest {
        assertError(ErrorCode.VALIDATION_ERROR) {
            repository.createOrder(createRequest(emptyList()), idempotencyKey = "key-1")
        }
        assertError(ErrorCode.VALIDATION_ERROR) {
            repository.createOrder(createRequest(listOf("BAT-12V-60" to 0)), idempotencyKey = "key-2")
        }
    }

    @Test
    fun `내 지점이 아닌 창고로 요청하면 WAREHOUSE_NOT_FOUND를 던진다`() = runTest {
        assertError(ErrorCode.WAREHOUSE_NOT_FOUND) {
            repository.createOrder(createRequest(warehouseCode = "WH-BR-002"), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `본인 요청은 취소되고 취소한 사람이 남는다`() = runTest {
        val created = repository.createOrder(createRequest(), idempotencyKey = "key-1")

        val canceled = repository.cancelOrder(created.soNo, created.version, idempotencyKey = "key-2")

        assertEquals(SalesOrderStatus.CANCELED, canceled.status)
        assertEquals("정민수", canceled.canceledByName)
        assertEquals(3, repository.getOrderCounts().closedCount)
    }

    @Test
    fun `직원이 다른 사람 요청을 취소하면 FORBIDDEN을 던진다`() = runTest {
        assertError(ErrorCode.FORBIDDEN) {
            repository.cancelOrder("SO-2026-0004", version = 1, idempotencyKey = "key-1")
        }
    }

    @Test
    fun `지점장은 지점의 다른 사람 요청도 취소한다`() = runTest {
        val manager = FakeStockAndOrders(
            auth = StubAuthRepository(branchUser("BR001", "이상철", UserRole.BRANCH_MANAGER)),
        ).salesOrders

        val canceled = manager.cancelOrder("SO-2026-0004", version = 1, idempotencyKey = "key-1")

        assertEquals(SalesOrderStatus.CANCELED, canceled.status)
        assertEquals("이상철", canceled.canceledByName)
    }

    @Test
    fun `승인된 발주를 취소하면 INVALID_STATE_TRANSITION을 던진다`() = runTest {
        assertError(ErrorCode.INVALID_STATE_TRANSITION) {
            repository.cancelOrder("SO-2026-0003", version = 2, idempotencyKey = "key-1")
        }
    }

    @Test
    fun `버전이 다르면 CONCURRENT_MODIFICATION을 던진다`() = runTest {
        val created = repository.createOrder(createRequest(), idempotencyKey = "key-1")

        assertError(ErrorCode.CONCURRENT_MODIFICATION) {
            repository.cancelOrder(created.soNo, version = created.version + 1, idempotencyKey = "key-2")
        }
    }

    @Test
    fun `도착을 확정하면 입고한 사람이 남는다`() = runTest {
        val result = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertEquals("정민수", result.receivedByName)
    }

    private companion object {
        /** 2026-05-27 12:20 (서울) */
        val FIXED_CLOCK: Clock = Clock.fixed(Instant.parse("2026-05-27T03:20:00Z"), ZoneId.of("Asia/Seoul"))
    }
}
