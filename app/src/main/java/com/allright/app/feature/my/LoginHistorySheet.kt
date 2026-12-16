package com.allright.app.feature.my

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.feature.inventory.ListMessage
import com.allright.app.feature.inventory.LoadingIndicator

/**
 * 최근 로그인 기록 시트. 서버가 주는 최근 5건을 최신순으로 보여 준다.
 * 맨 위 기록은 대개 지금 이 로그인이다. X, 아래로 끌기, 바깥 누르기로 닫는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoginHistorySheet(
    state: LoginHistoryState,
    onDismiss: () -> Unit,
    onRetryClick: () -> Unit,
) {
    val colors = AllRightTheme.colors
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
                Column(
                    modifier = Modifier.padding(end = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(text = "최근 로그인 기록", style = AllRightTheme.typography.title, color = colors.text1)
                    Text(text = "최근 5건", style = AllRightTheme.typography.label, color = colors.text3)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface, AllRightShapes.large)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    when (state) {
                        LoginHistoryState.Loading -> MessageBox { LoadingIndicator() }
                        LoginHistoryState.Error -> MessageBox {
                            ListMessage(
                                message = "로그인 기록을 불러오지 못했습니다",
                                actionLabel = "다시 시도",
                                onActionClick = onRetryClick,
                            )
                        }
                        is LoginHistoryState.Success ->
                            if (state.items.isEmpty()) {
                                MessageBox { ListMessage(message = "로그인 기록이 없습니다") }
                            } else {
                                state.items.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                                    }
                                    LoginHistoryRow(item = item)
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
                    tint = colors.text1,
                )
            }
        }
    }
}

@Composable
private fun MessageBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** "모바일 앱 [앱]" / "오늘 09:14 · 서울 강남지점" */
@Composable
private fun LoginHistoryRow(item: LoginHistoryItem) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = item.device, style = typography.bodyBold, color = colors.text1)
            Text(
                text = item.clientLabel,
                modifier = Modifier
                    .background(colors.secondary, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                style = typography.badge,
                color = colors.text2,
            )
        }
        Text(text = item.caption, style = typography.label, color = colors.text3)
    }
}
