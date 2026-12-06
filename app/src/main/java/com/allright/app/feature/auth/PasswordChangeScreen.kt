package com.allright.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightPasswordField
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * AU-02 비밀번호 변경.
 *
 * @param isForced 첫 로그인이면 `true`. 뒤로 가기·취소가 없고 로그아웃만 할 수 있다.
 * @param onBackClick 자율 모드의 뒤로 가기·취소
 * @param onPasswordChanged 변경에 성공했을 때
 * @param onNavigateToLogin 로그아웃했거나 로그인이 풀렸을 때
 */
@Composable
fun PasswordChangeScreen(
    isForced: Boolean,
    onBackClick: () -> Unit,
    onPasswordChanged: () -> Unit,
    onNavigateToLogin: () -> Unit,
    viewModel: PasswordChangeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.destination) {
        when (uiState.destination) {
            PasswordChangeDestination.Changed -> onPasswordChanged()
            PasswordChangeDestination.Login -> onNavigateToLogin()
            null -> Unit
        }
    }

    PasswordChangeContent(
        isForced = isForced,
        uiState = uiState,
        onCurrentPasswordChange = viewModel::onCurrentPasswordChange,
        onNewPasswordChange = viewModel::onNewPasswordChange,
        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
        onSubmitClick = viewModel::changePassword,
        onCancelClick = onBackClick,
        onLogoutClick = viewModel::logout,
        onSnackbarShown = viewModel::onSnackbarShown,
    )
}

@Composable
internal fun PasswordChangeContent(
    isForced: Boolean,
    uiState: PasswordChangeUiState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onSubmitClick: () -> Unit,
    onCancelClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onSnackbarShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onSnackbarShown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AllRightTheme.colors.surface)
            .then(if (isForced) Modifier.statusBarsPadding() else Modifier)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isForced) {
                AllRightBackTopBar(title = "비밀번호 변경", onBackClick = onCancelClick)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Header(isForced = isForced)
                PasswordFields(
                    isForced = isForced,
                    uiState = uiState,
                    onCurrentPasswordChange = onCurrentPasswordChange,
                    onNewPasswordChange = onNewPasswordChange,
                    onConfirmPasswordChange = onConfirmPasswordChange,
                    onDone = onSubmitClick,
                )
            }
            BottomActions(
                isForced = isForced,
                uiState = uiState,
                onSubmitClick = onSubmitClick,
                onCancelClick = onCancelClick,
                onLogoutClick = onLogoutClick,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun Header(isForced: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isForced) {
            Text(
                text = "비밀번호를 변경해 주세요",
                style = AllRightTheme.typography.title,
                color = AllRightTheme.colors.text1,
            )
        }
        Text(
            text = if (isForced) {
                "첫 로그인이라 임시 비밀번호를 새 비밀번호로 바꿔야 계속할 수 있습니다."
            } else {
                "현재 비밀번호를 확인한 뒤 새 비밀번호로 변경합니다."
            },
            style = AllRightTheme.typography.body,
            color = AllRightTheme.colors.text2,
        )
    }
}

@Composable
private fun PasswordFields(
    isForced: Boolean,
    uiState: PasswordChangeUiState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AllRightPasswordField(
            value = uiState.currentPassword,
            onValueChange = onCurrentPasswordChange,
            label = if (isForced) "현재(임시) 비밀번호" else "현재 비밀번호",
            placeholder = if (isForced) "임시 비밀번호를 입력해 주세요" else "현재 비밀번호를 입력해 주세요",
            errorMessage = uiState.currentPasswordError,
            imeAction = ImeAction.Next,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AllRightPasswordField(
                value = uiState.newPassword,
                onValueChange = onNewPasswordChange,
                label = "새 비밀번호",
                placeholder = "새 비밀번호를 입력해 주세요",
                isError = uiState.violatedRules.isNotEmpty(),
                imeAction = ImeAction.Next,
            )
            PasswordRuleChecklist(
                satisfiedRules = uiState.satisfiedRules,
                violatedRules = uiState.violatedRules,
            )
        }
        AllRightPasswordField(
            value = uiState.confirmPassword,
            onValueChange = onConfirmPasswordChange,
            label = "새 비밀번호 확인",
            placeholder = "새 비밀번호를 한 번 더 입력해 주세요",
            errorMessage = if (uiState.isConfirmMismatch) MESSAGE_CONFIRM_MISMATCH else null,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
    }
}

/** 규칙 체크리스트. 지키면 main, 아직이면 회색, 서버가 위반이라고 하면 빨강. */
@Composable
private fun PasswordRuleChecklist(
    satisfiedRules: Set<PasswordRule>,
    violatedRules: Set<PasswordRule>,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PasswordRule.entries.forEach { rule ->
            val color = when (rule) {
                in violatedRules -> AllRightTheme.colors.red
                in satisfiedRules -> AllRightTheme.colors.main
                else -> AllRightTheme.colors.textDisabled
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = color,
                )
                Text(text = rule.label, style = AllRightTheme.typography.label, color = color)
            }
        }
    }
}

@Composable
private fun BottomActions(
    isForced: Boolean,
    uiState: PasswordChangeUiState,
    onSubmitClick: () -> Unit,
    onCancelClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    if (isForced) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AllRightButton(
                text = "변경하고 시작하기",
                onClick = onSubmitClick,
                enabled = uiState.isSubmitEnabled,
                isLoading = uiState.isSubmitting,
            )
            Text(
                text = "로그아웃",
                modifier = Modifier.clickable(
                    enabled = !uiState.isLoading,
                    role = Role.Button,
                    onClick = onLogoutClick,
                ),
                style = AllRightTheme.typography.labelMedium,
                color = AllRightTheme.colors.text3,
            )
        }
    } else {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AllRightButton(
                text = "취소",
                onClick = onCancelClick,
                modifier = Modifier.weight(1f),
                style = AllRightButtonStyle.Secondary,
                enabled = !uiState.isLoading,
            )
            AllRightButton(
                text = "변경",
                onClick = onSubmitClick,
                modifier = Modifier.weight(1f),
                enabled = uiState.isSubmitEnabled,
                isLoading = uiState.isSubmitting,
            )
        }
    }
}

/** 화면 정의서 AU-02 경계 케이스의 문구 */
private const val MESSAGE_CONFIRM_MISMATCH = "비밀번호가 일치하지 않습니다."

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun PasswordChangeForcedPreview() {
    AllRightTheme {
        PasswordChangeContent(
            isForced = true,
            uiState = PasswordChangeUiState(
                currentPassword = "Temp1234!",
                newPassword = "allright",
                confirmPassword = "allrigh",
            ),
            onCurrentPasswordChange = {},
            onNewPasswordChange = {},
            onConfirmPasswordChange = {},
            onSubmitClick = {},
            onCancelClick = {},
            onLogoutClick = {},
            onSnackbarShown = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun PasswordChangeSelfPreview() {
    AllRightTheme {
        PasswordChangeContent(
            isForced = false,
            uiState = PasswordChangeUiState(),
            onCurrentPasswordChange = {},
            onNewPasswordChange = {},
            onConfirmPasswordChange = {},
            onSubmitClick = {},
            onCancelClick = {},
            onLogoutClick = {},
            onSnackbarShown = {},
        )
    }
}
