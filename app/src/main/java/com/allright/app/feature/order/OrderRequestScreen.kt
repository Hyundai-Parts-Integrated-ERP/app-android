package com.allright.app.feature.order

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightNotice
import com.allright.app.core.designsystem.component.AllRightSegment
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.component.requiredLabel
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.feature.scan.InfoRow
import com.allright.app.feature.scan.QuantityStepper
import java.time.LocalDate

/**
 * M-ORDER 발주 요청(화면 정의서 SO-05, 피그마 12·13·14·15).
 *
 * @param onBackClick 화면을 닫는다. 입력한 것이 있으면 확인 창을 거친 뒤에 부른다.
 * @param onDone 요청을 마쳤을 때. 발주 현황으로 돌아가 완료 안내를 띄운다.
 * @param onShowMessage 화면 아래 안내(토스트)를 띄운다.
 */
@Composable
fun OrderRequestScreen(
    onBackClick: () -> Unit,
    onDone: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: OrderRequestViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) onDone()
    }
    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            onShowMessage(it)
            viewModel.onMessageShown()
        }
    }
    val onBack = { if (viewModel.onLeaveRequest()) onBackClick() }
    BackHandler(onBack = onBack)

    OrderRequestContent(
        uiState = uiState,
        onBackClick = onBack,
        onDesiredDateClick = viewModel::onDesiredDateClick,
        onPriorityChange = viewModel::onPriorityChange,
        onNoteChange = viewModel::onNoteChange,
        onIncrease = viewModel::onIncrease,
        onDecrease = viewModel::onDecrease,
        onQuantityChange = viewModel::onQuantityChange,
        onRemoveLine = viewModel::onRemoveLine,
        onAddPartClick = viewModel::onAddPartClick,
        onSubmitClick = viewModel::onSubmitClick,
    )

    val desiredDate = uiState.desiredDate
    val minDate = uiState.minDesiredDate
    val maxDate = uiState.maxDesiredDate
    if (uiState.isDateSheetOpen && desiredDate != null && minDate != null && maxDate != null) {
        DesiredDateSheet(
            selectedDate = desiredDate,
            minDate = minDate,
            maxDate = maxDate,
            onSelect = viewModel::onDesiredDateSelect,
            onDismiss = viewModel::onDateSheetDismiss,
        )
    }
    uiState.partSheet?.let { sheet ->
        PartSearchSheet(
            state = sheet,
            onKeywordChange = viewModel::onPartKeywordChange,
            onSelect = viewModel::onPartSelect,
            onRetryClick = viewModel::onPartRetry,
            onDismiss = viewModel::onPartSheetDismiss,
        )
    }
    if (uiState.isConfirmDialogOpen) {
        AllRightDialog(
            title = "발주를 요청하시겠습니까?",
            confirmText = "요청",
            onConfirm = viewModel::onConfirm,
            onDismissRequest = viewModel::onConfirmDismiss,
            dismissText = "닫기",
        ) {
            OrderRequestSummary(
                partCount = uiState.lines.size,
                totalQuantity = uiState.totalQuantity,
                desiredDate = uiState.desiredDate?.toDateText().orEmpty(),
                priority = uiState.priority,
                shippingWarehouseName = uiState.shippingWarehouseName,
            )
        }
    }
    if (uiState.isLeaveDialogOpen) {
        AllRightDialog(
            title = "작성을 그만두시겠습니까?",
            message = "담은 부품과 비고는 저장되지 않습니다.",
            confirmText = "나가기",
            onConfirm = {
                viewModel.onLeaveDismiss()
                onBackClick()
            },
            onDismissRequest = viewModel::onLeaveDismiss,
            dismissText = "계속 작성",
            confirmStyle = AllRightButtonStyle.DangerSolid,
        )
    }
}

