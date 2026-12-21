package com.allright.app.feature.my

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.BuildConfig
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightImageTile
import com.allright.app.core.designsystem.component.AllRightTopBar
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator

/**
 * M-MY 마이(피그마 "06 마이"). 자주 보는 것부터 본인 정보 → 내 작업 이력 → 계정 → 앱 → 로그아웃 순서로 둔다.
 */
@Composable
fun MyScreen(
    onWorkLogClick: () -> Unit,
    onPasswordChangeClick: () -> Unit,
    onLogout: () -> Unit,
    viewModel: MyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // 비밀번호를 바꾸고 돌아오면 마지막 변경일이 달라지므로 내 정보를 다시 받는다.
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    MyContent(
        uiState = uiState,
        appVersion = BuildConfig.VERSION_NAME,
        onWorkLogClick = onWorkLogClick,
        onRecentWorkRetryClick = viewModel::onRecentWorkRetry,
        onProfileRetryClick = viewModel::onProfileRetry,
        onRefresh = viewModel::onRefresh,
        onPasswordChangeClick = onPasswordChangeClick,
        onLoginHistoryClick = viewModel::onLoginHistoryClick,
        onLogoutClick = viewModel::onLogoutClick,
    )

    uiState.loginHistory?.let { loginHistory ->
        LoginHistorySheet(
            state = loginHistory,
            onDismiss = viewModel::onLoginHistoryDismiss,
            onRetryClick = viewModel::onLoginHistoryRetry,
        )
    }
    if (uiState.isLogoutDialogOpen) {
        AllRightDialog(
            title = "로그아웃하시겠습니까?",
            message = "다시 사용하려면 사번으로 로그인해야 합니다.",
            confirmText = "로그아웃",
            dismissText = "취소",
            confirmStyle = AllRightButtonStyle.DangerSolid,
            onConfirm = {
                viewModel.onLogoutDismiss()
                onLogout()
            },
            onDismissRequest = viewModel::onLogoutDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MyContent(
    uiState: MyUiState,
    appVersion: String,
    onWorkLogClick: () -> Unit,
    onRecentWorkRetryClick: () -> Unit,
    onProfileRetryClick: () -> Unit,
    onRefresh: () -> Unit,
    onPasswordChangeClick: () -> Unit,
    onLoginHistoryClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightTopBar(title = "마이")
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProfileHeader(uiState = uiState, onRetryClick = onProfileRetryClick)
                SectionTitle(title = "내 작업 이력", actionLabel = "전체 보기", onActionClick = onWorkLogClick)
                RecentWorkCard(state = uiState.recentWork, onRetryClick = onRecentWorkRetryClick)
                SectionTitle(title = "계정")
                MenuCard {
                    MenuRow(
                        icon = R.drawable.ic_lock,
                        title = "비밀번호 변경",
                        caption = uiState.passwordChangedText,
                        onClick = onPasswordChangeClick,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        thickness = 1.dp,
                        color = AllRightTheme.colors.divider,
                    )
                    MenuRow(
                        icon = R.drawable.ic_clock,
                        title = "최근 로그인 기록",
                        caption = "최근 5건",
                        onClick = onLoginHistoryClick,
                    )
                }
                SectionTitle(title = "앱")
                MenuCard {
                    MenuRow(icon = R.drawable.ic_phone, title = "앱 정보", value = "버전 $appVersion")
                }
                AllRightButton(
                    text = "로그아웃",
                    onClick = onLogoutClick,
                    modifier = Modifier.padding(top = 12.dp),
                    style = AllRightButtonStyle.Danger,
                )
            }
        }
    }
}

/** 이름 첫 글자 칸, 역할 칩, 이름, 사번·직책, 소속. */
@Composable
private fun ProfileHeader(uiState: MyUiState, onRetryClick: () -> Unit) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Row(
        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(colors.tint, AllRightShapes.large),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = uiState.name.take(1), style = typography.title, color = colors.main)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (uiState.roleLabel.isNotEmpty()) {
                Text(
                    text = uiState.roleLabel,
                    modifier = Modifier
                        .background(colors.secondary, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    style = typography.badge,
                    color = colors.main,
                )
            }
            Text(text = "${uiState.name}님", style = typography.title, color = colors.text1)
            Text(text = uiState.employeeText, style = typography.label, color = colors.text3)
            if (uiState.tenancyText.isNotEmpty()) {
                Text(text = uiState.tenancyText, style = typography.label, color = colors.text3)
            }
            if (uiState.isProfileError) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "내 정보를 불러오지 못했습니다", style = typography.label, color = colors.red)
                    Text(
                        text = "다시 시도",
                        modifier = Modifier
                            .clip(AllRightShapes.small)
                            .clickable(onClickLabel = "내 정보 다시 불러오기", role = Role.Button, onClick = onRetryClick)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        style = typography.labelMedium,
                        color = colors.main,
                    )
                }
            }
        }
    }
}

