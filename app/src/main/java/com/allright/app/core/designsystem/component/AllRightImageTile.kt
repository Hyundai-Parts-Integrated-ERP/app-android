package com.allright.app.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes

/**
 * 둥근 사각형 안의 여러 색 그림. 피그마의 EmojiTile이다. 그림 색을 그대로 쓰려고 [Image]로 그린다.
 *
 * @param colorFilter 그림 색을 바꿀 때만 준다. 예: 읽은 알림은 회색으로 그린다.
 */
@Composable
fun AllRightImageTile(
    @DrawableRes image: Int,
    background: Color,
    modifier: Modifier = Modifier,
    colorFilter: ColorFilter? = null,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .background(background, AllRightShapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            colorFilter = colorFilter,
        )
    }
}
