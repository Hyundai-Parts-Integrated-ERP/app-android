package com.allright.app.data.salesorder

import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveLine
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateLine
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.TenancyType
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
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class FakeSalesOrderRepositoryTest {

    private val fakes = FakeStockAndOrders(clock = FIXED_CLOCK)
    private val repository = fakes.salesOrders
    private val inventory = fakes.inventory

    /** SO-2026-0003: 배터리(1번 줄) 10 EA, 브레이크 패드 전륜(2번 줄) 8 SET */
    private fun request(
        battery: Int = 10,
        brakePad: Int = 8,
        reason: DiscrepancyReason? = null,
        memo: String? = null,
    ) = ReceiveRequest(
        receivedDate = LocalDate.of(2026, 12, 6),
        discrepancyReason = reason,
        memo = memo,
        lines = listOf(ReceiveLine(1, battery), ReceiveLine(2, brakePad)),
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
        assertEquals(listOf("SO-2026-0003"), repository.getArrivalWaitingOrders("BRK-PAD-FR-001").map { it.soNumber })
        // 입고 완료(SO-0001)와 요청(SO-0004) 발주의 부품은 나오지 않는다.
        assertTrue(repository.getArrivalWaitingOrders("OIL-FLT-001").isEmpty())
        assertTrue(repository.getArrivalWaitingOrders("ENG-OIL-5W30-1L").isEmpty())
    }

    @Test
    fun `도착을 확정하면 입고 완료가 되고 줄별 도착 수량과 입고일이 남는다`() = runTest {
        val result = repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertEquals(SalesOrderStatus.RECEIVED, result.status)
        assertEquals(listOf(10, 8), result.lines.map { it.receivedQuantity })
        assertEquals(LocalDate.of(2026, 12, 6), result.receivedAt)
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
    fun `같은 키로 다른 내용을 보내면 IDEMPOTENCY_KEY_REUSED를 던진다`() = runTest {
        repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertError(ErrorCode.IDEMPOTENCY_KEY_REUSED) {
            repository.receive("SO-2026-0003", request(brakePad = 6, reason = DiscrepancyReason.DAMAGED), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `이미 입고된 발주를 다른 키로 보내면 INVALID_STATUS_TRANSITION을 던진다`() = runTest {
        repository.receive("SO-2026-0003", request(), idempotencyKey = "key-1")

        assertError(ErrorCode.INVALID_STATUS_TRANSITION) {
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
        note: String? = "정비 예약이 몰려 있습니다",
        desiredDate: LocalDate = LocalDate.of(2026, 6, 3),
    ) = SalesOrderCreateRequest(
        note = note,
        desiredDate = desiredDate,
        priority = SalesOrderPriority.URGENT,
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
            all.content.map { it.soNumber },
        )
        assertEquals(listOf("SO-2026-0004", "SO-2026-0003", "SO-2026-0002"), active.content.map { it.soNumber })
    }

    @Test
    fun `검색어는 발주 번호와 부품명에서 찾는다`() = runTest {
        val byItemName = repository.getOrders(keyword = "브레이크", statuses = allStatuses, page = 0, size = 20)
        val bySoNumber = repository.getOrders(keyword = "0004", statuses = allStatuses, page = 0, size = 20)

        assertEquals(listOf("SO-2026-0003", "SO-2026-0007", "SO-2026-0002"), byItemName.content.map { it.soNumber })
        assertEquals(listOf("SO-2026-0004"), bySoNumber.content.map { it.soNumber })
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

        assertEquals(listOf("SO-2026-0004"), result.content.map { it.soNumber })
    }

    @Test
    fun `목록은 페이지로 나눠 준다`() = runTest {
        val second = repository.getOrders(keyword = "", statuses = allStatuses, page = 1, size = 4)

        assertEquals(listOf("SO-2026-0002", "SO-2026-0001"), second.content.map { it.soNumber })
        assertEquals(6L, second.totalElements)
        assertFalse(second.hasNext)
    }

    @Test
    fun `목록 한 줄에 긴급도와 도착 희망일과 줄 수를 담고 희망일이 지난 입고 대기는 지연이다`() = runTest {
        val summaries = repository.getOrders(keyword = "", statuses = allStatuses, page = 0, size = 20).content
        val waiting = summaries.single { it.soNumber == "SO-2026-0003" }
        val requested = summaries.single { it.soNumber == "SO-2026-0004" }

        assertEquals(SalesOrderPriority.NORMAL, waiting.priority)
        assertEquals(LocalDate.of(2026, 5, 26), waiting.desiredDate)
        assertTrue(waiting.delayed)
        assertEquals(2 to 18, waiting.lineCount to waiting.totalQuantity)
        assertEquals("BR002", waiting.requestedBy)
        assertEquals(SalesOrderPriority.URGENT, requested.priority)
        assertFalse(requested.delayed)
    }

    @Test
    fun `도착 희망일이 오늘보다 앞이거나 60일 뒤보다 늦으면 요청을 막는다`() = runTest {
        val tooEarly = runCatching {
            repository.createOrder(createRequest(desiredDate = LocalDate.of(2026, 5, 26)), idempotencyKey = "key-1")
        }.exceptionOrNull() as ApiException
        val tooLate = runCatching {
            repository.createOrder(createRequest(desiredDate = LocalDate.of(2026, 7, 27)), idempotencyKey = "key-2")
        }.exceptionOrNull() as ApiException
        val lastDay = repository.createOrder(createRequest(desiredDate = LocalDate.of(2026, 7, 26)), idempotencyKey = "key-3")

        assertEquals(ErrorCode.VALIDATION_ERROR, tooEarly.code)
        assertEquals(ErrorCode.VALIDATION_ERROR, tooLate.code)
        assertEquals(LocalDate.of(2026, 7, 26), lastDay.desiredDate)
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

        assertEquals("SO-2026-0009", created.soNumber)
        assertEquals(SalesOrderStatus.REQUESTED, created.status)
        assertEquals("BR002", created.requestedBy)
        assertEquals(LocalDate.of(2026, 5, 27), created.requestedAt)
        assertEquals(LocalDate.of(2026, 6, 3), created.desiredDate)
        assertEquals(SalesOrderPriority.URGENT, created.priority)
        assertEquals("WH-HQ-001" to "WH-BR-001", created.fromWarehouseCode to created.toWarehouseCode)
        assertEquals(
            listOf(Triple(1, "엔진오일 5W-30 1L", 8_500L), Triple(2, "배터리 12V 60Ah", 95_000L)),
            created.lines.map { Triple(it.lineNo, it.name, it.unitPrice) },
        )
        assertEquals(455_000L, created.totalAmount)
        val first = repository.getOrders(keyword = "", statuses = allStatuses, page = 0, size = 20).content.first()
        assertEquals("SO-2026-0009", first.soNumber)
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
    fun `같은 키로 다른 발주를 요청하면 IDEMPOTENCY_KEY_REUSED를 던진다`() = runTest {
        repository.createOrder(createRequest(), idempotencyKey = "key-1")

        assertError(ErrorCode.IDEMPOTENCY_KEY_REUSED) {
            repository.createOrder(createRequest(listOf("BAT-12V-60" to 1)), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `줄이 없거나 수량이 0이거나 같은 부품이 두 줄이거나 비고가 길면 VALIDATION_ERROR를 던진다`() = runTest {
        assertError(ErrorCode.VALIDATION_ERROR) {
            repository.createOrder(createRequest(emptyList()), idempotencyKey = "key-1")
        }
        assertError(ErrorCode.VALIDATION_ERROR) {
            repository.createOrder(createRequest(listOf("BAT-12V-60" to 0)), idempotencyKey = "key-2")
        }
        assertError(ErrorCode.VALIDATION_ERROR) {
            repository.createOrder(createRequest(listOf("BAT-12V-60" to 1, "BAT-12V-60" to 2)), idempotencyKey = "key-3")
        }
        assertError(ErrorCode.VALIDATION_ERROR) {
            repository.createOrder(createRequest(note = "가".repeat(201)), idempotencyKey = "key-4")
        }
    }

    @Test
    fun `없는 부품이 있으면 ITEM_NOT_FOUND를 던진다`() = runTest {
        assertError(ErrorCode.ITEM_NOT_FOUND) {
            repository.createOrder(createRequest(listOf("NO-SUCH-SKU" to 1)), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `지점 소속이 아니면 요청할 수 없다`() = runTest {
        val hq = FakeStockAndOrders(
            auth = StubAuthRepository(branchUser("HQ001", "김영희", UserRole.HQ_MANAGER).copy(tenancyType = TenancyType.HQ)),
        ).salesOrders

        assertError(ErrorCode.FORBIDDEN) {
            hq.createOrder(createRequest(), idempotencyKey = "key-1")
        }
    }

    @Test
    fun `본인 요청은 취소된다`() = runTest {
        val created = repository.createOrder(createRequest(), idempotencyKey = "key-1")

        val canceled = repository.cancelOrder(created.soNumber, idempotencyKey = "key-2")

        assertEquals(SalesOrderStatus.CANCELED, canceled.status)
        assertEquals(3, repository.getOrderCounts().closedCount)
    }

    @Test
    fun `직원이 다른 사람 요청을 취소하면 FORBIDDEN을 던진다`() = runTest {
        assertError(ErrorCode.FORBIDDEN) {
            repository.cancelOrder("SO-2026-0004", idempotencyKey = "key-1")
        }
    }

    @Test
    fun `지점장은 지점의 다른 사람 요청도 취소한다`() = runTest {
        val manager = FakeStockAndOrders(
            auth = StubAuthRepository(branchUser("BR001", "이상철", UserRole.BRANCH_MANAGER)),
        ).salesOrders

        val canceled = manager.cancelOrder("SO-2026-0004", idempotencyKey = "key-1")

        assertEquals(SalesOrderStatus.CANCELED, canceled.status)
    }

    @Test
    fun `승인된 발주를 취소하면 INVALID_STATUS_TRANSITION을 던진다`() = runTest {
        assertError(ErrorCode.INVALID_STATUS_TRANSITION) {
            repository.cancelOrder("SO-2026-0003", idempotencyKey = "key-1")
        }
    }

    @Test
    fun `로그인하지 않은 채 요청하거나 취소하면 UNAUTHENTICATED를 던진다`() = runTest {
        val signedOut = FakeStockAndOrders(auth = StubAuthRepository(user = null), clock = FIXED_CLOCK).salesOrders

        assertError(ErrorCode.UNAUTHENTICATED) { signedOut.createOrder(createRequest(), idempotencyKey = "key-1") }
        assertError(ErrorCode.UNAUTHENTICATED) { signedOut.cancelOrder("SO-2026-0004", idempotencyKey = "key-1") }
    }

    private companion object {
        /** 2026-05-27 12:20 (서울) */
        val FIXED_CLOCK: Clock = Clock.fixed(Instant.parse("2026-05-27T03:20:00Z"), ZoneId.of("Asia/Seoul"))
    }
}
