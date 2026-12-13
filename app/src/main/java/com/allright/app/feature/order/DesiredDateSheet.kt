package com.allright.app.feature.order

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.theme.AllRightTheme
import java.time.LocalDate
import java.time.YearMonth

/**
 * 도착 희망일 달력(피그마 13 Date picker). [minDate]~[maxDate] 밖의 날은 회색이라 누를 수 없다.
 * 날을 눌러도 바로 닫지 않고 "선택"을 눌러야 [onSelect]로 넘긴다. 달은 고를 수 있는 범위 안에서만 넘긴다.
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
    var month by rememberSaveable { mutableStateOf(YearMonth.from(selectedDate)) }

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
                MonthHeader(
                    month = month,
                    canPrevious = month > YearMonth.from(minDate),
                    canNext = month < YearMonth.from(maxDate),
                    onPrevious = { month = month.minusMonths(1) },
                    onNext = { month = month.plusMonths(1) },
                )
                WeekdayHeader()
                MonthGrid(
                    month = month,
                    picked = picked,
                    minDate = minDate,
                    maxDate = maxDate,
                    onPick = { picked = it },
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

/** "‹ 2026년 12월 ›". 넘길 수 없는 쪽 화살표는 회색이다. 왼쪽 화살표는 오른쪽 아이콘을 뒤집어 쓴다. */
@Composable
private fun MonthHeader(
    month: YearMonth,
    canPrevious: Boolean,
    canNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = AllRightTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious, enabled = canPrevious) {
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = "이전 달",
                modifier = Modifier.rotate(180f),
                tint = if (canPrevious) colors.text1 else colors.textDisabled,
            )
        }
        Text(
            text = "${month.year}년 ${month.monthValue}월",
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.section,
            color = colors.text1,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = onNext, enabled = canNext) {
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = "다음 달",
                tint = if (canNext) colors.text1 else colors.textDisabled,
            )
        }
    }
}

@Composable
private fun WeekdayHeader() {
    Row {
        Weekdays.forEach { day ->
            Text(
                text = day,
                modifier = Modifier.weight(1f),
                style = AllRightTheme.typography.label,
                color = AllRightTheme.colors.text3,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 일요일부터 시작하는 6주. 달마다 높이가 바뀌지 않게 늘 6줄을 그린다. */
@Composable
private fun MonthGrid(
    month: YearMonth,
    picked: LocalDate,
    minDate: LocalDate,
    maxDate: LocalDate,
    onPick: (LocalDate) -> Unit,
) {
    // DayOfWeek는 월요일이 1, 일요일이 7이라 7로 나눈 나머지가 일요일부터 센 칸 수다.
    val leadingBlanks = month.atDay(1).dayOfWeek.value % 7
    Column {
        repeat(WEEKS) { week ->
            Row {
                repeat(DAYS_IN_WEEK) { weekday ->
                    val day = week * DAYS_IN_WEEK + weekday - leadingBlanks + 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day in 1..month.lengthOfMonth()) {
                            val date = month.atDay(day)
                            DayCell(
                                date = date,
                                selected = date == picked,
                                enabled = date in minDate..maxDate,
                                onClick = { onPick(date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = AllRightTheme.colors
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (selected) colors.main else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "${date.monthValue}월 ${date.dayOfMonth}일"
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = if (selected) AllRightTheme.typography.bodyBold else AllRightTheme.typography.body,
            color = when {
                selected -> colors.surface
                enabled -> colors.text1
                else -> colors.textDisabled
            },
        )
    }
}

private val Weekdays = listOf("일", "월", "화", "수", "목", "금", "토")
private const val WEEKS = 6
private const val DAYS_IN_WEEK = 7
