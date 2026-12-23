package com.allright.app.feature.worklog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightImageTile
import com.allright.app.core.designsystem.component.AllRightSearchField
import com.allright.app.core.designsystem.component.AllRightSegment
import com.allright.app.core.designsystem.component.AllRightTabs
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator
import com.allright.app.feature.inventory.StockDetailSheet
import java.time.LocalDate

/**
 * M-WORKLOG 내 작업 이력. 로그인한 사람이 처리한 입고·출고를 날짜별로 묶어 보여 준다.
 * 부품 코드, 기간, 구분(입고·출고)으로 거른다. 기간은 "직접"을 눌러 시트에서 고를 수도 있다.
 * 카드를 누르면 작업 상세 시트가, 거기서 "이 부품 재고 보기"를 누르면 재고 부품 상세 시트가 열린다.
 */
@Composable
fun WorkLogScreen(
    onBackClick: () -> Unit,
    viewModel: WorkLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    WorkLogContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onKeywordChange = viewModel::onKeywordChange,
        onPeriodSelect = viewModel::onPeriodSelect,
        onPeriodFieldClick = viewModel::onPeriodSheetOpen,
        onTypeSelect = viewModel::onTypeSelect,
        onFilterClear = viewModel::onFilterClear,
        onRetryClick = viewModel::onRetry,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onLoadMoreRetryClick = viewModel::onLoadMoreRetry,
        onItemClick = viewModel::onItemClick,
    )

    uiState.detail?.let { detail ->
        WorkLogDetailSheet(
            detail = detail,
            onDismiss = viewModel::onDetailDismiss,
            onStockClick = viewModel::onStockClick,
        )
    }
    uiState.stockDetail?.let { stockDetail ->
        StockDetailSheet(
            state = stockDetail,
            onDismiss = viewModel::onStockDetailDismiss,
            onRetryClick = viewModel::onStockDetailRetry,
            onWorkLogClick = viewModel::onStockDetailWorkLogClick,
        )
    }

    if (uiState.isPeriodSheetOpen) {
        WorkLogPeriodSheet(
            from = uiState.from,
            to = uiState.to,
            today = uiState.today,
            onSelect = viewModel::onCustomPeriodSelect,
            onDismiss = viewModel::onPeriodSheetDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkLogContent(
    uiState: WorkLogUiState,
    onBackClick: () -> Unit,
    onKeywordChange: (String) -> Unit,
    onPeriodSelect: (WorkLogPeriod) -> Unit,
    onPeriodFieldClick: () -> Unit,
    onTypeSelect: (WorkLogType) -> Unit,
    onFilterClear: () -> Unit,
    onRetryClick: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onItemClick: (id: Long) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightBackTopBar(title = "내 작업 이력", onBackClick = onBackClick)
        Column(
            modifier = Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AllRightSearchField(
                value = uiState.keyword,
                onValueChange = onKeywordChange,
                placeholder = "부품 코드 검색",
            )
            AllRightSegment(
                options = WorkLogPeriod.entries.map { it.label },
                selectedIndex = uiState.period.ordinal,
                onSelect = { onPeriodSelect(WorkLogPeriod.entries[it]) },
            )
            if (uiState.period == WorkLogPeriod.CUSTOM) {
                PeriodField(text = "${uiState.from} ~ ${uiState.to}", onClick = onPeriodFieldClick)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AllRightTheme.colors.surface),
        ) {
            AllRightTabs(
                labels = WorkLogType.entries.map { it.label },
                selectedIndex = uiState.type.ordinal,
                onSelect = { onTypeSelect(WorkLogType.entries[it]) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = 16.dp, end = 20.dp),
            )
            Text(
                text = uiState.summaryText,
                modifier = Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp),
                style = AllRightTheme.typography.labelMedium,
                color = AllRightTheme.colors.text3,
            )
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when (val list = uiState.list) {
                    WorkLogListState.Loading -> CenteredBox { LoadingIndicator() }
                    WorkLogListState.Error -> CenteredBox {
                        ListMessage(
                            message = "작업 이력을 불러오지 못했습니다",
                            actionLabel = "다시 시도",
                            onActionClick = onRetryClick,
                        )
                    }
                    is WorkLogListState.Success ->
                        if (list.days.isEmpty()) {
                            CenteredBox {
                                ListMessage(
                                    message = "작업 이력이 없습니다",
                                    actionLabel = if (uiState.isFiltered) "필터 초기화" else null,
                                    onActionClick = onFilterClear,
                                )
                            }
                        } else {
                            WorkLogList(
                                list = list,
                                isRefreshing = uiState.isRefreshing,
                                onLoadMore = onLoadMore,
                                onLoadMoreRetryClick = onLoadMoreRetryClick,
                                onItemClick = onItemClick,
                            )
                        }
                }
            }
        }
    }
}

