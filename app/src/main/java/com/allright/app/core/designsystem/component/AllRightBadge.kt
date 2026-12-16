package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 피그마 Badge의 네 가지 모양. 어떤 상태에 어떤 모양을 쓸지는 화면이 정한다. */
enum class AllRightBadgeStyle {
    /** 파란 글자, 연한 파란 바탕 (부족) */
    Accent,

    /** 빨간 글자, 연한 빨간 바탕 (없음) */
    Danger,

    /** 회색 글자, 회색 바탕 (정상) */
    Neutral,

    /** 파란 글자, 흰 바탕에 파란 테두리 (승인 대기) */
    Outline,

    /** 갈색 글자, 연한 노란 바탕 (지연) */
    Warning,
}

/** 상태를 짧게 보여 주는 작은 표. */
@Composable
fun AllRightBadge(
    text: String,
    modifier: Modifier = Modifier,
    style: AllRightBadgeStyle = AllRightBadgeStyle.Neutral,
) {
    val colors = AllRightTheme.colors
    val (containerColor, contentColor) = when (style) {
        AllRightBadgeStyle.Accent -> colors.tint to colors.main
        AllRightBadgeStyle.Danger -> colors.redTint to colors.red
        AllRightBadgeStyle.Neutral -> colors.secondary to colors.text3
        AllRightBadgeStyle.Outline -> colors.surface to colors.main
        AllRightBadgeStyle.Warning -> colors.amberTint to colors.amber
    }
    val borderColor = if (style == AllRightBadgeStyle.Outline) colors.mainDisabled else Color.Transparent

    Text(
        text = text,
        modifier = modifier
            .background(containerColor, AllRightShapes.small)
            .border(1.dp, borderColor, AllRightShapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = AllRightTheme.typography.badge,
        color = contentColor,
        maxLines = 1,
    )
}

@Preview(showBackground = true)
@Composable
private fun AllRightBadgePreview() {
    AllRightTheme {
        Row(
            modifier = Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AllRightBadge(text = "부족", style = AllRightBadgeStyle.Accent)
            AllRightBadge(text = "없음", style = AllRightBadgeStyle.Danger)
            AllRightBadge(text = "정상", style = AllRightBadgeStyle.Neutral)
            AllRightBadge(text = "승인 대기", style = AllRightBadgeStyle.Outline)
            AllRightBadge(text = "지연", style = AllRightBadgeStyle.Warning)
        }
    }
}
