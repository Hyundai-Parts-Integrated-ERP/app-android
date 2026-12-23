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
import com.allright.app.core.model.Item
import com.allright.app.core.model.Stock
import com.allright.app.core.model.UsageReason
import com.allright.app.core.ui.label

/** 출고 확인 단계(피그마 "19 출고 확인", "21 출고 등록 확인"). */
@Composable
internal fun ScanOutConfirmContent(
    uiState: ScanOutUiState,
    onBack: () -> Unit,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onQuantityChange: (Int) -> Unit,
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
                stock = stock,
                onDecrease = onDecrease,
                onIncrease = onIncrease,
                onQuantityChange = onQuantityChange,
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
            if (uiState.isInputLocked) {
                Text(
                    text = "처음 등록한 내용으로 다시 등록합니다",
                    style = AllRightTheme.typography.label,
                    color = AllRightTheme.colors.text3,
                )
            }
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
            title = "출고를 등록하시겠습니까?",
            message = "등록한 뒤에는 앱에서 고칠 수 없습니다.\n잘못 등록했다면 본사에 문의해 주세요.",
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
    stock: Stock,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onQuantityChange: (Int) -> Unit,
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
            isEditable = !uiState.isOutOfStock && uiState.canEdit,
            onDecrease = onDecrease,
            onIncrease = onIncrease,
            onQuantityChange = onQuantityChange,
            error = uiState.quantityError,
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
            InfoRow(label = "안전재고", value = "${stock.safetyStock} $unit")
            InfoRow(
                label = "출고 후",
                value = if (uiState.isOutOfStock || uiState.quantityError != null) "-" else "${uiState.quantityAfter} $unit",
                valueColor = AllRightTheme.colors.main,
            )
            InfoRow(label = "출고 창고", value = "${stock.warehouseName}\n(${stock.warehouseCode})")
            SelectRow(
                label = requiredLabel("사용 사유"),
                selected = uiState.reason,
                options = UsageReason.entries,
                optionLabel = { it.label },
                onSelect = onReasonSelect,
                placeholder = "사용 사유 선택",
                error = uiState.reasonError,
                enabled = uiState.canEdit,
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
            placeholder = "기타면 꼭 작성해 주세요 (200자 이내)",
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
            text = "내 지점 재고가 없습니다",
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

private val PreviewItem = Item("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "제동", "SET", 35000, 10, null, true)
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
            onQuantityChange = {},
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
