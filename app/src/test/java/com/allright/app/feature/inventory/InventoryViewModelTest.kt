package com.allright.app.feature.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.Page
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockItemDetail
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.StockSummary
import com.allright.app.core.model.UsageReason
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.FakeInventoryRepository
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.user.FakeAuthRepository
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val fakes = FakeStockAndOrders()
    private val repository = CountingRepository(fakes.inventory)
    private val authRepository = FakeAuthRepository()

    /** 2026-12-07 10:00 (서울) */
    private val clock = Clock.fixed(Instant.parse("2026-12-07T01:00:00Z"), ZoneId.of("Asia/Seoul"))

    private lateinit var viewModel: InventoryViewModel
    private val state get() = viewModel.uiState.value
    private val stocks get() = (state.list as StockListState.Success).stocks

    private suspend fun createViewModel() {
        authRepository.login("BR002", "Allright1")
        viewModel = InventoryViewModel(authRepository, repository, clock)
    }

    @Test
    fun `들어오면 요약과 첫 페이지를 한 번씩 불러온다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        assertEquals("서울 강남지점 · WH-BR-001", state.branchTitle)
        assertEquals(1, repository.summaryCalls)
        assertEquals(1, repository.stockCalls.size)
        assertEquals(11, stocks.size)
        assertEquals(
            listOf("전체 11", "부족 2", "없음 1", "정상 8"),
            StockFilter.entries.map { state.summary.tabLabel(it) },
        )
    }

    @Test
    fun `검색어는 입력을 멈추고 300ms 뒤에 한 번만 조회한다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onKeywordChange("브")
        viewModel.onKeywordChange("브레")
        viewModel.onKeywordChange("브레이크")
        advanceTimeBy(299)
        assertEquals(1, repository.stockCalls.size)

        advanceUntilIdle()
        assertEquals(2, repository.stockCalls.size)
        assertEquals("브레이크", repository.stockCalls.last().keyword)
        assertEquals(3, stocks.size)
    }

    @Test
    fun `정상 탭은 정상 상태만 조회한다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onFilterSelect(StockFilter.NORMAL)
        advanceUntilIdle()

        assertEquals(setOf(StockStatus.NORMAL), repository.stockCalls.last().statuses)
        assertEquals(8, stocks.size)
    }

    @Test
    fun `탭을 연달아 바꾸면 마지막 탭의 결과만 남는다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onFilterSelect(StockFilter.LOW)
        viewModel.onFilterSelect(StockFilter.OUT)
        advanceUntilIdle()

        assertEquals(StockFilter.OUT, state.filter)
        assertEquals(listOf("ENG-OIL-5W30-1L"), stocks.map { it.sku })
    }

    @Test
    fun `0건이면 필터 초기화로 처음 목록으로 돌아간다`() = runTest {
        createViewModel()
        viewModel.onFilterSelect(StockFilter.OUT)
        viewModel.onKeywordChange("브레이크")
        advanceUntilIdle()
        assertTrue(stocks.isEmpty())
        assertTrue(state.isFiltered)

        viewModel.onFilterClear()
        advanceUntilIdle()

        assertFalse(state.isFiltered)
        assertEquals(11, stocks.size)
    }

    @Test
    fun `요약을 못 받아도 목록은 보여 주고 탭 건수는 비워 둔다`() = runTest {
        repository.failSummary = true
        createViewModel()
        advanceUntilIdle()

        assertEquals("부족 -", state.summary.tabLabel(StockFilter.LOW))
        assertEquals(11, stocks.size)
    }

    @Test
    fun `목록을 못 받으면 다시 시도로 요약과 목록을 다시 부른다`() = runTest {
        repository.failSummary = true
        repository.failStocks = true
        createViewModel()
        advanceUntilIdle()
        assertEquals(StockListState.Error, state.list)

        repository.failSummary = false
        repository.failStocks = false
        viewModel.onRetry()
        advanceUntilIdle()

        assertEquals(11, stocks.size)
        assertEquals("부족 2", state.summary.tabLabel(StockFilter.LOW))
    }

    @Test
    fun `끝까지 내리면 다음 페이지를 이어 붙인다`() = runTest {
        repository.pageSize = 4
        createViewModel()
        advanceUntilIdle()

        viewModel.onLoadMore()
        advanceUntilIdle()
        viewModel.onLoadMore()
        advanceUntilIdle()

        assertEquals(11, stocks.size)
        assertFalse((state.list as StockListState.Success).hasNext)
        assertEquals(listOf(0, 1, 2), repository.stockCalls.map { it.page })
    }

    @Test
    fun `다음 페이지를 못 받으면 목록은 두고 다시 시도로만 부른다`() = runTest {
        repository.pageSize = 4
        createViewModel()
        advanceUntilIdle()

        repository.failStocks = true
        viewModel.onLoadMore()
        advanceUntilIdle()
        viewModel.onLoadMore()
        advanceUntilIdle()
        assertTrue((state.list as StockListState.Success).isLoadMoreFailed)
        assertEquals(4, stocks.size)
        assertEquals(2, repository.stockCalls.size)

        repository.failStocks = false
        viewModel.onLoadMoreRetry()
        advanceUntilIdle()
        assertEquals(8, stocks.size)
    }

    @Test
    fun `당겨서 새로고침하면 목록을 둔 채로 다시 부른다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onRefresh()
        assertTrue(state.isRefreshing)
        assertTrue(state.list is StockListState.Success)

        advanceUntilIdle()
        assertFalse(state.isRefreshing)
        assertEquals(2, repository.summaryCalls)
        assertEquals(2, repository.stockCalls.size)
    }

    @Test
    fun `출고로 재고가 바뀌면 요약과 목록을 다시 부른다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        fakes.inventory.fieldOutbound(
            FieldOutboundRequest("BRK-PAD-RR-001", "WH-BR-001", 3, UsageReason.REPAIR, null, null),
            idempotencyKey = "key-1",
        )
        advanceUntilIdle()

        assertEquals(2, repository.summaryCalls)
        assertEquals("부족 3", state.summary.tabLabel(StockFilter.LOW))
        assertEquals(9, stocks.first { it.sku == "BRK-PAD-RR-001" }.currentQuantity)
    }

    @Test
    fun `카드를 누르면 상세를 불러오고 이동 단위는 부품 단위로 채운다`() = runTest {
        repository.dropMovementUnit = true
        createViewModel()
        advanceUntilIdle()

        viewModel.onStockClick(stocks.first { it.sku == "BRK-PAD-RR-001" })
        assertEquals("브레이크 패드 (후륜)", (state.detail as StockDetailState.Loading).itemName)
        advanceUntilIdle()

        val detail = (state.detail as StockDetailState.Success).detail
        assertEquals("BRK-PAD-RR-001 · 제동", detail.description)
        assertEquals("서울 강남지점", detail.warehouse?.warehouseName)
        assertEquals("입고", detail.movements.single().typeLabel)
        assertEquals("+30 SET", detail.movements.single().quantityText)
    }

    @Test
    fun `다른 화면이 넘긴 부품 코드로 상세를 연다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onStockRequest("BRK-PAD-RR-001")
        // 이름을 모르니 불러오는 동안은 부품 코드를 제목으로 쓴다.
        assertEquals("BRK-PAD-RR-001", (state.detail as StockDetailState.Loading).itemName)
        advanceUntilIdle()

        assertEquals("브레이크 패드 (후륜)", (state.detail as StockDetailState.Success).detail.itemName)
    }

    @Test
    fun `상세를 불러오는 중에 시트를 닫으면 다시 열리지 않는다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onStockClick(stocks.first())
        viewModel.onDetailDismiss()
        advanceUntilIdle()

        assertNull(state.detail)
    }

    @Test
    fun `상세를 못 받으면 시트 안에서 다시 시도한다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        repository.failDetail = true

        viewModel.onStockClick(stocks.first())
        advanceUntilIdle()
        assertTrue(state.detail is StockDetailState.Error)

        repository.failDetail = false
        viewModel.onDetailRetry()
        advanceUntilIdle()
        assertTrue(state.detail is StockDetailState.Success)
    }

    @Test
    fun `새로고침 중에는 다음 페이지 다시 시도를 막는다`() = runTest {
        repository.pageSize = 4
        createViewModel()
        advanceUntilIdle()
        viewModel.onLoadMore()
        advanceUntilIdle()
        repository.failStocks = true
        viewModel.onLoadMore()
        advanceUntilIdle()
        repository.failStocks = false

        viewModel.onRefresh()
        viewModel.onLoadMoreRetry()
        advanceUntilIdle()

        assertEquals(listOf(0, 1, 2, 0), repository.stockCalls.map { it.page })
        assertEquals(4, stocks.size)
    }

    @Test
    fun `검색어 입력을 기다리는 중에는 다음 페이지를 부르지 않는다`() = runTest {
        repository.pageSize = 4
        createViewModel()
        advanceUntilIdle()

        viewModel.onKeywordChange("브레이크")
        viewModel.onLoadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 0), repository.stockCalls.map { it.page })
        assertEquals(3, stocks.size)
    }

    private data class StockCall(val keyword: String, val statuses: Set<StockStatus>, val page: Int)

    /** 부른 횟수와 조건을 기록하고, 정한 조회를 실패시킨다. 나머지는 목업 그대로다. */
    private class CountingRepository(
        private val fake: FakeInventoryRepository,
    ) : InventoryRepository by fake {
        val stockCalls = mutableListOf<StockCall>()
        var summaryCalls = 0
        var failStocks = false
        var failSummary = false
        var failDetail = false

        /** 페이지 나누기를 시험하려고 화면이 정한 크기 대신 쓴다. */
        var pageSize: Int? = null

        /** 서버처럼 이동 기록에 단위를 빼고 준다. */
        var dropMovementUnit = false

        override suspend fun getStocks(
            keyword: String,
            statuses: Set<StockStatus>,
            page: Int,
            size: Int,
        ): Page<Stock> {
            stockCalls += StockCall(keyword, statuses, page)
            if (failStocks) throw unavailable()
            return fake.getStocks(keyword, statuses, page, pageSize ?: size)
        }

        override suspend fun getStockSummary(): StockSummary {
            summaryCalls++
            if (failSummary) throw unavailable()
            return fake.getStockSummary()
        }

        override suspend fun getStockItemDetail(sku: String): StockItemDetail {
            if (failDetail) throw unavailable()
            val detail = fake.getStockItemDetail(sku)
            if (!dropMovementUnit) return detail
            return detail.copy(recentMovements = detail.recentMovements.map { it.copy(unit = null) })
        }

        private fun unavailable() = ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류")
    }
}
