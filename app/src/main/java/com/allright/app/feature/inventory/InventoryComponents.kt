package com.allright.app.feature.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightBadge
import com.allright.app.core.designsystem.component.AllRightBadgeStyle
import com.allright.app.core.designsystem.component.AllRightImageTile
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockStatus

// 재고 목록과 부품 상세 시트가 함께 쓰는 부품.

/** 상태 배지. 사용 중지 부품은 상태 대신 "비활성"을 보여 준다. */
@Composable
internal fun StockStatusBadge(status: StockStatus, itemActive: Boolean, modifier: Modifier = Modifier) {
    if (!itemActive) {
        AllRightBadge(text = "비활성", modifier = modifier, style = AllRightBadgeStyle.Neutral)
        return
    }
    when (status) {
        StockStatus.LOW -> AllRightBadge(text = "부족", modifier = modifier, style = AllRightBadgeStyle.Accent)
        StockStatus.OUT -> AllRightBadge(text = "없음", modifier = modifier, style = AllRightBadgeStyle.Danger)
        StockStatus.NORMAL, StockStatus.EXCESS ->
            AllRightBadge(text = "정상", modifier = modifier, style = AllRightBadgeStyle.Neutral)
    }
}

/** 현재고 숫자 색. 없음은 빨강, 부족은 파랑, 사용 중지 부품은 흐리게 쓴다. */
@Composable
internal fun quantityColor(status: StockStatus, itemActive: Boolean): Color = when {
    !itemActive -> AllRightTheme.colors.textDisabled
    status == StockStatus.OUT -> AllRightTheme.colors.red
    status == StockStatus.LOW -> AllRightTheme.colors.main
    else -> AllRightTheme.colors.text1
}

/** 재고 카드(피그마 StockCard). 누르면 부품 상세 시트를 연다. */
@Composable
internal fun StockCard(
    stock: Stock,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StockStatusBadge(status = stock.status, itemActive = stock.itemActive)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "안전재고 ${stock.safetyStock} ${stock.unit}",
                style = typography.label,
                color = colors.text3,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = stock.sku, style = typography.label, color = colors.text3)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stock.itemName,
                    modifier = Modifier
                        .weight(1f)
                        .alignByBaseline(),
                    style = typography.bodyBold,
                    color = if (stock.itemActive) colors.text1 else colors.textDisabled,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${stock.currentQuantity}",
                    modifier = Modifier.alignByBaseline(),
                    style = typography.title,
                    color = quantityColor(stock.status, stock.itemActive),
                )
                Text(
                    text = stock.unit,
                    modifier = Modifier.alignByBaseline(),
                    style = typography.labelMedium,
                    color = colors.text3,
                )
            }
        }
    }
}

/** 부품 상세의 최근 이동 한 줄(피그마 MovementRow). */
@Composable
internal fun MovementRow(movement: MovementItem, modifier: Modifier = Modifier) {
    val colors = AllRightTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AllRightImageTile(
            image = if (movement.isIncrease) R.drawable.ic_inbox else R.drawable.ic_wrench,
            background = colors.tint,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row {
                Text(
                    text = movement.typeLabel,
                    modifier = Modifier.weight(1f),
                    style = AllRightTheme.typography.bodyBold,
                    color = colors.text1,
                )
                Text(
                    text = movement.quantityText,
                    style = AllRightTheme.typography.bodyBold,
                    color = if (movement.isIncrease) colors.main else colors.text1,
                )
            }
            Text(text = movement.timeText, style = AllRightTheme.typography.label, color = colors.text3)
        }
    }
}

/**
 * 목록 대신 보여 주는 안내(0건, 불러오기 실패). [actionLabel]이 있으면 그 아래 글자 버튼을 둔다.
 */
@Composable
internal fun ListMessage(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = message, style = AllRightTheme.typography.body, color = AllRightTheme.colors.text3)
        if (actionLabel != null) {
            TextAction(label = actionLabel, onClick = onActionClick)
        }
    }
}

/** 파란 글자 버튼. "다시 시도", "필터 초기화"에 쓴다. */
@Composable
internal fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = label,
        modifier = modifier
            .clip(AllRightShapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = AllRightTheme.typography.labelMedium,
        color = AllRightTheme.colors.main,
    )
}

/** 가운데 도는 표시. */
@Composable
internal fun LoadingIndicator(modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier = modifier.size(24.dp),
        color = AllRightTheme.colors.main,
        strokeWidth = 2.dp,
    )
}
