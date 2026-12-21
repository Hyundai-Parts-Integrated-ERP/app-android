package com.allright.app.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 비활성 모양은 스타일이 아니라 `enabled = false`로 만든다. 처리 중이면 `isLoading = true`. */
enum class AllRightButtonStyle { Primary, Accent, Secondary, Danger, DangerSolid }

@Composable
fun AllRightButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: AllRightButtonStyle = AllRightButtonStyle.Primary,
    enabled: Boolean = true,
    isLoading: Boolean = false,
) {
    val colors = AllRightTheme.colors
    val (containerColor, contentColor) = when (style) {
        AllRightButtonStyle.Primary -> colors.brand to colors.surface
        AllRightButtonStyle.Accent -> colors.tint to colors.main
        AllRightButtonStyle.Secondary -> colors.secondary to colors.text1
        AllRightButtonStyle.Danger -> colors.dangerTint to colors.red
        AllRightButtonStyle.DangerSolid -> colors.red to colors.surface
    }

    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        enabled = enabled && !isLoading,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            // 처리 중에는 누를 수 없지만 원래 색을 유지해, 진행 표시가 연한 비활성 바탕에 묻히지 않게 한다.
            disabledContainerColor = when {
                isLoading -> containerColor
                style == AllRightButtonStyle.Primary -> colors.brandDisabled
                else -> colors.mainDisabled
            },
            disabledContentColor = if (isLoading) contentColor else colors.surface,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = LocalContentColor.current,
                strokeWidth = 2.dp,
            )
        } else {
            Text(text = text, style = AllRightTheme.typography.bodyBold)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun AllRightButtonPreview() {
    AllRightTheme {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AllRightButtonStyle.entries.forEach { style ->
                AllRightButton(text = style.name, onClick = {}, style = style)
            }
            AllRightButton(text = "Disabled", onClick = {}, enabled = false)
            AllRightButton(text = "Loading", onClick = {}, isLoading = true)
            AllRightButton(text = "Loading", onClick = {}, isLoading = true)
        }
    }
}