/** 직접 고른 기간 칸. 누르면 기간 시트를 다시 연다. */
@Composable
private fun PeriodField(text: String, onClick: () -> Unit) {
    val colors = AllRightTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(colors.surface)
            .clickable(role = Role.Button, onClickLabel = "기간 바꾸기", onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.bodyMedium,
            color = colors.text1,
        )
        Icon(
            painter = painterResource(R.drawable.ic_down),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = colors.text3,
        )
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
 * 날짜 머리글과 이력 카드 목록. 끝에서 [LOAD_MORE_THRESHOLD]개 안쪽이 보이면 다음 페이지를 부른다.
 * 새로고침이나 다음 페이지 조회가 끝나 다시 부를 수 있게 되면, 스크롤하지 않아도 끝 근처인지 다시 본다.
 */
@Composable
private fun WorkLogList(
    list: WorkLogListState.Success,
    isRefreshing: Boolean,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onItemClick: (id: Long) -> Unit,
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
        contentPadding = PaddingValues(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        list.days.forEach { day ->
            item(key = "day/${day.date}") {
                Text(
                    text = day.title,
                    modifier = Modifier.padding(top = 12.dp),
                    style = AllRightTheme.typography.labelMedium,
                    color = AllRightTheme.colors.text3,
                )
            }
            items(items = day.items, key = { it.id }) { item ->
                WorkLogCard(item = item, onClick = { onItemClick(item.id) })
            }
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

/** 이력 카드 한 장(피그마 WorkRow). 입고는 수량을 파랗게 쓴다. 누르면 작업 상세 시트를 연다. */
@Composable
private fun WorkLogCard(item: WorkLogItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AllRightImageTile(
            image = if (item.isIncrease) R.drawable.ic_inbox else R.drawable.ic_wrench,
            background = colors.tint,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = item.title,
                    modifier = Modifier.weight(1f),
                    style = typography.bodyBold,
                    color = colors.text1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.quantityText,
                    style = typography.bodyBold,
                    color = if (item.isIncrease) colors.main else colors.text1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = item.itemText,
                    modifier = Modifier.weight(1f),
                    style = typography.label,
                    color = colors.text3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = item.timeText, style = typography.label, color = colors.text3)
            }
        }
    }
}

private const val LOAD_MORE_THRESHOLD = 3

private val PreviewDays = listOf(
    WorkLogDay(
        date = LocalDate.of(2026, 12, 15),
        title = "12월 15일 (화) · 오늘",
        items = listOf(
            WorkLogItem(1, "발주 도착 입고", "+10 EA", true, "배터리 12V 60Ah · BAT-12V-60", "14:02"),
            WorkLogItem(2, "출고 · 수리", "-4 SET", false, "브레이크 패드 (후륜) · BRK-PAD-RR-001", "10:15"),
        ),
    ),
    WorkLogDay(
        date = LocalDate.of(2026, 12, 13),
        title = "12월 13일 (일)",
        items = listOf(
            WorkLogItem(3, "출고 · 교체", "-1 SET", false, "브레이크 패드 (후륜) · BRK-PAD-RR-001", "15:27"),
        ),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun WorkLogContentPreview() {
    AllRightTheme {
        WorkLogContent(
            uiState = WorkLogUiState(
                period = WorkLogPeriod.CUSTOM,
                today = LocalDate.of(2026, 12, 15),
                from = LocalDate.of(2026, 12, 1),
                to = LocalDate.of(2026, 12, 15),
                list = WorkLogListState.Success(days = PreviewDays, totalCount = 3, hasNext = false),
            ),
            onBackClick = {},
            onKeywordChange = {},
            onPeriodSelect = {},
            onPeriodFieldClick = {},
            onTypeSelect = {},
            onFilterClear = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
            onItemClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun WorkLogContentEmptyPreview() {
    AllRightTheme {
        WorkLogContent(
            uiState = WorkLogUiState(
                keyword = "BAT",
                type = WorkLogType.INBOUND,
                period = WorkLogPeriod.TODAY,
                today = LocalDate.of(2026, 12, 15),
                from = LocalDate.of(2026, 12, 15),
                to = LocalDate.of(2026, 12, 15),
                list = WorkLogListState.Success(days = emptyList(), totalCount = 0, hasNext = false),
            ),
            onBackClick = {},
            onKeywordChange = {},
            onPeriodSelect = {},
            onPeriodFieldClick = {},
            onTypeSelect = {},
            onFilterClear = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
            onItemClick = {},
        )
    }
}
