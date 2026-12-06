package com.allright.app.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 눈 아이콘으로 내용을 보이거나 가리는 비밀번호 입력칸.
 *
 * `imeAction = ImeAction.Next`이면 키보드의 다음 키가 아래 입력칸으로 간다.
 * 기본 동작은 같은 칸의 눈 아이콘으로 가서 키보드가 닫힌다.
 */
@Composable
fun AllRightPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    errorMessage: String? = null,
    isError: Boolean = errorMessage != null,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var isVisible by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val actions = if (imeAction == ImeAction.Next && keyboardActions.onNext == null) {
        KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
    } else {
        keyboardActions
    }

    AllRightTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        placeholder = placeholder,
        errorMessage = errorMessage,
        isError = isError,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        keyboardActions = actions,
        visualTransformation = if (isVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingContent = {
            IconButton(onClick = { isVisible = !isVisible }) {
                Icon(
                    painter = painterResource(R.drawable.ic_eye),
                    contentDescription = if (isVisible) "비밀번호 숨기기" else "비밀번호 보기",
                    modifier = Modifier.size(20.dp),
                    tint = AllRightTheme.colors.text2,
                )
            }
        },
    )
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun AllRightPasswordFieldPreview() {
    AllRightTheme {
        AllRightPasswordField(
            value = "password",
            onValueChange = {},
            label = "비밀번호",
            modifier = Modifier.padding(20.dp),
        )
    }
}
