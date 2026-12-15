package com.allright.app.feature.worklog

import androidx.lifecycle.SavedStateHandle
import com.allright.app.core.model.MovementSource
import com.allright.app.core.model.Page
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.WorkLogRepository
import com.allright.app.feature.inventory.StockDetailState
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
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class WorkLogViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** 2026-12-15 (화) 14:00 (서울). 날짜가 바뀌는 경우를 보려고 시각을 옮길 수 있다. */
    private val clock = MutableClock(Instant.parse("2026-12-15T05:00:00Z"), ZoneId.of("Asia/Seoul"))

    private val repository = ScriptedWorkLogRepository()

    /** 재고 부품 상세는 목업 재고를 쓴다. */
    private val inventory = FakeStockAndOrders().inventory

    private lateinit var viewModel: WorkLogViewModel
    private val state get() = viewModel.uiState.value
    private val list get() = state.list as WorkLogListState.Success

    /** @param sku 재고 부품 상세에서 들어올 때 받는 부품 코드 */
    private fun createViewModel(sku: String? = null) {
        viewModel = WorkLogViewModel(SavedStateHandle(mapOf(WORK_LOG_SKU_KEY to sku)), repository, inventory, clock)
    }

    @Test
    fun `들어오면 오늘 포함 최근 30일 입고·출고 첫 페이지를 부른다`() = runTest {
        repository.pages += page(0, totalPages = 1, receipt(1, "2026-12-15T14:02+09:00"))

        createViewModel()

        val call = repository.calls.single()
        assertEquals(LocalDate.of(2026, 11, 16), call.from)
        assertEquals(LocalDate.of(2026, 12, 15), call.to)
        assertEquals(setOf(StockMovementType.INBOUND, StockMovementType.OUTBOUND), call.types)
        assertEquals("", call.keyword)
        assertEquals(0, call.page)
        assertEquals("2026-11-16 ~ 2026-12-15 · 총 1건", state.summaryText)
        assertFalse(state.isFiltered)
    }

    @Test
    fun `재고 부품 상세에서 들어오면 그 부품 코드로 거른다`() = runTest {
        createViewModel(sku = "BRK-PAD-RR-001")

        assertEquals("BRK-PAD-RR-001", state.keyword)
        assertEquals("BRK-PAD-RR-001", repository.calls.single().keyword)
        assertTrue(state.isFiltered)
    }

    @Test
    fun `구분 탭을 누르면 그 종류만 첫 페이지부터 다시 부른다`() = runTest {
        createViewModel()

        viewModel.onTypeSelect(WorkLogType.INBOUND)
        viewModel.onTypeSelect(WorkLogType.INBOUND)

        assertEquals(2, repository.calls.size)
        assertEquals(setOf(StockMovementType.INBOUND), repository.calls.last().types)
        assertEquals(0, repository.calls.last().page)
    }

    @Test
    fun `기간을 고르면 오늘을 끝 날로 시작일을 다시 정한다`() = runTest {
        createViewModel()

        viewModel.onPeriodSelect(WorkLogPeriod.TODAY)
        assertEquals(LocalDate.of(2026, 12, 15), repository.calls.last().from)
        assertEquals("2026-12-15 ~ 2026-12-15 · 총 0건", state.summaryText)

        viewModel.onPeriodSelect(WorkLogPeriod.WEEK)
        assertEquals(LocalDate.of(2026, 12, 9), repository.calls.last().from)
        assertEquals(LocalDate.of(2026, 12, 15), repository.calls.last().to)
    }

    @Test
    fun `검색어는 입력을 멈추고 300ms 뒤에 한 번만 조회한다`() = runTest {
        createViewModel()

        viewModel.onKeywordChange("B")
        viewModel.onKeywordChange("BR")
        viewModel.onKeywordChange(" BRK ")
        advanceTimeBy(299)
        assertEquals(1, repository.calls.size)

        advanceUntilIdle()
        assertEquals(2, repository.calls.size)
        assertEquals("BRK", repository.calls.last().keyword)
    }

    @Test
    fun `필터 초기화는 검색어와 구분과 기간을 처음으로 돌린다`() = runTest {
        createViewModel(sku = "BAT-12V-60")
        viewModel.onTypeSelect(WorkLogType.OUTBOUND)
        viewModel.onPeriodSelect(WorkLogPeriod.TODAY)

        viewModel.onFilterClear()

        val call = repository.calls.last()
        assertEquals("", call.keyword)
        assertEquals(WorkLogType.ALL.types, call.types)
        assertEquals(LocalDate.of(2026, 11, 16), call.from)
        assertFalse(state.isFiltered)
    }

    @Test
    fun `직접을 누르면 기간 시트만 열고 고르기 전에는 다시 부르지 않는다`() = runTest {
        createViewModel()

        viewModel.onPeriodSelect(WorkLogPeriod.CUSTOM)

        assertTrue(state.isPeriodSheetOpen)
        assertEquals(WorkLogPeriod.MONTH, state.period)
        assertEquals(1, repository.calls.size)

        viewModel.onPeriodSheetDismiss()

        assertFalse(state.isPeriodSheetOpen)
        assertEquals(WorkLogPeriod.MONTH, state.period)
    }

    @Test
    fun `기간 시트에서 고르면 그 기간으로 첫 페이지부터 다시 부른다`() = runTest {
        createViewModel()
        viewModel.onPeriodSelect(WorkLogPeriod.CUSTOM)

        viewModel.onCustomPeriodSelect(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))

        val call = repository.calls.last()
        assertEquals(LocalDate.of(2026, 12, 1), call.from)
        assertEquals(LocalDate.of(2026, 12, 10), call.to)
        assertEquals(0, call.page)
        assertEquals(WorkLogPeriod.CUSTOM, state.period)
        assertFalse(state.isPeriodSheetOpen)
        assertTrue(state.isFiltered)

        viewModel.onFilterClear()

        assertEquals(WorkLogPeriod.MONTH, state.period)
        assertEquals(LocalDate.of(2026, 11, 16), repository.calls.last().from)
        assertEquals(LocalDate.of(2026, 12, 15), repository.calls.last().to)
    }

    @Test
    fun `기간 시트는 시작일 다음 종료일 순서로 고른다`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d5 = LocalDate.of(2026, 12, 5)
        val d10 = LocalDate.of(2026, 12, 10)

        // 둘 다 골라 둔 상태에서 누르면 그날부터 다시 고른다.
        assertEquals(d5 to null, pickPeriod(d1, d10, d5))
        // 시작일만 있으면 종료일을 채운다.
        assertEquals(d5 to d10, pickPeriod(d5, null, d10))
        // 시작일보다 앞선 날이면 새 시작일이다.
        assertEquals(d1 to null, pickPeriod(d5, null, d1))
        // 같은 날을 두 번 누르면 하루다.
        assertEquals(d5 to d5, pickPeriod(d5, null, d5))
    }

    @Test
    fun `카드를 누르면 받아 둔 이력으로 작업 상세를 연다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            receipt(1, "2026-12-14T09:40+09:00"),
            outbound(2, "2026-12-15T10:15+09:00", UsageReason.REPAIR).copy(memo = "후륜 패드 마모 교체"),
        )
        createViewModel()

        viewModel.onItemClick(2)

        val detail = checkNotNull(state.detail)
        assertEquals("출고 · 수리", detail.title)
        assertEquals("-4 SET", detail.quantityText)
        assertEquals("2026-12-15 (오늘) 10:15", detail.timeText)
        assertEquals("처리 번호", detail.sourceLabel)
        assertEquals("FO-2026-0002", detail.sourceNo)
        assertEquals("수리", detail.reasonText)
        assertEquals("후륜 패드 마모 교체", detail.memo)
        assertEquals(1, repository.calls.size)

        viewModel.onItemClick(1)

        assertEquals("발주 번호", state.detail?.sourceLabel)
        assertEquals("2026-12-14 (어제) 09:40", state.detail?.timeText)
        assertNull(state.detail?.reasonText)
    }

    @Test
    fun `이 부품 재고 보기를 누르면 작업 상세를 닫고 재고 상세를 불러온다`() = runTest {
        repository.pages += page(0, totalPages = 1, outbound(1, "2026-12-15T10:15+09:00", UsageReason.REPAIR))
        createViewModel()
        viewModel.onItemClick(1)

        viewModel.onStockClick()

        assertNull(state.detail)
        assertEquals(StockDetailState.Loading("BRK-PAD-RR-001", "브레이크 패드 (후륜)"), state.stockDetail)

        advanceUntilIdle()

        val stock = state.stockDetail as StockDetailState.Success
        assertEquals("BRK-PAD-RR-001", stock.detail.sku)

        viewModel.onStockDetailDismiss()

        assertNull(state.stockDetail)
    }

    @Test
    fun `재고 상세의 내 작업 이력에서 보기는 시트를 닫고 그 부품 코드로 거른다`() = runTest {
        repository.pages += page(0, totalPages = 1, outbound(1, "2026-12-15T10:15+09:00", UsageReason.REPAIR))
        createViewModel()
        viewModel.onItemClick(1)
        viewModel.onStockClick()
        advanceUntilIdle()

        viewModel.onStockDetailWorkLogClick("BRK-PAD-RR-001")

        assertNull(state.stockDetail)
        assertEquals("BRK-PAD-RR-001", state.keyword)
        assertEquals("BRK-PAD-RR-001", repository.calls.last().keyword)
        assertEquals(2, repository.calls.size)
    }

    @Test
    fun `다음 날 새로고침하면 기간 버튼의 날짜를 오늘 기준으로 다시 정한다`() = runTest {
        createViewModel()
        viewModel.onPeriodSelect(WorkLogPeriod.TODAY)

        clock.now = Instant.parse("2026-12-16T00:30:00Z") // 12/16 09:30 (서울)
        viewModel.onRefresh()

        assertEquals(LocalDate.of(2026, 12, 16), repository.calls.last().from)
        assertEquals(LocalDate.of(2026, 12, 16), repository.calls.last().to)
        assertEquals(LocalDate.of(2026, 12, 16), state.today)
    }

    @Test
    fun `다음 날 같은 기간 버튼을 다시 누르면 오늘 기준으로 다시 부른다`() = runTest {
        createViewModel()
        viewModel.onPeriodSelect(WorkLogPeriod.WEEK)

        clock.now = Instant.parse("2026-12-16T00:30:00Z")
        viewModel.onPeriodSelect(WorkLogPeriod.WEEK)

        assertEquals(3, repository.calls.size)
        assertEquals(LocalDate.of(2026, 12, 10), repository.calls.last().from)
        assertEquals(LocalDate.of(2026, 12, 16), repository.calls.last().to)
    }

    @Test
    fun `직접 고른 기간은 다음 날 새로고침해도 그대로다`() = runTest {
        createViewModel()
        viewModel.onCustomPeriodSelect(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))

        clock.now = Instant.parse("2026-12-16T00:30:00Z")
        viewModel.onRefresh()

        assertEquals(LocalDate.of(2026, 12, 1), repository.calls.last().from)
        assertEquals(LocalDate.of(2026, 12, 10), repository.calls.last().to)
    }

    @Test
    fun `날짜별로 묶고 오늘과 어제는 머리글에 붙인다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            receipt(1, "2026-12-15T14:02+09:00"),
            outbound(2, "2026-12-15T10:15+09:00", UsageReason.REPAIR),
            outbound(3, "2026-12-14T09:00+09:00", null),
            outbound(4, "2026-12-12T23:30Z", UsageReason.REPLACEMENT),
        )

        createViewModel()

        assertEquals(
            listOf("12월 15일 (화) · 오늘", "12월 14일 (월) · 어제", "12월 13일 (일)"),
            list.days.map { it.title },
        )
        val today = list.days[0].items
        assertEquals(listOf("발주 도착 입고", "출고 · 수리"), today.map { it.title })
        assertEquals(listOf("+10 EA", "-4 SET"), today.map { it.quantityText })
        assertEquals(listOf("14:02", "10:15"), today.map { it.timeText })
        assertEquals("출고", list.days[1].items.single().title)
        // 서버 시각(UTC 12/12 23:30)은 서울 날짜(12/13 08:30)로 묶는다.
        assertEquals("08:30", list.days[2].items.single().timeText)
    }

    @Test
    fun `다음 페이지를 이어 붙이면 같은 날은 한 묶음이고 겹친 이력은 한 번만 남긴다`() = runTest {
        repository.pages += page(0, totalPages = 2, receipt(1, "2026-12-15T14:02+09:00"))
        repository.pages += page(
            1,
            totalPages = 2,
            receipt(1, "2026-12-15T14:02+09:00"),
            outbound(2, "2026-12-15T10:15+09:00", UsageReason.REPAIR),
        )
        createViewModel()

        viewModel.onLoadMore()

        assertEquals(1, list.days.size)
        assertEquals(listOf(1L, 2L), list.days.single().items.map { it.id })
        assertFalse(list.hasNext)
    }

    @Test
    fun `첫 페이지를 못 받으면 실패를 보여 주고 다시 시도하면 다시 부른다`() = runTest {
        repository.pages += null
        repository.pages += page(0, totalPages = 1)
        createViewModel()
        assertEquals(WorkLogListState.Error, state.list)

        viewModel.onRetry()

        assertEquals(2, repository.calls.size)
        assertTrue(list.days.isEmpty())
        assertEquals("2026-11-16 ~ 2026-12-15 · 총 0건", state.summaryText)
    }

    @Test
    fun `다음 페이지를 못 받으면 목록은 두고 다시 시도로만 다시 부른다`() = runTest {
        repository.pages += page(0, totalPages = 2, receipt(1, "2026-12-15T14:02+09:00"))
        repository.pages += null
        repository.pages += page(1, totalPages = 2, outbound(2, "2026-12-15T10:15+09:00", null))
        createViewModel()

        viewModel.onLoadMore()
        assertTrue(list.isLoadMoreFailed)
        viewModel.onLoadMore()
        assertEquals(2, repository.calls.size)

        viewModel.onLoadMoreRetry()

        assertEquals(3, repository.calls.size)
        assertEquals(listOf(1L, 2L), list.days.single().items.map { it.id })
    }

    private class MutableClock(var now: Instant, private val zone: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
        override fun instant(): Instant = now
    }

    /**
     * 부른 조건을 남기고, [pages]를 앞에서부터 하나씩 돌려준다. null이면 실패한다.
     * [pages]가 비면 빈 페이지를 준다.
     */
    private class ScriptedWorkLogRepository : WorkLogRepository {
        data class Call(
            val keyword: String,
            val types: Set<StockMovementType>,
            val from: LocalDate,
            val to: LocalDate,
            val page: Int,
        )

        val calls = mutableListOf<Call>()
        val pages = ArrayDeque<Page<WorkLogEntry>?>()

        override suspend fun getMyWorkLogs(
            keyword: String,
            types: Set<StockMovementType>,
            from: LocalDate,
            to: LocalDate,
            page: Int,
            size: Int,
        ): Page<WorkLogEntry> {
            calls += Call(keyword, types, from, to, page)
            if (pages.isEmpty()) return page(page, totalPages = 0)
            return pages.removeFirst() ?: throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
        }
    }

    private companion object {
        fun page(page: Int, totalPages: Int, vararg entries: WorkLogEntry) = Page(
            content = entries.toList(),
            page = page,
            size = 20,
            totalElements = entries.size.toLong(),
            totalPages = totalPages,
        )

        fun receipt(id: Long, time: String) = WorkLogEntry(
            id = id,
            occurredAt = OffsetDateTime.parse(time),
            type = StockMovementType.INBOUND,
            quantity = 10,
            sku = "BAT-12V-60",
            itemName = "배터리 12V 60Ah",
            unit = "EA",
            warehouseName = "서울 강남지점",
            source = MovementSource.SALES_ORDER,
            sourceNo = "SO-2026-0002",
            usageReason = null,
            memo = null,
        )

        fun outbound(id: Long, time: String, reason: UsageReason?) = WorkLogEntry(
            id = id,
            occurredAt = OffsetDateTime.parse(time),
            type = StockMovementType.OUTBOUND,
            quantity = -4,
            sku = "BRK-PAD-RR-001",
            itemName = "브레이크 패드 (후륜)",
            unit = "SET",
            warehouseName = "서울 강남지점",
            source = MovementSource.FIELD_OUTBOUND,
            sourceNo = "FO-2026-%04d".format(id),
            usageReason = reason,
            memo = null,
        )
    }
}
