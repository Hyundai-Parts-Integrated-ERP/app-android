package com.allright.app.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 글자 탭. 고른 탭은 파란 글자와 밑줄로 보인다. 탭이 많으면 가로로 밀어서 본다.
 * - 누를 때 네모난 칸 전체를 덮는 물결 표시는 쓰지 않고 글자 색만 바뀐다.
 * - 밑줄은 하나만 그리고, 다른 탭을 고르면 그 탭의 위치·폭으로 미끄러져 옮겨 간다.
 * - 고른 탭이 화면 밖에 있으면 보이도록 스크롤한다.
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
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    // 탭마다 왼쪽 위치와 폭(px). 그려진 뒤에 알 수 있어 그때 채운다.
    val tabBounds = remember(labels.size) { mutableStateMapOf<Int, Pair<Int, Int>>() }
    val selected = tabBounds[selectedIndex]
    val indicatorOffset by animateDpAsState(
        targetValue = with(density) { (selected?.first ?: 0).toDp() },
        animationSpec = tween(INDICATOR_MOVE_MILLIS),
        label = "tabIndicatorOffset",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = with(density) { (selected?.second ?: 0).toDp() },
        animationSpec = tween(INDICATOR_MOVE_MILLIS),
        label = "tabIndicatorWidth",
    )

    LaunchedEffect(selectedIndex, selected, scrollState.viewportSize) {
        val (left, width) = selected ?: return@LaunchedEffect
        val viewport = scrollState.viewportSize
        when {
            left < scrollState.value -> scrollState.animateScrollTo(left)
            left + width > scrollState.value + viewport -> scrollState.animateScrollTo(left + width - viewport)
        }
    }

    Box(modifier = modifier.horizontalScroll(scrollState)) {
        Row(
            modifier = Modifier
                .selectableGroup()
                .padding(bottom = INDICATOR_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            labels.forEachIndexed { index, label ->
                Tab(
                    label = label,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    modifier = Modifier.onPlaced { tabBounds[index] = it.positionInParent().x.toInt() to it.size.width },
                )
            }
        }
        if (selected != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    // 그리기 단계에서만 옮겨, 밑줄이 움직이는 동안 탭 줄을 다시 배치하지 않는다.
                    .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(indicatorWidth)
                    .height(INDICATOR_HEIGHT)
                    .background(AllRightTheme.colors.main, AllRightShapes.small),
            )
        }
    }
}

/** 탭 하나. 글자 아래 4dp를 띄우고, 밑줄은 [AllRightTabs]가 그 자리에 하나만 그린다. */
@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = label,
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(top = 4.dp, bottom = 8.dp),
        style = AllRightTheme.typography.bodyBold,
        color = if (selected) AllRightTheme.colors.main else AllRightTheme.colors.text3,
        maxLines = 1,
    )
}

/** 밑줄 두께 */
private val INDICATOR_HEIGHT = 2.dp

/** 밑줄이 옮겨 가는 시간 */
private const val INDICATOR_MOVE_MILLIS = 250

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
