package com.allright.app.feature.inventory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.feature.scan.BarcodeScanArea
import com.allright.app.feature.scan.CodeInputDialog
import com.allright.app.feature.scan.ScanLayout
import com.allright.app.feature.scan.ScanTorchButton
import com.allright.app.feature.scan.rememberScanTorchState

/**
 * 재고 검색의 부품 스캔. 바코드·QR을 비추거나 "수동 입력"으로 부품을 찾으면 [onPartFound]로 부품 코드를 넘긴다.
 * 카메라 권한 거절·카메라 없음 안내와 플래시는 입고·출고 스캔과 같다.
 */
@Composable
fun PartScanScreen(
    onClose: () -> Unit,
    onPartFound: (sku: String) -> Unit,
    viewModel: PartScanViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val partCodes by viewModel.partCodes.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.foundSku) {
        uiState.foundSku?.let(onPartFound)
    }

    PartScanContent(
        uiState = uiState,
        onClose = onClose,
        onBarcodeScanned = viewModel::onBarcodeScanned,
        onCodeInputClick = viewModel::onCodeInputClick,
        onCodeChange = viewModel::onCodeChange,
        onCodeSubmit = viewModel::onCodeSubmit,
        onCodeInputDismiss = viewModel::onCodeInputDismiss,
        partCodes = partCodes,
    )
}

@Composable
internal fun PartScanContent(
    uiState: PartScanUiState,
    onClose: () -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onCodeInputClick: () -> Unit,
    onCodeChange: (String) -> Unit,
    onCodeSubmit: () -> Unit,
    onCodeInputDismiss: () -> Unit,
    partCodes: List<String> = emptyList(),
) {
    val torch = rememberScanTorchState()
    ScanLayout(title = "부품 스캔", onClose = onClose, actions = { ScanTorchButton(torch) }) {
        BarcodeScanArea(
            guide = if (uiState.isLookingUp) {
                "부품을 찾는 중입니다\n잠시만 기다려 주세요"
            } else {
                "바코드를 비추면 부품 재고를 바로 보여 줍니다\n네모 칸에 맞게 바코드를 비춰 주세요"
            },
            // 입력 창이 닫혀 있을 때의 오류는 카메라로 읽은 바코드의 결과다.
            notice = uiState.codeError.takeUnless { uiState.isCodeInputOpen },
            isScanning = !uiState.isLookingUp && !uiState.isCodeInputOpen && uiState.foundSku == null,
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
private fun PartScanContentPreview() {
    AllRightTheme {
        PartScanContent(
            uiState = PartScanUiState(),
            onClose = {},
            onBarcodeScanned = {},
            onCodeInputClick = {},
            onCodeChange = {},
            onCodeSubmit = {},
            onCodeInputDismiss = {},
        )
    }
}
