package com.allright.app.feature.order

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightCalendar
import com.allright.app.core.designsystem.theme.AllRightTheme
import java.time.LocalDate

/**
 * 도착 희망일 시트. 달력은 공용 [AllRightCalendar]를 쓰고 [minDate]~[maxDate] 밖의 날은 누를 수 없다.
 * 날을 눌러도 바로 닫지 않고 "선택"을 눌러야 [onSelect]로 넘긴다.
 *
 * @param selectedDate 지금 정해진 희망일. 이 날이 든 달을 먼저 보여 준다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DesiredDateSheet(
    selectedDate: LocalDate,
    minDate: LocalDate,
    maxDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(selectedDate) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AllRightTheme.colors.sheet,
        dragHandle = null,
    ) {
        Box {
            // 가로 화면처럼 창이 낮으면 시트가 화면보다 커져 "선택"이 밀려나므로 스크롤한다.
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 32.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "도착 희망일을\n선택해 주세요",
                    modifier = Modifier.padding(end = 40.dp),
                    style = AllRightTheme.typography.title,
                    color = AllRightTheme.colors.text1,
                )
                AllRightCalendar(
                    start = picked,
                    end = picked,
                    minDate = minDate,
                    maxDate = maxDate,
                    onDayClick = { picked = it },
                )
                AllRightButton(text = "선택", onClick = { onSelect(picked) })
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
