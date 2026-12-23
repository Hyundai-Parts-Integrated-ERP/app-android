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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.component.AllRightBadge
import com.allright.app.core.designsystem.component.AllRightBadgeStyle
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.RejectReason
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale

// 발주 현황·상세·요청이 함께 쓰는 부품과 글자.

/** 상태 이름. 웹과 같은 말을 쓴다(반려 대신 "거절"). */
internal val SalesOrderStatus.label: String
    get() = when (this) {
        SalesOrderStatus.REQUESTED -> "승인 대기"
        SalesOrderStatus.APPROVED -> "입고 대기"
        SalesOrderStatus.RECEIVED -> "입고 완료"
        SalesOrderStatus.REJECTED -> "거절"
        SalesOrderStatus.CANCELED -> "취소"
    }

/** 상태 배지. 웹 지점 발주와 같은 색이다: 승인 대기 주황, 입고 대기 파랑, 입고 완료 연두, 거절·취소 코랄. */
@Composable
internal fun OrderStatusBadge(status: SalesOrderStatus, modifier: Modifier = Modifier) {
    val style = when (status) {
        SalesOrderStatus.REQUESTED -> AllRightBadgeStyle.Orange
        SalesOrderStatus.APPROVED -> AllRightBadgeStyle.Primary
        SalesOrderStatus.RECEIVED -> AllRightBadgeStyle.Lime
        SalesOrderStatus.REJECTED, SalesOrderStatus.CANCELED -> AllRightBadgeStyle.Coral
    }
    AllRightBadge(text = status.label, modifier = modifier, style = style)
}

/** 거절 사유 이름. 웹과 같은 말을 쓴다. */
internal val RejectReason.label: String
    get() = when (this) {
        RejectReason.OUT_OF_STOCK -> "재고 부족"
        RejectReason.POLICY_VIOLATION -> "정책 위반"
        RejectReason.DUPLICATE_REQUEST -> "중복 요청"
        RejectReason.OTHER -> "기타"
    }

/** 긴급도 이름. 피그마와 같이 "일반"·"긴급"이다. */
internal val SalesOrderPriority.label: String
    get() = when (this) {
        SalesOrderPriority.NORMAL -> "일반"
        SalesOrderPriority.URGENT -> "긴급"
    }

/** 서버에 API가 없어 막은 버튼 아래 안내. 예: "입고 확인은 서버 준비 후 사용할 수 있습니다" */
@Composable
internal fun NotReadyCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth(),
        style = AllRightTheme.typography.label,
        color = AllRightTheme.colors.text3,
        textAlign = TextAlign.Center,
    )
}

internal const val MESSAGE_RECEIVE_NOT_READY = "입고 확인은 서버 준비 후 사용할 수 있습니다"
internal const val MESSAGE_CANCEL_NOT_READY = "요청 취소는 서버 준비 후 사용할 수 있습니다"

/** 수량과 단위. 서버 발주 응답에는 단위가 없어 비어 있으면 숫자만 쓴다. 예: "10 EA", "10" */
internal fun quantityText(quantity: Int, unit: String): String =
    if (unit.isBlank()) quantity.toString() else "$quantity $unit"

/** 금액. 기기 언어와 관계없이 쉼표로 끊는다. 예: "1,258,000원" */
internal fun Long.toWonText(): String = "%,d원".format(Locale.KOREA, this)

/** "05-22" */
internal fun TemporalAccessor.toMonthDayText(): String = MonthDayFormatter.format(this)

/** "2026-05-26" */
internal fun TemporalAccessor.toDateText(): String = DateFormatter.format(this)

private val MonthDayFormatter = DateTimeFormatter.ofPattern("MM-dd")
private val DateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * 발주 카드(피그마 OrderCard). 누르면 상세로 간다.
 * 제목은 첫 줄 부품 이름이고 오른쪽에 총액을 쓴다. 긴급·지연이면 아래 줄 앞에 표를 붙인다.
 * 입고 대기 발주면 아래에 "입고 확인" 버튼을 둔다([onReceiveClick]).
 *
 * @param canReceive false면 서버에 입고 확인 API가 없어 버튼을 막고 아래에 안내를 붙인다.
 */
