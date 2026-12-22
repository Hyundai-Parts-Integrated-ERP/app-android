package com.allright.app.feature.scan

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.UsageReason
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.testing.DisconnectedItems
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.OtherBranchFirstInventory
import com.allright.app.testing.StubAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanOutViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val inventoryRepository = FakeStockAndOrders().inventory
    private var viewModel = ScanOutViewModel(FakeItemRepository(), inventoryRepository, StubAuthRepository())

    private val state get() = viewModel.uiState.value

    /** 코드 입력 창을 열고 [code]를 넣어 찾는다. */
    private fun TestScope.findItem(code: String) {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange(code)
        viewModel.onCodeSubmit()
        advanceUntilIdle()
    }

    @Test
    fun `카메라로 바코드를 읽으면 입력한 코드처럼 찾아 출고 확인으로 넘어간다`() = runTest {
        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()

        assertEquals(ScanOutStep.Confirm, state.step)
        assertEquals("BRK-PAD-RR-001", state.item?.sku)
    }

    @Test
    fun `카메라로 읽은 부품이 없으면 입력 창을 열지 않고 안내를 남긴다`() = runTest {
        viewModel.onBarcodeScanned("2000000009999")
        advanceUntilIdle()

        assertEquals(ScanOutStep.Scan, state.step)
        assertFalse(state.isCodeInputOpen)
        assertEquals("등록되지 않은 부품입니다. 코드를 다시 확인해 주세요", state.codeError)
    }

    @Test
    fun `입력 창이 열려 있으면 카메라로 읽은 바코드는 넘긴다`() = runTest {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange("BRK")

        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()

        assertEquals(ScanOutStep.Scan, state.step)
        assertEquals("BRK", state.code)
    }

    @Test
    fun `코드를 비운 채 찾으면 입력 안내를 보여 준다`() = runTest {
        findItem("  ")

        assertEquals("부품 코드를 입력해 주세요", state.codeError)
        assertEquals(ScanOutStep.Scan, state.step)
    }

    @Test
    fun `등록되지 않은 코드면 안내하고 스캔 단계에 머문다`() = runTest {
        findItem("NO-SUCH-CODE")

        assertEquals("등록되지 않은 부품입니다. 코드를 다시 확인해 주세요", state.codeError)
        assertEquals(ScanOutStep.Scan, state.step)
    }

    @Test
    fun `부품을 찾다가 연결이 끊기면 네트워크를 확인하라고 안내한다`() = runTest {
        viewModel = ScanOutViewModel(DisconnectedItems(), inventoryRepository, StubAuthRepository())

        findItem("BRK-PAD-RR-001")

        assertEquals("서버에 연결할 수 없습니다. 네트워크를 확인해 주세요", state.codeError)
        assertEquals(ScanOutStep.Scan, state.step)
    }

    @Test
    fun `사용 중지 부품은 찾아도 출고로 넘어가지 않는다`() = runTest {
        findItem("OIL-FLT-OLD-01")

        assertEquals("사용이 중지된 부품이라 출고할 수 없습니다", state.codeError)
        assertEquals(ScanOutStep.Scan, state.step)
    }

    @Test
    fun `부품을 찾으면 지점 창고 현재고와 함께 출고 확인으로 넘어간다`() = runTest {
        findItem("2000000000022")

        assertEquals(ScanOutStep.Confirm, state.step)
        assertEquals("BRK-PAD-RR-001", state.item?.sku)
        assertEquals("WH-BR-001", state.stock?.warehouseCode)
        assertEquals(12, state.availableQuantity)
        assertEquals(1, state.quantity)
    }

    @Test
    fun `창고 목록에서 첫 지점 창고가 아니라 내 지점 창고의 재고를 불러온다`() = runTest {
        viewModel = ScanOutViewModel(FakeItemRepository(), OtherBranchFirstInventory(inventoryRepository), StubAuthRepository())

        findItem("BRK-PAD-RR-001")

        assertEquals(ScanOutStep.Confirm, state.step)
        assertEquals("WH-BR-001", state.stock?.warehouseCode)
    }

    @Test
    fun `수량은 1과 현재고 사이에서만 바뀐다`() = runTest {
        findItem("BRK-PAD-RR-001")

        viewModel.onDecrease()
        assertEquals(1, state.quantity)

        repeat(20) { viewModel.onIncrease() }
        assertEquals(12, state.quantity)
        assertEquals(0, state.quantityAfter)
    }

    @Test
    fun `직접 입력한 수량이 현재고보다 많으면 안내하고 등록을 막는다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)

        viewModel.onQuantityChange(15)

        assertEquals(15, state.quantity)
        assertEquals("최대 12 SET까지 출고할 수 있습니다", state.quantityError)
        viewModel.onSubmitClick()
        assertFalse(state.isConfirmDialogOpen)

        viewModel.onQuantityChange(12)
        assertNull(state.quantityError)
        viewModel.onSubmitClick()
        assertTrue(state.isConfirmDialogOpen)
    }

    @Test
    fun `0을 입력하면 안내하고 등록을 막는다`() = runTest {
        findItem("BRK-PAD-RR-001")

        viewModel.onQuantityChange(0)

        assertEquals("1 SET 이상 입력해 주세요", state.quantityError)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `현재고보다 많이 입력한 뒤 줄이면 현재고로 맞춘다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onQuantityChange(99)

        viewModel.onDecrease()

        assertEquals(12, state.quantity)
    }

    @Test
    fun `재고가 0인 부품은 출고 등록을 할 수 없다`() = runTest {
        findItem("ENG-OIL-5W30-1L")

        assertTrue(state.isOutOfStock)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `사유 없이 등록하면 사유 안내를 보여 주고 확인 창을 열지 않는다`() = runTest {
        findItem("BRK-PAD-RR-001")

        viewModel.onSubmitClick()

        assertEquals("사용 사유를 골라 주세요", state.reasonError)
        assertFalse(state.isConfirmDialogOpen)
    }

    @Test
    fun `사유가 기타인데 메모가 없으면 메모 안내를 보여 준다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.OTHER)

        viewModel.onSubmitClick()

        assertEquals("사유가 기타면 메모를 적어 주세요", state.memoError)
        assertFalse(state.isConfirmDialogOpen)
    }

    @Test
    fun `확인 후 등록하면 완료 단계로 가고 재고가 줄어든다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onIncrease()
        viewModel.onReasonSelect(UsageReason.REPAIR)

        viewModel.onSubmitClick()
        assertTrue(state.isConfirmDialogOpen)
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Done, state.step)
        assertEquals(-2, state.result?.movement?.quantity)
        assertEquals(10, state.result?.stock?.currentQuantity)
    }

    @Test
    fun `응답을 받지 못한 출고를 다시 등록하면 같은 작업 키를 보내 재고가 한 번만 줄어든다`() = runTest {
        val inventory = RecordingOutboundInventory(inventoryRepository, loseFirstResponse = true)
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        assertEquals(ScanOutStep.Confirm, state.step)
        // 서버가 출고했는지 모르므로 처음부터 다시 스캔하지 않고 같은 내용으로 다시 등록하게 한다.
        assertEquals("처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 등록해 주세요", state.message)
        assertTrue(state.isInputLocked)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Done, state.step)
        assertEquals(1, inventory.keys.distinct().size)
        assertEquals(11, state.result?.stock?.currentQuantity)
    }

    @Test
    fun `출고를 마치고 같은 부품을 또 출고하면 새 작업 키를 쓴다`() = runTest {
        val inventory = RecordingOutboundInventory(inventoryRepository)
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        repeat(2) {
            viewModel.onRescan()
            findItem("BRK-PAD-RR-001")
            viewModel.onReasonSelect(UsageReason.REPAIR)
            viewModel.onSubmitClick()
            viewModel.onConfirm()
            advanceUntilIdle()
        }

        assertEquals(2, inventory.keys.distinct().size)
        assertEquals(10, state.result?.stock?.currentQuantity)
    }

    @Test
    fun `그 사이 재고가 줄어 부족하면 현재고를 다시 불러오고 수량을 맞춘다`() = runTest {
        findItem("BRK-PAD-RR-001")
        repeat(11) { viewModel.onIncrease() } // 12개
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        // 다른 정비사가 먼저 10개를 꺼냈다.
        inventoryRepository.fieldOutbound(
            FieldOutboundRequest("BRK-PAD-RR-001", "WH-BR-001", 10, UsageReason.REPAIR, null, null),
            idempotencyKey = "other",
        )

        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Confirm, state.step)
        assertEquals(2, state.availableQuantity)
        assertEquals(2, state.quantity)
        assertNotNull(state.message)
    }

    @Test
    fun `등록 중에 다시 스캔을 눌러도 무시하고 등록 결과를 보여 준다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        assertTrue(state.isSubmitting)

        viewModel.onRescan()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Done, state.step)
        assertEquals("BRK-PAD-RR-001", state.item?.sku)
    }

    @Test
    fun `다시 스캔하면 입력한 내용을 모두 지우고 스캔 단계로 돌아간다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)

        viewModel.onRescan()

        assertEquals(ScanOutStep.Scan, state.step)
        assertNull(state.item)
        assertNull(state.reason)
    }

    @Test
    fun `고친 내용이 있을 때만 나가기 전에 확인 창을 연다`() = runTest {
        findItem("BRK-PAD-RR-001")
        assertTrue(viewModel.onLeaveRequest())
        assertFalse(state.isLeaveDialogOpen)

        viewModel.onQuantityChange(3)
        assertFalse(viewModel.onLeaveRequest())
        assertTrue(state.isLeaveDialogOpen)

        viewModel.onLeaveDismiss()
        assertFalse(state.isLeaveDialogOpen)
        assertEquals(3, state.quantity)
    }

    @Test
    fun `사유나 작업번호나 메모만 적어도 나가기 전에 확인한다`() = runTest {
        val edits = listOf<() -> Unit>(
            { viewModel.onReasonSelect(UsageReason.REPAIR) },
            { viewModel.onWorkOrderNoChange("12가 3456") },
            { viewModel.onMemoChange("메모") },
        )
        edits.forEach { edit ->
            viewModel.onRescan()
            findItem("BRK-PAD-RR-001")
            edit()

            assertFalse(viewModel.onLeaveRequest())
        }
    }

    @Test
    fun `등록 중에는 나가지 않고 확인 창도 열지 않는다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()

        assertFalse(viewModel.onLeaveRequest())
        assertFalse(state.isLeaveDialogOpen)
    }

    @Test
    fun `코드 입력 창을 닫으면 진행 중인 조회 결과를 반영하지 않는다`() = runTest {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange("BRK-PAD-RR-001")
        viewModel.onCodeSubmit()
        assertTrue(state.isLookingUp)

        viewModel.onCodeInputDismiss()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Scan, state.step)
        assertNull(state.item)
        assertFalse(state.isLookingUp)
    }

    @Test
    fun `다시 스캔하면 진행 중인 조회 결과를 반영하지 않는다`() = runTest {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange("BRK-PAD-RR-001")
        viewModel.onCodeSubmit()

        viewModel.onRescan()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Scan, state.step)
        assertNull(state.item)
    }

    @Test
    fun `등록 중에는 수량과 사유와 작업번호와 메모를 바꿀 수 없다`() = runTest {
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        assertTrue(state.isSubmitting)

        viewModel.onIncrease()
        viewModel.onQuantityChange(5)
        viewModel.onReasonSelect(UsageReason.OTHER)
        viewModel.onWorkOrderNoChange("12가 3456")
        viewModel.onMemoChange("바뀐 메모")
        advanceUntilIdle()

        assertEquals(ScanOutStep.Done, state.step)
        assertEquals(-1, state.result?.movement?.quantity)
        assertEquals(1, state.quantity)
        assertEquals(UsageReason.REPAIR, state.reason)
        assertEquals("", state.workOrderNo)
        assertEquals("", state.memo)
    }

    @Test
    fun `결과를 모르는 실패 뒤에는 입력을 바꿀 수 없고 처음 내용으로 다시 등록한다`() = runTest {
        val inventory = RecordingOutboundInventory(inventoryRepository, loseFirstResponse = true)
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        viewModel.onIncrease()
        viewModel.onQuantityChange(5)
        viewModel.onReasonSelect(UsageReason.OTHER)
        viewModel.onWorkOrderNoChange("12가 3456")
        viewModel.onMemoChange("바뀐 메모")
        assertEquals(1, state.quantity)
        assertEquals(UsageReason.REPAIR, state.reason)
        assertEquals("" to "", state.workOrderNo to state.memo)
        assertFalse(state.canDecrease || state.canIncrease)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Done, state.step)
        assertEquals(1, inventory.keys.distinct().size)
        assertEquals(11, state.result?.stock?.currentQuantity)
    }

    @Test
    fun `서버 오류로 결과를 모를 때도 입력을 잠그고 같은 내용으로 다시 등록하게 한다`() = runTest {
        val inventory = RecordingOutboundInventory(
            inventoryRepository,
            loseFirstResponse = true,
            firstError = ApiException(500, ErrorCode.INTERNAL_ERROR, "서버 오류"),
        )
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertTrue(state.isInputLocked)
        assertEquals("처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 등록해 주세요", state.message)
    }

    @Test
    fun `서버가 거절한 출고는 입력을 잠그지 않고 고쳐서 다시 등록할 수 있다`() = runTest {
        val inventory = RecordingOutboundInventory(
            inventoryRepository,
            rejectFirst = ApiException(403, ErrorCode.FORBIDDEN, "권한 없음"),
        )
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        assertFalse(state.isInputLocked)

        viewModel.onIncrease()
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertEquals(ScanOutStep.Done, state.step)
        assertEquals(2, inventory.keys.distinct().size)
        assertEquals(-2, state.result?.movement?.quantity)
    }

    @Test
    fun `잠긴 뒤 다시 등록했는데 서버가 거절하면 출고되지 않은 것이라 잠금을 푼다`() = runTest {
        val inventory = RecordingOutboundInventory(
            inventoryRepository,
            loseFirstResponse = true,
            rejectSecond = ApiException(409, ErrorCode.INSUFFICIENT_STOCK, "재고 부족"),
        )
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()
        assertTrue(state.isInputLocked)

        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertFalse(state.isInputLocked)
        assertTrue(state.canEdit)
    }

    @Test
    fun `본문을 읽지 못한 4xx도 서버가 거절한 것이라 입력을 잠그지 않는다`() = runTest {
        val inventory = RecordingOutboundInventory(
            inventoryRepository,
            rejectFirst = ApiException(400, ErrorCode.UNKNOWN, "알 수 없는 오류가 발생했습니다."),
        )
        viewModel = ScanOutViewModel(FakeItemRepository(), inventory, StubAuthRepository())
        findItem("BRK-PAD-RR-001")
        viewModel.onReasonSelect(UsageReason.REPAIR)
        viewModel.onSubmitClick()
        viewModel.onConfirm()
        advanceUntilIdle()

        assertFalse(state.isInputLocked)
        assertTrue(state.canEdit)
        assertEquals("일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요.", state.message)
    }

    /**
     * 보낸 작업 키를 모은다. [loseFirstResponse]면 첫 출고는 처리한 뒤 응답을 잃은 것처럼 [firstError]를 던진다.
     * [rejectFirst]·[rejectSecond]가 있으면 첫·두 번째 출고는 처리하지 않고 그 오류를 던진다(서버가 거절한 경우).
     */
    private class RecordingOutboundInventory(
        private val inventory: InventoryRepository,
        private val loseFirstResponse: Boolean = false,
        private val firstError: ApiException = ApiException(0, ErrorCode.NETWORK_ERROR, "서버에 연결할 수 없습니다."),
        private val rejectFirst: ApiException? = null,
        private val rejectSecond: ApiException? = null,
    ) : InventoryRepository by inventory {
        val keys = mutableListOf<String>()

        override suspend fun fieldOutbound(request: FieldOutboundRequest, idempotencyKey: String): FieldOutboundResult {
            keys += idempotencyKey
            if (rejectFirst != null && keys.size == 1) throw rejectFirst
            if (rejectSecond != null && keys.size == 2) throw rejectSecond
            val result = inventory.fieldOutbound(request, idempotencyKey)
            if (loseFirstResponse && keys.size == 1) throw firstError
            return result
        }
    }

    @Test
    fun `하이픈 없이 소문자로 입력해도 부품을 찾아 출고 확인으로 넘어간다`() = runTest {
        findItem("brkpadrr001")

        assertEquals(ScanOutStep.Confirm, state.step)
        assertEquals("BRK-PAD-RR-001", state.item?.sku)
    }
}
