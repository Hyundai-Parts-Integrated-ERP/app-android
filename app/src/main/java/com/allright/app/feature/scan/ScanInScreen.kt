package com.allright.app.feature.scan

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * M-SCAN-IN 입고 스캔. 스캔 -> (발주 선택) -> 도착 확인 -> 완료를 한 화면 안에서 단계로 바꾼다.
 *
 * @param onClose 처음 스캔 단계의 닫기
 * @param onShowMessage 화면 아래 안내(토스트)를 띄운다.
 */
@Composable
fun ScanInScreen(
    onClose: () -> Unit,
    onHomeClick: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: ScanInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            onShowMessage(it)
            viewModel.onMessageShown()
        }
    }
    // 시스템 뒤로 가기: 발주를 연 뒤의 스캔이면 도착 확인으로, 발주 선택·도착 확인이면 처음 스캔으로, 완료면 홈으로 간다.
    BackHandler(enabled = uiState.step == ScanInStep.Scan && uiState.order != null) { viewModel.onBackToConfirm() }
    BackHandler(enabled = uiState.step == ScanInStep.SelectOrder || uiState.step == ScanInStep.Confirm) {
        viewModel.onRescan()
    }
    BackHandler(enabled = uiState.step == ScanInStep.Done) { onHomeClick() }

    when (uiState.step) {
        ScanInStep.Scan -> ScanInCaptureContent(
            uiState = uiState,
            onClose = onClose,
            onBackToConfirm = viewModel::onBackToConfirm,
            onCodeInputClick = viewModel::onCodeInputClick,
            onCodeChange = viewModel::onCodeChange,
            onCodeSubmit = viewModel::onCodeSubmit,
            onCodeInputDismiss = viewModel::onCodeInputDismiss,
        )
        ScanInStep.SelectOrder -> ScanInOrderSelectContent(
            uiState = uiState,
            onBack = viewModel::onRescan,
            onOrderSelect = viewModel::onOrderSelect,
        )
        ScanInStep.Confirm -> ScanInConfirmContent(
            uiState = uiState,
            onBack = viewModel::onRescan,
            onDecrease = viewModel::onDecrease,
            onIncrease = viewModel::onIncrease,
            onReasonSelect = viewModel::onReasonSelect,
            onMemoChange = viewModel::onMemoChange,
            onScanMoreClick = viewModel::onScanMoreClick,
            onSubmitClick = viewModel::onSubmitClick,
            onConfirm = viewModel::onConfirm,
            onConfirmDismiss = viewModel::onConfirmDismiss,
        )
        ScanInStep.Done -> ScanInDoneContent(
            uiState = uiState,
            onNextOrderClick = viewModel::onRescan,
            onHomeClick = onHomeClick,
        )
    }
}
