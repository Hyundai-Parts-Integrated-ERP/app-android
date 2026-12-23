package com.allright.app.feature.scan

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.component.requiredLabel
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 도착 확인 단계(피그마 "20 입고 확인"을 발주 단위로 바꾼 화면).
 * 발주의 부품 줄마다 도착 수량을 맞추고, 수량이 다르면 차이 사유를 골라 한 번에 확정한다.
 */
@Composable
internal fun ScanInConfirmContent(
    uiState: ScanInUiState,
    onBack: () -> Unit,
    onDecrease: (lineNo: Int) -> Unit,
    onIncrease: (lineNo: Int) -> Unit,
    onQuantityChange: (lineNo: Int, quantity: Int) -> Unit,
    onReasonSelect: (DiscrepancyReason) -> Unit,
    onMemoChange: (String) -> Unit,
    onScanMoreClick: () -> Unit,
    onSubmitClick: () -> Unit,
    onConfirm: () -> Unit,
    onConfirmDismiss: () -> Unit,
) {
    val order = uiState.order ?: return
    val warehouse = uiState.warehouse ?: return

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        AllRightBackTopBar(title = "도착 확인", onBackClick = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ItemHeader(
                name = order.soNumber,
                description = listOfNotNull(
                    "출고 창고 ${order.fromWarehouseCode}",
                    order.approvedAt?.let { "승인 ${it.format(DateFormatter)}" },
                ).joinToString(" · "),
            )
            ProgressSteps(current = 1)
            LinesCard(
                uiState = uiState,
                onDecrease = onDecrease,
                onIncrease = onIncrease,
                onQuantityChange = onQuantityChange,
            )
            ArrivalInfoCard(
                uiState = uiState,
                warehouse = warehouse,
                onReasonSelect = onReasonSelect,
                onMemoChange = onMemoChange,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AllRightTheme.colors.surface)
                .navigationBarsPadding()
                .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AllRightButton(
                text = "도착 확정",
                onClick = onSubmitClick,
                enabled = uiState.canSubmit,
                isLoading = uiState.isSubmitting,
            )
            if (!uiState.canReceive) {
                Text(
                    text = "도착 확정은 서버 준비 후 사용할 수 있습니다",
                    style = AllRightTheme.typography.label,
                    color = AllRightTheme.colors.text3,
                )
            }
            if (uiState.isInputLocked) {
                Text(
                    text = "처음 확정한 내용으로 다시 확정합니다",
                    style = AllRightTheme.typography.label,
                    color = AllRightTheme.colors.text3,
                )
            }
            Text(
                text = "다음 부품 스캔",
                modifier = Modifier
                    .clip(AllRightShapes.small)
                    .clickable(enabled = !uiState.isSubmitting, role = Role.Button, onClick = onScanMoreClick)
                    .padding(8.dp),
                style = AllRightTheme.typography.bodyBold,
                color = if (uiState.isSubmitting) AllRightTheme.colors.textDisabled else AllRightTheme.colors.text1,
            )
        }
    }

    if (uiState.isConfirmDialogOpen) {
        AllRightDialog(
            title = "도착을 확정하시겠습니까?",
            message = "확정하면 지점 재고에 바로 반영됩니다.\n확정한 뒤에는 앱에서 고칠 수 없습니다.",
            confirmText = "확정",
            onConfirm = onConfirm,
            onDismissRequest = onConfirmDismiss,
            dismissText = "취소",
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AllRightTheme.colors.tile, AllRightShapes.medium)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                InfoRow(label = "발주", value = order.soNumber)
                InfoRow(label = "부품", value = "${uiState.lines.size}종")
                InfoRow(label = "수량이 다른 부품", value = "${uiState.discrepancyCount}종")
                uiState.discrepancyReason?.takeIf { uiState.hasDiscrepancy }?.let {
                    InfoRow(label = "차이 사유", value = it.label)
                }
                // 안내 문장 대신 요약 한 줄로 둔다. 문장은 길어서 단어 중간에서 줄이 바뀌었다.
                if (uiState.uncheckedCount > 0) {
                    InfoRow(
                        label = "스캔 안 한 부품",
                        value = "${uiState.uncheckedCount}종",
                        valueColor = AllRightTheme.colors.amber,
                    )
                }
            }
        }
    }
}

/** 발주 부품 줄 목록. 줄마다 확인 표시와 도착 수량 스테퍼가 있다. */
@Composable
private fun LinesCard(
    uiState: ScanInUiState,
    onDecrease: (lineNo: Int) -> Unit,
    onIncrease: (lineNo: Int) -> Unit,
    onQuantityChange: (lineNo: Int, quantity: Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .background(AllRightTheme.colors.surface, AllRightShapes.large)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "도착 품목",
                modifier = Modifier.weight(1f),
                style = AllRightTheme.typography.section,
                color = AllRightTheme.colors.text1,
            )
            Text(
                text = "${uiState.lines.size - uiState.uncheckedCount}/${uiState.lines.size} 확인",
                style = AllRightTheme.typography.labelMedium,
                color = AllRightTheme.colors.main,
            )
        }
        uiState.lines.forEachIndexed { index, line ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.border)
            LineRow(
                line = line,
                receivedQuantity = uiState.receivedQuantityOf(line),
                isChecked = line.lineNo in uiState.checkedLineNos,
                enabled = uiState.canEdit,
                onDecrease = { onDecrease(line.lineNo) },
                onIncrease = { onIncrease(line.lineNo) },
                onQuantityChange = { onQuantityChange(line.lineNo, it) },
                quantityError = uiState.quantityErrorOf(line),
            )
        }
    }
}

