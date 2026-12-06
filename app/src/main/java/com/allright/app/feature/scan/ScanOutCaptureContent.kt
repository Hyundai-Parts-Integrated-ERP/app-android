package com.allright.app.feature.scan

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 스캔 단계(피그마 "18 출고 스캔"). 지금은 카메라 대신 "번호로 입력"으로 부품을 찾는다. */
@Composable
internal fun ScanOutCaptureContent(
    uiState: ScanOutUiState,
    onClose: () -> Unit,
    onCodeInputClick: () -> Unit,
    onCodeChange: (String) -> Unit,
    onCodeSubmit: () -> Unit,
    onCodeInputDismiss: () -> Unit,
) {
    ScanLayout(title = "출고 스캔", onClose = onClose) {
        ScanFrame()
        ScanGuide(message = "카메라 인식은 준비 중이에요\n'번호로 입력'으로 부품 코드를 넣어 주세요")
        CodeInputButton(onClick = onCodeInputClick)
    }

    if (uiState.isCodeInputOpen) {
        CodeInputDialog(
            code = uiState.code,
            error = uiState.codeError,
            isLookingUp = uiState.isLookingUp,
            onCodeChange = onCodeChange,
            onSubmit = onCodeSubmit,
            onDismiss = onCodeInputDismiss,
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
            onCodeInputClick = {},
            onCodeChange = {},
            onCodeSubmit = {},
            onCodeInputDismiss = {},
        )
    }
}
