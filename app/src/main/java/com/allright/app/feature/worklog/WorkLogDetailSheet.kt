package com.allright.app.feature.worklog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightImageTile
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.feature.scan.InfoRow

/**
 * 작업 상세 시트(피그마 "작업 상세 시트"). 구분·수량·일시와 부품·창고·출처·사유·메모를 보여 준다.
 * 서버가 작업번호를 이력에 남기지 않아 피그마의 "작업번호" 대신 사유와 메모만 쓴다.
 * X, 아래로 끌기, 바깥 누르기로 닫는다.
 *
 * @param onStockClick "이 부품 재고 보기". 재고 부품 상세 시트를 연다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkLogDetailSheet(
    detail: WorkLogDetail,
    onDismiss: () -> Unit,
    onStockClick: () -> Unit,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.sheet,
        dragHandle = null,
    ) {
        Box {
            // 가로 화면처럼 창이 낮으면 시트가 화면보다 커지므로 스크롤한다.
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 32.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(end = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AllRightImageTile(
                        image = if (detail.isIncrease) R.drawable.ic_inbox else R.drawable.ic_wrench,
                        background = colors.tint,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = detail.title, style = typography.labelMedium, color = colors.text3)
                        Text(
                            text = detail.quantityText,
                            style = typography.heading,
                            color = if (detail.isIncrease) colors.main else colors.text1,
                        )
                        Text(text = detail.timeText, style = typography.label, color = colors.text3)
                    }
                }
                Column(
                    modifier = Modifier
                        .background(colors.surface, AllRightShapes.large)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    InfoRow(label = "부품", value = "${detail.itemName}\n${detail.sku}")
                    InfoRow(label = "창고", value = detail.warehouseName)
                    detail.sourceNo?.let { InfoRow(label = detail.sourceLabel, value = it) }
                    detail.reasonText?.let { InfoRow(label = "사유", value = it) }
                    detail.memo?.let { InfoRow(label = "메모", value = it) }
                }
                AllRightButton(
                    text = "이 부품 재고 보기",
                    onClick = onStockClick,
                    style = AllRightButtonStyle.Accent,
                )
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
                    tint = colors.text1,
                )
            }
        }
    }
}
