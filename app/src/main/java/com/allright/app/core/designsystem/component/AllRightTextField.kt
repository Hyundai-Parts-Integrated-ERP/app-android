package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 라벨이 위에 있는 한 줄 입력칸.
 *
 * @param errorMessage 입력칸 아래에 보여 줄 오류 문구
 * @param isError 문구 없이 테두리만 빨갛게 할 때 `true`
 * @param isRequired `true`면 라벨 뒤에 빨간 "*"를 붙인다.
 */
@Composable
fun AllRightTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isRequired: Boolean = false,
    errorMessage: String? = null,
    isError: Boolean = errorMessage != null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val borderColor = when {
        isError -> colors.red
        isFocused -> colors.main
        else -> colors.border
    }
    val borderWidth = if (isError || isFocused) 1.5.dp else 1.dp

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = typography.body.copy(color = colors.text1),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = true,
        visualTransformation = visualTransformation,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(colors.main),
        decorationBox = { innerTextField ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isRequired) requiredLabel(label) else AnnotatedString(label),
                    style = typography.bodyBold,
                    color = colors.text1,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .background(colors.surface, MaterialTheme.shapes.medium)
                        .border(borderWidth, borderColor, MaterialTheme.shapes.medium)
                        .padding(
                            start = 16.dp,
                            end = if (trailingContent == null) 16.dp else 2.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = typography.body,
                                color = colors.text3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                    trailingContent?.invoke()
                }
                if (errorMessage != null) {
                    Text(text = errorMessage, style = typography.label, color = colors.red)
                }
            }
        },
    )
}

/** 필수 항목 라벨. 라벨 뒤에 빨간 "*"를 붙인다. 입력칸 밖의 라벨(수량, 사용 사유 등)에도 쓴다. */
@Composable
fun requiredLabel(label: String): AnnotatedString = buildAnnotatedString {
    append(label)
    append(" ")
    withStyle(SpanStyle(color = AllRightTheme.colors.red)) { append("*") }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun AllRightTextFieldPreview() {
    AllRightTheme {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            AllRightTextField(
                value = "",
                onValueChange = {},
                label = "사번 또는 이메일",
                placeholder = "사번 또는 이메일을 입력해 주세요",
            )
            AllRightTextField(
                value = "BR002",
                onValueChange = {},
                label = "사번 또는 이메일",
                errorMessage = "사번 또는 비밀번호가 올바르지 않습니다.",
            )
        }
    }
}
