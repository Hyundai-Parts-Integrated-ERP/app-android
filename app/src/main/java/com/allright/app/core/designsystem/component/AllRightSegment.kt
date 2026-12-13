package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * 몇 개 중 하나를 고르는 칸(피그마 Segment). 회색 바탕 위에서 고른 칸만 흰 바탕에 파란 굵은 글자다.
 *
 * @param options 칸 글자. 왼쪽부터 놓는다.
 * @param selectedIndex 고른 칸의 순서
 */
@Composable
fun AllRightSegment(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AllRightTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.tile, AllRightShapes.medium)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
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
                    text = label,
                    style = if (selected) AllRightTheme.typography.bodyBold else AllRightTheme.typography.body,
                    color = if (selected) colors.main else colors.text3,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AllRightSegmentPreview() {
    var selected by remember { mutableIntStateOf(0) }
    AllRightTheme {
        AllRightSegment(
            options = listOf("일반", "긴급"),
            selectedIndex = selected,
            onSelect = { selected = it },
            modifier = Modifier.padding(20.dp),
        )
    }
}
