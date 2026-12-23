package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 배지 색. 웹 Badge(`Badge.css.ts`)와 같은 이름·색이다. 어떤 상태에 어떤 색을 쓸지는 화면이 정한다.
 * 웹 색 규칙: 처리할 일 남음 [Orange], 진행 중 [Primary], 완료·정상 [Lime], 문제·취소 [Coral], 재고 조정 [Purple], 비활성 [Neutral]
 */
enum class AllRightBadgeStyle {
    /** 파란 글자, 연한 파란 바탕 (입고 대기) */
    Primary,

    /** 진한 초록 글자, 연두 바탕 (입고 완료, 정상) */
    Lime,

    /** 주황 글자, 크림 바탕 (승인 대기, 부족) */
    Orange,

    /** 코랄 글자, 연한 빨간 바탕 (거절, 취소, 없음, 지연) */
    Coral,

    /** 진한 보라 글자, 연보라 바탕 (재고 조정) */
    Purple,

    /** 회색 글자, 회색 바탕 (비활성) */
    Neutral,
}

/** 상태를 짧게 보여 주는 작은 표. 웹 배지와 같은 한 가지 모양(높이 22, 테두리 없음)이다. */
@Composable
fun AllRightBadge(
    text: String,
    modifier: Modifier = Modifier,
    style: AllRightBadgeStyle = AllRightBadgeStyle.Neutral,
) {
    val colors = AllRightTheme.colors
    val (containerColor, contentColor) = when (style) {
        AllRightBadgeStyle.Primary -> colors.tint to colors.main
        AllRightBadgeStyle.Lime -> colors.limeTint to colors.lime
        AllRightBadgeStyle.Orange -> colors.cream to colors.orange
        AllRightBadgeStyle.Coral -> colors.redTint to colors.coral
        AllRightBadgeStyle.Purple -> colors.purple300 to colors.purple700
        AllRightBadgeStyle.Neutral -> colors.tile to colors.text2
    }

    // 글자 줄 높이 16 + 위아래 3 = 22 (웹 BADGE_HEIGHT_PX)
    Text(
        text = text,
        modifier = modifier
            .background(containerColor, AllRightShapes.small)
            .padding(horizontal = 8.dp, vertical = 3.dp),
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
            AllRightBadge(text = "승인 대기", style = AllRightBadgeStyle.Orange)
            AllRightBadge(text = "입고 대기", style = AllRightBadgeStyle.Primary)
            AllRightBadge(text = "입고 완료", style = AllRightBadgeStyle.Lime)
            AllRightBadge(text = "취소", style = AllRightBadgeStyle.Coral)
            AllRightBadge(text = "조정", style = AllRightBadgeStyle.Purple)
            AllRightBadge(text = "비활성", style = AllRightBadgeStyle.Neutral)
        }
    }
}
