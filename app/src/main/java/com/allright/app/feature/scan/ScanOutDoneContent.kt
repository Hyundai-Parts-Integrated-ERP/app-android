package com.allright.app.feature.scan

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.ui.label

/** 등록 완료 단계(피그마 "22 출고 등록 완료"). */
@Composable
internal fun ScanOutDoneContent(
    uiState: ScanOutUiState,
    onNextScanClick: () -> Unit,
    onHomeClick: () -> Unit,
) {
    val result = uiState.result ?: return
    val unit = result.stock.unit

    DoneLayout(
        title = "출고를 등록했습니다",
        buttons = {
            AllRightButton(text = "다음 부품 스캔", onClick = onNextScanClick)
            AllRightButton(text = "홈으로", onClick = onHomeClick, style = AllRightButtonStyle.Accent)
        },
    ) {
        Text(text = result.movement.itemName, style = AllRightTheme.typography.section, color = AllRightTheme.colors.text1)
        Text(text = result.movement.sku, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
        HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.divider)
        InfoRow(label = "출고 수량", value = "${result.movement.quantity} $unit", valueColor = AllRightTheme.colors.main)
        InfoRow(label = "내 지점 현재고", value = "${result.stock.currentQuantity} $unit")
        InfoRow(label = "사용 사유", value = uiState.reason?.label.orEmpty())
    }
}
