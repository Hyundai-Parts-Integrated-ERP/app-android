package com.allright.app.feature.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightSearchField
import com.allright.app.core.designsystem.component.AllRightTabs
import com.allright.app.core.designsystem.component.AllRightTopBar
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockSummary

/**
 * M-INVENTORY 모바일 재고 조회. 카드를 누르면 부품 상세 시트가 열린다.
 *
 * @param onScanClick 검색창의 바코드 버튼. 부품 스캔 화면을 연다.
 * @param requestedSku 다른 화면이 상세를 띄워 달라고 넘긴 부품 코드(재고 부족 알림, 부품 스캔). 연 뒤 [onRequestedSkuHandled]를 부른다.
 */
@Composable
fun InventoryScreen(
    onWorkLogClick: (sku: String) -> Unit,
    onScanClick: () -> Unit = {},
    requestedSku: String? = null,
    onRequestedSkuHandled: () -> Unit = {},
    viewModel: InventoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(requestedSku) {
        requestedSku?.let {
            viewModel.onStockRequest(it)
            onRequestedSkuHandled()
        }
    }

    InventoryContent(
        uiState = uiState,
        onKeywordChange = viewModel::onKeywordChange,
        onFilterSelect = viewModel::onFilterSelect,
        onFilterClear = viewModel::onFilterClear,
        onRetryClick = viewModel::onRetry,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onLoadMoreRetryClick = viewModel::onLoadMoreRetry,
        onStockClick = viewModel::onStockClick,
        onScanClick = onScanClick,
    )

    uiState.detail?.let { detail ->
        StockDetailSheet(
            state = detail,
            onDismiss = viewModel::onDetailDismiss,
            onRetryClick = viewModel::onDetailRetry,
            onWorkLogClick = { sku ->
                viewModel.onDetailDismiss()
                onWorkLogClick(sku)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InventoryContent(
    uiState: InventoryUiState,
    onKeywordChange: (String) -> Unit,
    onFilterSelect: (StockFilter) -> Unit,
    onFilterClear: () -> Unit,
    onRetryClick: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onStockClick: (Stock) -> Unit,
    onScanClick: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightTopBar(title = "재고")
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = uiState.branchTitle, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
            AllRightSearchField(
                value = uiState.keyword,
                onValueChange = onKeywordChange,
                placeholder = "부품명 · 부품 코드 검색",
                trailing = {
                    IconButton(onClick = onScanClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_barcode),
                            contentDescription = "바코드로 부품 찾기",
                            modifier = Modifier.size(22.dp),
                            tint = AllRightTheme.colors.text2,
                        )
                    }
                },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AllRightTheme.colors.surface),
        ) {
            AllRightTabs(
                labels = StockFilter.entries.map { uiState.summary.tabLabel(it) },
                selectedIndex = uiState.filter.ordinal,
                onSelect = { onFilterSelect(StockFilter.entries[it]) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = 16.dp, end = 20.dp),
            )
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when (val list = uiState.list) {
                    StockListState.Loading -> CenteredBox { LoadingIndicator() }
                    StockListState.Error -> CenteredBox {
                        ListMessage(
                            message = "재고를 불러오지 못했습니다",
                            actionLabel = "다시 시도",
                            onActionClick = onRetryClick,
                        )
                    }
                    is StockListState.Success ->
                        if (list.stocks.isEmpty()) {
                            CenteredBox {
                                ListMessage(
                                    message = "재고가 없습니다",
                                    actionLabel = if (uiState.isFiltered) "필터 초기화" else null,
                                    onActionClick = onFilterClear,
                                )
                            }
                        } else {
                            StockList(
                                list = list,
                                isRefreshing = uiState.isRefreshing,
                                onLoadMore = onLoadMore,
                                onLoadMoreRetryClick = onLoadMoreRetryClick,
                                onStockClick = onStockClick,
                            )
                        }
                }
            }
        }
    }
}

/** 당겨서 새로고침이 되도록 스크롤할 수 있는 칸 가운데에 내용을 둔다. */
@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 80.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        content()
    }
}

/**
 * 재고 카드 목록. 끝에서 [LOAD_MORE_THRESHOLD]개 안쪽이 보이면 다음 페이지를 부른다.
 * 새로고침이나 다음 페이지 조회가 끝나 다시 부를 수 있게 되면, 스크롤하지 않아도 끝 근처인지 다시 본다.
 */
@Composable
private fun StockList(
    list: StockListState.Success,
    isRefreshing: Boolean,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onStockClick: (Stock) -> Unit,
) {
    val listState = rememberLazyListState()
    val isNearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    val canLoadMore = list.hasNext && !list.isLoadingMore && !list.isLoadMoreFailed && !isRefreshing
    LaunchedEffect(isNearEnd, canLoadMore) {
        if (isNearEnd && canLoadMore) onLoadMore()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items = list.stocks, key = { "${it.sku}/${it.warehouseCode}" }) { stock ->
            StockCard(stock = stock, onClick = { onStockClick(stock) })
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

private const val LOAD_MORE_THRESHOLD = 3

private val PreviewStocks = listOf(
    Stock("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", "WH-BR-001", "서울 강남지점", 0, 0, 20, 0),
    Stock("BAT-12V-60", "배터리 12V 60Ah", "EA", "WH-BR-001", "서울 강남지점", 5, 5, 8, 0),
    Stock("OIL-FLT-OLD-01", "구형 오일 필터", "EA", "WH-BR-001", "서울 강남지점", 2, 2, 0, 0, itemActive = false),
    Stock("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", "WH-BR-001", "서울 강남지점", 12, 12, 10, 0),
)

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun InventoryContentPreview() {
    AllRightTheme {
        InventoryContent(
            uiState = InventoryUiState(
                branchTitle = "서울 강남지점 · WH-BR-001",
                summary = StockSummaryState.Success(StockSummary(totalSku = 11, lowStockCount = 2, outOfStockCount = 1)),
                list = StockListState.Success(stocks = PreviewStocks, hasNext = false),
            ),
            onKeywordChange = {},
            onFilterSelect = {},
            onFilterClear = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
            onStockClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun InventoryContentEmptyPreview() {
    AllRightTheme {
        InventoryContent(
            uiState = InventoryUiState(
                branchTitle = "서울 강남지점 · WH-BR-001",
                keyword = "없는 부품",
                summary = StockSummaryState.Error,
                list = StockListState.Success(stocks = emptyList(), hasNext = false),
            ),
            onKeywordChange = {},
            onFilterSelect = {},
            onFilterClear = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
            onStockClick = {},
        )
    }
}
