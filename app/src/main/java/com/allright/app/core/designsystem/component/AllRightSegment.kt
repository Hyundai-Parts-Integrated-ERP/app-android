package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 둘 이상 중 하나를 고르는 칸(피그마 Segment). 고른 칸은 흰 바탕에 파란 굵은 글자다.
 * 칸 너비는 똑같이 나눈다.
 */
@Composable
fun AllRightSegment(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.tile, AllRightShapes.medium)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(AllRightShapes.small)
                    .background(if (selected) colors.surface else Color.Transparent)
                    .selectable(
                        selected = selected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = if (selected) typography.bodyBold else typography.body,
                    color = if (selected) colors.main else colors.text3,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AllRightSegmentPreview() {
    AllRightTheme {
        AllRightSegment(
            options = listOf("일반", "긴급"),
            selectedIndex = 0,
            onSelect = {},
            modifier = Modifier.padding(20.dp),
        )
    }
}
