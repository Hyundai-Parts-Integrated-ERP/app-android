package com.allright.app.feature.order

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary

/**
 * M-ORDER-LIST 화면 상태.
 *
 * @property branchName 검색 칸 위 소속. 예: "서울 강남지점"
 * @property keyword 검색 칸 글자. 조회는 입력을 멈추고 잠시 뒤에 한다.
 * @property isRefreshing 당겨서 새로고침 중이면 true. 목록은 그대로 두고 위쪽 표시만 돈다.
 * @property isReloading 지금 목록을 둔 채로 첫 페이지를 다시 부르는 중이면 true(새로고침, 발주 변경).
 * 곧 바뀔 목록이라 다음 페이지를 붙이지 않는다.
 */
data class OrderListUiState(
    val branchName: String = "",
    val keyword: String = "",
    val filter: OrderFilter = OrderFilter.ALL,
    val counts: OrderCountsState = OrderCountsState.Loading,
    val list: OrderListState = OrderListState.Loading,
    val isRefreshing: Boolean = false,
    val isReloading: Boolean = false,
    /** false면 서버에 입고 확인 API가 없어 카드의 "입고 확인"을 막는다. */
    val canReceive: Boolean = true,
) {
    /** 검색어나 탭을 바꿨으면 true. 0건일 때 "필터 초기화"를 보여 준다. */
    val isFiltered: Boolean
        get() = keyword.isNotBlank() || filter != OrderFilter.ALL
}

/**
 * 상태 탭. 서버는 상태를 빼면 취소·반려를 숨겨서 전체도 상태를 모두 채워 보낸다.
 * 진행 중은 승인 대기와 입고 대기다.
 */
enum class OrderFilter(val statuses: Set<SalesOrderStatus>) {
    ALL(SalesOrderStatus.entries.toSet()),
    ACTIVE(setOf(SalesOrderStatus.REQUESTED, SalesOrderStatus.APPROVED)),
    RECEIVED(setOf(SalesOrderStatus.RECEIVED)),
    CLOSED(setOf(SalesOrderStatus.CANCELED, SalesOrderStatus.REJECTED)),
}

internal val OrderFilter.label: String
    get() = when (this) {
        OrderFilter.ALL -> "전체"
        OrderFilter.ACTIVE -> "진행 중"
        OrderFilter.RECEIVED -> "완료"
        OrderFilter.CLOSED -> "취소·반려"
    }

/** 탭 건수. 실패해도 목록은 그대로 보여 준다. */
sealed interface OrderCountsState {
    data object Loading : OrderCountsState
    data object Error : OrderCountsState
    data class Success(val counts: SalesOrderCounts) : OrderCountsState
}

/** 탭 글자. 예: "진행 중 3". 건수를 못 받았으면 "진행 중 -", 불러오는 중이면 이름만 쓴다. */
internal fun OrderCountsState.tabLabel(filter: OrderFilter): String = when (this) {
    OrderCountsState.Loading -> filter.label
    OrderCountsState.Error -> "${filter.label} -"
    is OrderCountsState.Success -> "${filter.label} ${counts.count(filter)}"
}

private fun SalesOrderCounts.count(filter: OrderFilter): Int = when (filter) {
    OrderFilter.ALL -> totalCount
    OrderFilter.ACTIVE -> activeCount
    OrderFilter.RECEIVED -> receivedCount
    OrderFilter.CLOSED -> closedCount
}

/** 발주 목록. 다음 페이지는 [Success] 안에서 이어 붙인다. */
sealed interface OrderListState {
    data object Loading : OrderListState
    data object Error : OrderListState

    /**
     * @property isLoadingMore 다음 페이지를 불러오는 중이면 true
     * @property isLoadMoreFailed 다음 페이지를 못 받았으면 true. 목록 끝에 "다시 시도"를 둔다.
     */
    @Immutable
    data class Success(
        val orders: List<SalesOrderSummary>,
        val hasNext: Boolean,
        val isLoadingMore: Boolean = false,
        val isLoadMoreFailed: Boolean = false,
    ) : OrderListState
}
