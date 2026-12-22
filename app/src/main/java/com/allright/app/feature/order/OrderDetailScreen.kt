package com.allright.app.feature.order

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightNotice
import com.allright.app.core.designsystem.component.AllRightNoticeStyle
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.RejectReason
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator
import com.allright.app.feature.scan.InfoRow
import com.allright.app.feature.scan.label
import java.time.LocalDate

/**
 * M-ORDER-DETAIL 발주 상세(화면 정의서 SO-02 지점 조회). 상태에 따라 아래 버튼이 바뀐다.
 * 승인 대기는 "요청 취소", 입고 대기는 "입고 확인", 반려·취소는 "새로 요청", 입고 완료는 버튼이 없다.
 *
 * @param onReceiveClick 입고 대기 발주의 도착 확인을 연다.
 * @param onRequestAgainClick 반려·취소된 발주의 부품으로 새 발주 요청을 연다.
 * @param onShowMessage 화면 아래 안내(토스트)를 띄운다.
 */
@Composable
fun OrderDetailScreen(
    onBackClick: () -> Unit,
    onReceiveClick: (soNumber: String) -> Unit,
    onRequestAgainClick: (soNumber: String) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: OrderDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            onShowMessage(it)
            viewModel.onMessageShown()
        }
    }

    OrderDetailContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onRetryClick = viewModel::onRetry,
        onCancelClick = viewModel::onCancelClick,
        onReceiveClick = { onReceiveClick(uiState.soNumber) },
        onRequestAgainClick = { onRequestAgainClick(uiState.soNumber) },
    )

    if (uiState.isCancelDialogOpen) {
        AllRightDialog(
            title = "발주 요청을 취소하시겠습니까?",
            message = "${uiState.soNumber}\n취소한 요청은 되돌릴 수 없습니다.",
            confirmText = "요청 취소",
            onConfirm = viewModel::onCancelConfirm,
            onDismissRequest = viewModel::onCancelDismiss,
            dismissText = "닫기",
            confirmStyle = AllRightButtonStyle.DangerSolid,
        )
    }
}

