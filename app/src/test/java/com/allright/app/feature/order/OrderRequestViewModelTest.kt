package com.allright.app.feature.order

import androidx.lifecycle.SavedStateHandle
import com.allright.app.core.model.Page
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockStatus
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.StubAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class OrderRequestViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val fakes = FakeStockAndOrders(clock = FIXED_CLOCK)

    private lateinit var viewModel: OrderRequestViewModel
    private val state get() = viewModel.uiState.value

    private fun createViewModel(
        args: Map<String, String> = emptyMap(),
        salesOrders: SalesOrderRepository = fakes.salesOrders,
        inventory: InventoryRepository = fakes.inventory,
    ) {
        viewModel = OrderRequestViewModel(
            SavedStateHandle(args),
            StubAuthRepository(),
            salesOrders,
            inventory,
            fakes.items,
            FIXED_CLOCK,
        )
    }

    private fun line(sku: String) = state.lines.single { it.sku == sku }

    private fun info(sku: String) = line(sku).info as LineInfo.Loaded

    /** 시트를 열고 부품 코드로 찾아 담는다. */
    private fun TestScope.addPart(sku: String) {
        viewModel.onAddPartClick()
        advanceUntilIdle()
        viewModel.onPartSelect(state.partSheet!!.results!!.single { it.sku == sku })
        advanceUntilIdle()
    }

    @Test
    fun `받는 지점과 출고 창고를 보여 준다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        assertEquals("서울 강남지점 (WH-BR-001)", state.branchName)
        assertEquals("서울 창고", state.shippingWarehouseName)
        assertTrue(state.lines.isEmpty())
        assertFalse(state.canSubmit)
    }

    @Test
    fun `출고에서 넘겨받은 부품을 담고 재고와 진행 중인 발주로 권장 수량을 채운다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "ENG-OIL-5W30-1L"))
        advanceUntilIdle()

        val line = line("ENG-OIL-5W30-1L")
        assertEquals("엔진오일 5W-30 1L" to "EA", line.name to line.unit)
        // 현재고 0, 안전재고 20이라 20개를 권한다.
        assertEquals(20, line.quantity)
        assertEquals(0 to 20, info("ENG-OIL-5W30-1L").currentQuantity to info("ENG-OIL-5W30-1L").safetyStock)
        assertEquals(
            listOf(OpenOrder("SO-2026-0004", SalesOrderStatus.REQUESTED, 30)),
            info("ENG-OIL-5W30-1L").openOrders,
        )
        assertTrue(state.hasOpenOrders)
    }

    @Test
    fun `새로 요청은 이전 발주의 부품과 수량을 그대로 담는다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_COPY_FROM_KEY to "SO-2026-0007"))
        advanceUntilIdle()

        assertEquals(
            listOf("ENG-OIL-5W30-1L" to 20, "BRK-DSC-FR-001" to 10),
            state.lines.map { it.sku to it.quantity },
        )
        // 재고 행이 없는 부품도 현재고 0으로 불러온다.
        assertEquals(0, info("BRK-DSC-FR-001").currentQuantity)
    }

    @Test
    fun `부품 추가 시트는 사용 중인 부품과 내 지점 현재고를 보여 주고 담은 부품은 뺀다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onAddPartClick()
        advanceUntilIdle()
        val options = state.partSheet!!.results!!
        assertEquals(11, options.size)
        assertEquals(12, options.single { it.sku == "BRK-PAD-RR-001" }.currentQuantity)
        assertEquals(0, options.single { it.sku == "BRK-DSC-FR-001" }.currentQuantity)
        assertTrue(options.none { it.sku == "OIL-FLT-OLD-01" })

        viewModel.onPartSelect(options.single { it.sku == "BAT-12V-60" })
        advanceUntilIdle()
        viewModel.onAddPartClick()
        advanceUntilIdle()

        assertTrue(state.partSheet!!.results!!.none { it.sku == "BAT-12V-60" })
    }

    @Test
    fun `시트 현재고는 같은 검색어로 지점 재고를 불러 붙인다`() = runTest {
        // 검색어 없이 부르면 첫 페이지에 이 부품들이 없는 큰 지점처럼 빈 목록을 준다.
        val inventory = KeywordOnlyStockRepository(fakes.inventory)
        createViewModel(inventory = inventory)
        advanceUntilIdle()
        viewModel.onAddPartClick()
        advanceUntilIdle()

        viewModel.onPartKeywordChange("후륜")
        advanceUntilIdle()

        assertEquals("후륜", inventory.keywords.last())
        assertEquals(12, state.partSheet!!.results!!.single { it.sku == "BRK-PAD-RR-001" }.currentQuantity)
    }

    @Test
    fun `재고 목록에 다음 페이지가 있으면 빠진 부품의 현재고는 0이 아니라 비워 둔다`() = runTest {
        // 재고가 100건을 넘는 지점처럼, 첫 페이지에 BRK-PAD-RR-001이 없고 다음 페이지가 남은 응답을 준다.
        createViewModel(inventory = PartialStockRepository(fakes.inventory, missingSku = "BRK-PAD-RR-001"))
        advanceUntilIdle()

        viewModel.onAddPartClick()
        advanceUntilIdle()

        val options = state.partSheet!!.results!!
        assertNull(options.single { it.sku == "BRK-PAD-RR-001" }.currentQuantity)
        assertEquals(8, options.single { it.sku == "BRK-PAD-FR-001" }.currentQuantity)
    }

    @Test
    fun `시트 현재고는 부품 검색과 같은 앞 50자로 재고를 찾는다`() = runTest {
        val inventory = KeywordOnlyStockRepository(fakes.inventory)
        createViewModel(inventory = inventory)
        advanceUntilIdle()
        viewModel.onAddPartClick()
        advanceUntilIdle()

        viewModel.onPartKeywordChange("가".repeat(60))
        advanceUntilIdle()

        assertEquals("가".repeat(50), inventory.keywords.last())
    }

    @Test
    fun `시트 검색어는 입력을 멈추고 300ms 뒤에 찾는다`() = runTest {
        createViewModel()
        viewModel.onAddPartClick()
        advanceUntilIdle()

        viewModel.onPartKeywordChange("브레")
        viewModel.onPartKeywordChange("브레이크")
        advanceTimeBy(299)
        assertEquals(11, state.partSheet!!.results!!.size)

        advanceUntilIdle()
        assertEquals(
            listOf("BRK-DSC-FR-001", "BRK-FLU-DOT4-1L", "BRK-PAD-FR-001", "BRK-PAD-RR-001"),
            state.partSheet!!.results!!.map { it.sku },
        )
    }

    @Test
    fun `시트에서 고르면 시트를 닫고 줄을 담는다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        addPart("BAT-12V-60")

        assertNull(state.partSheet)
        // 현재고 5, 안전재고 8이라 3개를 권하고, 입고 대기 SO-2026-0003에 10개가 있다.
        assertEquals(3, line("BAT-12V-60").quantity)
        assertEquals(
            listOf(OpenOrder("SO-2026-0003", SalesOrderStatus.APPROVED, 10)),
            info("BAT-12V-60").openOrders,
        )
    }

    @Test
    fun `수량은 1보다 작아지지 않고 바꾼 뒤에는 권장 수량으로 덮어쓰지 않는다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        addPart("OIL-FLT-001")
        // 현재고 45가 안전재고 25보다 많아 1개에서 시작한다.
        assertEquals(1, line("OIL-FLT-001").quantity)

        viewModel.onDecrease("OIL-FLT-001")
        assertEquals(1, line("OIL-FLT-001").quantity)
        viewModel.onIncrease("OIL-FLT-001")
        viewModel.onIncrease("OIL-FLT-001")

        assertEquals(3, line("OIL-FLT-001").quantity)
        assertTrue(line("OIL-FLT-001").isQuantityEdited)
    }

    @Test
    fun `직접 입력한 수량이 1부터 9999 사이가 아니면 안내하고 요청을 막는다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        addPart("OIL-FLT-001")

        viewModel.onQuantityChange("OIL-FLT-001", 10_000)
        assertEquals("최대 9,999 EA까지 요청할 수 있습니다", line("OIL-FLT-001").quantityError)
        assertFalse(state.canSubmit)

        viewModel.onQuantityChange("OIL-FLT-001", 0)
        assertEquals("1 EA 이상 입력해 주세요", line("OIL-FLT-001").quantityError)
        assertFalse(state.canSubmit)

        viewModel.onQuantityChange("OIL-FLT-001", 9_999)
        assertNull(line("OIL-FLT-001").quantityError)
        assertTrue(state.canSubmit)
    }

    @Test
    fun `재고를 불러오기 전에 입력한 수량은 권장 수량으로 덮어쓰지 않는다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "ENG-OIL-5W30-1L"))

        viewModel.onQuantityChange("ENG-OIL-5W30-1L", 50)
        advanceUntilIdle()

        assertEquals(50, line("ENG-OIL-5W30-1L").quantity)
    }

    @Test
    fun `줄을 빼면 목록에서 없어진다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "BAT-12V-60"))
        advanceUntilIdle()

        viewModel.onRemoveLine("BAT-12V-60")

        assertTrue(state.lines.isEmpty())
        assertFalse(state.canSubmit)
    }

    @Test
    fun `재고를 못 받으면 줄에 실패를 표시하고 수량은 1로 둔다`() = runTest {
        createViewModel(
            mapOf(ORDER_REQUEST_SKU_KEY to "BAT-12V-60"),
            inventory = NoStockRepository(fakes.inventory),
        )
        advanceUntilIdle()

        assertEquals(LineInfo.Error, line("BAT-12V-60").info)
        assertEquals(1, line("BAT-12V-60").quantity)
    }

    @Test
    fun `확인 창에서 요청하면 승인 대기 발주가 생기고 화면을 마친다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "BAT-12V-60"))
        advanceUntilIdle()
        viewModel.onNoteChange("  정비 예약이 몰려 있습니다  ")

        viewModel.onSubmitClick()
        assertTrue(state.isConfirmDialogOpen)
        viewModel.onConfirm()
        assertTrue(state.isSubmitting)
        advanceUntilIdle()

        assertTrue(state.isDone)
        val created = fakes.salesOrders.getOrder("SO-2026-0009")
        assertEquals(SalesOrderStatus.REQUESTED, created.status)
        assertEquals("정비 예약이 몰려 있습니다", created.note)
        // 도착 희망일은 처음에 7일 뒤, 긴급도는 일반으로 채워져 그대로 보낸다.
        assertEquals(LocalDate.of(2026, 6, 3), created.desiredDate)
        assertEquals(SalesOrderPriority.NORMAL, created.priority)
        assertEquals(listOf("BAT-12V-60" to 3), created.lines.map { it.sku to it.quantity })
    }

    @Test
    fun `도착 희망일은 오늘부터 60일 뒤까지만 고를 수 있고 고르면 달력을 닫는다`() = runTest {
        createViewModel()

        viewModel.onDesiredDateClick()
        assertTrue(state.isDateSheetOpen)
        assertEquals(LocalDate.of(2026, 5, 27) to LocalDate.of(2026, 7, 26), state.minDesiredDate to state.maxDesiredDate)

        viewModel.onDesiredDateSelect(LocalDate.of(2026, 7, 27))
        assertEquals(LocalDate.of(2026, 6, 3), state.desiredDate)
        assertTrue(state.isDateSheetOpen)

        viewModel.onDesiredDateSelect(LocalDate.of(2026, 7, 26))
        assertEquals(LocalDate.of(2026, 7, 26), state.desiredDate)
        assertFalse(state.isDateSheetOpen)
    }

    @Test
    fun `고른 도착 희망일과 긴급도로 요청한다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "BAT-12V-60"))
        advanceUntilIdle()
        viewModel.onDesiredDateSelect(LocalDate.of(2026, 5, 29))
        viewModel.onPriorityChange(SalesOrderPriority.URGENT)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        val created = fakes.salesOrders.getOrder("SO-2026-0009")
        assertEquals(LocalDate.of(2026, 5, 29), created.desiredDate)
        assertEquals(SalesOrderPriority.URGENT, created.priority)
    }

    @Test
    fun `재고를 불러오기 전에 요청하면 보낸 수량을 권장 수량으로 바꾸지 않는다`() = runTest {
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "ENG-OIL-5W30-1L"))
        runCurrent()
        assertTrue(line("ENG-OIL-5W30-1L").info is LineInfo.Loading)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        val created = fakes.salesOrders.getOrder("SO-2026-0009")
        assertEquals(listOf(1), created.lines.map { it.quantity })
        assertEquals(1, line("ENG-OIL-5W30-1L").quantity)
    }

    @Test
    fun `요청에 실패하면 안내하고 같은 내용은 같은 키로 다시 보낸다`() = runTest {
        val failing = FailingCreateRepository(fakes.salesOrders)
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "BAT-12V-60"), salesOrders = failing)
        advanceUntilIdle()

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        assertEquals("발주를 요청하지 못했습니다. 다시 시도해 주세요", state.message)
        assertFalse(state.isDone)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        viewModel.onIncrease("BAT-12V-60")
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        // 첫 두 번은 같은 내용이라 같은 키, 수량을 바꾼 세 번째는 새 키다.
        assertEquals(failing.keys[0], failing.keys[1])
        assertTrue(failing.keys[2] != failing.keys[1])
    }

    @Test
    fun `서버가 부품이나 재고 서버에 닿지 못하면 입력을 두고 잠시 뒤 다시 요청하도록 안내한다`() = runTest {
        val failing = FailingCreateRepository(fakes.salesOrders, code = ErrorCode.UPSTREAM_UNAVAILABLE)
        createViewModel(mapOf(ORDER_REQUEST_SKU_KEY to "BAT-12V-60"), salesOrders = failing)
        advanceUntilIdle()
        viewModel.onNoteChange("급하게 필요합니다")

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals("요청을 처리하지 못했습니다. 잠시 뒤 다시 시도해 주세요", state.message)
        assertFalse(state.isDone)
        assertFalse(state.isSubmitting)
        assertEquals(listOf("BAT-12V-60"), state.lines.map { it.sku })
        assertEquals("급하게 필요합니다", state.note)
    }

    @Test
    fun `입력한 것이 있으면 나가기 전에 확인 창을 연다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.onLeaveRequest())

        viewModel.onNoteChange("메모")

        assertFalse(viewModel.onLeaveRequest())
        assertTrue(state.isLeaveDialogOpen)
        viewModel.onLeaveDismiss()
        assertFalse(state.isLeaveDialogOpen)
    }

    @Test
    fun `비고는 200자까지만 받는다`() = runTest {
        createViewModel()

        viewModel.onNoteChange("가".repeat(201))

        assertEquals(200, state.note.length)
    }

    /** 요청을 모두 [code] 오류(기본은 "일시적 오류")로 실패시키고, 보낸 키를 기록한다. */
    private class FailingCreateRepository(
        private val fake: SalesOrderRepository,
        private val code: String = "SERVICE_UNAVAILABLE",
    ) : SalesOrderRepository by fake {
        val keys = mutableListOf<String>()

        override suspend fun createOrder(request: SalesOrderCreateRequest, idempotencyKey: String): SalesOrder {
            keys += idempotencyKey
            throw ApiException(503, code, "일시적인 오류")
        }
    }

    /** 재고 목록 검색어를 기록하고, 검색어가 없으면 빈 목록을 준다. */
    private class KeywordOnlyStockRepository(
        private val fake: InventoryRepository,
    ) : InventoryRepository by fake {
        val keywords = mutableListOf<String>()

        override suspend fun getStocks(keyword: String, statuses: Set<StockStatus>, page: Int, size: Int): Page<Stock> {
            keywords += keyword
            val result = fake.getStocks(keyword, statuses, page, size)
            return if (keyword.isBlank()) result.copy(content = emptyList()) else result
        }
    }

    /** 재고 목록 첫 페이지에서 [missingSku]를 빼고, 다음 페이지가 남은 것처럼 답한다. */
    private class PartialStockRepository(
        private val fake: InventoryRepository,
        private val missingSku: String,
    ) : InventoryRepository by fake {
        override suspend fun getStocks(keyword: String, statuses: Set<StockStatus>, page: Int, size: Int): Page<Stock> {
            val result = fake.getStocks(keyword, statuses, page, size)
            return result.copy(content = result.content.filterNot { it.sku == missingSku }, totalPages = page + 2)
        }
    }

    private class NoStockRepository(
        private val fake: InventoryRepository,
    ) : InventoryRepository by fake {
        override suspend fun getStock(sku: String, warehouseCode: String): Stock =
            throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류")
    }

    private companion object {
        /** 2026-05-27 12:20 (서울) */
        val FIXED_CLOCK: Clock = Clock.fixed(Instant.parse("2026-05-27T03:20:00Z"), ZoneId.of("Asia/Seoul"))
    }
}
