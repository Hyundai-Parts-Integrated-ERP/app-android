package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 안내 상자의 색. 어떤 상황에 어떤 색을 쓸지는 화면이 정한다. */
enum class AllRightNoticeStyle {
    /** 노란 바탕, 갈색 제목 (확인이 필요한 안내) */
    Warning,

    /** 빨간 바탕, 빨간 제목 (반려 등) */
    Danger,

    /** 회색 바탕, 검정 제목 (취소 등) */
    Neutral,
}

/** 굵은 제목과 설명으로 된 안내 상자(피그마 Notice). */
@Composable
fun AllRightNotice(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    style: AllRightNoticeStyle = AllRightNoticeStyle.Warning,
) {
    val colors = AllRightTheme.colors
    val (containerColor, titleColor) = when (style) {
        AllRightNoticeStyle.Warning -> colors.amberTint to colors.amber
        AllRightNoticeStyle.Danger -> colors.dangerTint to colors.red
        AllRightNoticeStyle.Neutral -> colors.tile to colors.text1
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor, AllRightShapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, style = AllRightTheme.typography.bodyBold, color = titleColor)
        if (message != null) {
            Text(text = message, style = AllRightTheme.typography.label, color = colors.text2)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AllRightNoticePreview() {
    AllRightTheme {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AllRightNotice(title = "이미 요청했거나 들어올 부품이 있습니다", message = "중복 발주가 아닌지 확인해 주세요.")
            AllRightNotice(
                title = "반려된 발주입니다 · 재고 부족",
                message = "서울 창고 재고가 부족합니다.",
                style = AllRightNoticeStyle.Danger,
            )
            AllRightNotice(title = "취소된 발주입니다", style = AllRightNoticeStyle.Neutral)
        }
    }
}
