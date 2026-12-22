package com.allright.app.feature.scan

import androidx.lifecycle.SavedStateHandle
import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveLine
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.data.item.ItemRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.data.salesorder.toSummary
import com.allright.app.testing.DisconnectedItems
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.NotReadySalesOrders
import com.allright.app.testing.OtherBranchFirstInventory
import com.allright.app.testing.StubAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ScanInViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val fakes = FakeStockAndOrders()

    /** 2026-12-06 10:00 (서울) */
    private val clock = Clock.fixed(Instant.parse("2026-12-06T01:00:00Z"), ZoneId.of("Asia/Seoul"))

    private var viewModel = createViewModel(fakes.salesOrders)

    private val state get() = viewModel.uiState.value

    private fun createViewModel(
        salesOrders: SalesOrderRepository,
        soNumber: String? = null,
        inventory: InventoryRepository = fakes.inventory,
        items: ItemRepository = FakeItemRepository(),
    ) =
        ScanInViewModel(
            SavedStateHandle(listOfNotNull(soNumber?.let { SCAN_IN_SO_NUMBER_KEY to it }).toMap()),
            items,
            salesOrders,
            inventory,
            StubAuthRepository(),
            clock,
        )

    /** 코드 입력 창을 열고 [code]를 넣어 찾는다. */
    private fun TestScope.scan(code: String) {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange(code)
        viewModel.onCodeSubmit()
        advanceUntilIdle()
    }

    @Test
    fun `카메라로 바코드를 읽으면 입력한 코드처럼 입고 대기 발주를 찾는다`() = runTest {
        viewModel.onBarcodeScanned("BRK-PAD-FR-001")
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
    }

    @Test
    fun `카메라로 읽은 부품이 발주에 없으면 입력 창을 열지 않고 안내를 남긴다`() = runTest {
        viewModel.onBarcodeScanned("ENG-OIL-5W30-1L")
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertFalse(state.isCodeInputOpen)
        assertEquals("입고 대기 중인 발주에 없는 부품입니다", state.codeError)
    }

    @Test
    fun `찾는 중에 카메라가 다른 바코드를 읽어도 넘긴다`() = runTest {
        viewModel.onBarcodeScanned("BRK-PAD-FR-001")
        // 조회가 끝나기 전(advanceUntilIdle 전)에 다른 바코드가 들어온다.
        viewModel.onBarcodeScanned("ENG-OIL-5W30-1L")
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
    }

    @Test
    fun `코드를 비운 채 찾으면 입력 안내를 보여 준다`() = runTest {
        scan("  ")

        assertEquals("부품 코드를 입력해 주세요", state.codeError)
        assertEquals(ScanInStep.Scan, state.step)
    }

    @Test
    fun `등록되지 않은 부품이면 안내하고 스캔 단계에 머문다`() = runTest {
        scan("NO-SUCH-CODE")

        assertEquals("등록되지 않은 부품입니다. 코드를 다시 확인해 주세요", state.codeError)
        assertEquals(ScanInStep.Scan, state.step)
    }

    @Test
    fun `부품을 찾다가 연결이 끊기면 네트워크를 확인하라고 안내한다`() = runTest {
        viewModel = createViewModel(fakes.salesOrders, items = DisconnectedItems())

        scan("BRK-PAD-FR-001")

        assertEquals("서버에 연결할 수 없습니다. 네트워크를 확인해 주세요", state.codeError)
        assertEquals(ScanInStep.Scan, state.step)
    }

    @Test
    fun `발주를 열다가 연결이 끊기면 네트워크를 확인하라고 안내한다`() = runTest {
        viewModel = createViewModel(DisconnectedOrderRepository(fakes.salesOrders), soNumber = "SO-2026-0003")
        advanceUntilIdle()

        assertEquals("서버에 연결할 수 없습니다. 네트워크를 확인해 주세요", state.message)
        assertEquals(ScanInStep.Scan, state.step)
    }

    @Test
    fun `사용 중지 부품이면 안내하고 스캔 단계에 머문다`() = runTest {
        scan("OIL-FLT-OLD-01")

        assertEquals("사용이 중지된 부품입니다. 관리자에게 문의해 주세요", state.codeError)
        assertEquals(ScanInStep.Scan, state.step)
    }

    @Test
    fun `입고 대기 발주에 없는 부품이면 안내한다`() = runTest {
        scan("ENG-OIL-5W30-1L")

        assertEquals("입고 대기 중인 발주에 없는 부품입니다", state.codeError)
        assertEquals(ScanInStep.Scan, state.step)
    }

    @Test
    fun `창고 목록에서 첫 지점 창고가 아니라 내 지점 창고로 받는다`() = runTest {
        viewModel = createViewModel(fakes.salesOrders, inventory = OtherBranchFirstInventory(fakes.inventory))

        scan("BRK-PAD-FR-001")

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("WH-BR-001", state.warehouse?.code)
    }

    @Test
    fun `서버에 입고 확인 API가 없으면 도착 확정을 막고 확인 창을 열지 않는다`() = runTest {
        viewModel = createViewModel(NotReadySalesOrders(fakes.salesOrders))
        scan("BRK-PAD-FR-001")
        assertEquals(ScanInStep.Confirm, state.step)

        viewModel.onSubmitClick()

        assertFalse(state.canReceive)
        assertFalse(state.canSubmit)
        assertFalse(state.isConfirmDialogOpen)
    }

    @Test
    fun `발주가 하나면 바로 도착 확인으로 가고 스캔한 줄에 확인 표시를 한다`() = runTest {
        scan("BRK-PAD-FR-001")

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
        assertEquals("WH-BR-001", state.warehouse?.code)
        assertEquals(LocalDate.of(2026, 12, 6), state.receivedDate)
        assertEquals(setOf(2), state.checkedLineNos)
        assertEquals(1, state.uncheckedCount)
        assertEquals(18, state.totalReceived)
        assertFalse(state.hasDiscrepancy)
    }

    @Test
    fun `발주가 여러 건이면 발주 선택으로 가고 고른 발주를 연다`() = runTest {
        viewModel = createViewModel(TwoOrdersRepository(fakes.salesOrders))
        scan("BRK-PAD-FR-001")
        assertEquals(ScanInStep.SelectOrder, state.step)
        assertEquals(2, state.orderOptions.size)

        viewModel.onOrderSelect("SO-2026-0003")
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
        assertEquals(setOf(2), state.checkedLineNos)
    }

    @Test
    fun `같은 발주의 다른 부품을 스캔하면 확인 표시가 늘고 다른 발주 부품이면 안내한다`() = runTest {
        scan("BRK-PAD-FR-001")

        viewModel.onScanMoreClick()
        scan("BAT-12V-60")
        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals(setOf(1, 2), state.checkedLineNos)

        viewModel.onScanMoreClick()
        scan("BRK-PAD-RR-001")
        assertEquals(ScanInStep.Scan, state.step)
        assertEquals("이 발주에 없는 부품입니다", state.codeError)
    }

    @Test
    fun `도착 수량은 0과 승인 수량 사이에서만 바뀐다`() = runTest {
        scan("BRK-PAD-FR-001")

        viewModel.onIncrease(2)
        assertEquals(8, state.receivedQuantities[2])

        repeat(10) { viewModel.onDecrease(2) }
        assertEquals(0, state.receivedQuantities[2])
        assertEquals(1, state.discrepancyCount)
    }

    @Test
    fun `직접 입력한 도착 수량이 승인 수량보다 많으면 안내하고 확정을 막는다`() = runTest {
        scan("BRK-PAD-FR-001")
        val line = state.lines.last()

        viewModel.onQuantityChange(line.lineNo, 9)

        assertEquals("승인 수량 8 SET까지 입력할 수 있습니다", state.quantityErrorOf(line))
        viewModel.onReasonSelect(DiscrepancyReason.OTHER)
        viewModel.onMemoChange("확인 필요")
        viewModel.onSubmitClick()
        assertFalse(state.isConfirmDialogOpen)

        viewModel.onDecrease(line.lineNo)
        assertEquals(8, state.receivedQuantityOf(line))
        viewModel.onSubmitClick()
        assertTrue(state.isConfirmDialogOpen)
    }

    @Test
    fun `도착 수량은 0도 입력할 수 있다`() = runTest {
        scan("BRK-PAD-FR-001")
        val line = state.lines.last()

        viewModel.onQuantityChange(line.lineNo, 0)

        assertNull(state.quantityErrorOf(line))
        assertTrue(state.canSubmit)
        assertTrue(state.hasDiscrepancy)
    }

    @Test
    fun `도착 수량이 다른데 사유 없이 확정하면 사유 안내를 보여 주고 확인 창을 열지 않는다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onDecrease(2)

        viewModel.onSubmitClick()

        assertEquals("도착 수량이 다른 부품이 있습니다. 차이 사유를 골라 주세요", state.reasonError)
        assertFalse(state.isConfirmDialogOpen)
    }

    @Test
    fun `차이 사유가 기타인데 메모가 없으면 메모 안내를 보여 준다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onDecrease(2)
        viewModel.onReasonSelect(DiscrepancyReason.OTHER)

        viewModel.onSubmitClick()

        assertEquals("사유가 기타면 메모를 적어 주세요", state.memoError)
        assertFalse(state.isConfirmDialogOpen)
    }

    @Test
    fun `수량이 모두 같으면 사유 없이 확정하고 지점 재고가 는다`() = runTest {
        scan("BRK-PAD-FR-001")

        viewModel.onSubmitClick()
        assertTrue(state.isConfirmDialogOpen)
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanInStep.Done, state.step)
        assertEquals("SO-2026-0003", state.result?.soNumber)
        assertEquals(16, fakes.inventory.getStock("BRK-PAD-FR-001", "WH-BR-001").currentQuantity)
        assertEquals(1, fakes.inventory.getMobileSummary().awaitingReceiptCount)
    }

    @Test
    fun `다른 사용자가 먼저 처리했으면 안내하고 처음 스캔으로 돌아간다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onSubmitClick()
        // 같은 지점의 다른 정비사가 먼저 확정했다.
        fakes.salesOrders.receive(
            "SO-2026-0003",
            ReceiveRequest(LocalDate.of(2026, 12, 6), null, null, listOf(ReceiveLine(1, 10), ReceiveLine(2, 8))),
            idempotencyKey = "other",
        )

        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
        assertEquals("이미 입고됐거나 취소된 발주입니다", state.message)
    }

    @Test
    fun `확정 중에 다시 스캔을 눌러도 무시하고 확정 결과를 보여 준다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        assertTrue(state.isSubmitting)

        viewModel.onRescan()
        advanceUntilIdle()

        assertEquals(ScanInStep.Done, state.step)
    }

    @Test
    fun `다시 스캔하면 발주와 입력을 모두 지운다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onDecrease(2)

        viewModel.onRescan()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
        assertTrue(state.receivedQuantities.isEmpty())
    }

    @Test
    fun `고친 내용이 있을 때만 나가기 전에 확인 창을 연다`() = runTest {
        scan("BRK-PAD-FR-001")
        assertTrue(viewModel.onLeaveRequest())
        assertFalse(state.isLeaveDialogOpen)

        viewModel.onQuantityChange(2, 5)
        assertFalse(viewModel.onLeaveRequest())
        assertTrue(state.isLeaveDialogOpen)

        viewModel.onLeaveDismiss()
        assertFalse(state.isLeaveDialogOpen)
        assertEquals(5, state.receivedQuantities[2])
    }

    @Test
    fun `메모만 적어도 나가기 전에 확인한다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onMemoChange("포장 젖음")

        assertFalse(viewModel.onLeaveRequest())
    }

    @Test
    fun `확정 중에는 나가지 않고 확인 창도 열지 않는다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onSubmitClick()
        viewModel.onConfirm()

        assertFalse(viewModel.onLeaveRequest())
        assertFalse(state.isLeaveDialogOpen)
    }

    @Test
    fun `확정 중에는 도착 수량과 사유와 메모를 바꿀 수 없다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onDecrease(2)
        viewModel.onReasonSelect(DiscrepancyReason.DAMAGED)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        assertTrue(state.isSubmitting)

        viewModel.onIncrease(2)
        viewModel.onQuantityChange(2, 3)
        viewModel.onReasonSelect(DiscrepancyReason.OTHER)
        viewModel.onMemoChange("바뀐 메모")
        advanceUntilIdle()

        assertEquals(ScanInStep.Done, state.step)
        assertEquals(7, state.result?.lines?.last()?.receivedQuantity)
        assertEquals(7, state.receivedQuantities[2])
        assertEquals(DiscrepancyReason.DAMAGED, state.discrepancyReason)
        assertEquals("", state.memo)
    }

    @Test
    fun `확정 중에는 다음 부품 스캔으로 가지 않는다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onSubmitClick()
        viewModel.onConfirm()

        viewModel.onScanMoreClick()
        assertEquals(ScanInStep.Confirm, state.step)
        advanceUntilIdle()

        assertEquals(ScanInStep.Done, state.step)
    }

    @Test
    fun `결과를 모르는 실패 뒤에는 입력을 잠그고 처음과 같은 내용으로 다시 확정한다`() = runTest {
        val repository = PendingOnceRepository(fakes.salesOrders)
        viewModel = createViewModel(repository)
        scan("BRK-PAD-FR-001")
        viewModel.onDecrease(2)
        viewModel.onReasonSelect(DiscrepancyReason.DAMAGED)
        viewModel.onMemoChange("박스 파손")

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        assertEquals("처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 확정해 주세요", state.message)
        assertTrue(state.isInputLocked)

        // 잠긴 동안에는 수량·사유·메모가 바뀌지 않는다.
        viewModel.onIncrease(2)
        viewModel.onReasonSelect(DiscrepancyReason.MISSING)
        viewModel.onMemoChange("바꾼 메모")
        assertEquals(DiscrepancyReason.DAMAGED to "박스 파손", state.discrepancyReason to state.memo)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals("처음 보낸 내용 그대로", repository.requests[0], repository.requests[1])
        assertEquals(repository.keys[0], repository.keys[1])
        assertEquals(ScanInStep.Done, state.step)
        assertEquals(7, state.result?.lines?.last()?.receivedQuantity)
    }

    @Test
    fun `처음 확정한 내용과 다르다는 응답이면 안내하고 입력은 잠그지 않는다`() = runTest {
        viewModel = createViewModel(FailingReceiveRepository(fakes.salesOrders, ErrorCode.STOCK_COMMAND_BUSY, status = 409))
        scan("BRK-PAD-FR-001")

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals("입고를 처리하는 중인 발주입니다. 처음 확정한 수량·사유·메모로 다시 확정해 주세요", state.message)
        assertFalse(state.isInputLocked)
        viewModel.onDecrease(2)
        assertEquals(7, state.receivedQuantityOf(state.lines.last()))
    }

    @Test
    fun `다른 사람이 먼저 도착을 확인했으면 처음으로 돌아가 안내한다`() = runTest {
        viewModel = createViewModel(FailingReceiveRepository(fakes.salesOrders, ErrorCode.ALREADY_RECEIVED, status = 409))
        scan("BRK-PAD-FR-001")

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
        assertEquals("이미 입고됐거나 취소된 발주입니다", state.message)
    }

    @Test
    fun `연동 서버에 잠시 닿지 못하면 입력을 그대로 두고 잠근다`() = runTest {
        viewModel = createViewModel(FailingReceiveRepository(fakes.salesOrders, ErrorCode.UPSTREAM_UNAVAILABLE, status = 503))
        scan("BRK-PAD-FR-001")
        viewModel.onDecrease(2)
        viewModel.onReasonSelect(DiscrepancyReason.DAMAGED)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals(DiscrepancyReason.DAMAGED, state.discrepancyReason)
        assertFalse(state.isSubmitting)
        assertEquals("처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 확정해 주세요", state.message)
        assertTrue(state.isInputLocked)
    }

    @Test
    fun `서버 오류나 읽지 못한 응답도 결과를 모르므로 입력을 잠근다`() = runTest {
        // 서버 500, 본문을 읽지 못한 502·504, 모양이 다른 성공 응답(status 0)
        val failures = listOf(
            ErrorCode.INTERNAL_ERROR to 500,
            ErrorCode.UNKNOWN to 502,
            ErrorCode.UNKNOWN to 504,
            ErrorCode.UNKNOWN to 0,
        )
        failures.forEach { (code, status) ->
            viewModel = createViewModel(FailingReceiveRepository(fakes.salesOrders, code, status))
            scan("BRK-PAD-FR-001")

            viewModel.onSubmitClick()
            viewModel.onConfirm()
            advanceUntilIdle()

            assertTrue("$code $status", state.isInputLocked)
            assertEquals("처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 확정해 주세요", state.message)
        }
    }

    @Test
    fun `다른 발주를 입고하러 처음으로 돌아가면 잠금이 풀린다`() = runTest {
        viewModel = createViewModel(FailingReceiveRepository(fakes.salesOrders, ErrorCode.NETWORK_ERROR, status = 0))
        scan("BRK-PAD-FR-001")
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        assertTrue(state.isInputLocked)

        viewModel.onRescan()

        assertFalse(state.isInputLocked)
    }

    @Test
    fun `도착을 확정하면 재고가 바뀌었다고 알린다`() = runTest {
        // 서버 입고처럼 재고 저장소를 직접 바꾸지 않는 발주 저장소
        viewModel = createViewModel(ServerLikeReceiveRepository(fakes.salesOrders))
        val changes = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { fakes.inventory.stockChanges.collect { changes += it } }
        scan("BRK-PAD-FR-001")

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanInStep.Done, state.step)
        assertEquals(1, changes.size)
    }

    @Test
    fun `부품을 찾는 중에 처음으로 돌아가면 그 조회 결과를 반영하지 않는다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onScanMoreClick()
        viewModel.onCodeInputClick()
        viewModel.onCodeChange("BAT-12V-60")
        viewModel.onCodeSubmit()
        assertTrue(state.isLookingUp)

        viewModel.onRescan()
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
    }

    @Test
    fun `발주를 여는 중에 처음으로 돌아가면 발주를 열지 않는다`() = runTest {
        viewModel = createViewModel(TwoOrdersRepository(fakes.salesOrders))
        scan("BRK-PAD-FR-001")
        viewModel.onOrderSelect("SO-2026-0003")
        assertTrue(state.isLookingUp)

        viewModel.onRescan()
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
    }

    @Test
    fun `코드 입력 창을 닫으면 진행 중인 조회 결과를 반영하지 않는다`() = runTest {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange("BRK-PAD-FR-001")
        viewModel.onCodeSubmit()
        assertTrue(state.isLookingUp)

        viewModel.onCodeInputDismiss()
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
        assertFalse(state.isLookingUp)
    }

    @Test
    fun `도착 확인으로 돌아가면 진행 중인 조회 결과를 반영하지 않는다`() = runTest {
        scan("BRK-PAD-FR-001")
        viewModel.onScanMoreClick()
        viewModel.onCodeInputClick()
        viewModel.onCodeChange("BAT-12V-60")
        viewModel.onCodeSubmit()

        viewModel.onBackToConfirm()
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals(setOf(2), state.checkedLineNos)
        assertFalse(state.isLookingUp)
    }

    @Test
    fun `발주 번호를 받아 열면 스캔 없이 그 발주의 도착 확인으로 간다`() = runTest {
        viewModel = createViewModel(fakes.salesOrders, soNumber = "SO-2026-0003")
        assertTrue(state.isLookingUp)
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
        assertTrue(state.isOpenedFromOrder)
        assertFalse(state.isLookingUp)
        // 스캔하지 않아서 확인 표시한 줄은 없다.
        assertTrue(state.checkedLineNos.isEmpty())
    }

    @Test
    fun `발주를 바로 여는 중에는 코드 입력 창을 열지 않는다`() = runTest {
        viewModel = createViewModel(fakes.salesOrders, soNumber = "SO-2026-0003")

        // 창이 열리면 "취소"가 발주 열기까지 멈춘다.
        viewModel.onCodeInputClick()
        assertFalse(state.isCodeInputOpen)
        advanceUntilIdle()

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
    }

    @Test
    fun `받은 발주가 입고 대기가 아니면 안내하고 처음 스캔으로 간다`() = runTest {
        viewModel = createViewModel(fakes.salesOrders, soNumber = "SO-2026-0001")
        advanceUntilIdle()

        assertEquals(ScanInStep.Scan, state.step)
        assertNull(state.order)
        assertEquals("이미 입고됐거나 취소된 발주입니다", state.message)
    }

    /** 같은 부품이 든 입고 대기 발주가 두 건인 상황을 만든다. 나머지는 목업 그대로다. */
    private class TwoOrdersRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        override suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary> =
            listOf("SO-2026-0002", "SO-2026-0003").map { fake.getOrder(it).toSummary(LocalDate.of(2026, 12, 6)) }
    }

    /** 발주 상세를 부르면 연결 오류를 낸다. 나머지는 목업 그대로다. */
    private class DisconnectedOrderRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        override suspend fun getOrder(soNumber: String): SalesOrder =
            throw ApiException(0, ErrorCode.NETWORK_ERROR, "서버에 연결할 수 없습니다.")
    }

    /** 첫 확정에 "결과 모름(503)"으로 답하고, 보낸 내용과 키를 모두 기록한다. 나머지는 목업 그대로다. */
    private class PendingOnceRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        val keys = mutableListOf<String>()
        val requests = mutableListOf<ReceiveRequest>()
        var failNext = true

        override suspend fun receive(soNumber: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder {
            keys += idempotencyKey
            requests += request
            if (failNext) {
                failNext = false
                throw ApiException(503, ErrorCode.STOCK_RESULT_PENDING, "재고 반영 결과를 기다리는 중입니다.")
            }
            return fake.receive(soNumber, request, idempotencyKey)
        }
    }

    /** 도착 확정에 [code] 오류로 답한다. 나머지는 목업 그대로다. */
    private class FailingReceiveRepository(
        private val fake: SalesOrderRepository,
        private val code: String,
        private val status: Int,
    ) : SalesOrderRepository by fake {
        override suspend fun receive(soNumber: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder =
            throw ApiException(status, code, "실패")
    }

    /** 서버처럼 발주만 입고 완료로 돌려주고 목업 재고는 건드리지 않는다. */
    private class ServerLikeReceiveRepository(
        private val fake: SalesOrderRepository,
    ) : SalesOrderRepository by fake {
        override suspend fun receive(soNumber: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder =
            fake.getOrder(soNumber).copy(status = SalesOrderStatus.RECEIVED)
    }

    @Test
    fun `하이픈 없이 소문자로 입력해도 입고 대기 발주를 찾는다`() = runTest {
        scan("brkpadfr001")

        assertEquals(ScanInStep.Confirm, state.step)
        assertEquals("SO-2026-0003", state.order?.soNumber)
    }
}
