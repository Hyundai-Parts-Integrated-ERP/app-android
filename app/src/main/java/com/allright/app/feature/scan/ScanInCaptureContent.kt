package com.allright.app.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 입고 스캔 단계. 발주를 열기 전에는 도착한 부품으로 발주를 찾고,
 * 연 뒤에는 같은 발주의 다른 부품을 확인한다. 카메라로 바코드를 읽거나 "수동 입력"을 쓴다.
 */
@Composable
internal fun ScanInCaptureContent(
    uiState: ScanInUiState,
    onClose: () -> Unit,
    onBackToConfirm: () -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onCodeInputClick: () -> Unit,
    onCodeChange: (String) -> Unit,
    onCodeSubmit: () -> Unit,
    onCodeInputDismiss: () -> Unit,
    partCodes: List<String> = emptyList(),
) {
    val order = uiState.order
    // 발주를 연 뒤의 닫기는 입고를 그만두지 않고 도착 확인으로 돌아간다.
    val torch = rememberScanTorchState()
    ScanLayout(
        title = "입고 스캔",
        onClose = if (order == null) onClose else onBackToConfirm,
        actions = { ScanTorchButton(torch) },
    ) {
        if (order != null) {
            Text(
                text = "${order.soNumber} · ${uiState.lines.size - uiState.uncheckedCount}/${uiState.lines.size} 확인",
                modifier = Modifier
                    .background(AllRightTheme.colors.surface.copy(alpha = 0.12f), AllRightShapes.small)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = AllRightTheme.typography.labelMedium,
                color = AllRightTheme.colors.surface,
            )
        }
        BarcodeScanArea(
            guide = when {
                uiState.isLookingUp -> "부품을 찾는 중입니다\n잠시만 기다려 주세요"
                order == null -> "도착한 부품으로 발주를 찾습니다\n네모 칸에 맞게 바코드를 비춰 주세요"
                else -> "같은 발주의 다른 부품을 확인합니다\n네모 칸에 맞게 바코드를 비춰 주세요"
            },
            // 입력 창이 닫혀 있을 때의 오류는 카메라로 읽은 바코드의 결과다.
            notice = uiState.codeError.takeUnless { uiState.isCodeInputOpen },
            isScanning = !uiState.isLookingUp && !uiState.isCodeInputOpen,
            torch = torch,
            isCameraOn = !uiState.isCodeInputOpen,
            onBarcode = onBarcodeScanned,
            onCodeInputClick = onCodeInputClick,
        )
        if (order != null) {
            Text(
                text = "도착 확인으로 돌아가기",
                modifier = Modifier
                    .clip(AllRightShapes.small)
                    .clickable(role = Role.Button, onClick = onBackToConfirm)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = AllRightTheme.typography.body,
                color = AllRightTheme.colors.textDisabled,
            )
        }
    }

    if (uiState.isCodeInputOpen) {
        CodeInputDialog(
            code = uiState.code,
            error = uiState.codeError,
            isLookingUp = uiState.isLookingUp,
            onCodeChange = onCodeChange,
            onSubmit = onCodeSubmit,
            onDismiss = onCodeInputDismiss,
            partCodes = partCodes,
        )
    }
}

@Preview(heightDp = 800)
@Composable
private fun ScanInCaptureContentPreview() {
    AllRightTheme {
        ScanInCaptureContent(
            uiState = ScanInUiState(),
            onClose = {},
            onBackToConfirm = {},
            onBarcodeScanned = {},
            onCodeInputClick = {},
            onCodeChange = {},
            onCodeSubmit = {},
            onCodeInputDismiss = {},
        )
    }
}
