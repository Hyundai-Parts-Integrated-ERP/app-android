package com.allright.app.feature.order

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightSearchField
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator

/**
 * 부품 추가 시트(피그마 14). 부품명·부품 코드로 찾고, 누르면 그 부품을 담는다.
 * 오른쪽 숫자는 내 지점 현재고이고, 0이면 빨간 글자다.
 * 검색 결과 수에 따라 시트가 오르내리지 않게 높이를 화면의 [SHEET_HEIGHT_FRACTION]로 고정하고, 결과 목록만 스크롤한다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PartSearchSheet(
    state: PartSheetState,
    onKeywordChange: (String) -> Unit,
    onSelect: (PartOption) -> Unit,
    onRetryClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AllRightTheme.colors.sheet,
        dragHandle = null,
    ) {
        Box(modifier = Modifier.fillMaxHeight(SHEET_HEIGHT_FRACTION)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 20.dp, top = 32.dp, end = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "추가할 부품을\n선택해 주세요",
                    modifier = Modifier.padding(end = 40.dp),
                    style = AllRightTheme.typography.title,
                    color = AllRightTheme.colors.text1,
                )
                AllRightSearchField(
                    value = state.keyword,
                    onValueChange = onKeywordChange,
                    placeholder = "부품명 · 부품 코드 검색",
                )
                val results = state.results
                // 남은 높이를 결과 자리로 쓴다. 키보드가 열리면 이 자리만 줄어든다.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when {
                        state.isError -> SheetMessage {
                            ListMessage(message = "부품을 불러오지 못했습니다", actionLabel = "다시 시도", onActionClick = onRetryClick)
                        }
                        results == null -> SheetMessage { LoadingIndicator() }
                        results.isEmpty() -> SheetMessage { ListMessage(message = "찾는 부품이 없습니다") }
                        else -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                            itemsIndexed(items = results, key = { _, option -> option.sku }) { index, option ->
                                if (index > 0) HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.border)
                                PartRow(option = option, onClick = { onSelect(option) })
                            }
                        }
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 20.dp, end = 8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "닫기",
                    tint = AllRightTheme.colors.text1,
                )
            }
        }
    }
}

/** 시트 높이: 화면 높이의 90% */
private const val SHEET_HEIGHT_FRACTION = 0.9f

/** 결과 자리 위쪽에 두는 안내(불러오는 중, 실패, 0건). */
@Composable
private fun SheetMessage(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 부품 한 줄. 내 지점 재고를 못 받았으면 수량 자리에 "-"를 쓴다. */
@Composable
private fun PartRow(option: PartOption, onClick: () -> Unit) {
    val colors = AllRightTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = option.name, style = AllRightTheme.typography.bodyBold, color = colors.text1)
            Text(text = option.sku, style = AllRightTheme.typography.label, color = colors.text3)
        }
        Text(
            text = option.currentQuantity?.let { "$it ${option.unit}" } ?: "-",
            style = AllRightTheme.typography.bodyBold,
            color = if (option.currentQuantity == 0) colors.red else colors.text3,
        )
    }
}
