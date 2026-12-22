package com.allright.app.feature.scan

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * M-SCAN-OUT 출고 스캔. 스캔 → 출고 확인 → 등록 완료를 한 화면 안에서 단계로 바꾼다.
 *
 * @param onClose 스캔 단계의 닫기
 * @param onOrderRequestClick 재고가 없을 때 그 부품이 담긴 발주 요청을 연다.
 * @param onShowMessage 화면 아래 안내(토스트)를 띄운다.
 */
@Composable
fun ScanOutScreen(
    onClose: () -> Unit,
    onHomeClick: () -> Unit,
    onOrderRequestClick: (sku: String) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: ScanOutViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val partCodes by viewModel.partCodes.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            onShowMessage(it)
            viewModel.onMessageShown()
        }
    }
    // 출고 확인에서 뒤로 가기·"다시 스캔": 고친 내용이 있으면 확인 창을 거쳐 스캔으로 간다.
    val onBackFromConfirm = { if (viewModel.onLeaveRequest()) viewModel.onRescan() }
    // 시스템 뒤로 가기: 출고 확인이면 스캔으로, 완료면 홈으로 간다.
    BackHandler(enabled = uiState.step == ScanOutStep.Confirm, onBack = onBackFromConfirm)
    BackHandler(enabled = uiState.step == ScanOutStep.Done) { onHomeClick() }

    when (uiState.step) {
        ScanOutStep.Scan -> ScanOutCaptureContent(
            uiState = uiState,
            onClose = onClose,
            onBarcodeScanned = viewModel::onBarcodeScanned,
            onCodeInputClick = viewModel::onCodeInputClick,
            onCodeChange = viewModel::onCodeChange,
            onCodeSubmit = viewModel::onCodeSubmit,
            onCodeInputDismiss = viewModel::onCodeInputDismiss,
            partCodes = partCodes,
        )
        ScanOutStep.Confirm -> ScanOutConfirmContent(
            uiState = uiState,
            onBack = onBackFromConfirm,
            onDecrease = viewModel::onDecrease,
            onIncrease = viewModel::onIncrease,
            onQuantityChange = viewModel::onQuantityChange,
            onReasonSelect = viewModel::onReasonSelect,
            onWorkOrderNoChange = viewModel::onWorkOrderNoChange,
            onMemoChange = viewModel::onMemoChange,
            onOrderRequestClick = { uiState.item?.sku?.let(onOrderRequestClick) },
            onSubmitClick = viewModel::onSubmitClick,
            onConfirm = viewModel::onConfirm,
            onConfirmDismiss = viewModel::onConfirmDismiss,
        )
        ScanOutStep.Done -> ScanOutDoneContent(
            uiState = uiState,
            onNextScanClick = viewModel::onRescan,
            onHomeClick = onHomeClick,
        )
    }

    if (uiState.isLeaveDialogOpen) {
        // 처음으로 돌아가면서 상태가 새로 만들어져 확인 창도 닫힌다.
        LeaveInputDialog(onLeave = viewModel::onRescan, onDismiss = viewModel::onLeaveDismiss)
    }
}
