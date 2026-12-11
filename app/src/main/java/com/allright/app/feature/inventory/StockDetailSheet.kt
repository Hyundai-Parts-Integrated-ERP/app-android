package com.allright.app.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBadge
import com.allright.app.core.designsystem.component.AllRightBadgeStyle
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.model.StockStatus
import com.allright.app.feature.scan.InfoRow

/**
 * 부품 상세 시트(피그마 "05 재고 · 부품 상세"). X, 아래로 끌기, 바깥 누르기로 닫는다.
 * 내용이 화면보다 길면(가로 화면, 큰 글꼴) 시트 안에서 스크롤한다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StockDetailSheet(
    state: StockDetailState,
    onDismiss: () -> Unit,
    onRetryClick: () -> Unit,
    onWorkLogClick: (sku: String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AllRightTheme.colors.sheet,
        dragHandle = null,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 32.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.padding(end = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(text = state.itemName, style = AllRightTheme.typography.title, color = AllRightTheme.colors.text1)
                    Text(
                        text = (state as? StockDetailState.Success)?.detail?.description ?: state.sku,
                        style = AllRightTheme.typography.label,
                        color = AllRightTheme.colors.text3,
                    )
                }
                when (state) {
                    is StockDetailState.Loading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SHEET_MESSAGE_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }
                    is StockDetailState.Error -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SHEET_MESSAGE_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
                        ListMessage(
                            message = "부품 정보를 불러오지 못했습니다",
                            actionLabel = "다시 시도",
                            onActionClick = onRetryClick,
                        )
                    }
                    is StockDetailState.Success -> DetailBody(
                        detail = state.detail,
                        onWorkLogClick = { onWorkLogClick(state.detail.sku) },
                    )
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

private val SHEET_MESSAGE_HEIGHT = 160.dp

/** 현재고·창고·안전재고와 최근 이동. 사용 중지 부품은 재고 대신 안내만 둔다. */
@Composable
private fun DetailBody(detail: StockDetail, onWorkLogClick: () -> Unit) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    val warehouse = detail.warehouse

    if (detail.itemActive) {
        val status = warehouse?.status ?: StockStatus.OUT
        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "현재고", style = typography.section, color = colors.text1)
            StockStatusBadge(status = status, itemActive = true)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${warehouse?.currentQuantity ?: 0} ${detail.unit}",
                style = typography.heading,
                color = quantityColor(status, itemActive = true),
            )
        }
        InfoRow(label = "창고", value = warehouse?.warehouseName ?: "-")
        InfoRow(label = "안전재고", value = warehouse?.let { "${it.safetyStock} ${detail.unit}" } ?: "-")
    } else {
        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AllRightBadge(text = "비활성", style = AllRightBadgeStyle.Neutral)
            Text(text = "사용이 중지된 부품입니다", style = typography.body, color = colors.text3)
        }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.divider)
    Text(text = "최근 이동 ${detail.movements.size}건", style = typography.section, color = colors.text1)
    if (detail.movements.isEmpty()) {
        Text(text = "최근 이동이 없습니다", style = typography.body, color = colors.text3)
    } else {
        detail.movements.forEach { movement ->
            MovementRow(movement = movement)
        }
    }
    AllRightButton(
        text = "내 작업 이력에서 보기",
        onClick = onWorkLogClick,
        style = AllRightButtonStyle.Accent,
    )
}