@Composable
internal fun OrderCard(
    order: SalesOrderSummary,
    onClick: () -> Unit,
    onReceiveClick: () -> Unit,
    modifier: Modifier = Modifier,
    canReceive: Boolean = true,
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
                text = order.soNumber,
                modifier = Modifier.weight(1f),
                style = typography.label,
                color = colors.text3,
            )
            OrderStatusBadge(status = order.status)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = order.title,
                    modifier = Modifier.weight(1f),
                    style = typography.bodyBold,
                    color = colors.text1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = order.totalAmount.toWonText(), style = typography.bodyMedium, color = colors.text1)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 긴급과 지연은 같은 코랄 배지로 맞춘다(웹은 긴급을 글자만 쓰지만 앱은 지연 배지와 모양을 같게).
                if (order.priority == SalesOrderPriority.URGENT) {
                    AllRightBadge(text = SalesOrderPriority.URGENT.label, style = AllRightBadgeStyle.Coral)
                }
                if (order.delayed) {
                    AllRightBadge(text = "지연", style = AllRightBadgeStyle.Coral)
                }
                Text(text = order.dateText, style = typography.label, color = colors.text3)
            }
        }
        if (order.status == SalesOrderStatus.ARRIVAL_WAITING) {
            AllRightButton(
                text = "입고 확인",
                onClick = onReceiveClick,
                style = AllRightButtonStyle.Accent,
                enabled = canReceive,
            )
            if (!canReceive) NotReadyCaption(text = MESSAGE_RECEIVE_NOT_READY)
        }
    }
}

/** 카드 제목. 부품이 여러 개면 나머지 수를 붙인다. 예: "배터리 12V 60Ah 외 1건" */
internal val SalesOrderSummary.title: String
    get() = if (lineCount > 1) "$name 외 ${lineCount - 1}건" else name

/**
 * 카드 아래 줄. 상태마다 볼 날짜를 고른다.
 * 승인 대기는 요청일·도착 희망일, 입고 대기는 승인일·도착 희망일, 입고 완료는 요청일·입고일, 거절·취소는 요청일만 쓴다.
 * 승인일·입고일이 비어 있으면 그 자리는 요청일이거나 빈다.
 * 예: "05-23 승인 · 05-26 도착 희망"
 */
internal val SalesOrderSummary.dateText: String
    get() = when (status) {
        SalesOrderStatus.REQUESTED -> listOf(requestedAt.dayText("요청"), desiredDate.dayText("도착 희망"))
        SalesOrderStatus.APPROVED -> listOf(
            approvedAt?.dayText("승인") ?: requestedAt.dayText("요청"),
            desiredDate.dayText("도착 희망"),
        )
        SalesOrderStatus.RECEIVED -> listOfNotNull(requestedAt.dayText("요청"), receivedAt?.dayText("입고"))
        SalesOrderStatus.REJECTED, SalesOrderStatus.CANCELED -> listOf(requestedAt.dayText("요청"))
    }.joinToString(" · ")

/** "05-22 요청" */
private fun LocalDate.dayText(event: String): String = "${toMonthDayText()} $event"

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun OrderCardPreview() {
    val requestedAt = LocalDate.of(2026, 5, 22)
    AllRightTheme {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OrderCard(
                order = SalesOrderSummary(
                    soNumber = "SO-2026-0003",
                    name = "배터리 12V 60Ah",
                    status = SalesOrderStatus.APPROVED,
                    priority = SalesOrderPriority.NORMAL,
                    requestedAt = requestedAt,
                    desiredDate = requestedAt.plusDays(4),
                    approvedAt = requestedAt.plusDays(1),
                    receivedAt = null,
                    delayed = true,
                    requestedBy = "BR002",
                    lineCount = 2,
                    totalQuantity = 18,
                    totalAmount = 1_258_000,
                ),
                onClick = {},
                onReceiveClick = {},
            )
            OrderCard(
                order = SalesOrderSummary(
                    soNumber = "SO-2026-0004",
                    name = "엔진오일 5W-30 1L",
                    status = SalesOrderStatus.REQUESTED,
                    priority = SalesOrderPriority.URGENT,
                    requestedAt = requestedAt.plusDays(3),
                    desiredDate = requestedAt.plusDays(10),
                    approvedAt = null,
                    receivedAt = null,
                    delayed = false,
                    requestedBy = "BR003",
                    lineCount = 1,
                    totalQuantity = 30,
                    totalAmount = 255_000,
                ),
                onClick = {},
                onReceiveClick = {},
            )
        }
    }
}
