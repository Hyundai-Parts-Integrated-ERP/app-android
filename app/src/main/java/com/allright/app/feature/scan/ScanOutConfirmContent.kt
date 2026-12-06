package com.allright.app.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.component.requiredLabel
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.Item
import com.allright.app.core.model.Stock
import com.allright.app.core.model.UsageReason

/** 출고 확인 단계(피그마 "19 출고 확인", "21 출고 등록 확인"). */
@Composable
internal fun ScanOutConfirmContent(
    uiState: ScanOutUiState,
    onBack: () -> Unit,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onReasonSelect: (UsageReason) -> Unit,
    onWorkOrderNoChange: (String) -> Unit,
    onMemoChange: (String) -> Unit,
    onOrderRequestClick: () -> Unit,
    onSubmitClick: () -> Unit,
    onConfirm: () -> Unit,
    onConfirmDismiss: () -> Unit,
) {
    val item = uiState.item ?: return
    val stock = uiState.stock ?: return

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        AllRightBackTopBar(title = "출고 확인", onBackClick = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ItemHeader(
                name = item.name,
                description = "${item.sku} · ${item.category}",
            )
            ProgressSteps(current = 1)
            OutboundCard(
                uiState = uiState,
                item = item,
                stock = stock,
                onDecrease = onDecrease,
                onIncrease = onIncrease,
                onReasonSelect = onReasonSelect,
                onWorkOrderNoChange = onWorkOrderNoChange,
                onMemoChange = onMemoChange,
                onOrderRequestClick = onOrderRequestClick,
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
                text = "출고 등록",
                onClick = onSubmitClick,
                enabled = uiState.canSubmit,
                isLoading = uiState.isSubmitting,
            )
            Text(
                text = "다시 스캔",
                modifier = Modifier
                    .clip(AllRightShapes.small)
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(8.dp),
                style = AllRightTheme.typography.bodyBold,
                color = AllRightTheme.colors.text1,
            )
        }
    }

    if (uiState.isConfirmDialogOpen) {
        AllRightDialog(
            title = "출고 등록할까요?",
            message = "등록한 뒤에는 앱에서 고칠 수 없어요.\n잘못 등록했다면 본사에 문의해 주세요.",
            confirmText = "등록",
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
                InfoRow(label = "부품", value = item.name)
                InfoRow(label = "부품 코드", value = item.sku)
                InfoRow(label = "수량", value = "-${uiState.quantity} ${stock.unit}")
                InfoRow(label = "사용 사유", value = uiState.reason?.label.orEmpty())
            }
        }
    }
}

@Composable
private fun OutboundCard(
    uiState: ScanOutUiState,
    item: Item,
    stock: Stock,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onReasonSelect: (UsageReason) -> Unit,
    onWorkOrderNoChange: (String) -> Unit,
    onMemoChange: (String) -> Unit,
    onOrderRequestClick: () -> Unit,
) {
    val unit = stock.unit
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .background(AllRightTheme.colors.surface, AllRightShapes.large)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "출고 내역", style = AllRightTheme.typography.section, color = AllRightTheme.colors.text1)
        QuantityStepper(
            quantity = uiState.quantity,
            caption = "최대 ${uiState.availableQuantity} $unit",
            canDecrease = uiState.canDecrease,
            canIncrease = uiState.canIncrease,
            onDecrease = onDecrease,
            onIncrease = onIncrease,
        )
        Column {
            InfoRow(
                label = "현재고",
                value = "${stock.currentQuantity} $unit",
                valueColor = if (uiState.isOutOfStock) AllRightTheme.colors.red else AllRightTheme.colors.text1,
            )
            if (uiState.isOutOfStock) {
                OutOfStockNotice(onOrderRequestClick = onOrderRequestClick)
            }
            InfoRow(label = "안전재고", value = "${item.safetyStock} $unit")
            InfoRow(
                label = "출고 후",
                value = if (uiState.isOutOfStock) "-" else "${uiState.quantityAfter} $unit",
                valueColor = AllRightTheme.colors.main,
            )
            InfoRow(label = "출고 창고", value = "${stock.warehouseName}\n(${stock.warehouseCode})")
            ReasonRow(
                reason = uiState.reason,
                error = uiState.reasonError,
                onReasonSelect = onReasonSelect,
            )
        }
        HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.divider)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AllRightTextField(
                value = uiState.workOrderNo,
                onValueChange = onWorkOrderNoChange,
                label = "작업번호",
                placeholder = "예: 12가 3456",
            )
            Text(text = "차량번호나 작업지시 번호", style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
        }
        AllRightTextField(
            value = uiState.memo,
            onValueChange = onMemoChange,
            label = "메모",
            placeholder = "사유가 기타면 꼭 적어 주세요",
            isRequired = uiState.reason == UsageReason.OTHER,
            errorMessage = uiState.memoError,
        )
    }
}