@Composable
internal fun OrderRequestContent(
    uiState: OrderRequestUiState,
    onBackClick: () -> Unit,
    onDesiredDateClick: () -> Unit,
    onPriorityChange: (SalesOrderPriority) -> Unit,
    onNoteChange: (String) -> Unit,
    onIncrease: (sku: String) -> Unit,
    onDecrease: (sku: String) -> Unit,
    onQuantityChange: (sku: String, quantity: Int) -> Unit,
    onRemoveLine: (sku: String) -> Unit,
    onAddPartClick: () -> Unit,
    onSubmitClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        AllRightBackTopBar(title = "발주 요청", onBackClick = onBackClick)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DestinationCard(
                uiState = uiState,
                onDesiredDateClick = onDesiredDateClick,
                onPriorityChange = onPriorityChange,
            )
            if (uiState.hasOpenOrders) {
                AllRightNotice(
                    title = "이미 요청했거나 들어올 부품이 있습니다",
                    message = "중복 발주가 아닌지 확인해 주세요.",
                )
            }
            LinesCard(
                uiState = uiState,
                onIncrease = onIncrease,
                onDecrease = onDecrease,
                onQuantityChange = onQuantityChange,
                onRemoveLine = onRemoveLine,
                onAddPartClick = onAddPartClick,
            )
            AllRightTextField(
                value = uiState.note,
                onValueChange = onNoteChange,
                label = "본사에 전할 말 (선택)",
                placeholder = "예: 정비 예약이 몰려 있습니다",
            )
        }
        AllRightButton(
            text = "발주 요청하기",
            onClick = onSubmitClick,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 12.dp),
            enabled = uiState.lines.isNotEmpty() && !uiState.hasInvalidQuantity,
            isLoading = uiState.isSubmitting,
        )
    }
}

/**
 * "받는 곳" 카드(피그마 12). 받는 지점·출고 창고 아래에 도착 희망일 줄(누르면 달력)과 긴급도 선택을 둔다.
 */
@Composable
private fun DestinationCard(
    uiState: OrderRequestUiState,
    onDesiredDateClick: () -> Unit,
    onPriorityChange: (SalesOrderPriority) -> Unit,
) {
    val enabled = !uiState.isSubmitting
    RequestCard {
        CardTitle(text = "받는 곳")
        Column {
            InfoRow(label = "받는 지점", value = uiState.branchName)
            InfoRow(label = "출고 창고", value = uiState.shippingWarehouseName.ifEmpty { "-" })
            Row(
                modifier = Modifier.clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = "도착 희망일 바꾸기",
                    onClick = onDesiredDateClick,
                ),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InfoRow(
                    label = "도착 희망일",
                    value = uiState.desiredDate?.toDateText() ?: "-",
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_down),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = AllRightTheme.colors.text3,
                )
            }
        }
        Text(
            text = "오늘 이후 60일 이내로 고를 수 있습니다",
            style = AllRightTheme.typography.label,
            color = AllRightTheme.colors.text3,
        )
        HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.border)
        Text(text = "긴급도", style = AllRightTheme.typography.bodyBold, color = AllRightTheme.colors.text1)
        AllRightSegment(
            options = SalesOrderPriority.entries.map { it.label },
            selectedIndex = uiState.priority.ordinal,
            onSelect = { onPriorityChange(SalesOrderPriority.entries[it]) },
            enabled = enabled,
        )
    }
}

/** "요청 부품 N", 줄마다 재고 안내·수량 스테퍼·빼기, 아래 "부품 추가" */
@Composable
private fun LinesCard(
    uiState: OrderRequestUiState,
    onIncrease: (sku: String) -> Unit,
    onDecrease: (sku: String) -> Unit,
    onQuantityChange: (sku: String, quantity: Int) -> Unit,
    onRemoveLine: (sku: String) -> Unit,
    onAddPartClick: () -> Unit,
) {
    RequestCard {
        CardTitle(text = "요청 부품 ${uiState.lines.size}")
        if (uiState.lines.isEmpty()) {
            Text(
                text = "요청할 부품을 추가해 주세요.",
                modifier = Modifier.fillMaxWidth(),
                style = AllRightTheme.typography.body,
                color = AllRightTheme.colors.text3,
                textAlign = TextAlign.Center,
            )
        }
        uiState.lines.forEachIndexed { index, line ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.border)
            // 줄을 빼도 입력 중인 숫자가 다른 줄로 옮겨 가지 않게 부품 코드로 구분한다.
            key(line.sku) {
                LineItem(
                    line = line,
                    enabled = !uiState.isSubmitting,
                    onIncrease = { onIncrease(line.sku) },
                    onDecrease = { onDecrease(line.sku) },
                    onQuantityChange = { onQuantityChange(line.sku, it) },
                    onRemove = { onRemoveLine(line.sku) },
                )
            }
        }
        AllRightButton(
            text = "부품 추가",
            onClick = onAddPartClick,
            style = AllRightButtonStyle.Accent,
            enabled = !uiState.isSubmitting,
        )
    }
}

