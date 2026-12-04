package com.allright.app.feature.scan

import android.app.Activity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.allright.app.R
import com.allright.app.core.designsystem.component.requiredLabel
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme

// 스캔 화면들이 함께 쓰는 작은 부품. 입고 스캔도 같이 쓴다.

/** 왼쪽 이름, 오른쪽 값으로 된 한 줄. */
@Composable
internal fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = AllRightTheme.colors.text1,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = AllRightTheme.typography.body, color = AllRightTheme.colors.text3)
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.bodyBold,
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}

/** 부품 이름과 코드·분류. 출고 확인 화면 맨 위. */
@Composable
internal fun ItemHeader(
    name: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = name, style = AllRightTheme.typography.heading, color = AllRightTheme.colors.text1)
        Text(text = description, style = AllRightTheme.typography.body, color = AllRightTheme.colors.text3)
    }
}

/** 스캔 -> 정보 확인 -> 등록 완료 진행 표시. [current]는 지금 단계의 순서(0부터). */
@Composable
internal fun ProgressSteps(current: Int, modifier: Modifier = Modifier) {
    val steps = listOf(
        "스캔" to R.drawable.ic_barcode,
        "정보 확인" to R.drawable.ic_edit,
        "등록 완료" to R.drawable.ic_check,
    )
    val lineColor = AllRightTheme.colors.divider
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .drawBehind {
                // 동그라미 사이 선. 동그라미 중심에서 20dp 떨어진 곳부터 그린다.
                val stepWidth = size.width / steps.size
                val y = 16.dp.toPx()
                val gap = 20.dp.toPx()
                for (i in 0 until steps.lastIndex) {
                    drawLine(
                        color = lineColor,
                        start = Offset(stepWidth * (i + 0.5f) + gap, y),
                        end = Offset(stepWidth * (i + 1.5f) - gap, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
    ) {
        steps.forEachIndexed { index, (label, icon) ->
            val (background, iconColor, textColor) = when {
                index < current -> Triple(AllRightTheme.colors.tint, AllRightTheme.colors.main, AllRightTheme.colors.text3)
                index == current -> Triple(AllRightTheme.colors.main, AllRightTheme.colors.surface, AllRightTheme.colors.main)
                else -> Triple(AllRightTheme.colors.tile, AllRightTheme.colors.text3, AllRightTheme.colors.text3)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = iconColor,
                    )
                }
                Text(text = label, style = AllRightTheme.typography.labelMedium, color = textColor)
            }
        }
    }
}

/** 수량 스테퍼. 1씩 늘리고 줄인다. */
@Composable
internal fun QuantityStepper(
    quantity: Int,
    caption: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(AllRightTheme.colors.tile, AllRightShapes.medium)
            .padding(start = 16.dp, top = 4.dp, end = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = requiredLabel("수량"), style = AllRightTheme.typography.bodyBold, color = AllRightTheme.colors.text1)
            Text(text = caption, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
        }
        StepButton(icon = R.drawable.ic_remove, description = "수량 줄이기", enabled = canDecrease, onClick = onDecrease)
        Text(
            text = "$quantity",
            modifier = Modifier.width(40.dp),
            style = AllRightTheme.typography.bodyBold,
            color = AllRightTheme.colors.text1,
            textAlign = TextAlign.Center,
        )
        StepButton(icon = R.drawable.ic_add, description = "수량 늘리기", enabled = canIncrease, onClick = onIncrease)
    }
}

@Composable
private fun StepButton(
    @DrawableRes icon: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(AllRightShapes.small)
            .background(AllRightTheme.colors.surface)
            .clickable(enabled = enabled, onClickLabel = description, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = if (enabled) AllRightTheme.colors.text1 else AllRightTheme.colors.textDisabled,
        )
    }
}

/** 어두운 화면에서 상태 표시줄 아이콘을 밝게 바꾸고, 화면을 떠나면 되돌린다. */
@Composable
internal fun LightStatusBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (controller != null && wasLight != null) controller.isAppearanceLightStatusBars = wasLight
        }
    }
}

/** 카메라 화면 자리의 네모 칸과 네 모서리 표시. */
@Composable
internal fun ScanFrame(modifier: Modifier = Modifier) {
    val cornerColor = AllRightTheme.colors.surface
    Box(
        modifier = modifier
            .size(width = 264.dp, height = 230.dp)
            .drawBehind {
                val length = 28.dp.toPx()
                val stroke = 3.dp.toPx()
                val w = size.width
                val h = size.height
                // 왼쪽 위, 오른쪽 위, 왼쪽 아래, 오른쪽 아래 순서
                listOf(
                    Offset(0f, 0f) to Pair(1f, 1f),
                    Offset(w, 0f) to Pair(-1f, 1f),
                    Offset(0f, h) to Pair(1f, -1f),
                    Offset(w, h) to Pair(-1f, -1f),
                ).forEach { (corner, direction) ->
                    drawLine(cornerColor, corner, corner + Offset(length * direction.first, 0f), stroke)
                    drawLine(cornerColor, corner, corner + Offset(0f, length * direction.second), stroke)
                }
            }
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(214.dp)
                .background(AllRightTheme.colors.textDisabled.copy(alpha = 0.35f), AllRightShapes.small),
        )
    }
}
