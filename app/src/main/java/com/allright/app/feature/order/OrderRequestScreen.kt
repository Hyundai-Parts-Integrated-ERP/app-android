package com.allright.app.feature.order

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.component.requiredLabel
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.feature.scan.InfoRow
import com.allright.app.feature.scan.QuantityStepper

/**
 * M-ORDER 발주 요청(화면 정의서 SO-05, 피그마 12·14·15).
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
        onNoteChange = viewModel::onNoteChange,
        onIncrease = viewModel::onIncrease,
        onDecrease = viewModel::onDecrease,
        onRemoveLine = viewModel::onRemoveLine,
        onAddPartClick = viewModel::onAddPartClick,
        onSubmitClick = viewModel::onSubmitClick,
    )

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
            message = "부품 ${uiState.lines.size}종 · 총 ${uiState.totalQuantity}개\n" +
                "본사가 승인하면 ${uiState.shippingWarehouseName.ifEmpty { "담당 본사 창고" }}에서 보냅니다.",
            confirmText = "요청",
            onConfirm = viewModel::onConfirm,
            onDismissRequest = viewModel::onConfirmDismiss,
            dismissText = "닫기",
        )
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
    onNoteChange: (String) -> Unit,
    onIncrease: (sku: String) -> Unit,
    onDecrease: (sku: String) -> Unit,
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
            RequestCard {
                CardTitle(text = "받는 곳")
                Column {
                    InfoRow(label = "받는 지점", value = uiState.branchName)
                    InfoRow(label = "출고 창고", value = uiState.shippingWarehouseName.ifEmpty { "-" })
                }
            }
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
            enabled = uiState.lines.isNotEmpty(),
            isLoading = uiState.isSubmitting,
        )
    }
}

/** "요청 부품 N", 줄마다 재고 안내·수량 스테퍼·빼기, 아래 "부품 추가" */
@Composable
private fun LinesCard(
    uiState: OrderRequestUiState,
    onIncrease: (sku: String) -> Unit,
    onDecrease: (sku: String) -> Unit,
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
            LineItem(
                line = line,
                enabled = !uiState.isSubmitting,
                onIncrease = { onIncrease(line.sku) },
                onDecrease = { onDecrease(line.sku) },
                onRemove = { onRemoveLine(line.sku) },
            )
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
            canIncrease = enabled,
            onDecrease = onDecrease,
            onIncrease = onIncrease,
            title = requiredLabel("요청 수량"),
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

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD, heightDp = 1200)
@Composable
private fun OrderRequestContentPreview() {
    AllRightTheme {
        OrderRequestContent(
            uiState = OrderRequestUiState(
                branchName = "서울 강남지점 (WH-BR-001)",
                shippingWarehouseName = "서울 창고",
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
            onNoteChange = {},
            onIncrease = {},
            onDecrease = {},
            onRemoveLine = {},
            onAddPartClick = {},
            onSubmitClick = {},
        )
    }
}
