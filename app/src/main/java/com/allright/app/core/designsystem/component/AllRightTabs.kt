package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 글자 탭. 고른 탭은 파란 글자와 밑줄로 보인다. 탭이 많으면 가로로 밀어서 본다.
 *
 * @param labels 탭 글자. 건수를 붙일 때는 화면에서 "부족 2"처럼 만들어 넘긴다.
 */
@Composable
fun AllRightTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        labels.forEachIndexed { index, label ->
            Tab(label = label, selected = index == selectedIndex, onClick = { onSelect(index) })
        }
    }
}

/** 탭 하나. 밑줄은 글자 폭만큼 그린다. */
@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AllRightTheme.colors
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = AllRightTheme.typography.bodyBold,
            color = if (selected) colors.main else colors.text3,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .then(if (selected) Modifier.background(colors.main, AllRightShapes.small) else Modifier),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AllRightTabsPreview() {
    AllRightTheme {
        AllRightTabs(
            labels = listOf("전체 6", "부족 2", "없음 1", "정상 3"),
            selectedIndex = 0,
            onSelect = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        )
    }
}
