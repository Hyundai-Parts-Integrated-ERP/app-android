package com.allright.app.feature.scan

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 입고 완료 단계. 확정한 발주와 부품별 입고 수량을 보여 준다. */
@Composable
internal fun ScanInDoneContent(
    uiState: ScanInUiState,
    onNextOrderClick: () -> Unit,
    onHomeClick: () -> Unit,
) {
    val result = uiState.result ?: return

    DoneLayout(
        title = "도착을 확정했습니다",
        buttons = {
            AllRightButton(text = "다른 발주 입고", onClick = onNextOrderClick)
            AllRightButton(text = "홈으로", onClick = onHomeClick, style = AllRightButtonStyle.Accent)
        },
    ) {
        Text(text = result.soNumber, style = AllRightTheme.typography.section, color = AllRightTheme.colors.text1)
        Text(
            text = "${uiState.warehouse?.name.orEmpty()} 재고에 반영했습니다",
            style = AllRightTheme.typography.label,
            color = AllRightTheme.colors.text3,
        )
        HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.divider)
        result.lines.forEach { line ->
            InfoRow(
                label = line.name,
                value = "+${line.receivedQuantity ?: 0} ${line.unit}",
                valueColor = AllRightTheme.colors.main,
            )
        }
        uiState.discrepancyReason?.takeIf { uiState.hasDiscrepancy }?.let {
            InfoRow(label = "차이 사유", value = it.label)
        }
    }
}
