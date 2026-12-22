package com.allright.app.feature.scan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveLine
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseType
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.item.ItemRepository
import com.allright.app.data.item.PartCodeCatalog
import com.allright.app.data.item.lookupPartCode
import com.allright.app.data.user.AuthRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** 도착 확인을 바로 열 발주 번호. 화면 경로(`ScanInRoute`)의 값 이름과 같아야 한다. 예: 발주 화면의 "입고 확인" */
const val SCAN_IN_SO_NUMBER_KEY = "soNumber"

/**
 * M-SCAN-IN. 부품 스캔 -> (발주 선택) -> 도착 확인 -> 완료를 한 ViewModel에서 이어 간다.
 * 부품을 스캔해 승인된 발주와 맞춰 보고 발주의 모든 줄을 한 번에 확정한다.
 * 발주 화면에서 발주 번호를 받아 열면 스캔 없이 그 발주의 도착 확인부터 시작한다.
 */
@HiltViewModel
class ScanInViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val itemRepository: ItemRepository,
    private val salesOrderRepository: SalesOrderRepository,
    private val inventoryRepository: InventoryRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
) : ViewModel() {
    /** 서버에 입고 확인 API가 없으면 false. 처음으로 돌아가도 그대로 둔다. */
    private val canReceive = salesOrderRepository.supportsReceive

    private val _uiState = MutableStateFlow(ScanInUiState(canReceive = canReceive))
    val uiState: StateFlow<ScanInUiState> = _uiState.asStateFlow()

    /** 수동 입력 창이 하이픈을 넣어 보여 주는 데 쓰는 부품 코드. 창을 처음 열 때 받는다. */
    private val partCodeCatalog = PartCodeCatalog(itemRepository)
    val partCodes: StateFlow<List<String>> = partCodeCatalog.codes

    /** 자기 지점 수신 창고. 처음 발주를 열 때 한 번 불러와 둔다. */
    private var warehouse: Warehouse? = null

    /** 발주를 고르기 전에 스캔한 부품. 발주를 열면 그 줄을 확인 표시한다. */
    private var scannedSku: String? = null

    /**
     * 마지막으로 보낸 도착 확정 요청과 그 키. 서버가 "처리 중"으로 답했을 때 같은 내용으로 다시 보내면 같은 키를 써서
     * 두 번 입고되지 않게 한다. 내용이 바뀌었으면 새 키를 쓴다(같은 키면 서버가 처음 내용으로 처리한다).
     */
    private var lastReceipt: Pair<ReceiveRequest, String>? = null

    /** 진행 중인 부품 조회나 발주 열기. 처음으로 돌아가면 취소해서 늦게 끝난 결과가 화면을 바꾸지 못하게 한다. */
    private var loadJob: Job? = null

    init {
        savedStateHandle.get<String>(SCAN_IN_SO_NUMBER_KEY)?.let { soNumber ->
            _uiState.update { it.copy(isLookingUp = true, isOpenedFromOrder = true) }
            loadJob = viewModelScope.launch { openOrder(soNumber) }
        }
    }

    /** 발주를 바로 여는 중에는 열지 않는다. 입력 창을 닫으면 찾는 중이던 조회와 함께 발주 열기도 멈추기 때문이다. */
    fun onCodeInputClick() {
        if (_uiState.value.isLookingUp) return
        partCodeCatalog.load(viewModelScope)
        _uiState.update { it.copy(isCodeInputOpen = true, codeError = null) }
    }

    /** 코드 입력 창의 "취소". 찾는 중이던 조회도 멈춘다. */
    fun onCodeInputDismiss() {
        cancelLoad()
        _uiState.update { it.copy(isCodeInputOpen = false, code = "", codeError = null, isLookingUp = false) }
    }

    fun onCodeChange(value: String) {
        _uiState.update { it.copy(code = value.take(MAX_CODE_LENGTH), codeError = null) }
    }

    /**
     * 카메라가 바코드를 읽으면 입력한 코드처럼 찾는다. 찾는 중이거나 입력 창이 열려 있으면 넘긴다.
     * 오류는 같은 [ScanInUiState.codeError]에 담기고, 입력 창이 닫혀 있으므로 화면은 카메라 아래에 보여 준다.
     */
    fun onBarcodeScanned(code: String) {
        val state = _uiState.value
        if (state.step != ScanInStep.Scan || state.isCodeInputOpen || state.isLookingUp) return
        _uiState.update { it.copy(code = code.take(MAX_CODE_LENGTH), codeError = null) }
        onCodeSubmit()
    }

    /**
     * 입력한 코드로 부품을 찾는다.
     * 발주를 열기 전이면 그 부품이 든 입고 대기 발주를 찾고, 연 뒤면 그 발주의 줄에 확인 표시를 한다.
     */
    fun onCodeSubmit() {
        val state = _uiState.value
        val code = state.code.trim()
        if (state.isLookingUp) return
        if (code.isEmpty()) {
            _uiState.update { it.copy(codeError = MESSAGE_CODE_REQUIRED) }
            return
        }
        _uiState.update { it.copy(isLookingUp = true, codeError = null) }

        loadJob = viewModelScope.launch {
            try {
                val item = itemRepository.lookupPartCode(code, partCodes.value)
                if (!item.active) {
                    _uiState.update { it.copy(isLookingUp = false, codeError = MESSAGE_INACTIVE_ITEM) }
                    return@launch
                }
                val order = _uiState.value.order
                if (order == null) findOrders(item.sku) else checkLine(order, item.sku)
            } catch (e: ApiException) {
                val error = when (e.code) {
                    ErrorCode.ITEM_NOT_FOUND -> MESSAGE_ITEM_NOT_FOUND
                    ErrorCode.NETWORK_ERROR -> MESSAGE_NETWORK
                    else -> MESSAGE_UNKNOWN
                }
                _uiState.update { it.copy(isLookingUp = false, codeError = error) }
            }
        }
    }

    /** 발주 선택 단계에서 발주 하나를 고른다. */
    fun onOrderSelect(soNumber: String) {
        if (_uiState.value.isLookingUp) return
        _uiState.update { it.copy(isLookingUp = true) }
        loadJob = viewModelScope.launch { openOrder(soNumber) }
    }

    /** 도착 확인에서 "다음 부품 스캔". 발주는 그대로 두고 스캔 단계로 간다. 확정 중에는 막는다. */
    fun onScanMoreClick() {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(step = ScanInStep.Scan, code = "", codeError = null) }
    }

    /** 발주를 연 뒤의 스캔 단계에서 도착 확인으로 돌아간다. 찾는 중이던 조회도 멈춘다. */
    fun onBackToConfirm() {
        cancelLoad()
        _uiState.update { it.copy(step = ScanInStep.Confirm, isCodeInputOpen = false, code = "", codeError = null, isLookingUp = false) }
    }

    fun onDecrease(lineNo: Int) {
        changeQuantity(lineNo, delta = -1)
    }

    fun onIncrease(lineNo: Int) {
        changeQuantity(lineNo, delta = 1)
    }

    /** 직접 입력한 도착 수량. 승인 수량보다 많아도 그대로 담고, 안내([ScanInUiState.quantityErrorOf])를 보여 주며 확정을 막는다. */
    fun onQuantityChange(lineNo: Int, quantity: Int) {
        _uiState.update { state ->
            if (!state.canEdit) state else state.copy(receivedQuantities = state.receivedQuantities + (lineNo to quantity))
        }
    }

    fun onReasonSelect(reason: DiscrepancyReason) {
        if (!_uiState.value.canEdit) return
        _uiState.update { it.copy(discrepancyReason = reason, reasonError = null, memoError = null) }
    }

    fun onMemoChange(value: String) {
        if (!_uiState.value.canEdit) return
        _uiState.update { it.copy(memo = value.take(MAX_MEMO_LENGTH), memoError = null) }
    }

    /** "도착 확정". 입력을 확인하고 문제가 없으면 확인 창을 연다. */
    fun onSubmitClick() {
        val state = _uiState.value
        if (!state.canSubmit) return
        val reason = state.discrepancyReason
        val reasonError = if (state.hasDiscrepancy && reason == null) MESSAGE_REASON_REQUIRED else null
        val memoError = if (state.hasDiscrepancy && reason == DiscrepancyReason.OTHER && state.memo.isBlank()) {
            MESSAGE_MEMO_REQUIRED
        } else {
            null
        }
        _uiState.update {
            it.copy(
                reasonError = reasonError,
                memoError = memoError,
                isConfirmDialogOpen = reasonError == null && memoError == null,
            )
        }
    }

    fun onConfirmDismiss() {
        _uiState.update { it.copy(isConfirmDialogOpen = false) }
    }

    /** 확인 창의 "확정". 발주의 모든 줄을 한 번에 보낸다. */
    fun onConfirm() {
        val state = _uiState.value
        val order = state.order ?: return
        val receivedDate = state.receivedDate ?: return
        if (!state.canSubmit) return
        _uiState.update { it.copy(isConfirmDialogOpen = false, isSubmitting = true) }

        val request = ReceiveRequest(
            receivedDate = receivedDate,
            discrepancyReason = if (state.hasDiscrepancy) state.discrepancyReason else null,
            memo = state.memo.trim().ifEmpty { null },
            lines = order.lines.map { ReceiveLine(it.lineNo, state.receivedQuantityOf(it)) },
        )
        val key = lastReceipt?.takeIf { it.first == request }?.second ?: UUID.randomUUID().toString()
        lastReceipt = request to key
        viewModelScope.launch {
            try {
                val result = salesOrderRepository.receive(order.soNumber, request, key)
                lastReceipt = null
                // 지점 재고는 Sales가 Inventory를 불러 바꿔서, 재고를 보여 주는 화면(홈·마이)에 직접 알린다.
                inventoryRepository.notifyStockChanged()
                _uiState.update { it.copy(isSubmitting = false, step = ScanInStep.Done, result = result) }
            } catch (e: ApiException) {
                handleSubmitError(e)
            }
        }
    }

    /**
     * 처음 스캔 단계로 돌아간다("다른 발주 입고", 도착 확인에서 [onLeaveRequest]를 거친 뒤로 가기).
     * 확정 중에는 막는다. 진행 중인 요청이 끝나면서 새 화면을 완료 화면으로 덮어쓰지 않게 하려는 것이다.
     */
    fun onRescan() {
        if (_uiState.value.isSubmitting) return
        reset()
    }

    /** 뒤로 가기. 고친 내용이 있으면 확인 창을 연다. 확정 중에는 막는다. 나가도 되면 true */
    fun onLeaveRequest(): Boolean {
        val state = _uiState.value
        if (state.isSubmitting) return false
        if (!state.hasInput) return true
        _uiState.update { it.copy(isLeaveDialogOpen = true) }
        return false
    }

    fun onLeaveDismiss() {
        _uiState.update { it.copy(isLeaveDialogOpen = false) }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }

    /** 부품이 든 입고 대기 발주를 찾는다. 하나면 바로 열고 여럿이면 고르게 한다. */
    private suspend fun findOrders(sku: String) {
        val orders = salesOrderRepository.getArrivalWaitingOrders(sku)
        scannedSku = sku
        when (orders.size) {
            0 -> _uiState.update { it.copy(isLookingUp = false, codeError = MESSAGE_NOT_IN_ORDERS) }
            1 -> openOrder(orders.single().soNumber)
            else -> _uiState.update {
                it.copy(
                    step = ScanInStep.SelectOrder,
                    orderOptions = orders,
                    isLookingUp = false,
                    isCodeInputOpen = false,
                    code = "",
                )
            }
        }
    }

    /** 발주 상세와 수신 창고를 불러와 도착 확인으로 간다. 도착 수량은 승인 수량으로 채운다. 입고 대기가 아니면 처음 스캔으로 돌아간다. */
    private suspend fun openOrder(soNumber: String) {
        try {
            val order = salesOrderRepository.getOrder(soNumber)
            // 발주 화면에서 연 사이에 다른 사용자가 확정했거나 본사가 취소했을 수 있다.
            if (order.status != SalesOrderStatus.ARRIVAL_WAITING) {
                reset(message = MESSAGE_ALREADY_PROCESSED)
                return
            }
            val warehouse = branchWarehouse()
            if (warehouse == null) {
                reset(message = MESSAGE_NO_WAREHOUSE)
                return
            }
            lastReceipt = null
            _uiState.update {
                it.copy(
                    step = ScanInStep.Confirm,
                    isLookingUp = false,
                    isCodeInputOpen = false,
                    code = "",
                    orderOptions = emptyList(),
                    order = order,
                    warehouse = warehouse,
                    receivedDate = LocalDate.now(clock),
                    receivedQuantities = order.lines.associate { line -> line.lineNo to line.quantity },
                    checkedLineNos = order.lines.filter { line -> line.sku == scannedSku }.map { line -> line.lineNo }.toSet(),
                )
            }
        } catch (e: ApiException) {
            val message = when (e.code) {
                ErrorCode.SALES_ORDER_NOT_FOUND -> MESSAGE_ORDER_NOT_FOUND
                ErrorCode.NETWORK_ERROR -> MESSAGE_NETWORK
                else -> MESSAGE_UNKNOWN
            }
            reset(message = message)
        }
    }

    /** 연 발주에 스캔한 부품이 있으면 그 줄을 확인 표시하고 도착 확인으로 돌아간다. */
    private fun checkLine(order: SalesOrder, sku: String) {
        val line = order.lines.firstOrNull { it.sku == sku }
        if (line == null) {
            _uiState.update { it.copy(isLookingUp = false, codeError = MESSAGE_NOT_IN_THIS_ORDER) }
            return
        }
        _uiState.update {
            it.copy(
                step = ScanInStep.Confirm,
                isLookingUp = false,
                isCodeInputOpen = false,
                code = "",
                checkedLineNos = it.checkedLineNos + line.lineNo,
            )
        }
    }

    /**
     * 도착 수량을 0과 승인 수량 사이에서 바꾼다. 확정 중이거나 첫 확정 내용으로만 다시 확정해야 하면 바꾸지 않는다
     * (보낸 내용과 화면이 달라지지 않게).
     */
    private fun changeQuantity(lineNo: Int, delta: Int) {
        _uiState.update { state ->
            if (!state.canEdit) return@update state
            val line = state.lines.firstOrNull { it.lineNo == lineNo } ?: return@update state
            val quantity = (state.receivedQuantityOf(line) + delta).coerceIn(0, line.quantity)
            state.copy(receivedQuantities = state.receivedQuantities + (lineNo to quantity))
        }
    }

    private suspend fun branchWarehouse(): Warehouse? {
        warehouse?.let { return it }
        // 서버는 소속과 관계없이 창고 전체를 주므로, 지점 사용자의 소속 코드(= 지점 창고 코드)로 고른다.
        val branchCode = authRepository.currentUser.value?.tenancyCode ?: return null
        return inventoryRepository.getWarehouses()
            .firstOrNull { it.code == branchCode && it.type == WarehouseType.BRANCH && it.active }
            .also { warehouse = it }
    }

    private fun handleSubmitError(e: ApiException) {
        when (e.code) {
            ErrorCode.INVALID_STATUS_TRANSITION, ErrorCode.ALREADY_RECEIVED -> reset(message = MESSAGE_ALREADY_PROCESSED)
            ErrorCode.SALES_ORDER_NOT_FOUND -> reset(message = MESSAGE_ORDER_NOT_FOUND)
            ErrorCode.DISCREPANCY_REASON_REQUIRED -> _uiState.update {
                it.copy(isSubmitting = false, reasonError = MESSAGE_REASON_REQUIRED)
            }
            ErrorCode.QUANTITY_EXCEEDS_APPROVED -> showSubmitMessage(MESSAGE_QUANTITY_EXCEEDED)
            // 서버가 첫 확정 내용을 저장했을 수 있다. 처음과 다른 내용은 받지 않아서 입력을 잠그고 같은 내용으로 다시 보내게 한다.
            in UNKNOWN_RESULT_CODES -> _uiState.update {
                it.copy(isSubmitting = false, isInputLocked = true, message = MESSAGE_RETRY_SAME)
            }
            // 처리 중이거나 처음 확정한 내용과 다르다. 다른 기기에서 먼저 확정했을 수 있어 입력은 잠그지 않는다.
            ErrorCode.STOCK_COMMAND_BUSY -> showSubmitMessage(MESSAGE_BUSY)
            ErrorCode.FORBIDDEN -> showSubmitMessage(MESSAGE_FORBIDDEN)
            else -> showSubmitMessage(MESSAGE_UNKNOWN)
        }
    }

    private fun showSubmitMessage(message: String) {
        _uiState.update { it.copy(isSubmitting = false, message = message) }
    }

    /** 진행 중인 부품 조회나 발주 열기를 멈춘다. 늦게 끝난 결과가 화면을 바꾸지 않게 한다. */
    private fun cancelLoad() {
        loadJob?.cancel()
        loadJob = null
    }

    private fun reset(message: String? = null) {
        cancelLoad()
        scannedSku = null
        lastReceipt = null
        _uiState.value = ScanInUiState(message = message, canReceive = canReceive)
    }

    private companion object {
        const val MAX_CODE_LENGTH = 50

        /** 화면 정의서 M-SCAN-IN: 메모 200자 */
        const val MAX_MEMO_LENGTH = 200

        const val MESSAGE_CODE_REQUIRED = "부품 코드를 입력해 주세요"
        const val MESSAGE_ITEM_NOT_FOUND = "등록되지 않은 부품입니다. 코드를 다시 확인해 주세요"
        const val MESSAGE_INACTIVE_ITEM = "사용이 중지된 부품입니다. 관리자에게 문의해 주세요"
        const val MESSAGE_NOT_IN_ORDERS = "입고 대기 중인 발주에 없는 부품입니다"
        const val MESSAGE_NOT_IN_THIS_ORDER = "이 발주에 없는 부품입니다"
        const val MESSAGE_NO_WAREHOUSE = "입고할 지점 창고가 없습니다. 관리자에게 문의해 주세요"
        const val MESSAGE_ORDER_NOT_FOUND = "발주를 찾을 수 없습니다. 다시 스캔해 주세요"
        const val MESSAGE_REASON_REQUIRED = "도착 수량이 다른 부품이 있습니다. 차이 사유를 골라 주세요"
        const val MESSAGE_MEMO_REQUIRED = "사유가 기타면 메모를 적어 주세요"
        /** 다른 사용자가 먼저 도착을 확정했거나 본사가 승인을 취소했다. */
        const val MESSAGE_ALREADY_PROCESSED = "이미 입고됐거나 취소된 발주입니다"
        const val MESSAGE_QUANTITY_EXCEEDED = "도착 수량이 승인 수량보다 많습니다. 다시 확인해 주세요"
        const val MESSAGE_RETRY_SAME = "처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 확정해 주세요"
        const val MESSAGE_BUSY = "입고를 처리하는 중인 발주입니다. 처음 확정한 수량·사유·메모로 다시 확정해 주세요"

        /**
         * 서버가 첫 확정 내용을 저장했는지 모르는 실패. 연동 서버 실패, 재고 반영 결과 모름, 저장 충돌, 연결 실패,
         * 서버 오류(500), 본문을 읽지 못한 응답(502·504 등)이다.
         */
        val UNKNOWN_RESULT_CODES = setOf(
            ErrorCode.UPSTREAM_UNAVAILABLE,
            ErrorCode.STOCK_RESULT_PENDING,
            ErrorCode.CONCURRENT_MODIFICATION,
            ErrorCode.NETWORK_ERROR,
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            ErrorCode.UNKNOWN,
        )
        const val MESSAGE_FORBIDDEN = "입고 권한이 없습니다"
        const val MESSAGE_NETWORK = "서버에 연결할 수 없습니다. 네트워크를 확인해 주세요"

        // 팀 공통 에러 정책의 문구
        const val MESSAGE_UNKNOWN = "일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요."
    }
}