@Composable
internal fun OrderDetailContent(
    uiState: OrderDetailUiState,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onCancelClick: () -> Unit,
    onReceiveClick: () -> Unit,
    onRequestAgainClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightBackTopBar(title = "발주 상세", onBackClick = onBackClick)
        when (val state = uiState.detail) {
            OrderDetailState.Loading -> CenterBox { LoadingIndicator() }
            is OrderDetailState.Error -> CenterBox {
                ListMessage(
                    message = state.message,
                    actionLabel = if (state.canRetry) "다시 시도" else null,
                    onActionClick = onRetryClick,
                )
            }
            is OrderDetailState.Success -> {
                val hasFooter = state.detail.hasFooter
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        // 아래 버튼이 없으면 목록 끝이 시스템 내비게이션 바에 가리지 않게 한다.
                        .then(if (hasFooter) Modifier else Modifier.navigationBarsPadding())
                        .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeaderCard(detail = state.detail)
                    LinesCard(order = state.detail.order)
                }
                if (hasFooter) {
                    FooterButton(
                        detail = state.detail,
                        supportsCancel = uiState.supportsCancel,
                        supportsReceive = uiState.supportsReceive,
                        isCanceling = uiState.isCanceling,
                        onCancelClick = onCancelClick,
                        onReceiveClick = onReceiveClick,
                        onRequestAgainClick = onRequestAgainClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 80.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * 반려·취소 사유 상자. 반려는 사유 이름과 본사 메모, 취소는 취소 사유를 보여 준다.
 * 지점이 직접 취소한 발주처럼 사유가 없으면 상자를 두지 않는다.
 */
@Composable
private fun ClosedReasonNotice(order: SalesOrder) {
    when (order.status) {
        SalesOrderStatus.REJECTED -> order.rejectReason?.let { reason ->
            AllRightNotice(title = reason.label, message = order.rejectMemo, style = AllRightNoticeStyle.Danger)
        }
        SalesOrderStatus.CANCELED -> order.cancelReason?.let { reason ->
            AllRightNotice(title = "취소 사유", message = reason, style = AllRightNoticeStyle.Neutral)
        }
        else -> Unit
    }
}

/** 발주 번호·상태와 반려·취소 사유, 요청·승인·도착 희망·입고 정보(피그마 08·09). 이름은 서버에 없어 사번으로 보여 준다. */
@Composable
private fun HeaderCard(detail: OrderDetail) {
    val order = detail.order
    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = order.soNumber,
                modifier = Modifier.weight(1f),
                style = AllRightTheme.typography.title,
                color = AllRightTheme.colors.text1,
            )
            OrderStatusBadge(status = order.status)
        }
        ClosedReasonNotice(order = order)
        Column {
            InfoRow(label = "요청", value = "${order.requestedBy} · ${order.requestedAt.toMonthDayText()}")
            order.processRow()?.let { (label, value) -> InfoRow(label = label, value = value) }
            InfoRow(label = "도착 희망일", value = order.desiredDate.toDateText())
            InfoRow(label = "긴급도", value = order.priority.label)
            order.receivedAt?.let { InfoRow(label = "입고", value = it.toMonthDayText()) }
            order.discrepancyReason?.let { InfoRow(label = "차이 사유", value = it.label) }
            order.receiveMemo?.let { InfoRow(label = "입고 메모", value = it) }
            InfoRow(label = "출고 창고", value = detail.shippingWarehouseName)
            order.note?.takeIf { it.isNotBlank() }?.let { InfoRow(label = "비고", value = it) }
        }
    }
}

/**
 * 요청 다음 줄(이름, 값). 승인 대기면 "본사 검토 전", 승인됐으면 승인자·승인일, 반려·취소면 처리한 사람·날짜다.
 * 승인자·승인일을 주지 않는 서버도 있어서 둘 다 없으면 "승인 완료"로 쓴다.
 * 반려·취소는 처리 이력이 없는 예전 발주면 줄을 두지 않는다.
 */
internal fun SalesOrder.processRow(): Pair<String, String>? = when (status) {
    SalesOrderStatus.REQUESTED -> "승인" to "본사 검토 전"
    SalesOrderStatus.APPROVED, SalesOrderStatus.RECEIVED ->
        "승인" to whoAndWhen(approvedBy, approvedAt).ifEmpty { "승인 완료" }
    SalesOrderStatus.REJECTED -> whoAndWhen(rejectedBy, rejectedAt).takeIf { it.isNotEmpty() }?.let { "반려" to it }
    SalesOrderStatus.CANCELED -> whoAndWhen(canceledBy, canceledAt).takeIf { it.isNotEmpty() }?.let { "취소" to it }
}

/** "HQ002 · 12-21". 둘 다 없으면 빈 글자다. */
private fun whoAndWhen(employeeNumber: String?, date: LocalDate?): String =
    listOfNotNull(employeeNumber, date?.toMonthDayText()).joinToString(" · ")

/** "요청 부품 N"과 부품 줄. 입고 완료면 도착 수량을 보여 주고, 요청 수량과 다르면 아래에 요청 수량을 적는다. */
@Composable
private fun LinesCard(order: SalesOrder) {
    DetailCard {
        Text(
            text = "요청 부품 ${order.lines.size}",
            style = AllRightTheme.typography.section,
            color = AllRightTheme.colors.text1,
        )
        Column {
            order.lines.forEachIndexed { index, line ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.border)
                LineRow(line = line, isReceived = order.status == SalesOrderStatus.RECEIVED)
            }
        }
    }
}

@Composable
private fun LineRow(line: SalesOrderLine, isReceived: Boolean) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    // 도착 수량을 모르면(서버가 주지 않음) 차이가 있다고 보이지 않게 승인 수량을 쓴다.
    val quantity = if (isReceived) line.receivedQuantity ?: line.quantity else line.quantity
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = line.name, style = typography.bodyBold, color = colors.text1)
            Text(text = line.sku, style = typography.label, color = colors.text3)
            if (isReceived && quantity != line.quantity) {
                Text(text = "요청 ${quantityText(line.quantity, line.unit)}", style = typography.label, color = colors.amber)
            }
        }
        Text(text = quantityText(quantity, line.unit), style = typography.bodyBold, color = colors.text1)
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .background(AllRightTheme.colors.surface, AllRightShapes.large)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}

