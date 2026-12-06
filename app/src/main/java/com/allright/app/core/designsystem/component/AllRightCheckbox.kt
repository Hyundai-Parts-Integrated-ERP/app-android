package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 글자와 함께 쓰는 체크박스. 상자와 글자 어디를 눌러도 바뀐다.
 * 칸 높이는 피그마대로 20이고, 누르는 영역은 Compose가 48dp까지 넓혀 준다.
 *
 * 피그마: 상자 20, 모서리 8, 테두리 1.5(divider), 글자와 간격 8.
 * 체크한 모양은 피그마에 없어서 main 색 채움 + 흰 체크로 정했다.
 */
@Composable
fun AllRightCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onCheckedChange,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckboxBox(checked = checked)
        Text(
            text = label,
            style = AllRightTheme.typography.label,
            color = AllRightTheme.colors.text1,
        )
    }
}

@Composable
private fun CheckboxBox(checked: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val boxModifier = if (checked) {
        Modifier.background(AllRightTheme.colors.main, shape)
    } else {
        Modifier.border(1.5.dp, AllRightTheme.colors.divider, shape)
    }
    Box(
        modifier = Modifier
            .size(20.dp)
            .then(boxModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = AllRightTheme.colors.surface,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AllRightCheckboxPreview() {
    AllRightTheme {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AllRightCheckbox(checked = false, onCheckedChange = {}, label = "로그인 상태 유지")
            AllRightCheckbox(checked = true, onCheckedChange = {}, label = "로그인 상태 유지")
        }
    }
}