/** 재고가 없을 때 빨간 안내와 발주 요청으로 가는 글자 버튼. */
@Composable
private fun OutOfStockNotice(onOrderRequestClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "내 지점 재고가 없어요",
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.label,
            color = AllRightTheme.colors.red,
        )
        Text(
            text = "발주 요청하기",
            modifier = Modifier
                .clip(AllRightShapes.small)
                .clickable(role = Role.Button, onClick = onOrderRequestClick)
                .padding(4.dp),
            style = AllRightTheme.typography.labelMedium,
            color = AllRightTheme.colors.main,
        )
    }
}

/**
 * 사용 사유 줄. 왼쪽은 이름, 오른쪽은 테두리가 있는 선택 칸이다.
 * 선택 칸을 누르면 그 아래에 사유 4가지 목록이 열린다.
 */
@Composable
private fun ReasonRow(
    reason: UsageReason?,
    error: String?,
    onReasonSelect: (UsageReason) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val borderColor = when {
        error != null -> AllRightTheme.colors.red
        expanded -> AllRightTheme.colors.main
        else -> AllRightTheme.colors.border
    }
    Column(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = requiredLabel("사용 사유"),
                modifier = Modifier.weight(1f),
                style = AllRightTheme.typography.body,
                color = AllRightTheme.colors.text3,
            )
            Box {
                Row(
                    modifier = Modifier
                        .width(REASON_BOX_WIDTH)
                        .clip(AllRightShapes.medium)
                        .background(AllRightTheme.colors.surface)
                        .border(1.dp, borderColor, AllRightShapes.medium)
                        .clickable(onClickLabel = "사용 사유 고르기", role = Role.DropdownList) { expanded = true }
                        .padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = reason?.label ?: "골라 주세요",
                        modifier = Modifier.weight(1f),
                        style = AllRightTheme.typography.bodyBold,
                        color = if (reason == null) AllRightTheme.colors.text3 else AllRightTheme.colors.text1,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_down),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = AllRightTheme.colors.text3,
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.width(REASON_BOX_WIDTH),
                    containerColor = AllRightTheme.colors.surface,
                ) {
                    UsageReason.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(text = option.label, style = AllRightTheme.typography.body) },
                            onClick = {
                                onReasonSelect(option)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
        if (error != null) {
            Text(text = error, style = AllRightTheme.typography.label, color = AllRightTheme.colors.red)
        }
    }
}

/** 선택 칸과 목록의 폭. "골라 주세요"와 화살표가 한 줄에 들어가는 크기 */
private val REASON_BOX_WIDTH = 144.dp

private val PreviewItem = Item("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "제동", "SET", 10, null, true)
private val PreviewStock = Stock("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", "WH-BR-001", "서울 강남지점", 12, 12, 10, 0)

@Preview(heightDp = 1000)
@Composable
private fun ScanOutConfirmContentPreview() {
    AllRightTheme {
        ScanOutConfirmContent(
            uiState = ScanOutUiState(
                step = ScanOutStep.Confirm,
                item = PreviewItem,
                stock = PreviewStock,
                reason = UsageReason.REPAIR,
            ),
            onBack = {},
            onDecrease = {},
            onIncrease = {},
            onReasonSelect = {},
            onWorkOrderNoChange = {},
            onMemoChange = {},
            onOrderRequestClick = {},
            onSubmitClick = {},
            onConfirm = {},
            onConfirmDismiss = {},
        )
    }
}