/** 아래 버튼이 있는 상태. 취소할 수 없는 승인 대기와 입고 완료는 버튼이 없다. */
private val OrderDetail.hasFooter: Boolean
    get() = when (order.status) {
        SalesOrderStatus.REQUESTED -> canCancel
        SalesOrderStatus.APPROVED, SalesOrderStatus.REJECTED, SalesOrderStatus.CANCELED -> true
        SalesOrderStatus.RECEIVED -> false
    }

/**
 * 상태별 아래 버튼. 승인 대기는 "요청 취소", 입고 대기는 "입고 확인", 반려·취소는 "새로 요청"이다.
 * [supportsCancel]·[supportsReceive]가 false면 그 버튼을 막고 아래에 안내를 붙인다.
 */
@Composable
private fun FooterButton(
    detail: OrderDetail,
    supportsCancel: Boolean,
    supportsReceive: Boolean,
    isCanceling: Boolean,
    onCancelClick: () -> Unit,
    onReceiveClick: () -> Unit,
    onRequestAgainClick: () -> Unit,
) {
    // 탭이 없는 화면이라 시스템 내비게이션 바 위에 둔다.
    val modifier = Modifier
        .navigationBarsPadding()
        .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 12.dp)
    when (detail.order.status) {
        SalesOrderStatus.REQUESTED -> Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AllRightButton(
                text = "요청 취소",
                onClick = onCancelClick,
                style = AllRightButtonStyle.Danger,
                enabled = supportsCancel,
                isLoading = isCanceling,
            )
            if (!supportsCancel) NotReadyCaption(text = MESSAGE_CANCEL_NOT_READY)
        }
        SalesOrderStatus.APPROVED -> Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AllRightButton(text = "입고 확인", onClick = onReceiveClick, enabled = supportsReceive)
            if (!supportsReceive) NotReadyCaption(text = MESSAGE_RECEIVE_NOT_READY)
        }
        SalesOrderStatus.REJECTED, SalesOrderStatus.CANCELED ->
            AllRightButton(text = "새로 요청", onClick = onRequestAgainClick, modifier = modifier)
        SalesOrderStatus.RECEIVED -> Unit
    }
}

private val PreviewOrder = SalesOrder(
    soNumber = "SO-2026-0003",
    status = SalesOrderStatus.APPROVED,
    priority = SalesOrderPriority.NORMAL,
    fromWarehouseCode = "WH-HQ-001",
    toWarehouseCode = "WH-BR-001",
    requestedAt = LocalDate.of(2026, 5, 22),
    desiredDate = LocalDate.of(2026, 5, 26),
    approvedAt = LocalDate.of(2026, 5, 23),
    receivedAt = null,
    requestedBy = "BR002",
    approvedBy = "HQ001",
    totalAmount = 1_258_000,
    note = "정비 예약이 몰려 있습니다",
    lines = listOf(
        SalesOrderLine(1, "BAT-12V-60", "배터리 12V 60Ah", "EA", 95_000, 10, null),
        SalesOrderLine(2, "BRK-PAD-FR-001", "브레이크 패드 (전륜)", "SET", 38_500, 8, null),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun OrderDetailContentPreview() {
    AllRightTheme {
        OrderDetailContent(
            uiState = OrderDetailUiState(
                soNumber = PreviewOrder.soNumber,
                detail = OrderDetailState.Success(OrderDetail(PreviewOrder, "서울 창고", canCancel = false)),
            ),
            onBackClick = {},
            onRetryClick = {},
            onCancelClick = {},
            onReceiveClick = {},
            onRequestAgainClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 800)
@Composable
private fun OrderDetailRejectedPreview() {
    val rejected = PreviewOrder.copy(
        status = SalesOrderStatus.REJECTED,
        approvedAt = null,
        approvedBy = null,
        note = null,
        rejectReason = RejectReason.OUT_OF_STOCK,
        rejectMemo = "서울 창고 재고가 모자랍니다. 다음 주 입고 뒤 다시 요청해 주세요.",
        rejectedBy = "HQ002",
        rejectedAt = LocalDate.of(2026, 12, 21),
    )
    AllRightTheme {
        OrderDetailContent(
            uiState = OrderDetailUiState(
                soNumber = rejected.soNumber,
                detail = OrderDetailState.Success(OrderDetail(rejected, "서울 창고", canCancel = false)),
            ),
            onBackClick = {},
            onRetryClick = {},
            onCancelClick = {},
            onReceiveClick = {},
            onRequestAgainClick = {},
        )
    }
}
