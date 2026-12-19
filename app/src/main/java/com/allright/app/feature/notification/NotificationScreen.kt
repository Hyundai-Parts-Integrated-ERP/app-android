package com.allright.app.feature.notification

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightImageTile
import com.allright.app.core.designsystem.component.AllRightTopBarTextAction
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.NotificationSource
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator

/**
 * M-NOTI 알림. 내 알림을 오늘·어제·이전으로 묶어 카드로 보여 준다(피그마 "MOBILE · M-NOTI 알림"을 내 작업 이력과 같은 카드 모양으로).
 * 종류 탭은 서버에 종류 조건이 없어 두지 않고, 카드의 그림과 "발주 · 16:40" 같은 글자로 종류를 알린다.
 * 카드를 누르면 읽음으로 바꾸고, 발주 알림은 발주 상세로, 재고 알림은 재고 탭의 그 부품 상세로 간다.
 *
 * @param onOrderClick 발주 상세로 간다. 발주 번호를 받는다.
 * @param onStockClick 재고 탭으로 간다. 부품 코드가 있으면 받아서 그 부품 상세를 연다.
 * @param onShowMessage 화면 아래 안내(토스트)를 띄운다.
 */
@Composable
fun NotificationScreen(
    onBackClick: () -> Unit,
    onOrderClick: (soNumber: String) -> Unit,
    onStockClick: (sku: String?) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: NotificationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            onShowMessage(it)
            viewModel.onMessageShown()
        }
    }

    NotificationContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onReadAllClick = viewModel::onReadAllClick,
        onItemClick = { item ->
            viewModel.onItemClick(item.id)
            when (val destination = item.destination) {
                is NotificationDestination.Order -> onOrderClick(destination.soNumber)
                is NotificationDestination.Stock -> onStockClick(destination.sku)
                null -> Unit
            }
        },
        onRetryClick = viewModel::onRetry,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onLoadMoreRetryClick = viewModel::onLoadMoreRetry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationContent(
    uiState: NotificationUiState,
    onBackClick: () -> Unit,
    onReadAllClick: () -> Unit,
    onItemClick: (NotificationItem) -> Unit,
    onRetryClick: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightBackTopBar(title = "알림", onBackClick = onBackClick) {
            AllRightTopBarTextAction(text = "모두 읽음", onClick = onReadAllClick, enabled = uiState.hasUnread)
        }
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val list = uiState.list) {
                NotificationListState.Loading -> CenteredBox { LoadingIndicator() }
                NotificationListState.Error -> CenteredBox {
                    ListMessage(
                        message = "알림을 불러오지 못했습니다",
                        actionLabel = "다시 시도",
                        onActionClick = onRetryClick,
                    )
                }
                is NotificationListState.Success ->
                    if (list.groups.isEmpty()) {
                        CenteredBox { EmptyNotice() }
                    } else {
                        NotificationList(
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

/** 당겨서 새로고침이 되도록 스크롤할 수 있는 칸 가운데에 내용을 둔다. */
@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 120.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        content()
    }
}

/** 알림이 없을 때. 두 줄 안내는 길이가 비슷하도록 줄을 직접 나눈다. */
@Composable
private fun EmptyNotice() {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Column(
        modifier = Modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(colors.tint, AllRightShapes.large),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_notice),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = "새 알림이 없습니다",
            modifier = Modifier.padding(top = 16.dp),
            style = typography.section,
            color = colors.text1,
        )
        Text(
            text = "발주와 재고 소식을\n여기에서 모아 볼 수 있습니다",
            modifier = Modifier.padding(top = 8.dp),
            style = typography.label.copy(lineBreak = PhraseLineBreak),
            color = colors.text3,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 날짜 묶음 머리글과 알림 카드 목록. 끝에서 [LOAD_MORE_THRESHOLD]개 안쪽이 보이면 다음 페이지를 부른다.
 * 새로고침이나 다음 페이지 조회가 끝나 다시 부를 수 있게 되면, 스크롤하지 않아도 끝 근처인지 다시 본다.
 */
@Composable
private fun NotificationList(
    list: NotificationListState.Success,
    isRefreshing: Boolean,
    onLoadMore: () -> Unit,
    onLoadMoreRetryClick: () -> Unit,
    onItemClick: (NotificationItem) -> Unit,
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
        list.groups.forEach { group ->
            item(key = "group/${group.title}") {
                Text(
                    text = group.title,
                    modifier = Modifier.padding(top = 12.dp),
                    style = AllRightTheme.typography.labelMedium,
                    color = AllRightTheme.colors.text3,
                )
            }
            items(items = group.items, key = { it.id }) { item ->
                NotificationCard(item = item, onClick = { onItemClick(item) })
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
                            message = "다음 알림을 불러오지 못했습니다",
                            actionLabel = "다시 시도",
                            onActionClick = onLoadMoreRetryClick,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 알림 카드 한 장. 안 읽은 알림은 오른쪽 위에 파란 점을 찍고, 읽은 알림은 그림을 회색으로 바꾸고 글자를 흐리게 쓴다.
 * 본문은 띄어쓰기 단위로 줄을 바꾼다(Android 13 이상. 그 아래에서는 글자 단위로 바뀐다).
 */
@Composable
private fun NotificationCard(item: NotificationItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
    ) {
        AllRightImageTile(
            image = item.source.image,
            background = when {
                item.isRead -> colors.tile
                item.source == NotificationSource.STOCK || item.source == NotificationSource.UNKNOWN -> colors.amberTint
                else -> colors.tint
            },
            colorFilter = if (item.isRead) GrayFilter else null,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = (if (item.isRead) typography.body else typography.bodyBold).copy(lineBreak = PhraseLineBreak),
                color = if (item.isRead) colors.text2 else colors.text1,
            )
            Text(
                text = item.body,
                modifier = Modifier.padding(top = 4.dp),
                style = typography.label.copy(lineBreak = PhraseLineBreak),
                color = if (item.isRead) colors.text3 else colors.text2,
            )
            Text(
                text = item.metaText,
                modifier = Modifier.padding(top = 6.dp),
                style = typography.caption,
                color = colors.text3,
            )
        }
        if (!item.isRead) {
            Box(
                modifier = Modifier
                    .padding(top = 7.dp)
                    .size(8.dp)
                    .background(colors.main, CircleShape)
                    .clearAndSetSemantics { contentDescription = "안 읽음" },
            )
        }
    }
}

/** 종류별 그림. 발주는 트럭, 재고는 상자, 앱이 모르는 종류는 종이다. */
@get:DrawableRes
private val NotificationSource.image: Int
    get() = when (this) {
        NotificationSource.SALES_ORDER, NotificationSource.PURCHASE_ORDER -> R.drawable.ic_truck
        NotificationSource.STOCK -> R.drawable.ic_box
        NotificationSource.UNKNOWN -> R.drawable.ic_notice
    }

/** 한국어를 음절이 아닌 띄어쓰기 단위로 줄바꿈한다(Android 13 이상). */
private val PhraseLineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)

/** 읽은 알림의 그림을 회색으로 바꾼다. */
private val GrayFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private const val LOAD_MORE_THRESHOLD = 3

private val PreviewGroups = listOf(
    NotificationGroup(
        title = "오늘",
        items = listOf(
            NotificationItem(6, NotificationSource.STOCK, "재고 부족", "배터리 12V 60Ah\n현재 5 EA · 안전재고 8 EA", "재고 · 09:20", false, NotificationDestination.Stock("BAT-12V-60")),
        ),
    ),
    NotificationGroup(
        title = "어제",
        items = listOf(
            NotificationItem(
                5,
                NotificationSource.SALES_ORDER,
                "발주 출고",
                "SO-2026-0003이 출고되었습니다.\n도착 시 입고를 확인해 주세요.",
                "발주 · 16:40",
                false,
                NotificationDestination.Order("SO-2026-0003"),
            ),
        ),
    ),
    NotificationGroup(
        title = "이전",
        items = listOf(
            NotificationItem(
                4,
                NotificationSource.SALES_ORDER,
                "발주 출고",
                "SO-2026-0002가 출고되었습니다.\n도착 시 입고를 확인해 주세요.",
                "발주 · 12월 14일",
                true,
                NotificationDestination.Order("SO-2026-0002"),
            ),
        ),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun NotificationContentPreview() {
    AllRightTheme {
        NotificationContent(
            uiState = NotificationUiState(list = NotificationListState.Success(groups = PreviewGroups, hasNext = false)),
            onBackClick = {},
            onReadAllClick = {},
            onItemClick = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun NotificationContentEmptyPreview() {
    AllRightTheme {
        NotificationContent(
            uiState = NotificationUiState(list = NotificationListState.Success(groups = emptyList(), hasNext = false)),
            onBackClick = {},
            onReadAllClick = {},
            onItemClick = {},
            onRetryClick = {},
            onRefresh = {},
            onLoadMore = {},
            onLoadMoreRetryClick = {},
        )
    }
}
