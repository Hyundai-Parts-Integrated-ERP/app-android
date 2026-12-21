package com.allright.app.feature.order

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.ReceiveLine
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderCreateLine
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.Warehouse
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.data.user.AuthRepository
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.NotReadySalesOrders
import com.allright.app.testing.StubAuthRepository
import com.allright.app.testing.branchUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class OrderDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = StubAuthRepository()
    private val fakes = FakeStockAndOrders(auth = auth)

    private lateinit var viewModel: OrderDetailViewModel
    private val state get() = viewModel.uiState.value
    private val detail get() = (state.detail as OrderDetailState.Success).detail

    private fun createViewModel(
        soNumber: String,
        salesOrders: SalesOrderRepository = fakes.salesOrders,
        inventory: InventoryRepository = fakes.inventory,
        authRepository: AuthRepository = auth,
    ) {
        viewModel = OrderDetailViewModel(
            SavedStateHandle(mapOf(ORDER_DETAIL_SO_NUMBER_KEY to soNumber)),
            authRepository,
            salesOrders,
            inventory,
        )
    }

    /** 정민수(BR002) 이름으로 승인 대기 발주를 하나 만든다. SO-2026-0009가 된다. */
    private suspend fun createOwnRequest(): String = fakes.salesOrders.createOrder(
        SalesOrderCreateRequest(
            note = null,
            desiredDate = LocalDate.now().plusDays(7),
            priority = SalesOrderPriority.NORMAL,
            lines = listOf(SalesOrderCreateLine("BAT-12V-60", 3)),
        ),
        idempotencyKey = "create",
    ).soNumber

    @Test
    fun `발주와 출고 창고 이름을 불러온다`() = runTest {
        createViewModel("SO-2026-0003")
        advanceUntilIdle()

        assertEquals("SO-2026-0003", detail.order.soNumber)
        assertEquals(SalesOrderStatus.APPROVED, detail.order.status)
        assertEquals("서울 창고", detail.shippingWarehouseName)
        assertFalse(detail.canCancel)
    }

    @Test
    fun `직원은 본인이 요청한 승인 대기 발주만 취소할 수 있다`() = runTest {
        val own = createOwnRequest()

        createViewModel(own)
        advanceUntilIdle()
        assertTrue(detail.canCancel)

        // SO-2026-0004는 한미영(BR003)이 요청했다.
        createViewModel("SO-2026-0004")
        advanceUntilIdle()
        assertFalse(detail.canCancel)
    }

    @Test
    fun `지점장도 다른 사람이 요청한 발주는 취소할 수 없다`() = runTest {
        val manager = StubAuthRepository(branchUser("BR001", "이상철", UserRole.BRANCH_MANAGER))
        createViewModel("SO-2026-0004", authRepository = manager)
        advanceUntilIdle()

        assertFalse(detail.canCancel)
    }

    @Test
    fun `취소할 수 없는 발주는 확인 창을 열지 않는다`() = runTest {
        createViewModel("SO-2026-0004")
        advanceUntilIdle()

        viewModel.onCancelClick()

        assertFalse(state.isCancelDialogOpen)
    }

    @Test
    fun `서버에 취소 API가 없으면 본인 요청이어도 확인 창을 열지 않는다`() = runTest {
        val own = createOwnRequest()
        createViewModel(own, salesOrders = NotReadySalesOrders(fakes.salesOrders))
        advanceUntilIdle()

        viewModel.onCancelClick()

        assertTrue(detail.canCancel)
        assertFalse(state.supportsCancel)
        assertFalse(state.isCancelDialogOpen)
    }

    @Test
    fun `확인 창에서 취소하면 취소 상태로 바뀌고 안내를 보여 준다`() = runTest {
        val own = createOwnRequest()
        createViewModel(own)
        advanceUntilIdle()

        viewModel.onCancelClick()
        assertTrue(state.isCancelDialogOpen)
        viewModel.onCancelConfirm()
        assertFalse(state.isCancelDialogOpen)
        assertTrue(state.isCanceling)
        advanceUntilIdle()

        assertFalse(state.isCanceling)
        assertEquals(SalesOrderStatus.CANCELED, detail.order.status)
        assertFalse(detail.canCancel)
        assertEquals("발주 요청을 취소했습니다", state.message)
        viewModel.onMessageShown()
        assertNull(state.message)
    }

    @Test
    fun `취소를 확인한 뒤 바로 화면을 떠나도 취소는 끝까지 보낸다`() = runTest {
        val own = createOwnRequest()
        createViewModel(own)
        advanceUntilIdle()
        viewModel.onCancelClick()
        viewModel.onCancelConfirm()
        runCurrent()

        // 뒤로 가기로 화면이 닫히면 ViewModel의 범위가 취소된다.
        viewModel.viewModelScope.cancel()
        advanceUntilIdle()

        assertEquals(SalesOrderStatus.CANCELED, fakes.salesOrders.getOrder(own).status)
    }

    @Test
    fun `취소에 실패하면 안내하고 다시 보낼 때 같은 키를 쓴다`() = runTest {
        val own = createOwnRequest()
        val failing = FailingCancelRepository(fakes.salesOrders, failures = 1)
        createViewModel(own, salesOrders = failing)
        advanceUntilIdle()

        viewModel.onCancelClick()
        viewModel.onCancelConfirm()
        advanceUntilIdle()
        assertEquals("요청을 취소하지 못했습니다. 다시 시도해 주세요", state.message)
        assertEquals(SalesOrderStatus.REQUESTED, detail.order.status)

        viewModel.onCancelClick()
        viewModel.onCancelConfirm()
        advanceUntilIdle()

        assertEquals(SalesOrderStatus.CANCELED, detail.order.status)
        assertEquals(1, failing.keys.toSet().size)
    }

    @Test
    fun `본사가 승인을 처리하는 중이면 안내하고 발주를 다시 불러온다`() = runTest {
        val own = createOwnRequest()
        val busy = HqProcessingRepository(fakes.salesOrders)
        createViewModel(own, salesOrders = busy)
        advanceUntilIdle()
        val loadsBefore = busy.loads

        viewModel.onCancelClick()
        viewModel.onCancelConfirm()
        advanceUntilIdle()

        assertEquals("본사에서 처리 중인 발주입니다. 잠시 뒤 다시 확인해 주세요", state.message)
        assertFalse(state.isCanceling)
        assertEquals(loadsBefore + 1, busy.loads)
        assertEquals(SalesOrderStatus.REQUESTED, detail.order.status)
    }

    @Test
    fun `그사이 본사가 처리했으면 안내하고 지금 상태를 다시 불러온다`() = runTest {
        val own = createOwnRequest()
        createViewModel(own, salesOrders = ApprovedMeanwhileRepository(fakes.salesOrders))
        advanceUntilIdle()

        viewModel.onCancelClick()
        viewModel.onCancelConfirm()
        advanceUntilIdle()

        assertEquals("이미 처리된 발주라 취소할 수 없습니다", state.message)
        assertEquals(SalesOrderStatus.APPROVED, detail.order.status)
        assertFalse(detail.canCancel)
    }

    @Test
    fun `없는 발주면 다시 시도 없이 안내한다`() = runTest {
        createViewModel("SO-2026-9999")
        advanceUntilIdle()

        assertEquals(OrderDetailState.Error("발주를 찾을 수 없습니다", canRetry = false), state.detail)
    }

    @Test
    fun `불러오지 못하면 다시 시도로 다시 부른다`() = runTest {
        val failing = FailingGetRepository(fakes.salesOrders)
        createViewModel("SO-2026-0003", salesOrders = failing)
        advanceUntilIdle()
        assertEquals(OrderDetailState.Error("발주를 불러오지 못했습니다", canRetry = true), state.detail)

        failing.fail = false
        viewModel.onRetry()
        advanceUntilIdle()

        assertEquals("SO-2026-0003", detail.order.soNumber)
    }

    @Test
    fun `창고 목록을 못 받으면 출고 창고를 코드로 보여 준다`() = runTest {
        createViewModel("SO-2026-0003", inventory = NoWarehousesRepository(fakes.inventory))
        advanceUntilIdle()

        assertEquals("WH-HQ-001", detail.shippingWarehouseName)
    }

    @Test
    fun `도착을 확정하면 상세를 다시 불러와 입고 완료로 보여 준다`() = runTest {
        createViewModel("SO-2026-0003")
        advanceUntilIdle()

        fakes.salesOrders.receive(
            "SO-2026-0003",
            ReceiveRequest(LocalDate.of(2026, 12, 9), null, null, listOf(ReceiveLine(1, 10), ReceiveLine(2, 8))),
            idempotencyKey = "receive",
        )
        advanceUntilIdle()

        assertEquals(SalesOrderStatus.RECEIVED, detail.order.status)
        assertEquals(LocalDate.of(2026, 12, 9), detail.order.receivedAt)
    }

    /** 처음 [failures]번은 취소를 "일시적 오류"로 실패시키고, 보낸 키를 모두 기록한다. */
    private class FailingCancelRepository(
        private val fake: SalesOrderRepository,
        private var failures: Int,
    ) : SalesOrderRepository by fake {
        val keys = mutableListOf<String>()

        override suspend fun cancelOrder(soNumber: String, idempotencyKey: String): SalesOrder {
            keys += idempotencyKey
            if (failures > 0) {
                failures--
                throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류")
            }
            return fake.cancelOrder(soNumber, idempotencyKey)
        }
    }

    /** 취소에 "본사 처리 중(409)"으로 답하고, 발주를 불러온 횟수를 센다. */
    private class HqProcessingRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        var loads = 0

        override suspend fun getOrder(soNumber: String): SalesOrder {
            loads++
            return fake.getOrder(soNumber)
        }

        override suspend fun cancelOrder(soNumber: String, idempotencyKey: String): SalesOrder =
            throw ApiException(409, ErrorCode.STOCK_COMMAND_BUSY, "처리 중입니다.")
    }

    /** 취소를 보내기 전에 본사가 승인한 상황. 서버처럼 승인된 발주 취소는 403, 다시 부르면 승인된 발주다. */
    private class ApprovedMeanwhileRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        private var approved = false

        override suspend fun getOrder(soNumber: String): SalesOrder {
            val order = fake.getOrder(soNumber)
            return if (approved) order.copy(status = SalesOrderStatus.APPROVED) else order
        }

        override suspend fun cancelOrder(soNumber: String, idempotencyKey: String): SalesOrder {
            approved = true
            throw ApiException(403, ErrorCode.FORBIDDEN, "권한이 없습니다.")
        }
    }

    private class FailingGetRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        var fail = true

        override suspend fun getOrder(soNumber: String): SalesOrder {
            if (fail) throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류")
            return fake.getOrder(soNumber)
        }
    }

    private class NoWarehousesRepository(
        private val fake: InventoryRepository,
    ) : InventoryRepository by fake {
        override suspend fun getWarehouses(): List<Warehouse> =
            throw ApiException(503, "SERVICE_UNAVAILABLE", "일시적인 오류")
    }
}
