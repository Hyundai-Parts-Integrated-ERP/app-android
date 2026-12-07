package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 제목, 설명, 버튼으로 된 다이얼로그.
 *
 * @param dismissText 있으면 왼쪽에 닫기 버튼을 둔다. 누르면 [onDismissRequest]를 부른다.
 * @param content 설명 아래에 넣을 내용(예: 정보 상자)
 */
@Composable
fun AllRightDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    dismissText: String? = null,
    confirmStyle: AllRightButtonStyle = AllRightButtonStyle.Primary,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(SCRIM_ALPHA) }

        Column(
            modifier = modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .background(AllRightTheme.colors.surface, MaterialTheme.shapes.large)
                // 내용이 화면보다 길면(가로 화면, 큰 글꼴) 버튼까지 스크롤할 수 있게 한다.
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = title,
                    style = AllRightTheme.typography.section,
                    color = AllRightTheme.colors.text1,
                )
                if (message != null) {
                    Text(
                        text = message,
                        style = AllRightTheme.typography.label,
                        color = AllRightTheme.colors.text2,
                    )
                }
            }
            content?.invoke(this)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dismissText != null) {
                    AllRightButton(
                        text = dismissText,
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f),
                        style = AllRightButtonStyle.Secondary,
                    )
                }
                AllRightButton(
                    text = confirmText,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    style = confirmStyle,
                )
            }
        }
    }
}

/** 피그마 Scrim: 검정 31% */
private const val SCRIM_ALPHA = 0.31f

@Preview
@Composable
private fun AllRightDialogPreview() {
    AllRightTheme {
        AllRightDialog(
            title = "발주를 요청하시겠습니까?",
            message = "본사가 승인하면 서울 창고에서 보냅니다.",
            confirmText = "요청",
            onConfirm = {},
            onDismissRequest = {},
            dismissText = "닫기",
        )
    }
}
