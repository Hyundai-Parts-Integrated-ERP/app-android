package com.allright.app.feature.order

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightSearchField
import com.allright.app.core.designsystem.component.AllRightTabs
import com.allright.app.core.designsystem.component.AllRightTopBar
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator
import java.time.LocalDate

/**
 * M-ORDER-LIST 발주 현황. 카드를 누르면 상세로, 입고 대기 카드의 "입고 확인"은 도착 확인으로 간다.
 *
 * @param onReceiveClick 입고 대기 발주의 도착 확인을 연다.
 * @param requestedFilter 다른 화면이 정해 준 탭(홈 "입고 대기" → 진행 중). 바꾼 뒤 [onRequestedFilterHandled]를 부른다.
 */
@Composable
fun OrderListScreen(
    onOrderClick: (soNumber: String) -> Unit,
    onReceiveClick: (soNumber: String) -> Unit,
    onRequestClick: () -> Unit,
    requestedFilter: OrderFilter? = null,
    onRequestedFilterHandled: () -> Unit = {},
    viewModel: OrderListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(requestedFilter) {
        requestedFilter?.let {
            viewModel.onFilterRequest(it)
            onRequestedFilterHandled()
        }
    }

    OrderListContent(
        uiState = uiState,
        onKeywordChange = viewModel::onKeywordChange,
        onFilterSelect = viewModel::onFilterSelect,
        onFilterClear = viewModel::onFilterClear,
        onRetryClick = viewModel::onRetry,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onLoadMoreRetryClick = viewModel::onLoadMoreRetry,
        onOrderClick = onOrderClick,
        onReceiveClick = onReceiveClick,
        onRequestClick = onRequestClick,
    )
}

