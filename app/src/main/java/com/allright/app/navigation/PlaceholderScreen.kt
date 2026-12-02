package com.allright.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.allright.app.core.designsystem.component.AllRightBackTopBar
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightTopBar
import com.allright.app.core.designsystem.theme.AllRightTheme

/** 빈 화면의 이동 버튼 하나. */
internal data class PlaceholderAction(val label: String, val onClick: () -> Unit)

/**
 * 화면을 만들기 전에 이동만 확인하는 임시 화면.
 * 각 화면을 구현하면 NavHost에서 실제 화면으로 바꾸고, 모두 바꾸면 이 파일을 지운다.
 */
@Composable
internal fun PlaceholderScreen(
    screenId: String,
    title: String,
    onBackClick: (() -> Unit)? = null,
    actions: List<PlaceholderAction> = emptyList(),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (onBackClick == null) {
            AllRightTopBar(title = title)
        } else {
            AllRightBackTopBar(title = title, onBackClick = onBackClick)
        }
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = screenId,
                style = AllRightTheme.typography.label,
                color = AllRightTheme.colors.text3,
            )
            actions.forEach { action ->
                AllRightButton(text = action.label, onClick = action.onClick)
            }
        }
    }
}