@Composable
private fun LineItem(
    line: RequestLine,
    enabled: Boolean,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onQuantityChange: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(text = line.name, style = typography.bodyBold, color = colors.text1)
                when (val info = line.info) {
                    LineInfo.Loading -> Text(text = "재고를 불러오는 중입니다", style = typography.label, color = colors.text3)
                    LineInfo.Error -> Text(text = "재고를 불러오지 못했습니다", style = typography.label, color = colors.text3)
                    is LineInfo.Loaded -> {
                        Text(
                            text = "현재고 ${info.currentQuantity} ${line.unit} · 안전재고 ${info.safetyStock} ${line.unit}",
                            style = typography.label,
                            color = if (info.isBelowSafety) colors.red else colors.text3,
                        )
                        info.openOrders.forEach { order ->
                            Text(text = order.text(line.unit), style = typography.label, color = colors.main)
                        }
                    }
                }
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "${line.name} 빼기",
                    tint = colors.text3,
                )
            }
        }
        QuantityStepper(
            quantity = line.quantity,
            caption = line.unit,
            canDecrease = enabled && line.quantity > 1,
            canIncrease = enabled && line.quantity < MAX_REQUEST_QUANTITY,
            isEditable = enabled,
            onDecrease = onDecrease,
            onIncrease = onIncrease,
            onQuantityChange = onQuantityChange,
            title = requiredLabel("요청 수량"),
            error = line.quantityError,
        )
    }
}

/** 진행 중인 발주 한 줄. 예: "승인 대기 30 EA · SO-2026-0004", "입고 예정 10 EA · SO-2026-0003" */
private fun OpenOrder.text(unit: String): String {
    val label = if (status == SalesOrderStatus.ARRIVAL_WAITING) "입고 예정" else "승인 대기"
    return "$label $quantity $unit · $soNumber"
}

@Composable
private fun CardTitle(text: String) {
    Text(text = text, style = AllRightTheme.typography.section, color = AllRightTheme.colors.text1)
}

@Composable
private fun RequestCard(content: @Composable () -> Unit) {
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

/**
 * 발주 요청 확인 창의 요약. 한 줄에 이어 쓰면 날짜와 "일반"이 무엇인지 안 보여서 항목마다 이름을 붙여 한 줄씩 쓴다.
 * 긴급이면 긴급도 값만 코랄로 쓴다(발주 카드의 긴급 표시와 같은 색).
 */
@Composable
private fun OrderRequestSummary(
    partCount: Int,
    totalQuantity: Int,
    desiredDate: String,
    priority: SalesOrderPriority,
    shippingWarehouseName: String,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = "부품 ${partCount}종 · 총 ${totalQuantity}개", style = typography.labelMedium, color = colors.text1)
            SummaryRow(label = "도착 희망일", value = desiredDate)
            SummaryRow(
                label = "긴급도",
                value = priority.label,
                valueColor = if (priority == SalesOrderPriority.URGENT) colors.coral else colors.text1,
                valueWeight = if (priority == SalesOrderPriority.URGENT) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
        Text(
            text = "본사가 승인하면 ${shippingWarehouseName.ifEmpty { "담당 본사 창고" }}에서 보냅니다.",
            style = typography.label,
            color = colors.text2,
        )
    }
}

/** 요약의 한 줄: 회색 이름 + 값 */
@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: Color = AllRightTheme.colors.text1,
    valueWeight: FontWeight = FontWeight.Medium,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
        Text(text = value, style = AllRightTheme.typography.label.copy(fontWeight = valueWeight), color = valueColor)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 1200)
@Composable
private fun OrderRequestContentPreview() {
    AllRightTheme {
        OrderRequestContent(
            uiState = OrderRequestUiState(
                branchName = "서울 강남지점 (WH-BR-001)",
                shippingWarehouseName = "서울 창고",
                desiredDate = LocalDate.of(2026, 5, 30),
                lines = listOf(
                    RequestLine(
                        "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 20,
                        info = LineInfo.Loaded(0, 20, listOf(OpenOrder("SO-2026-0004", SalesOrderStatus.REQUESTED, 30))),
                    ),
                    RequestLine(
                        "BAT-12V-60", "배터리 12V 60Ah", "EA", 3,
                        info = LineInfo.Loaded(5, 8, listOf(OpenOrder("SO-2026-0003", SalesOrderStatus.APPROVED, 10))),
                    ),
                ),
            ),
            onBackClick = {},
            onDesiredDateClick = {},
            onPriorityChange = {},
            onNoteChange = {},
            onIncrease = {},
            onDecrease = {},
            onQuantityChange = { _, _ -> },
            onRemoveLine = {},
            onAddPartClick = {},
            onSubmitClick = {},
        )
    }
}
