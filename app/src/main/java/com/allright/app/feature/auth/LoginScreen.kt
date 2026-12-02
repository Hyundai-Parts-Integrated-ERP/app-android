package com.allright.app.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightCheckbox
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightPasswordField
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.theme.AllRightTheme

/** AU-01 로그인. 성공하면 [onLoginSuccess], 첫 로그인이면 [onPasswordChangeRequired]를 부른다. */
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onPasswordChangeRequired: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.destination) {
        when (uiState.destination) {
            LoginDestination.Home -> onLoginSuccess()
            LoginDestination.PasswordChange -> onPasswordChangeRequired()
            null -> Unit
        }
    }

    LoginContent(
        uiState = uiState,
        onEmployeeNumberChange = viewModel::onEmployeeNumberChange,
        onPasswordChange = viewModel::onPasswordChange,
        onKeepLoggedInChange = viewModel::onKeepLoggedInChange,
        onLoginClick = viewModel::login,
        onTemporaryPasswordClick = viewModel::requestTemporaryPassword,
        onDialogDismiss = viewModel::onDialogDismiss,
        onSnackbarShown = viewModel::onSnackbarShown,
    )
}

@Composable
internal fun LoginContent(
    uiState: LoginUiState,
    onEmployeeNumberChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onKeepLoggedInChange: (Boolean) -> Unit,
    onLoginClick: () -> Unit,
    onTemporaryPasswordClick: () -> Unit,
    onDialogDismiss: () -> Unit,
    onSnackbarShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onSnackbarShown()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AllRightTheme.colors.surface)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 20.dp, end = 20.dp, bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo_mark),
                contentDescription = null,
            )
            Text(
                text = "AllRight",
                style = AllRightTheme.typography.heading,
                color = AllRightTheme.colors.main,
            )
            Spacer(modifier = Modifier.height(12.dp))
            AllRightTextField(
                value = uiState.employeeNumber,
                onValueChange = onEmployeeNumberChange,
                label = "사번",
                placeholder = "사번을 입력해 주세요",
                errorMessage = uiState.employeeNumberError,
                isError = uiState.employeeNumberError != null || uiState.passwordError != null,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next,
                ),
            )
            AllRightPasswordField(
                value = uiState.password,
                onValueChange = onPasswordChange,
                label = "비밀번호",
                placeholder = "비밀번호를 입력해 주세요",
                errorMessage = uiState.passwordError,
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { onLoginClick() }),
            )
            AllRightCheckbox(
                checked = uiState.isKeepLoggedIn,
                onCheckedChange = onKeepLoggedInChange,
                label = "로그인 상태 유지",
                modifier = Modifier.fillMaxWidth(),
            )
            AllRightButton(
                text = "로그인",
                onClick = onLoginClick,
                enabled = uiState.isLoginEnabled,
                isLoading = uiState.isLoggingIn,
            )
            TemporaryPasswordLink(
                onClick = onTemporaryPasswordClick,
                enabled = !uiState.isLoading,
            )
            Text(
                text = "비밀번호를 잊었다면 관리자에게 문의해 주세요.",
                style = AllRightTheme.typography.caption,
                color = AllRightTheme.colors.text3,
                textAlign = TextAlign.Center,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    when (val dialog = uiState.dialog) {
        is LoginDialog.TemporaryPasswordSent -> TemporaryPasswordSentDialog(
            maskedEmail = dialog.maskedEmail,
            onDismiss = onDialogDismiss,
        )
        LoginDialog.AccountSuspended -> AllRightDialog(
            title = "로그인할 수 없어요",
            message = "정지된 계정입니다. 관리자에게 문의해 주세요.",
            confirmText = "확인",
            onConfirm = onDialogDismiss,
            onDismissRequest = onDialogDismiss,
        )
        null -> Unit
    }
}

/**
 * 첫 로그인용 임시 비밀번호 요청 글자 버튼.
 * 칸은 글자 크기 그대로 두고, 누르는 영역은 Compose가 48dp까지 넓혀 준다.
 */
@Composable
private fun TemporaryPasswordLink(
    onClick: () -> Unit,
    enabled: Boolean,
) {
    Text(
        text = "처음 로그인하나요?",
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        style = AllRightTheme.typography.labelMedium,
        color = AllRightTheme.colors.main,
    )
}

@Composable
private fun TemporaryPasswordSentDialog(
    maskedEmail: String,
    onDismiss: () -> Unit,
) {
    AllRightDialog(
        title = "임시 비밀번호를 보냈어요",
        message = "아래 이메일에서 임시 비밀번호를 확인한 뒤\n사번과 함께 로그인해 주세요.",
        confirmText = "확인",
        onConfirm = onDismiss,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AllRightTheme.colors.tile, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "이메일",
                style = AllRightTheme.typography.body,
                color = AllRightTheme.colors.text3,
            )
            Text(
                text = maskedEmail,
                modifier = Modifier.weight(1f),
                style = AllRightTheme.typography.bodyBold,
                color = AllRightTheme.colors.text1,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun LoginContentPreview() {
    AllRightTheme {
        LoginContent(
            uiState = LoginUiState(employeeNumber = "BR002"),
            onEmployeeNumberChange = {},
            onPasswordChange = {},
            onKeepLoggedInChange = {},
            onLoginClick = {},
            onTemporaryPasswordClick = {},
            onDialogDismiss = {},
            onSnackbarShown = {},
        )
    }
}
