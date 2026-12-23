package com.allright.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightNotice
import com.allright.app.core.designsystem.component.AllRightTopBar
import com.allright.app.core.designsystem.theme.AllRightTheme

/** M-HOME 모바일 홈. 카드를 누르면 해당 화면으로 이동한다. */
@Composable
fun HomeScreen(
    onNotificationClick: () -> Unit,
    onAwaitingReceiptClick: () -> Unit,
    onScanInClick: () -> Unit,
    onScanOutClick: () -> Unit,
    onInventoryClick: () -> Unit,
    onWorkLogClick: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // 앱이나 홈 탭, 알림 화면에서 돌아올 때마다 날짜 글자를 확인하고 알림 수를 다시 받는다.
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    HomeContent(
        uiState = uiState,
        onNotificationClick = onNotificationClick,
        onAwaitingReceiptClick = onAwaitingReceiptClick,
        onScanInClick = onScanInClick,
        onScanOutClick = onScanOutClick,
        onInventoryClick = onInventoryClick,
        onWorkLogClick = onWorkLogClick,
        onRetryClick = viewModel::retrySummary,
    )
}

@Composable
internal fun HomeContent(
    uiState: HomeUiState,
    onNotificationClick: () -> Unit,
    onAwaitingReceiptClick: () -> Unit,
    onScanInClick: () -> Unit,
    onScanOutClick: () -> Unit,
    onInventoryClick: () -> Unit,
    onWorkLogClick: () -> Unit,
    onRetryClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightTopBar(title = uiState.branchTitle) {
            NotificationBell(
                count = uiState.unreadNotificationCount,
                onClick = onNotificationClick,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TodayCard(
                userName = uiState.userName,
                jobLabel = uiState.jobLabel,
                summary = uiState.summary,
                onAwaitingReceiptClick = onAwaitingReceiptClick,
            )
            if (uiState.isOffline) {
                AllRightNotice(
                    title = "네트워크 연결이 필요합니다",
                    message = "연결되면 입출고 스캔을 사용할 수 있습니다",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScanCard(
                    title = "입고 스캔",
                    caption = "IN · 입고 확인",
                    image = R.drawable.ic_inbox,
                    containerColor = AllRightTheme.colors.main,
                    onClick = onScanInClick,
                    enabled = !uiState.isOffline,
                    modifier = Modifier.weight(1f),
                )
                ScanCard(
                    title = "출고 스캔",
                    caption = "OUT · 작업 사용",
                    image = R.drawable.ic_wrench,
                    containerColor = AllRightTheme.colors.text1,
                    onClick = onScanOutClick,
                    enabled = !uiState.isOffline,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutCard(
                    title = "재고 조회",
                    caption = "부품 검색",
                    icon = R.drawable.ic_search,
                    onClick = onInventoryClick,
                    modifier = Modifier.weight(1f),
                )
                ShortcutCard(
                    title = "내 작업 이력",
                    caption = "최근 30일",
                    icon = R.drawable.ic_edit,
                    onClick = onWorkLogClick,
                    modifier = Modifier.weight(1f),
                )
            }
            SectionHeader(title = "최근 활동", onMoreClick = onWorkLogClick)
            RecentActivityCard(
                summary = uiState.summary,
                onRetryClick = onRetryClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private val PreviewUiState = HomeUiState(
    branchTitle = "서울 강남지점 · WH-BR-001",
    userName = "정민수",
    jobLabel = "정비사",
    unreadNotificationCount = 3,
    summary = HomeSummaryState.Success(
        awaitingReceiptCount = 2,
        recentActivities = listOf(
            RecentActivity(1, "에어 클리너 카트리지", "입고 · HMC-EN-10331", "+60 EA", true, "오늘 09:14"),
            RecentActivity(2, "엔진오일 필터", "출고 · HMC-EN-10042", "-4 EA", false, "어제 17:22"),
            RecentActivity(3, "브레이크 패드 (후륜)", "입고 · BRK-PAD-RR-001", "+30 SET", true, "5/19 11:08"),
        ),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 900)
@Composable
private fun HomeContentPreview() {
    AllRightTheme {
        HomeContent(
            uiState = PreviewUiState,
            onNotificationClick = {},
            onAwaitingReceiptClick = {},
            onScanInClick = {},
            onScanOutClick = {},
            onInventoryClick = {},
            onWorkLogClick = {},
            onRetryClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 900)
@Composable
private fun HomeContentErrorPreview() {
    AllRightTheme {
        HomeContent(
            uiState = PreviewUiState.copy(
                unreadNotificationCount = 0,
                summary = HomeSummaryState.Error,
            ),
            onNotificationClick = {},
            onAwaitingReceiptClick = {},
            onScanInClick = {},
            onScanOutClick = {},
            onInventoryClick = {},
            onWorkLogClick = {},
            onRetryClick = {},
        )
    }
}
