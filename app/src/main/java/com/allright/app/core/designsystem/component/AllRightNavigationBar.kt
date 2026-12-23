package com.allright.app.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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

/** 하단 탭 막대. 안에 [AllRightNavigationBarItem]을 넣는다. */
@Composable
fun AllRightNavigationBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(AllRightTheme.colors.surface)
            .navigationBarsPadding()
            .height(64.dp)
            .padding(horizontal = 4.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * 하단 탭 한 칸. 선택되면 채워진 아이콘과 주 색상으로 바뀐다.
 * 누를 때 네모난 칸 전체를 덮는 물결 표시는 쓰지 않는다(웹 하단 메뉴처럼 아이콘·글자 색만 바뀐다).
 */
@Composable
fun RowScope.AllRightNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    @DrawableRes selectedIcon: Int = icon,
) {
    val color = if (selected) AllRightTheme.colors.main else AllRightTheme.colors.text3

    Column(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(if (selected) selectedIcon else icon),
            contentDescription = null,
            tint = color,
        )
        Text(text = label, style = AllRightTheme.typography.caption, color = color)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun AllRightNavigationBarPreview() {
    AllRightTheme {
        AllRightNavigationBar {
            AllRightNavigationBarItem(
                selected = true,
                onClick = {},
                label = "홈",
                icon = R.drawable.ic_home,
                selectedIcon = R.drawable.ic_home_on,
            )
            AllRightNavigationBarItem(
                selected = false,
                onClick = {},
                label = "스캔",
                icon = R.drawable.ic_barcode,
            )
        }
    }
}
