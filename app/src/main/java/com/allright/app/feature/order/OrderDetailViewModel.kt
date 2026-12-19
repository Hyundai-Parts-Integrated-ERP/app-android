package com.allright.app.feature.order

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * 발주 상세 화면이 받는 발주 번호의 이름. 화면 경로(`OrderDetailRoute`)의 값 이름과 같아야
 * [SavedStateHandle]에서 꺼낼 수 있다.
 */
const val ORDER_DETAIL_SO_NUMBER_KEY = "soNumber"

/**
 * M-ORDER-DETAIL. 들어올 때 발주와 창고 목록을 함께 한 번 불러온다. 화면 회전에는 다시 부르지 않는다.
 * 승인 전 본인 요청(지점장은 지점 전체)은 확인 창을 거쳐 취소한다.
 * 이 앱에서 발주가 바뀌면(도착 확정 등) 지금 화면을 둔 채로 다시 부른다.
 */
@HiltViewModel
class OrderDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val salesOrderRepository: SalesOrderRepository,
    private val inventoryRepository: InventoryRepository,
) : ViewModel() {

    private val soNumber: String = checkNotNull(savedStateHandle[ORDER_DETAIL_SO_NUMBER_KEY])

    private val _uiState = MutableStateFlow(
        OrderDetailUiState(
            soNumber = soNumber,
            supportsCancel = salesOrderRepository.supportsCancel,
            supportsReceive = salesOrderRepository.supportsReceive,
        ),
    )
    val uiState: StateFlow<OrderDetailUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    /** 실패한 취소를 다시 보낼 때 쓰는 키. 같은 키로 보내면 서버가 두 번 처리하지 않는다. */
    private var cancelKey: String? = null

    init {
        load()
        viewModelScope.launch {
            salesOrderRepository.orderChanges.collect { load(showLoading = false) }
        }
    }

    /** 불러오기 실패 때 "다시 시도" */
    fun onRetry() {
        load()
    }

    /** "요청 취소". 취소할 수 있을 때만 확인 창을 연다. */
    fun onCancelClick() {
        val detail = (_uiState.value.detail as? OrderDetailState.Success)?.detail ?: return
        val state = _uiState.value
        if (!detail.canCancel || !state.supportsCancel || state.isCanceling) return
        _uiState.update { it.copy(isCancelDialogOpen = true) }
    }

    fun onCancelDismiss() {
        _uiState.update { it.copy(isCancelDialogOpen = false) }
    }

    /**
     * 확인 창의 "요청 취소". 확인한 뒤 바로 뒤로 가도 서버 요청은 끝까지 보낸다([NonCancellable]).
     * 화면이 닫혀 결과를 못 보여 줘도, 발주 현황은 저장소의 변경 알림으로 다시 불러온다.
     */
    fun onCancelConfirm() {
        if (_uiState.value.isCanceling) return
        _uiState.update { it.copy(isCancelDialogOpen = false, isCanceling = true) }
        val key = cancelKey ?: UUID.randomUUID().toString().also { cancelKey = it }
        viewModelScope.launch {
            try {
                val canceled = withContext(NonCancellable) { salesOrderRepository.cancelOrder(soNumber, key) }
                cancelKey = null
                _uiState.update { state ->
                    val detail = (state.detail as? OrderDetailState.Success)?.detail
                    state.copy(
                        isCanceling = false,
                        message = MESSAGE_CANCELED,
                        detail = if (detail == null) state.detail else OrderDetailState.Success(detail.with(canceled)),
                    )
                }
            } catch (e: ApiException) {
                handleCancelError(e)
            }
        }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }

    /** @param showLoading false면 지금 화면을 둔 채로 바꿔 끼운다(발주 변경, 취소 실패 뒤). */
    private fun load(showLoading: Boolean = true) {
        loadJob?.cancel()
        if (showLoading) _uiState.update { it.copy(detail = OrderDetailState.Loading) }
        loadJob = viewModelScope.launch {
            val detail = try {
                coroutineScope {
                    val order = async { salesOrderRepository.getOrder(soNumber) }
                    // 창고 이름은 없어도 코드로 보여 줄 수 있어서, 창고 목록 실패로 화면을 막지 않는다.
                    val warehouses = async {
                        try {
                            inventoryRepository.getWarehouses()
                        } catch (e: ApiException) {
                            emptyList()
                        }
                    }
                    val result = order.await()
                    val warehouseName = warehouses.await().firstOrNull { it.code == result.fromWarehouseCode }?.name
                    OrderDetailState.Success(
                        OrderDetail(
                            order = result,
                            shippingWarehouseName = warehouseName ?: result.fromWarehouseCode,
                            canCancel = canCancel(result),
                        ),
                    )
                }
            } catch (e: ApiException) {
                if (e.code == ErrorCode.SALES_ORDER_NOT_FOUND) {
                    OrderDetailState.Error(MESSAGE_NOT_FOUND, canRetry = false)
                } else {
                    OrderDetailState.Error(MESSAGE_LOAD_FAILED, canRetry = true)
                }
            }
            _uiState.update { it.copy(detail = detail) }
        }
    }

    /**
     * 승인 전이고 본인이 요청한 발주면 취소할 수 있다.
     * 앱은 현장 정비사가 쓰고, 정비사는 서버에서도 본인 요청만 취소할 수 있다.
     */
    private fun canCancel(order: SalesOrder): Boolean {
        if (order.status != SalesOrderStatus.REQUESTED) return false
        val user = authRepository.currentUser.value ?: return false
        return order.requestedBy == user.employeeNumber
    }

    private fun OrderDetail.with(order: SalesOrder) = copy(order = order, canCancel = canCancel(order))

    private fun handleCancelError(e: ApiException) {
        when (e.code) {
            // 그사이 본사가 승인·반려했거나 이미 취소됐다. 키는 버리고 지금 상태를 다시 보여 준다.
            // 서버는 승인된 발주의 지점 취소를 403으로 거절한다.
            // 화면은 본인 요청에만 취소를 보여 주므로 403도 그사이 승인된 경우로 보고 같은 안내를 띄운다.
            ErrorCode.INVALID_STATUS_TRANSITION, ErrorCode.SALES_ORDER_NOT_FOUND, ErrorCode.FORBIDDEN -> {
                cancelKey = null
                _uiState.update { it.copy(isCanceling = false, message = MESSAGE_ALREADY_PROCESSED) }
                load(showLoading = false)
            }
            // 본사가 승인(재고 예약)을 처리하는 중이다. 곧 상태가 바뀔 수 있어 안내하고 다시 불러온다.
            ErrorCode.STOCK_COMMAND_BUSY -> {
                _uiState.update { it.copy(isCanceling = false, message = MESSAGE_HQ_PROCESSING) }
                load(showLoading = false)
            }
            else -> _uiState.update { it.copy(isCanceling = false, message = MESSAGE_CANCEL_FAILED) }
        }
    }

    private companion object {
        const val MESSAGE_NOT_FOUND = "발주를 찾을 수 없습니다"
        const val MESSAGE_LOAD_FAILED = "발주를 불러오지 못했습니다"
        const val MESSAGE_CANCELED = "발주 요청을 취소했습니다"
        const val MESSAGE_ALREADY_PROCESSED = "이미 처리된 발주라 취소할 수 없습니다"
        const val MESSAGE_CANCEL_FAILED = "요청을 취소하지 못했습니다. 다시 시도해 주세요"
        const val MESSAGE_HQ_PROCESSING = "본사에서 처리 중인 발주입니다. 잠시 뒤 다시 확인해 주세요"
    }
}
