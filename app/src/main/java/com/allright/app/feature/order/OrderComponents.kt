package com.allright.app.feature.order

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.component.AllRightBadge
import com.allright.app.core.designsystem.component.AllRightBadgeStyle
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor

// 발주 현황·상세·요청이 함께 쓰는 부품과 글자.

/** 상태 이름. 피그마와 같이 거절 대신 "반려"를 쓴다. */
internal val SalesOrderStatus.label: String
    get() = when (this) {
        SalesOrderStatus.REQUESTED -> "승인 대기"
        SalesOrderStatus.APPROVED -> "입고 대기"
        SalesOrderStatus.RECEIVED -> "입고 완료"
        SalesOrderStatus.REJECTED -> "반려"
        SalesOrderStatus.CANCELED -> "취소"
    }

/** 상태가 바뀐 일을 부르는 말. 카드의 "05-23 승인"에 쓴다. 요청 상태는 없다. */
internal val SalesOrderStatus.changeLabel: String?
    get() = when (this) {
        SalesOrderStatus.REQUESTED -> null
        SalesOrderStatus.APPROVED -> "승인"
        SalesOrderStatus.RECEIVED -> "입고"
        SalesOrderStatus.REJECTED -> "반려"
        SalesOrderStatus.CANCELED -> "취소"
    }

internal val SalesOrderPriority.label: String
    get() = when (this) {
        SalesOrderPriority.NORMAL -> "일반"
        SalesOrderPriority.URGENT -> "긴급"
    }

/** 상태 배지(피그마 Badge). 승인 대기는 테두리, 입고 대기는 파랑, 반려는 빨강, 나머지는 회색이다. */
@Composable
internal fun OrderStatusBadge(status: SalesOrderStatus, modifier: Modifier = Modifier) {
    val style = when (status) {
        SalesOrderStatus.REQUESTED -> AllRightBadgeStyle.Outline
        SalesOrderStatus.APPROVED -> AllRightBadgeStyle.Accent
        SalesOrderStatus.REJECTED -> AllRightBadgeStyle.Danger
        SalesOrderStatus.RECEIVED, SalesOrderStatus.CANCELED -> AllRightBadgeStyle.Neutral
    }
    AllRightBadge(text = status.label, modifier = modifier, style = style)
}

/** "05-22" */
internal fun TemporalAccessor.toMonthDayText(): String = MonthDayFormatter.format(this)

/** "2026-05-26" */
internal fun TemporalAccessor.toDateText(): String = DateFormatter.format(this)

private val MonthDayFormatter = DateTimeFormatter.ofPattern("MM-dd")
private val DateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * 발주 카드(피그마 OrderCard). 누르면 상세로 간다.
 * 입고 대기 발주면 아래에 "입고 확인" 버튼을 둔다([onReceiveClick]).
 */
@Composable
internal fun OrderCard(
    order: SalesOrderSummary,
    onClick: () -> Unit,
    onReceiveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = order.soNo,
                modifier = Modifier.weight(1f),
                style = typography.label,
                color = colors.text3,
            )
            OrderStatusBadge(status = order.status)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = order.title,
                style = typography.bodyBold,
                color = colors.text1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildAnnotatedString {
                    if (order.priority == SalesOrderPriority.URGENT) {
                        withStyle(SpanStyle(color = colors.red, fontWeight = FontWeight.Bold)) {
                            append(SalesOrderPriority.URGENT.label)
                        }
                        append(" · ")
                    }
                    append(order.summaryText)
                },
                style = typography.label,
                color = colors.text3,
            )
        }
        if (order.status == SalesOrderStatus.ARRIVAL_WAITING) {
            AllRightButton(text = "입고 확인", onClick = onReceiveClick, style = AllRightButtonStyle.Accent)
        }
    }
}

/** 카드 제목. 예: "배터리 12V 60Ah 외 1건" */
internal val SalesOrderSummary.title: String
    get() = if (lineCount > 1) "$representativeItemName 외 ${lineCount - 1}건" else representativeItemName

/** 카드 아래 줄. 예: "05-22 요청 · 05-23 승인 · 정민수" */
private val SalesOrderSummary.summaryText: String
    get() = listOfNotNull(
        "${requestedAt.toMonthDayText()} 요청",
        status.changeLabel?.let { label -> statusChangedAt?.let { "${it.toMonthDayText()} $label" } },
        requestedByName,
    ).joinToString(" · ")

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun OrderCardPreview() {
    val requestedAt = OffsetDateTime.of(2026, 5, 22, 10, 0, 0, 0, ZoneOffset.ofHours(9))
    AllRightTheme {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OrderCard(
                order = SalesOrderSummary(
                    "SO-2026-0003", SalesOrderStatus.APPROVED, SalesOrderPriority.NORMAL, "정민수", requestedAt,
                    null, "배터리 12V 60Ah", 2, 18, requestedAt.plusDays(1),
                ),
                onClick = {},
                onReceiveClick = {},
            )
            OrderCard(
                order = SalesOrderSummary(
                    "SO-2026-0004", SalesOrderStatus.REQUESTED, SalesOrderPriority.URGENT, "한미영",
                    requestedAt.plusDays(3), null, "엔진오일 5W-30 1L", 1, 30, null,
                ),
                onClick = {},
                onReceiveClick = {},
            )
        }
    }
}
