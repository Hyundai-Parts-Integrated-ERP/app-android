package com.allright.app.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

private val TopBarHeight = 56.dp

/** 하단 탭 화면의 상단바. 오른쪽에 버튼(알림 등)을 넣을 수 있다. */
@Composable
fun AllRightTopBar(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(TopBarHeight)
            .padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.title,
            color = AllRightTheme.colors.text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** 뒤로 가기 버튼이 있고 제목이 가운데인 상단바. 오른쪽에 글자 버튼(모두 읽음 등)을 넣을 수 있다. */
@Composable
fun AllRightBackTopBar(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(TopBarHeight),
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = "뒤로",
                tint = AllRightTheme.colors.text1,
            )
        }
        Text(
            text = title,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp),
            style = AllRightTheme.typography.section,
            color = AllRightTheme.colors.text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/**
 * 상단바 오른쪽 글자 버튼. 누를 수 없으면 회색으로 그린다.
 *
 * @param enabled false면 눌러도 아무 일도 없다. 예: 안 읽은 알림이 없을 때 "모두 읽음"
 */
@Composable
fun AllRightTopBarTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Text(
        text = text,
        modifier = modifier
            .clip(AllRightShapes.small)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        style = AllRightTheme.typography.labelMedium,
        color = if (enabled) AllRightTheme.colors.main else AllRightTheme.colors.textDisabled,
    )
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F8FD)
@Composable
private fun AllRightTopBarPreview() {
    AllRightTheme {
        Column {
            AllRightTopBar(title = "재고")
            AllRightBackTopBar(title = "출고 확인", onBackClick = {})
            AllRightBackTopBar(title = "알림", onBackClick = {}) {
                AllRightTopBarTextAction(text = "모두 읽음", onClick = {})
            }
        }
    }
}
