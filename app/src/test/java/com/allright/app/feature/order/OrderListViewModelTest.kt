package com.allright.app.feature.order

import com.allright.app.core.model.Page
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateLine
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException
import com.allright.app.data.salesorder.FakeSalesOrderRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.NotReadySalesOrders
import com.allright.app.testing.StubAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class OrderListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val fakes = FakeStockAndOrders(clock = FIXED_CLOCK)
    private val repository = CountingRepository(fakes.salesOrders)

    private lateinit var viewModel: OrderListViewModel
    private val state get() = viewModel.uiState.value
    private val orders get() = (state.list as OrderListState.Success).orders.map { it.soNumber }

    private fun createViewModel() {
        viewModel = OrderListViewModel(StubAuthRepository(), repository)
    }

    @Test
    fun `서버에 입고 확인 API가 없으면 카드의 입고 확인을 막는다`() = runTest {
        assertTrue(OrderListViewModel(StubAuthRepository(), fakes.salesOrders).uiState.value.canReceive)

        val notReady = OrderListViewModel(StubAuthRepository(), NotReadySalesOrders(fakes.salesOrders))

        assertFalse(notReady.uiState.value.canReceive)
    }

    @Test
    fun `들어오면 건수와 첫 페이지를 한 번씩 불러온다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        assertEquals("서울 강남지점", state.branchName)
        assertEquals(1, repository.countsCalls)
        assertEquals(1, repository.listCalls.size)
        // 전체 탭도 상태를 모두 채워 보낸다. 빼면 서버가 취소·반려를 숨긴다.
        assertEquals(SalesOrderStatus.entries.toSet(), repository.listCalls.single().statuses)
        assertEquals(6, orders.size)
        assertEquals(
            listOf("전체 6", "진행 중 3", "완료 1", "취소·반려 2"),
            OrderFilter.entries.map { state.counts.tabLabel(it) },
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
        assertEquals(1, repository.listCalls.size)

        advanceUntilIdle()
        assertEquals(2, repository.listCalls.size)
        assertEquals("브레이크", repository.listCalls.last().keyword)
        assertEquals(listOf("SO-2026-0003", "SO-2026-0007", "SO-2026-0002"), orders)
    }

    @Test
    fun `진행 중 탭은 승인 대기와 입고 대기를 조회한다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onFilterSelect(OrderFilter.ACTIVE)
        advanceUntilIdle()

        assertEquals(setOf(SalesOrderStatus.REQUESTED, SalesOrderStatus.APPROVED), repository.listCalls.last().statuses)
        assertEquals(listOf("SO-2026-0004", "SO-2026-0003", "SO-2026-0002"), orders)
    }

    @Test
    fun `0건이면 필터 초기화로 처음 목록으로 돌아간다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        viewModel.onFilterSelect(OrderFilter.RECEIVED)
        viewModel.onKeywordChange("없는 발주")
        advanceUntilIdle()
        assertTrue(orders.isEmpty())
        assertTrue(state.isFiltered)

        viewModel.onFilterClear()
        advanceUntilIdle()

        assertEquals("", state.keyword)
        assertEquals(OrderFilter.ALL, state.filter)
        assertEquals(6, orders.size)
    }

    @Test
    fun `건수를 못 받아도 목록은 보여 주고 탭 건수는 비워 둔다`() = runTest {
        repository.failCounts = true
        createViewModel()
        advanceUntilIdle()

        assertEquals(6, orders.size)
        assertEquals("진행 중 -", state.counts.tabLabel(OrderFilter.ACTIVE))
    }

    @Test
    fun `목록을 못 받으면 다시 시도로 건수와 목록을 다시 부른다`() = runTest {
        repository.failList = true
        repository.failCounts = true
        createViewModel()
        advanceUntilIdle()
        assertEquals(OrderListState.Error, state.list)

        repository.failList = false
        repository.failCounts = false
        viewModel.onRetry()
        advanceUntilIdle()

        assertEquals(6, orders.size)
        assertEquals(2, repository.countsCalls)
        assertEquals("전체 6", state.counts.tabLabel(OrderFilter.ALL))
    }

    @Test
    fun `끝까지 내리면 다음 페이지를 이어 붙인다`() = runTest {
        repository.pageSize = 4
        createViewModel()
        advanceUntilIdle()

        viewModel.onLoadMore()
        advanceUntilIdle()

        assertEquals(6, orders.size)
        assertFalse((state.list as OrderListState.Success).hasNext)
        assertEquals(listOf(0, 1), repository.listCalls.map { it.page })
    }

    @Test
    fun `다음 페이지를 못 받으면 목록은 두고 다시 시도로만 부른다`() = runTest {
        repository.pageSize = 4
        createViewModel()
        advanceUntilIdle()

        repository.failList = true
        viewModel.onLoadMore()
        advanceUntilIdle()
        viewModel.onLoadMore()
        advanceUntilIdle()
        assertTrue((state.list as OrderListState.Success).isLoadMoreFailed)
        assertEquals(4, orders.size)
        assertEquals(2, repository.listCalls.size)

        repository.failList = false
        viewModel.onLoadMoreRetry()
        advanceUntilIdle()
        assertEquals(6, orders.size)
    }

    @Test
    fun `당겨서 새로고침하면 목록을 둔 채로 다시 부른다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        viewModel.onRefresh()
        assertTrue(state.isRefreshing)
        assertTrue(state.list is OrderListState.Success)

        advanceUntilIdle()
        assertFalse(state.isRefreshing)
        assertEquals(2, repository.countsCalls)
        assertEquals(2, repository.listCalls.size)
    }

    @Test
    fun `발주를 요청하면 건수와 목록을 다시 불러 새 발주가 맨 위에 온다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        fakes.salesOrders.createOrder(
            SalesOrderCreateRequest(
            note = null,
            desiredDate = LocalDate.of(2026, 6, 3),
            priority = SalesOrderPriority.NORMAL,
            lines = listOf(SalesOrderCreateLine("BAT-12V-60", 3)),
        ),
            idempotencyKey = "key-1",
        )
        advanceUntilIdle()

        assertEquals("SO-2026-0009", orders.first())
        assertEquals("진행 중 4", state.counts.tabLabel(OrderFilter.ACTIVE))
        assertTrue(state.list is OrderListState.Success)
    }

    @Test
    fun `발주가 바뀌어 목록을 다시 부르는 동안은 다시 부르는 중으로 표시한다`() = runTest {
        createViewModel()
        advanceUntilIdle()

        fakes.salesOrders.createOrder(
            SalesOrderCreateRequest(
            note = null,
            desiredDate = LocalDate.of(2026, 6, 3),
            priority = SalesOrderPriority.NORMAL,
            lines = listOf(SalesOrderCreateLine("BAT-12V-60", 3)),
        ),
            idempotencyKey = "key-1",
        )
        runCurrent()
        assertTrue(state.isReloading)
        assertTrue(state.list is OrderListState.Success)

        advanceUntilIdle()
        assertFalse(state.isReloading)
    }

    @Test
    fun `다른 화면이 탭을 정해 주면 검색어를 지우고 그 탭으로 바꾼다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        viewModel.onKeywordChange("배터리")
        advanceUntilIdle()

        viewModel.onFilterRequest(OrderFilter.ACTIVE)
        advanceUntilIdle()

        assertEquals(OrderFilter.ACTIVE, state.filter)
        assertEquals("", state.keyword)
        assertEquals("" to OrderFilter.ACTIVE.statuses, repository.listCalls.last().let { it.keyword to it.statuses })
    }

    @Test
    fun `이미 그 탭이고 검색어가 없으면 다시 부르지 않는다`() = runTest {
        createViewModel()
        advanceUntilIdle()
        viewModel.onFilterSelect(OrderFilter.ACTIVE)
        advanceUntilIdle()

        viewModel.onFilterRequest(OrderFilter.ACTIVE)
        advanceUntilIdle()

        assertEquals(2, repository.listCalls.size)
    }

    private data class ListCall(val keyword: String, val statuses: Set<SalesOrderStatus>, val page: Int)

    /** 부른 횟수와 조건을 기록하고, 정한 조회를 실패시킨다. 나머지는 목업 그대로다. */
    private class CountingRepository(
        private val fake: FakeSalesOrderRepository,
    ) : SalesOrderRepository by fake {
        val listCalls = mutableListOf<ListCall>()
        var countsCalls = 0
        var failList = false
        var failCounts = false

        /** 페이지 나누기를 시험하려고 화면이 정한 크기 대신 쓴다. */
        var pageSize: Int? = null

        override suspend fun getOrders(
            keyword: String,
            statuses: Set<SalesOrderStatus>,
            sku: String?,
            page: Int,
            size: Int,
        ): Page<SalesOrderSummary> {
            listCalls += ListCall(keyword, statuses, page)
            if (failList) throw unavailable()
            return fake.getOrders(keyword, statuses, sku, page, pageSize ?: size)
        }

        override suspend fun getOrderCounts(): SalesOrderCounts {
            countsCalls++
            if (failCounts) throw unavailable()
            return fake.getOrderCounts()
        }

        private fun unavailable() = ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류")
    }

    private companion object {
        /** 2026-05-27 12:20 (서울). 새 발주의 요청일이 시드 발주보다 늦도록 고정한다. */
        val FIXED_CLOCK: Clock = Clock.fixed(Instant.parse("2026-05-27T03:20:00Z"), ZoneId.of("Asia/Seoul"))
    }
}