/** 구역 제목. [actionLabel]이 있으면 오른쪽에 파란 글자 버튼을 둔다. */
@Composable
private fun SectionTitle(
    title: String,
    actionLabel: String? = null,
    onActionClick: () -> Unit = {},
) {
    val colors = AllRightTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.section,
            color = colors.text1,
        )
        if (actionLabel != null) {
            Row(
                modifier = Modifier
                    .clip(AllRightShapes.small)
                    .clickable(onClickLabel = "$title $actionLabel", role = Role.Button, onClick = onActionClick)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = actionLabel, style = AllRightTheme.typography.labelMedium, color = colors.main)
                Icon(
                    painter = painterResource(R.drawable.ic_right),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.main,
                )
            }
        }
    }
}

/** 내 작업 이력 최근 5건. 불러오는 중·실패·0건일 때도 카드 모양은 그대로 둔다. */
@Composable
private fun RecentWorkCard(state: RecentWorkState, onRetryClick: () -> Unit) {
    MenuCard(contentPadding = 20.dp) {
        when (state) {
            RecentWorkState.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MESSAGE_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
            RecentWorkState.Error -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MESSAGE_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                ListMessage(
                    message = "작업 이력을 불러오지 못했습니다",
                    actionLabel = "다시 시도",
                    onActionClick = onRetryClick,
                )
            }
            is RecentWorkState.Success ->
                if (state.items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(MESSAGE_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
                        ListMessage(message = "최근 1년 동안 처리한 작업이 없습니다")
                    }
                } else {
                    state.items.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                thickness = 1.dp,
                                color = AllRightTheme.colors.divider,
                            )
                        }
                        RecentWorkRow(item = item)
                    }
                }
        }
    }
}

private val MESSAGE_HEIGHT = 120.dp

@Composable
private fun RecentWorkRow(item: RecentWorkItem) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AllRightImageTile(
            image = if (item.isIncrease) R.drawable.ic_inbox else R.drawable.ic_wrench,
            background = colors.tint,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.itemName,
                style = typography.bodyBold,
                color = colors.text1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.description,
                style = typography.label,
                color = colors.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.quantityText,
                style = typography.bodyBold,
                color = if (item.isIncrease) colors.main else colors.text1,
            )
            Text(text = item.timeText, style = typography.label, color = colors.text3)
        }
    }
}

/** 흰 카드. 계정·앱 목록과 최근 작업이 같은 모양을 쓴다. */
@Composable
private fun MenuCard(
    contentPadding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(AllRightTheme.colors.surface)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * 목록 한 줄. 왼쪽에 [icon]을 연한 칸에 넣고, [onClick]이 있으면 누를 수 있고 오른쪽에 화살표를,
 * 없으면 [value]를 오른쪽에 둔다.
 *
 * @param caption 제목 아래 작은 글자. 예: "마지막 변경: 2026-12-10"
 */
@Composable
private fun MenuRow(
    @DrawableRes icon: Int,
    title: String,
    caption: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AllRightImageTile(image = icon, background = colors.tint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = typography.bodyBold, color = colors.text1)
            if (caption != null) {
                Text(text = caption, style = typography.label, color = colors.text3)
            }
        }
        if (value != null) {
            Text(text = value, style = typography.body, color = colors.text3)
        }
        if (onClick != null) {
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.text3,
            )
        }
    }
}

private val PreviewUiState = MyUiState(
    name = "정민수",
    roleLabel = "지점 직원",
    employeeText = "사번 BR002 · 정비사",
    tenancyText = "서울 강남지점 · WH-BR-001",
    passwordChangedText = "마지막 변경: 2026-12-10",
    recentWork = RecentWorkState.Success(
        listOf(
            RecentWorkItem(1, "배터리 12V 60Ah", "발주 도착 입고 · BAT-12V-60", "+10 EA", true, "오늘 14:02"),
            RecentWorkItem(2, "브레이크 패드 (후륜)", "출고 · 수리 · BRK-PAD-RR-001", "-4 SET", false, "어제 10:15"),
        ),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 1000)
@Composable
private fun MyContentPreview() {
    AllRightTheme {
        MyContent(
            uiState = PreviewUiState,
            appVersion = "1.0",
            onWorkLogClick = {},
            onRecentWorkRetryClick = {},
            onProfileRetryClick = {},
            onRefresh = {},
            onPasswordChangeClick = {},
            onLoginHistoryClick = {},
            onLogoutClick = {},
        )
    }
}
