package com.allright.app.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 스캔 단계(피그마 "18 출고 스캔"). 지금은 카메라 대신 "번호로 입력"으로 부품을 찾는다. */
@Composable
internal fun ScanCaptureContent(
    uiState: ScanOutUiState,
    onClose: () -> Unit,
    onCodeInputClick: () -> Unit,
    onCodeChange: (String) -> Unit,
    onCodeSubmit: () -> Unit,
    onCodeInputDismiss: () -> Unit,
) {
    LightStatusBarIcons()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AllRightTheme.colors.scan)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
        ) {
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "닫기",
                    tint = AllRightTheme.colors.surface,
                )
            }
            Text(
                text = "출고 스캔",
                modifier = Modifier.align(Alignment.Center),
                style = AllRightTheme.typography.section,
                color = AllRightTheme.colors.surface,
            )
        }
        // 화면이 낮으면(가로 모드, 분할 화면) 스크롤로 "번호로 입력"까지 내려갈 수 있게 한다.
        // 높이가 넉넉하면 최소 높이를 화면만큼 잡아 지금처럼 가운데에 둔다.
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ScanFrame()
                Icon(
                    painter = painterResource(R.drawable.ic_barcode),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = AllRightTheme.colors.surface,
                )
                Text(
                    text = "카메라 인식은 준비 중이에요\n'번호로 입력'으로 부품 코드를 넣어 주세요",
                    style = AllRightTheme.typography.section,
                    color = AllRightTheme.colors.surface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "번호로 입력",
                    modifier = Modifier
                        .clip(AllRightShapes.small)
                        .clickable(role = Role.Button, onClick = onCodeInputClick)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    style = AllRightTheme.typography.bodyBold,
                    color = AllRightTheme.colors.surface,
                )
            }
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
        )
    }
}

/** 부품 코드나 바코드 숫자를 직접 넣는 창. 열리면 바로 입력할 수 있게 포커스를 준다. */
@Composable
private fun CodeInputDialog(
    code: String,
    error: String?,
    isLookingUp: Boolean,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AllRightDialog(
        title = "부품 코드 입력",
        message = "부품 코드나 바코드 숫자를 입력해 주세요.",
        confirmText = if (isLookingUp) "찾는 중" else "찾기",
        onConfirm = onSubmit,
        onDismissRequest = onDismiss,
        dismissText = "취소",
    ) {
        AllRightTextField(
            value = code,
            onValueChange = onCodeChange,
            label = "부품 코드",
            modifier = Modifier.focusRequester(focusRequester),
            placeholder = "예: BRK-PAD-RR-001",
            errorMessage = error,
            // 부품 코드는 영문·숫자라 영문 키보드로 연다.
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        )
    }
}

@Preview(heightDp = 800)
@Composable
private fun ScanCaptureContentPreview() {
    AllRightTheme {
        ScanCaptureContent(
            uiState = ScanOutUiState(),
            onClose = {},
            onCodeInputClick = {},
            onCodeChange = {},
            onCodeSubmit = {},
            onCodeInputDismiss = {},
        )
    }
}
