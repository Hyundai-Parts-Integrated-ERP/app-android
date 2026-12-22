package com.allright.app.feature.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseType
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.item.ItemRepository
import com.allright.app.data.item.PartCodeCatalog
import com.allright.app.data.item.lookupPartCode
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/**
 * M-SCAN-OUT. 부품 찾기 -> 출고 확인 -> 등록 완료를 한 ViewModel에서 이어 간다.
 * 부품은 카메라로 읽은 바코드([onBarcodeScanned])나 직접 입력한 코드([onCodeSubmit])로 찾고, 둘은 같은 조회를 쓴다.
 */
@HiltViewModel
class ScanOutViewModel @Inject constructor(
    private val itemRepository: ItemRepository,
    private val inventoryRepository: InventoryRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ScanOutUiState())
    val uiState: StateFlow<ScanOutUiState> = _uiState.asStateFlow()

    /** 수동 입력 창이 하이픈을 넣어 보여 주는 데 쓰는 부품 코드. 창을 처음 열 때 받는다. */
    private val partCodeCatalog = PartCodeCatalog(itemRepository)
    val partCodes: StateFlow<List<String>> = partCodeCatalog.codes

    /** 자기 지점 출고 창고. 처음 부품을 찾을 때 한 번 불러와 둔다. */
    private var warehouse: Warehouse? = null

    /**
     * 결과를 모르는 출고와 그 작업 키. 응답을 받지 못했으면 서버가 이미 출고했을 수 있어서,
     * 같은 내용으로 다시 등록할 때 같은 키를 보낸다. 서버는 같은 키면 재고를 다시 빼지 않고 처음 결과를 준다.
     * 출고가 끝나거나 서버가 거절해 결과가 분명해지면 지운다.
     */
    private var pendingOutbound: Pair<FieldOutboundRequest, String>? = null

    /** 진행 중인 부품 조회. 입력 창을 닫거나 다시 스캔하면 취소해서 늦게 끝난 결과가 화면을 바꾸지 못하게 한다. */
    private var lookupJob: Job? = null

    fun onCodeInputClick() {
        partCodeCatalog.load(viewModelScope)
        _uiState.update {
            it.copy(isCodeInputOpen = true, codeError = null)
        }
    }

    /** 코드 입력 창의 "취소". 찾는 중이던 조회도 멈춘다. */
    fun onCodeInputDismiss() {
        cancelLookup()
        _uiState.update {
            it.copy(isCodeInputOpen = false, code = "", codeError = null, isLookingUp = false)
        }
    }

    fun onCodeChange(value: String) {
        _uiState.update {
            it.copy(code = value.take(MAX_CODE_LENGTH), codeError = null)
        }
    }

    /**
     * 카메라가 바코드를 읽으면 입력한 코드처럼 찾는다. 찾는 중이거나 입력 창이 열려 있으면 넘긴다.
     * 오류는 같은 [ScanOutUiState.codeError]에 담기고, 입력 창이 닫혀 있으므로 화면은 카메라 아래에 보여 준다.
     */
    fun onBarcodeScanned(code: String) {
        val state = _uiState.value
        if (state.step != ScanOutStep.Scan || state.isCodeInputOpen || state.isLookingUp) return
        _uiState.update { it.copy(code = code.take(MAX_CODE_LENGTH), codeError = null) }
        onCodeSubmit()
    }

    /** 입력한 코드로 부품을 찾고, 찾으면 출고 창고의 현재고까지 불러와 출고 확인으로 넘어간다. */
    fun onCodeSubmit() {
        val state = _uiState.value
        val code = state.code.trim()
        if (state.isLookingUp) return
        if (code.isEmpty()) {
            _uiState.update { it.copy(codeError = MESSAGE_CODE_REQUIRED) }
            return
        }
        _uiState.update { it.copy(isLookingUp = true, codeError = null) }

        lookupJob = viewModelScope.launch {
            try {
                val item = itemRepository.lookupPartCode(code, partCodes.value)
                if (!item.active) {
                    _uiState.update { it.copy(isLookingUp = false, codeError = MESSAGE_INACTIVE_ITEM) }
                    return@launch
                }
                val warehouse = branchWarehouse()
                if (warehouse == null) {
                    _uiState.update { it.copy(isLookingUp = false, codeError = MESSAGE_NO_WAREHOUSE) }
                    return@launch
                }
                val stock = inventoryRepository.getStock(item.sku, warehouse.code)
                _uiState.value = ScanOutUiState(step = ScanOutStep.Confirm, item = item, stock = stock)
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

    /** 직접 입력한 수량이 현재고보다 많았으면 현재고로 줄인다. */
    fun onDecrease() {
        _uiState.update {
            if (it.canDecrease) it.copy(quantity = (it.quantity - 1).coerceAtMost(maxOf(1, it.availableQuantity))) else it
        }
    }

    fun onIncrease() {
        _uiState.update { if (it.canIncrease) it.copy(quantity = it.quantity + 1) else it }
    }

    /** 직접 입력한 수량. 범위를 벗어나도 그대로 담고, 안내([ScanOutUiState.quantityError])를 보여 주며 등록을 막는다. */
    fun onQuantityChange(quantity: Int) {
        if (!_uiState.value.canEdit) return
        _uiState.update { it.copy(quantity = quantity) }
    }

    fun onReasonSelect(reason: UsageReason) {
        if (!_uiState.value.canEdit) return
        _uiState.update { it.copy(reason = reason, reasonError = null, memoError = null) }
    }

    fun onWorkOrderNoChange(value: String) {
        if (!_uiState.value.canEdit) return
        _uiState.update { it.copy(workOrderNo = value.take(MAX_WORK_ORDER_LENGTH)) }
    }

    fun onMemoChange(value: String) {
        if (!_uiState.value.canEdit) return
        _uiState.update { it.copy(memo = value.take(MAX_MEMO_LENGTH), memoError = null) }
    }

    /** "출고 등록". 입력을 확인하고 문제가 없으면 확인 창을 연다. */
    fun onSubmitClick() {
        val state = _uiState.value
        if (!state.canSubmit) return
        val reasonError = if (state.reason == null) MESSAGE_REASON_REQUIRED else null
        val memoError = if (state.reason == UsageReason.OTHER && state.memo.isBlank()) MESSAGE_MEMO_REQUIRED else null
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

    /** 확인 창의 "등록". 서버에 출고를 보낸다. */
    fun onConfirm() {
        val state = _uiState.value
        val item = state.item ?: return
        val stock = state.stock ?: return
        val reason = state.reason ?: return
        if (state.isSubmitting) return
        _uiState.update { it.copy(isConfirmDialogOpen = false, isSubmitting = true) }

        val request = FieldOutboundRequest(
            sku = item.sku,
            warehouseCode = stock.warehouseCode,
            quantity = state.quantity,
            usageReason = reason,
            workOrderNo = state.workOrderNo.trim().ifEmpty { null },
            memo = state.memo.trim().ifEmpty { null },
        )
        val key = pendingOutbound?.takeIf { it.first == request }?.second ?: UUID.randomUUID().toString()
        pendingOutbound = request to key
        viewModelScope.launch {
            try {
                val result = inventoryRepository.fieldOutbound(request, idempotencyKey = key)
                pendingOutbound = null
                _uiState.update {
                    it.copy(isSubmitting = false, step = ScanOutStep.Done, result = result, stock = result.stock)
                }
            } catch (e: ApiException) {
                // 서버가 답한 4xx는 출고하지 않은 것이다. 잠가 둔 입력도 풀어 고쳐서 등록하게 한다.
                // 연결 실패(0)나 서버 오류(5xx)는 결과를 모른다.
                if (e.status in 400..499) {
                    pendingOutbound = null
                    _uiState.update { it.copy(isInputLocked = false) }
                }
                handleSubmitError(e)
            }
        }
    }

    /**
     * "다시 스캔", "다음 부품 스캔", 출고 확인에서 뒤로 가기([onLeaveRequest]를 거친 뒤). 처음 스캔 단계로 돌아간다.
     * 등록 중에는 막는다. 진행 중인 요청이 끝나면서 새 스캔 화면을 완료 화면으로 덮어쓰지 않게 하려는 것이다.
     */
    fun onRescan() {
        if (_uiState.value.isSubmitting) return
        cancelLookup()
        _uiState.value = ScanOutUiState()
    }

    /** 뒤로 가기. 고친 내용이 있으면 확인 창을 연다. 등록 중에는 막는다. 나가도 되면 true */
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

    private fun cancelLookup() {
        lookupJob?.cancel()
        lookupJob = null
    }

    private suspend fun branchWarehouse(): Warehouse? {
        warehouse?.let { return it }
        // 서버는 소속과 관계없이 창고 전체를 주므로, 지점 사용자의 소속 코드(= 지점 창고 코드)로 고른다.
        val branchCode = authRepository.currentUser.value?.tenancyCode ?: return null
        return inventoryRepository.getWarehouses()
            .firstOrNull { it.code == branchCode && it.type == WarehouseType.BRANCH && it.active }
            .also { warehouse = it }
    }

    private suspend fun handleSubmitError(e: ApiException) {
        // 이미 출고됐을 수도 있다. 입력을 잠가 같은 내용(같은 작업 키)으로만 다시 등록하게 해 두 번 빠지지 않게 한다.
        // 서버가 답한 4xx는 본문을 읽지 못했어도(UNKNOWN) 출고하지 않은 것이라 잠그지 않는다(작업 키도 이미 지웠다).
        if (e.code in UNKNOWN_RESULT_CODES && e.status !in 400..499) {
            _uiState.update { it.copy(isSubmitting = false, isInputLocked = true, message = MESSAGE_RETRY_SAME) }
            return
        }
        when (e.code) {
            ErrorCode.INSUFFICIENT_STOCK -> reloadStock(MESSAGE_INSUFFICIENT_STOCK)
            ErrorCode.CONCURRENT_MODIFICATION -> reloadStock(MESSAGE_CONFLICT)
            ErrorCode.FORBIDDEN -> _uiState.update { it.copy(isSubmitting = false, message = MESSAGE_FORBIDDEN) }
            ErrorCode.INACTIVE_ITEM -> _uiState.update { it.copy(isSubmitting = false, message = MESSAGE_INACTIVE_ITEM) }
            else -> _uiState.update { it.copy(isSubmitting = false, message = MESSAGE_UNKNOWN) }
        }
    }

    /** 현재고를 다시 불러오고, 수량이 새 현재고를 넘으면 줄인다. */
    private suspend fun reloadStock(message: String) {
        val state = _uiState.value
        val item = state.item ?: return
        val warehouseCode = state.stock?.warehouseCode ?: return
        val stock = try {
            inventoryRepository.getStock(item.sku, warehouseCode)
        } catch (e: ApiException) {
            state.stock
        }
        _uiState.update {
            it.copy(
                isSubmitting = false,
                stock = stock,
                quantity = it.quantity.coerceIn(1, maxOf(1, stock.availableQuantity)),
                message = message,
            )
        }
    }

    private companion object {
        const val MAX_CODE_LENGTH = 50
        const val MAX_WORK_ORDER_LENGTH = 50

        /** 화면 정의서 M-SCAN-OUT: 메모 200자 */
        const val MAX_MEMO_LENGTH = 200

        const val MESSAGE_CODE_REQUIRED = "부품 코드를 입력해 주세요"
        const val MESSAGE_ITEM_NOT_FOUND = "등록되지 않은 부품입니다. 코드를 다시 확인해 주세요"
        const val MESSAGE_INACTIVE_ITEM = "사용이 중지된 부품이라 출고할 수 없습니다"
        const val MESSAGE_NO_WAREHOUSE = "출고할 지점 창고가 없습니다. 관리자에게 문의해 주세요"
        const val MESSAGE_REASON_REQUIRED = "사용 사유를 골라 주세요"
        const val MESSAGE_MEMO_REQUIRED = "사유가 기타면 메모를 적어 주세요"
        const val MESSAGE_INSUFFICIENT_STOCK = "재고가 부족합니다. 현재고를 다시 불러왔습니다"
        const val MESSAGE_CONFLICT = "다른 사용자가 먼저 처리했습니다. 현재고를 다시 불러왔습니다"
        const val MESSAGE_FORBIDDEN = "출고 권한이 없습니다"
        const val MESSAGE_NETWORK = "서버에 연결할 수 없습니다. 네트워크를 확인해 주세요"
        const val MESSAGE_RETRY_SAME = "처리 결과를 확인하지 못했습니다. 같은 내용으로 다시 등록해 주세요"

        /** 서버가 출고했는지 모르는 실패. 연결 실패, 서버 오류(500·503), 본문을 읽지 못한 응답(502·504 등)이다. 4xx는 출고하지 않은 것이다. */
        val UNKNOWN_RESULT_CODES = setOf(
            ErrorCode.NETWORK_ERROR,
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            ErrorCode.UNKNOWN,
        )

        // 팀 공통 에러 정책의 문구
        const val MESSAGE_UNKNOWN = "일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요."
    }
}
