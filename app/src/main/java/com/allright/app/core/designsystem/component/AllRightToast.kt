package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 완료를 알리는 토스트(피그마 Toast). `SnackbarHost`의 내용으로 쓴다.
 *
 * 피그마: 배경 text1, 모서리 12, 안쪽 여백 16, 아이콘 20 + 글자 15(흰색), 간격 8.
 */
@Composable
fun AllRightToast(
    message: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(AllRightTheme.colors.text1, MaterialTheme.shapes.medium)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = AllRightTheme.colors.surface,
        )
        Text(
            text = message,
            style = AllRightTheme.typography.body,
            color = AllRightTheme.colors.surface,
        )
    }
}

@Preview
@Composable
private fun AllRightToastPreview() {
    AllRightTheme {
        AllRightToast(message = "비밀번호를 변경했습니다", modifier = Modifier.padding(20.dp))
    }
}
