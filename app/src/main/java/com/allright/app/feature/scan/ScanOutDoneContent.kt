package com.allright.app.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow

/** 등록 완료 단계(피그마 "22 출고 등록 완료"). */
@Composable
internal fun ScanOutDoneContent(
    uiState: ScanOutUiState,
    onNextScanClick: () -> Unit,
    onHomeClick: () -> Unit,
) {
    val result = uiState.result ?: return
    val unit = result.stock.unit

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check_circle),
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = AllRightTheme.colors.main,
            )
            Text(text = "출고를 등록했어요", style = AllRightTheme.typography.heading, color = AllRightTheme.colors.text1)
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardShadow()
                    .background(AllRightTheme.colors.surface, AllRightShapes.large)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = result.movement.itemName, style = AllRightTheme.typography.section, color = AllRightTheme.colors.text1)
                Text(text = result.movement.sku, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
                HorizontalDivider(thickness = 1.dp, color = AllRightTheme.colors.divider)
                InfoRow(label = "출고 수량", value = "${result.movement.quantity} $unit", valueColor = AllRightTheme.colors.main)
                InfoRow(label = "내 지점 현재고", value = "${result.stock.currentQuantity} $unit")
                InfoRow(label = "사용 사유", value = uiState.reason?.label.orEmpty())
            }
        }
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AllRightButton(text = "다음 부품 스캔", onClick = onNextScanClick)
            AllRightButton(text = "홈으로", onClick = onHomeClick, style = AllRightButtonStyle.Accent)
        }
    }
}