/** 부품 줄 하나. 이름·코드, 확인 표시, 도착 수량, 승인 수량과의 차이. 확정 중([enabled]가 false)에는 수량을 바꿀 수 없다. */
@Composable
private fun LineRow(
    line: SalesOrderLine,
    receivedQuantity: Int,
    isChecked: Boolean,
    enabled: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onQuantityChange: (Int) -> Unit,
    quantityError: String?,
) {
    val approved = line.quantity
    val difference = receivedQuantity - approved
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = line.name, style = AllRightTheme.typography.bodyBold, color = AllRightTheme.colors.text1)
                Text(text = line.sku, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
            }
            Text(
                text = if (isChecked) "확인" else "미확인",
                modifier = Modifier
                    .background(
                        if (isChecked) AllRightTheme.colors.tint else AllRightTheme.colors.tile,
                        AllRightShapes.small,
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                style = AllRightTheme.typography.badge,
                color = if (isChecked) AllRightTheme.colors.main else AllRightTheme.colors.text3,
            )
        }
        QuantityStepper(
            quantity = receivedQuantity,
            caption = "승인 $approved ${line.unit}",
            canDecrease = enabled && receivedQuantity > 0,
            canIncrease = enabled && receivedQuantity < approved,
            isEditable = enabled,
            onDecrease = onDecrease,
            onIncrease = onIncrease,
            onQuantityChange = onQuantityChange,
            title = AnnotatedString("도착 수량"),
            error = quantityError,
        )
        if (difference != 0 && quantityError == null) {
            Text(
                text = "승인 수량과 ${difference} ${line.unit} 차이",
                style = AllRightTheme.typography.label,
                color = AllRightTheme.colors.amber,
            )
        }
    }
}

/** 수신 창고, 도착 일자, 차이 사유, 메모. */
@Composable
private fun ArrivalInfoCard(
    uiState: ScanInUiState,
    warehouse: Warehouse,
    onReasonSelect: (DiscrepancyReason) -> Unit,
    onMemoChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .background(AllRightTheme.colors.surface, AllRightShapes.large)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "도착 정보", style = AllRightTheme.typography.section, color = AllRightTheme.colors.text1)
        Column {
            InfoRow(label = "수신 창고", value = "${warehouse.name}\n(${warehouse.code})")
            uiState.receivedDate?.let { InfoRow(label = "도착 일자", value = "오늘 (${it.format(DateFormatter)})") }
            // 수량이 다른 부품이 있을 때만 보이고, 그때는 필수다. 비활성 칸으로 두면 왜 안 눌리는지 알 수 없어 숨긴다.
            if (uiState.hasDiscrepancy) {
                SelectRow(
                    label = requiredLabel("차이 사유"),
                    selected = uiState.discrepancyReason,
                    options = DiscrepancyReason.entries,
                    optionLabel = { it.label },
                    onSelect = onReasonSelect,
                    placeholder = "차이 사유 선택",
                    error = uiState.reasonError,
                    enabled = uiState.canEdit,
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.border)
        AllRightTextField(
            value = uiState.memo,
            onValueChange = onMemoChange,
            label = "메모",
            placeholder = "포장 상태, 파손 부위 등",
            isRequired = uiState.hasDiscrepancy && uiState.discrepancyReason == DiscrepancyReason.OTHER,
            errorMessage = uiState.memoError,
        )
    }
}

private val DateFormatter = DateTimeFormatter.ofPattern("M/d")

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
    note = null,
    lines = listOf(
        SalesOrderLine(1, "BAT-12V-60", "배터리 12V 60Ah", "EA", 95_000, 10, null),
        SalesOrderLine(2, "BRK-PAD-FR-001", "브레이크 패드 (전륜)", "SET", 38_500, 8, null),
    ),
)

@Preview(heightDp = 1200)
@Composable
private fun ScanInConfirmContentPreview() {
    AllRightTheme {
        ScanInConfirmContent(
            uiState = ScanInUiState(
                step = ScanInStep.Confirm,
                order = PreviewOrder,
                warehouse = Warehouse("WH-BR-001", "서울 강남지점", WarehouseType.BRANCH, "WH-HQ-001", active = true),
                receivedDate = LocalDate.of(2026, 12, 6),
                receivedQuantities = mapOf(1 to 10, 2 to 6),
                checkedLineNos = setOf(2),
                discrepancyReason = DiscrepancyReason.DAMAGED,
            ),
            onBack = {},
            onDecrease = {},
            onIncrease = {},
            onQuantityChange = { _, _ -> },
            onReasonSelect = {},
            onMemoChange = {},
            onScanMoreClick = {},
            onSubmitClick = {},
            onConfirm = {},
            onConfirmDismiss = {},
        )
    }
}
