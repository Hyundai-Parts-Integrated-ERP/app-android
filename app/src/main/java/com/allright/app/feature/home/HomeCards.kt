package com.allright.app.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow

// M-HOME에서만 쓰는 카드들. 다른 화면에서도 쓰게 되면 designsystem으로 옮긴다.

/** 상단바 종 아이콘. 안 읽은 알림이 있으면 개수 배지를 단다. */
@Composable
internal fun NotificationBell(count: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Box {
            Icon(
                painter = painterResource(R.drawable.ic_bell),
                contentDescription = if (count > 0) "알림, 안 읽은 알림 ${count}개" else "알림",
                tint = AllRightTheme.colors.text1,
            )
            if (count > 0) {
                Text(
                    text = if (count > MAX_BADGE_COUNT) "$MAX_BADGE_COUNT+" else "$count",
                    modifier = Modifier
                        .offset(x = 10.dp, y = (-7).dp)
                        .clearAndSetSemantics {}
                        .background(AllRightTheme.colors.count, CircleShape)
                        .heightIn(min = 16.dp)
                        .widthIn(min = 16.dp)
                        .padding(horizontal = 5.dp),
                    style = AllRightTheme.typography.badge,
                    color = AllRightTheme.colors.surface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private const val MAX_BADGE_COUNT = 99

/** 인사와 도착 대기 건수. 건수 줄을 누르면 발주 현황으로 간다. */
@Composable
internal fun TodayCard(
    userName: String,
    jobLabel: String,
    summary: HomeSummaryState,
    onAwaitingReceiptClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val awaitingText = when (summary) {
        HomeSummaryState.Loading -> ""
        HomeSummaryState.Error -> "—건"
        is HomeSummaryState.Success -> summary.awaitingReceiptCount?.let { "${it}건" } ?: "—건"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow()
            .background(AllRightTheme.colors.surface, AllRightShapes.large)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (jobLabel.isNotEmpty()) {
                    Text(
                        text = jobLabel,
                        modifier = Modifier
                            .background(AllRightTheme.colors.secondary, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        style = AllRightTheme.typography.badge,
                        color = AllRightTheme.colors.main,
                    )
                }
                Text(
                    text = "$userName 님,\n오늘 처리할 항목입니다",
                    style = AllRightTheme.typography.title,
                    color = AllRightTheme.colors.text1,
                )
            }
            Image(
                painter = painterResource(R.drawable.ic_logo_mark),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
        }
        HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AllRightShapes.small)
                .clickable(onClickLabel = "발주 현황 보기", role = Role.Button, onClick = onAwaitingReceiptClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "도착 대기",
                modifier = Modifier.weight(1f),
                style = AllRightTheme.typography.body,
                color = AllRightTheme.colors.text2,
            )
            Text(
                text = awaitingText,
                style = AllRightTheme.typography.section,
                color = AllRightTheme.colors.main,
            )
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = null,
                tint = AllRightTheme.colors.text3,
            )
        }
    }
}

/** 큰 스캔 카드. 입고는 파란색, 출고는 검은색 바탕이다. */
@Composable
internal fun ScanCard(
    title: String,
    caption: String,
    @DrawableRes image: Int,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ImageTile(image = image, background = AllRightTheme.colors.surface)
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = null,
                tint = AllRightTheme.colors.surface,
            )
        }
        Spacer(modifier = Modifier.height(36.dp))
        Text(text = title, style = AllRightTheme.typography.title, color = AllRightTheme.colors.surface)
        Text(text = caption, style = AllRightTheme.typography.label, color = AllRightTheme.colors.surface)
    }
}

/** 작은 바로가기 카드(재고 조회, 내 작업 이력). */
@Composable
internal fun ShortcutCard(
    title: String,
    caption: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(AllRightTheme.colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, top = 16.dp, end = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, tint = AllRightTheme.colors.main, background = AllRightTheme.colors.tint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AllRightTheme.typography.bodyBold,
                color = AllRightTheme.colors.text1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = caption, style = AllRightTheme.typography.caption, color = AllRightTheme.colors.text3)
        }
    }
}

/** 구역 제목과 오른쪽 "더보기". */
@Composable
internal fun SectionHeader(
    title: String,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.section,
            color = AllRightTheme.colors.text1,
        )
        Row(
            modifier = Modifier
                .clip(AllRightShapes.small)
                .clickable(onClickLabel = "$title 더보기", role = Role.Button, onClick = onMoreClick)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "더보기", style = AllRightTheme.typography.labelMedium, color = AllRightTheme.colors.main)
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AllRightTheme.colors.main,
            )
        }
    }
}

/** 최근 활동 카드. 불러오는 중·실패·0건일 때도 카드 모양은 그대로 둔다. */
@Composable
internal fun RecentActivityCard(
    summary: HomeSummaryState,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .cardShadow()
            .background(AllRightTheme.colors.surface, AllRightShapes.large)
            .padding(20.dp),
    ) {
        when (summary) {
            HomeSummaryState.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MESSAGE_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = AllRightTheme.colors.main,
                    strokeWidth = 2.dp,
                )
            }
            HomeSummaryState.Error -> CardMessage(
                message = "최근 활동을 불러오지 못했습니다",
                actionLabel = "다시 시도",
                onActionClick = onRetryClick,
            )
            is HomeSummaryState.Success ->
                if (summary.recentActivities.isEmpty()) {
                    CardMessage(message = "최근 활동이 없습니다")
                } else {
                    summary.recentActivities.forEachIndexed { index, activity ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                thickness = 1.dp,
                                color = AllRightTheme.colors.divider,
                            )
                        }
                        RecentActivityRow(activity = activity)
                    }
                }
        }
    }
}

private val MESSAGE_HEIGHT = 120.dp

@Composable
private fun RecentActivityRow(activity: RecentActivity) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImageTile(
            image = if (activity.isIncrease) R.drawable.ic_inbox else R.drawable.ic_wrench,
            background = AllRightTheme.colors.tint,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = activity.itemName,
                style = AllRightTheme.typography.bodyBold,
                color = AllRightTheme.colors.text1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = activity.description,
                style = AllRightTheme.typography.label,
                color = AllRightTheme.colors.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = activity.quantityText,
                style = AllRightTheme.typography.bodyBold,
                color = if (activity.isIncrease) AllRightTheme.colors.main else AllRightTheme.colors.text1,
            )
            Text(text = activity.timeText, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
        }
    }
}

/** 카드 안 안내 문구. [actionLabel]이 있으면 그 아래 글자 버튼을 둔다. */
@Composable
private fun CardMessage(
    message: String,
    actionLabel: String? = null,
    onActionClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MESSAGE_HEIGHT),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = message, style = AllRightTheme.typography.body, color = AllRightTheme.colors.text3)
        if (actionLabel != null) {
            Text(
                text = actionLabel,
                modifier = Modifier
                    .clip(AllRightShapes.small)
                    .clickable(role = Role.Button, onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                style = AllRightTheme.typography.labelMedium,
                color = AllRightTheme.colors.main,
            )
        }
    }
}

/** 둥근 사각형 안의 여러 색 그림. 피그마의 EmojiTile이다. 그림 색을 그대로 쓰려고 [Image]로 그린다. */
@Composable
private fun ImageTile(
    @DrawableRes image: Int,
    background: Color,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(background, AllRightShapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** 둥근 사각형 안의 한 색 아이콘. [tint] 색으로 칠한다. */
@Composable
private fun IconTile(
    @DrawableRes icon: Int,
    tint: Color,
    background: Color,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(background, AllRightShapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = tint,
        )
    }
}