/**
 * 소속·검색 칸·탭도 목록과 함께 스크롤한다. 아래 "발주 요청" 버튼이 늘 자리를 차지해서
 * 위를 고정하면 가로 화면에서 목록 칸이 거의 남지 않는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderListContent(
    uiState: OrderListUiState,
    onKeywordChange: (String) -> Unit,
    onFilterSelect: (OrderFilter) -> Unit,
    onFilterClear: () -> Unit,
    onRetryClick: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onOrderClick: (soNumber: String) -> Unit,
    onReceiveClick: (soNumber: String) -> Unit,
    onRequestClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightTopBar(title = "발주 현황")
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            OrderList(
                uiState = uiState,
                onKeywordChange = onKeywordChange,
                onFilterSelect = onFilterSelect,
                onFilterClear = onFilterClear,
                onRetryClick = onRetryClick,
                onLoadMore = onLoadMore,
                onLoadMoreRetryClick = onLoadMoreRetryClick,
                onOrderClick = onOrderClick,
                onReceiveClick = onReceiveClick,
            )
        }
        AllRightButton(
            text = "발주 요청",
            onClick = onRequestClick,
            modifier = Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 12.dp),
        )
    }
}

/** 소속, 검색 칸, 건수가 붙은 상태 탭. 목록 맨 위 항목이다. */
@Composable
private fun ListHeader(
    uiState: OrderListUiState,
    onKeywordChange: (String) -> Unit,
    onFilterSelect: (OrderFilter) -> Unit,
) {
    Column(
        modifier = Modifier.padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = uiState.branchName, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
        AllRightSearchField(
            value = uiState.keyword,
            onValueChange = onKeywordChange,
            placeholder = "발주 번호 검색",
        )
        AllRightTabs(
            labels = OrderFilter.entries.map { uiState.counts.tabLabel(it) },
            selectedIndex = uiState.filter.ordinal,
            onSelect = { onFilterSelect(OrderFilter.entries[it]) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 머리말과 발주 카드 목록. 끝에서 [LOAD_MORE_THRESHOLD]개 안쪽이 보이면 다음 페이지를 부른다.
 * 목록을 다시 부르거나(새로고침, 발주 변경) 다음 페이지를 부르는 일이 끝나 다시 부를 수 있게 되면, 스크롤하지 않아도 끝 근처인지 다시 본다.
 */
@Composable
private fun OrderList(
    uiState: OrderListUiState,
    onKeywordChange: (String) -> Unit,
    onFilterSelect: (OrderFilter) -> Unit,
    onFilterClear: () -> Unit,
    onRetryClick: () -> Unit,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onOrderClick: (soNumber: String) -> Unit,
    onReceiveClick: (soNumber: String) -> Unit,
) {
    val list = uiState.list
    val listState = rememberLazyListState()
    val isNearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    val canLoadMore = list is OrderListState.Success &&
            list.hasNext && !list.isLoadingMore && !list.isLoadMoreFailed && !uiState.isReloading
    LaunchedEffect(isNearEnd, canLoadMore) {
        if (isNearEnd && canLoadMore) onLoadMore()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            ListHeader(uiState = uiState, onKeywordChange = onKeywordChange, onFilterSelect = onFilterSelect)
        }
        when (list) {
            OrderListState.Loading -> item(key = "loading") { MessageBox { LoadingIndicator() } }
            OrderListState.Error -> item(key = "error") {
                MessageBox {
                    ListMessage(
                        message = "발주를 불러오지 못했습니다",
                        actionLabel = "다시 시도",
                        onActionClick = onRetryClick,
                    )
                }
            }
            is OrderListState.Success -> {
                if (list.orders.isEmpty()) {
                    item(key = "empty") {
                        MessageBox {
                            ListMessage(
                                message = "발주가 없습니다",
                                actionLabel = if (uiState.isFiltered) "필터 초기화" else null,
                                onActionClick = onFilterClear,
                            )
                        }
                    }
                }
                items(items = list.orders, key = { it.soNumber }) { order ->
                    OrderCard(
                        order = order,
                        onClick = { onOrderClick(order.soNumber) },
                        onReceiveClick = { onReceiveClick(order.soNumber) },
                        canReceive = uiState.canReceive,
                    )
                }
                if (list.isLoadingMore || list.isLoadMoreFailed) {
                    item(key = "footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (list.isLoadingMore) {
                                LoadingIndicator()
                            } else {
                                ListMessage(
                                    message = "다음 목록을 불러오지 못했습니다",
                                    actionLabel = "다시 시도",
                                    onActionClick = onLoadMoreRetryClick,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 목록 대신 보여 주는 안내(불러오는 중, 실패, 0건). 머리말 아래 가운데에 둔다. */
@Composable
private fun MessageBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private const val LOAD_MORE_THRESHOLD = 3

private val PreviewRequestedAt: LocalDate = LocalDate.of(2026, 5, 25)

private val PreviewOrders = listOf(
    previewOrder("SO-2026-0004", "엔진오일 5W-30 1L", SalesOrderStatus.REQUESTED, daysAgo = 0, lineCount = 1),
    previewOrder("SO-2026-0003", "배터리 12V 60Ah", SalesOrderStatus.APPROVED, daysAgo = 3, lineCount = 2),
    previewOrder("SO-2026-0001", "브레이크 패드 (전륜)", SalesOrderStatus.RECEIVED, daysAgo = 9, lineCount = 3),
)

private fun previewOrder(
    soNumber: String,
    name: String,
    status: SalesOrderStatus,
    daysAgo: Long,
    lineCount: Int,
): SalesOrderSummary {
    val requestedAt = PreviewRequestedAt.minusDays(daysAgo)
    return SalesOrderSummary(
        soNumber = soNumber,
        name = name,
        status = status,
        priority = if (daysAgo == 0L) SalesOrderPriority.URGENT else SalesOrderPriority.NORMAL,
        requestedAt = requestedAt,
        desiredDate = requestedAt.plusDays(7),
        approvedAt = if (status == SalesOrderStatus.REQUESTED) null else requestedAt.plusDays(1),
        receivedAt = if (status == SalesOrderStatus.RECEIVED) requestedAt.plusDays(5) else null,
        delayed = false,
        requestedBy = "BR002",
        lineCount = lineCount,
        totalQuantity = lineCount * 10,
        totalAmount = lineCount * 95_000L,
    )
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun OrderListContentPreview() {
    AllRightTheme {
        OrderListContent(
            uiState = OrderListUiState(
                branchName = "서울 강남지점",
                counts = OrderCountsState.Success(
                    SalesOrderCounts(totalCount = 6, activeCount = 3, receivedCount = 1, closedCount = 2),
                ),
                list = OrderListState.Success(orders = PreviewOrders, hasNext = false),
            ),
            onKeywordChange = {},
            onFilterSelect = {},
            onFilterClear = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
            onOrderClick = {},
            onReceiveClick = {},
            onRequestClick = {},
        )
    }
}
