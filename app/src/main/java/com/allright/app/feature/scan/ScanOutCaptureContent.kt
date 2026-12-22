package com.allright.app.feature.scan

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 스캔 단계(피그마 "18 출고 스캔"). 카메라로 바코드를 읽거나 "수동 입력"으로 부품을 찾는다. */
@Composable
internal fun ScanOutCaptureContent(
    uiState: ScanOutUiState,
    onClose: () -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onCodeInputClick: () -> Unit,
    onCodeChange: (String) -> Unit,
    onCodeSubmit: () -> Unit,
    onCodeInputDismiss: () -> Unit,
    partCodes: List<String> = emptyList(),
) {
    val torch = rememberScanTorchState()
    ScanLayout(title = "출고 스캔", onClose = onClose, actions = { ScanTorchButton(torch) }) {
        BarcodeScanArea(
            guide = if (uiState.isLookingUp) {
                "부품을 찾는 중입니다\n잠시만 기다려 주세요"
            } else {
                "부품 바코드를 자동으로 인식합니다\n네모 칸에 맞게 바코드를 비춰 주세요"
            },
            // 입력 창이 닫혀 있을 때의 오류는 카메라로 읽은 바코드의 결과다.
            notice = uiState.codeError.takeUnless { uiState.isCodeInputOpen },
            isScanning = !uiState.isLookingUp && !uiState.isCodeInputOpen,
            torch = torch,
            isCameraOn = !uiState.isCodeInputOpen,
            onBarcode = onBarcodeScanned,
            onCodeInputClick = onCodeInputClick,
        )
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
private fun ScanOutCaptureContentPreview() {
    AllRightTheme {
        ScanOutCaptureContent(
            uiState = ScanOutUiState(),
            onClose = {},
            onBarcodeScanned = {},
            onCodeInputClick = {},
            onCodeChange = {},
            onCodeSubmit = {},
            onCodeInputDismiss = {},
        )
    }
}
