package com.allright.app.feature.order

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.SalesOrder

/**
 * M-ORDER-DETAIL 화면 상태.
 *
 * @property isCanceling 요청 취소를 보내는 중이면 true. 버튼을 잠근다.
 * @property message 한 번 보여 주고 지우는 안내(토스트)
 */
data class OrderDetailUiState(
    val soNumber: String = "",
    val detail: OrderDetailState = OrderDetailState.Loading,
    val isCancelDialogOpen: Boolean = false,
    val isCanceling: Boolean = false,
    val message: String? = null,
    /** false면 저장소가 취소를 할 수 없어 "요청 취소"를 막고 안내를 붙인다. */
    val supportsCancel: Boolean = true,
    /** false면 서버에 입고 확인 API가 없어 "입고 확인"을 막고 안내를 붙인다. */
    val supportsReceive: Boolean = true,
)

/** 발주 상세. 다시 불러오는 동안에는 이전 값을 그대로 둔다. */
sealed interface OrderDetailState {
    data object Loading : OrderDetailState

    /** @property canRetry 없는 발주면 다시 불러도 소용없어서 false */
    data class Error(val message: String, val canRetry: Boolean) : OrderDetailState

    data class Success(val detail: OrderDetail) : OrderDetailState
}

/**
 * 상세 화면에 그대로 쓰는 값.
 *
 * @property shippingWarehouseName 출고 창고 이름. 창고 목록을 못 받으면 코드를 쓴다.
 * @property canCancel 승인 전이고 본인 요청(지점장은 지점 전체)이면 true
 */
@Immutable
data class OrderDetail(
    val order: SalesOrder,
    val shippingWarehouseName: String,
    val canCancel: Boolean,
)
