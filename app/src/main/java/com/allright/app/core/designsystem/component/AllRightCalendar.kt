package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightTheme
import java.time.LocalDate
import java.time.YearMonth

/**
 * 한 달 달력(피그마 13 Date picker). 달 머리글, 요일 줄, 6주 칸을 그린다.
 * [minDate]~[maxDate] 밖의 날은 회색이라 누를 수 없고, 달은 그 범위 안에서만 넘긴다.
 * [start]와 [end]는 고른 날이다. 하루만 고를 때는 둘을 같게 준다. 고른 날은 파란 원으로 그린다.
 * 기간이면 두 날 사이를 연한 파란 띠로 잇는다. 띠는 주가 바뀌는 곳과 달의 첫날·마지막 날에서 둥글게 끊는다.
 *
 * @param start 고른 첫날. 없으면 null
 * @param end 고른 마지막 날. 없으면 null
 * @param onDayClick 누른 날. 무엇을 고른 것으로 볼지는 부르는 쪽이 정한다.
 */
@Composable
fun AllRightCalendar(
    start: LocalDate?,
    end: LocalDate?,
    minDate: LocalDate,
    maxDate: LocalDate,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 고른 날이 든 달을 먼저 보여 준다. 아무것도 고르지 않았으면 마지막으로 고를 수 있는 달이다.
    var month by rememberSaveable { mutableStateOf(YearMonth.from(end ?: start ?: maxDate)) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            start = start,
            end = end,
            minDate = minDate,
            maxDate = maxDate,
            onDayClick = onDayClick,
        )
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

/** 일요일부터 시작하는 6주. 달마다 높이가 바뀌지 않게 늘 6줄을 그리고, 기간 띠가 붙어 보이지 않게 줄 사이를 띄운다. */
@Composable
private fun MonthGrid(
    month: YearMonth,
    start: LocalDate?,
    end: LocalDate?,
    minDate: LocalDate,
    maxDate: LocalDate,
    onDayClick: (LocalDate) -> Unit,
) {
    // DayOfWeek는 월요일이 1, 일요일이 7이라 7로 나눈 나머지가 일요일부터 센 칸 수다.
    val leadingBlanks = month.atDay(1).dayOfWeek.value % 7
    Column(verticalArrangement = Arrangement.spacedBy(WeekGap)) {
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
                            val part = rangePart(date, start, end)
                            if (part != RangePart.NONE) {
                                RangeBand(
                                    part = part,
                                    isRowStart = weekday == 0 || day == 1,
                                    isRowEnd = weekday == DAYS_IN_WEEK -1 || day == month.lengthOfMonth(),
                                )
                            }
                            DayCell(
                                date = date,
                                selected = date == start || date == end,
                                inRange = part == RangePart.MIDDLE,
                                enabled = date in minDate..maxDate,
                                onClick = { onDayClick(date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 기간 띠에서 그날이 맡는 자리. 하루만 골랐거나 기간 밖이면 [NONE]이다. */
private enum class RangePart { NONE, START, MIDDLE, END }

private fun rangePart(date: LocalDate, start: LocalDate?, end: LocalDate?): RangePart = when {
    start == null || end == null || start >= end -> RangePart.NONE
    date == start -> RangePart.START
    date == end -> RangePart.END
    date > start && date < end -> RangePart.MIDDLE
    else -> RangePart.NONE
}

@Composable
private fun BoxScope.RangeBand(part: RangePart, isRowStart: Boolean, isRowEnd: Boolean) {
    val startRadius = if (part != RangePart.START && isRowStart) BandRadius else 0.dp
    val endRadius = if (part != RangePart.END && isRowEnd) BandRadius else 0.dp
    Box(
        modifier = Modifier
            .align (
                when (part) {
                    RangePart.START -> Alignment.CenterEnd
                    RangePart.END -> Alignment.CenterStart
                    else -> Alignment.Center
                },
            )
            .fillMaxWidth(if (part == RangePart.MIDDLE) 1f else 0.5f)
            .height(BandHeight)
            .background(
                color = AllRightTheme.colors.tint,
                shape = RoundedCornerShape(
                    topStart = startRadius,
                    bottomStart = startRadius,
                    topEnd = endRadius,
                    bottomEnd = endRadius,
                ),
            ),
    )
}

/** @param inRange 기간 안(시작일과 종료일 사이)이면 true, 누를 수 있는 날이면 글자를 파랗게 쓴다. */
@Composable
private fun DayCell(date: LocalDate, selected: Boolean, inRange: Boolean, enabled: Boolean, onClick: () -> Unit) {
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
                !enabled -> colors.textDisabled
                inRange -> colors.main
                else -> colors.text1
            },
        )
    }
}

private val Weekdays = listOf("일", "월", "화", "수", "목", "금", "토")
private const val WEEKS = 6
private const val DAYS_IN_WEEK = 7

/** 주(줄) 사이 간격. 띠가 날짜 칸과 높이가 같아 이 값이 곧 줄 사이 띠 틈이다. */
private val WeekGap = 6.dp

private val BandHeight = 40.dp

/** 띠 끝을 반원으로 깎는다. */
private val BandRadius = BandHeight / 2

@Preview(showBackground = true)
@Composable
private fun AllRightCalendarPreview() {
    AllRightTheme {
        val picked = LocalDate.of(2026, 12, 22)
        AllRightCalendar(
            start = picked,
            end = picked,
            minDate = LocalDate.of(2026, 12, 15),
            maxDate = LocalDate.of(2027, 3, 15),
            onDayClick = {},
            modifier = Modifier.padding(20.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AllRightCalendarRangePreview() {
    AllRightTheme {
        AllRightCalendar(
            start = LocalDate.of(2026, 12, 2),
            end = LocalDate.of(2026, 12, 11),
            minDate = LocalDate.of(2025, 12, 16),
            maxDate = LocalDate.of(2026, 12, 15),
            onDayClick = {},
            modifier = Modifier.padding(20.dp),
        )
    }
}
