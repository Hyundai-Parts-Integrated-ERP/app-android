package com.allright.app.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 발주 선택 단계. 스캔한 부품이 든 입고 대기 발주가 두 건 이상이면 도착한 발주를 고른다. */
@Composable
internal fun ScanInOrderSelectContent(
    uiState: ScanInUiState,
    onBack: () -> Unit,
    onOrderSelect: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AllRightBackTopBar(title = "발주 선택", onBackClick = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "이 부품이 든 입고 대기 발주가 ${uiState.orderOptions.size}건입니다",
                    style = AllRightTheme.typography.section,
                    color = AllRightTheme.colors.text1,
                )
                Text(
                    text = "도착한 상자의 발주 번호를 선택해 주세요",
                    style = AllRightTheme.typography.body,
                    color = AllRightTheme.colors.text3,
                )
            }
            uiState.orderOptions.forEach { order ->
                OrderOptionCard(
                    order = order,
                    enabled = !uiState.isLookingUp,
                    onClick = { onOrderSelect(order.soNo) },
                )
            }
        }
    }
}

/** 발주 한 건. 발주 번호와 요청일·부품 수를 보여 준다. */
@Composable
private fun OrderOptionCard(
    order: SalesOrderSummary,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(AllRightTheme.colors.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = order.soNo, style = AllRightTheme.typography.bodyBold, color = AllRightTheme.colors.text1)
            Text(
                text = "요청 ${order.requestedAt.format(DateFormatter)} · 부품 ${order.lineCount}종 · ${order.totalQuantity}개",
                style = AllRightTheme.typography.label,
                color = AllRightTheme.colors.text3,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_right),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = AllRightTheme.colors.text3,
        )
    }
}

private val DateFormatter = DateTimeFormatter.ofPattern("M/d")

@Preview(heightDp = 600)
@Composable
private fun ScanInOrderSelectContentPreview() {
    val requestedAt = OffsetDateTime.of(2026, 5, 22, 10, 0, 0, 0, ZoneOffset.ofHours(9))
    AllRightTheme {
        ScanInOrderSelectContent(
            uiState = ScanInUiState(
                step = ScanInStep.SelectOrder,
                orderOptions = listOf(
                    previewSummary("SO-2026-0002", requestedAt.minusDays(7), "브레이크 패드 (후륜)", totalQuantity = 25),
                    previewSummary("SO-2026-0003", requestedAt, "배터리 12V 60Ah", totalQuantity = 18),
                ),
            ),
            onBack = {},
            onOrderSelect = {},
        )
    }
}

private fun previewSummary(soNo: String, requestedAt: OffsetDateTime, itemName: String, totalQuantity: Int) =
    SalesOrderSummary(
        soNo = soNo,
        status = SalesOrderStatus.APPROVED,
        priority = SalesOrderPriority.NORMAL,
        requestedByName = "정민수",
        requestedAt = requestedAt,
        desiredDate = null,
        representativeItemName = itemName,
        lineCount = 2,
        totalQuantity = totalQuantity,
        statusChangedAt = requestedAt.plusDays(1),
    )
