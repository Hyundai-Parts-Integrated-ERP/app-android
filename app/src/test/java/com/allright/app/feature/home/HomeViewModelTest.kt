package com.allright.app.feature.home

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.Notification
import com.allright.app.core.model.Page
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockItemDetail
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.StockSummary
import com.allright.app.core.model.Warehouse
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.notification.NotificationRepository
import com.allright.app.data.user.FakeAuthRepository
import com.allright.app.testing.FakeNetworkMonitor
import com.allright.app.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val authRepository = FakeAuthRepository()
    private val inventoryRepository = StubInventoryRepository()
    private val notificationRepository = StubNotificationRepository()
    private val networkMonitor = FakeNetworkMonitor()

    /** 서울 2026-12-03 23:59에 멈춘 시계. 테스트에서 시각을 옮길 수 있다. */
    private val clock = MutableClock(Instant.parse("2026-12-03T14:59:00Z"), ZoneId.of("Asia/Seoul"))

    private suspend fun createViewModel(): HomeViewModel {
        authRepository.login("BR002", "Allright1")
        return HomeViewModel(authRepository, inventoryRepository, notificationRepository, networkMonitor, clock)
    }

    @Test
    fun `로그인한 사용자의 지점과 이름, 직무를 보여 준다`() = runTest {
        val state = createViewModel().uiState.value

        assertEquals("서울 강남지점 · WH-BR-001", state.branchTitle)
        assertEquals("정민수", state.userName)
        assertEquals("정비사", state.jobLabel)
    }

    @Test
    fun `들어오면 요약과 알림 수를 한 번씩만 불러온다`() = runTest {
        val state = createViewModel().uiState.value

        assertEquals(1, inventoryRepository.callCount)
        assertEquals(1, notificationRepository.callCount)
        assertEquals(3, state.unreadNotificationCount)
    }

    @Test
    fun `도착 대기 건수와 최근 활동은 3건까지 보여 준다`() = runTest {
        inventoryRepository.result = { summary(awaitingReceiptCount = 2, movementCount = 5) }

        val summary = createViewModel().uiState.value.summary as HomeSummaryState.Success

        assertEquals(2, summary.awaitingReceiptCount)
        assertEquals(3, summary.recentActivities.size)
    }

    @Test
    fun `도착 대기 건수만 받지 못하면 건수 없이 최근 활동을 보여 준다`() = runTest {
        inventoryRepository.result = { summary(awaitingReceiptCount = null, movementCount = 1) }

        val summary = createViewModel().uiState.value.summary as HomeSummaryState.Success

        assertNull(summary.awaitingReceiptCount)
        assertEquals(1, summary.recentActivities.size)
    }

    @Test
    fun `요약을 불러오지 못하면 오류가 되고 다시 시도하면 보여 준다`() = runTest {
        inventoryRepository.result = { throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류") }
        val viewModel = createViewModel()
        assertEquals(HomeSummaryState.Error, viewModel.uiState.value.summary)

        inventoryRepository.result = { summary(awaitingReceiptCount = 1, movementCount = 0) }
        viewModel.retrySummary()

        assertTrue(viewModel.uiState.value.summary is HomeSummaryState.Success)
        assertEquals(2, inventoryRepository.callCount)
    }

    @Test
    fun `알림 수를 불러오지 못해도 요약은 보여 주고 배지는 숨긴다`() = runTest {
        notificationRepository.result = { throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류") }

        val state = createViewModel().uiState.value

        assertEquals(0, state.unreadNotificationCount)
        assertTrue(state.summary is HomeSummaryState.Success)
    }

    @Test
    fun `알림을 읽음으로 바꾸면 홈에 돌아오지 않아도 배지를 다시 받는다`() = runTest {
        val viewModel = createViewModel()

        // "모두 읽음"을 누르고 바로 홈으로 돌아와, 홈의 조회가 읽음 요청보다 먼저 끝난 뒤 읽음이 반영됨
        notificationRepository.result = { 0 }
        notificationRepository.readChanges.tryEmit(Unit)

        assertEquals(2, notificationRepository.callCount)
        assertEquals(0, viewModel.uiState.value.unreadNotificationCount)
    }

    @Test
    fun `홈이 다시 보이면 알림 수를 다시 받는다`() = runTest {
        val viewModel = createViewModel()

        viewModel.onResume() // 처음 보일 때는 init에서 이미 불렀다.
        assertEquals(1, notificationRepository.callCount)

        notificationRepository.result = { 1 } // 알림 화면에서 두 건을 읽고 돌아옴
        viewModel.onResume()

        assertEquals(2, notificationRepository.callCount)
        assertEquals(1, viewModel.uiState.value.unreadNotificationCount)
        assertEquals("요약은 다시 부르지 않는다", 1, inventoryRepository.callCount)
    }

    @Test
    fun `알림 수를 다시 받다 실패하면 배지를 그대로 두고 다음에 다시 받는다`() = runTest {
        val viewModel = createViewModel()
        viewModel.onResume()

        notificationRepository.result = { throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류") }
        viewModel.onResume()
        assertEquals(3, viewModel.uiState.value.unreadNotificationCount)

        notificationRepository.result = { 0 }
        viewModel.onResume()
        assertEquals(0, viewModel.uiState.value.unreadNotificationCount)
    }

    @Test
    fun `날짜가 바뀐 뒤 돌아오면 다시 조회하지 않고 오늘을 어제로 바꾼다`() = runTest {
        inventoryRepository.result = { summary(awaitingReceiptCount = 1, movementCount = 1) }
        val viewModel = createViewModel()
        assertEquals("오늘 23:50", recentTimeText(viewModel))

        clock.now = Instant.parse("2026-12-03T15:10:00Z") // 서울 12/4 00:10
        viewModel.refreshRelativeDates()

        assertEquals("어제 23:50", recentTimeText(viewModel))
        assertEquals(1, inventoryRepository.callCount)
    }

    @Test
    fun `같은 날 돌아오면 최근 활동을 그대로 둔다`() = runTest {
        inventoryRepository.result = { summary(awaitingReceiptCount = 1, movementCount = 1) }
        val viewModel = createViewModel()
        val before = viewModel.uiState.value.summary

        viewModel.refreshRelativeDates()

        assertSame(before, viewModel.uiState.value.summary)
    }

    @Test
    fun `재고가 바뀌면 요약을 다시 불러온다`() = runTest {
        createViewModel()

        inventoryRepository.stockChanges.tryEmit(Unit)

        assertEquals(2, inventoryRepository.callCount)
    }

    private fun recentTimeText(viewModel: HomeViewModel): String =
        (viewModel.uiState.value.summary as HomeSummaryState.Success).recentActivities.first().timeText

    private fun summary(awaitingReceiptCount: Int?, movementCount: Int) = MobileSummary(
        awaitingReceiptCount = awaitingReceiptCount,
        lowStockSkuCount = 0,
        recentMovements = List(movementCount) { index ->
            StockMovement(
                id = index.toLong(),
                occurredAt = OffsetDateTime.parse("2026-12-03T23:50:00+09:00"),
                type = StockMovementType.INBOUND,
                quantity = 10,
                sku = "SKU-$index",
                itemName = "부품 $index",
                unit = "EA",
            )
        },
    )

    @Test
    fun `연결이 끊기면 스캔 카드를 막고 다시 연결되면 요약을 다시 불러온다`() = runTest {
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.isOffline)
        val calls = inventoryRepository.callCount

        networkMonitor.isOnline.value = false
        assertTrue(viewModel.uiState.value.isOffline)
        assertEquals(calls, inventoryRepository.callCount)

        networkMonitor.isOnline.value = true
        assertFalse(viewModel.uiState.value.isOffline)
        // 끊긴 동안 실패했을 요약을 연결되자마자 다시 받는다.
        assertEquals(calls + 1, inventoryRepository.callCount)
    }

    @Test
    fun `처음부터 연결돼 있으면 요약을 한 번만 부른다`() = runTest {
        createViewModel()

        assertEquals(1, inventoryRepository.callCount)
    }

    /** 원하는 시각으로 옮길 수 있는 시계. */
    private class MutableClock(var now: Instant, private val zone: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
        override fun instant(): Instant = now
    }

    private class StubInventoryRepository : InventoryRepository {
        var callCount = 0
        var result: () -> MobileSummary = {
            MobileSummary(awaitingReceiptCount = 0, lowStockSkuCount = 0, recentMovements = emptyList())
        }

        override val stockChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        override fun notifyStockChanged() {
            stockChanges.tryEmit(Unit)
        }

        override suspend fun getMobileSummary(): MobileSummary {
            callCount++
            return result()
        }

        // 홈 테스트에서는 쓰지 않는다.
        override suspend fun getWarehouses(): List<Warehouse> = error("사용하지 않음")
        override suspend fun getStock(sku: String, warehouseCode: String): Stock = error("사용하지 않음")
        override suspend fun getStocks(
            keyword: String,
            statuses: Set<StockStatus>,
            page: Int,
            size: Int,
        ): Page<Stock> = error("사용하지 않음")
        override suspend fun getStockSummary(): StockSummary = error("사용하지 않음")
        override suspend fun getStockItemDetail(sku: String): StockItemDetail = error("사용하지 않음")
        override suspend fun fieldOutbound(
            request: FieldOutboundRequest,
            idempotencyKey: String
        ): FieldOutboundResult = error("사용하지 않음")
    }

    private class StubNotificationRepository : NotificationRepository {
        override val readChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var callCount = 0
        var result: () -> Int = { 3 }

        override suspend fun getUnreadCount(): Int {
            callCount++
            return result()
        }

        override suspend fun getNotifications(page: Int, size: Int): Page<Notification> = error("사용하지 않음")
        override suspend fun markAsRead(id: Long) = error("사용하지 않음")
        override suspend fun markAllAsRead() = error("사용하지 않음")
    }
}
