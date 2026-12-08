package com.allright.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * 날짜 하나를 고르는 아래 시트(피그마 Date picker). [minDate]~[maxDate] 밖의 날은 흐리게 보이고 눌리지 않는다.
 * 고른 날은 "선택"을 눌러야 [onConfirm]으로 넘어간다.
 *
 * @param initialDate 처음 고른 날. null이면 아무것도 고르지 않은 채 [minDate]가 든 달을 보여 준다.
 * @param onClear 있으면 "선택 안 함" 버튼을 둔다. 고르지 않아도 되는 날짜에 쓴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllRightDatePickerSheet(
    title: String,
    initialDate: LocalDate?,
    minDate: LocalDate,
    maxDate: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onClear: (() -> Unit)? = null,
) {
    // 화면을 돌려도 보던 달과 고른 날이 남도록 문자열로 저장한다.
    var month by rememberSaveable { mutableStateOf(YearMonth.from(initialDate ?: minDate).toString()) }
    var selected by rememberSaveable { mutableStateOf(initialDate?.toString()) }
    val shownMonth = YearMonth.parse(month)
    val selectedDate = selected?.let(LocalDate::parse)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AllRightTheme.colors.sheet,
        dragHandle = null,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 32.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    modifier = Modifier.padding(end = 40.dp),
                    style = AllRightTheme.typography.title,
                    color = AllRightTheme.colors.text1,
                )
                MonthHeader(
                    month = shownMonth,
                    canGoPrevious = shownMonth > YearMonth.from(minDate),
                    canGoNext = shownMonth < YearMonth.from(maxDate),
                    onPrevious = { month = shownMonth.minusMonths(1).toString() },
                    onNext = { month = shownMonth.plusMonths(1).toString() },
                )
                MonthGrid(
                    month = shownMonth,
                    selected = selectedDate,
                    minDate = minDate,
                    maxDate = maxDate,
                    onSelect = { selected = it.toString() },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onClear != null) {
                        AllRightButton(
                            text = "선택 안 함",
                            onClick = onClear,
                            modifier = Modifier.weight(1f),
                            style = AllRightButtonStyle.Secondary,
                        )
                    }
                    AllRightButton(
                        text = "선택",
                        onClick = { selectedDate?.let(onConfirm) },
                        modifier = Modifier.weight(if (onClear != null) 2f else 1f),
                        enabled = selectedDate != null,
                    )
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
                    tint = AllRightTheme.colors.text1,
                )
            }
        }
    }
}

/** "2026년 5월"과 앞뒤 달 버튼. 고를 수 있는 날이 없는 달로는 가지 않는다. */
@Composable
private fun MonthHeader(
    month: YearMonth,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = AllRightTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious, enabled = canGoPrevious) {
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = "이전 달",
                modifier = Modifier.rotate(180f),
                tint = if (canGoPrevious) colors.text1 else colors.textDisabled,
            )
        }
        Text(
            text = "${month.year}년 ${month.monthValue}월",
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.section,
            color = colors.text1,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(
                painter = painterResource(R.drawable.ic_right),
                contentDescription = "다음 달",
                tint = if (canGoNext) colors.text1 else colors.textDisabled,
            )
        }
    }
}

/** 일요일부터 시작하는 달력. 고른 날은 파란 원이다. */
@Composable
private fun MonthGrid(
    month: YearMonth,
    selected: LocalDate?,
    minDate: LocalDate,
    maxDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    // 1일 앞의 빈칸 수. 일요일이면 0이다.
    val leadingBlanks = month.atDay(1).dayOfWeek.value % 7
    val cells = remember(month) {
        List(leadingBlanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    }

    Column {
        Row {
            WEEKDAY_LABELS.forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = typography.label,
                    color = colors.text3,
                    textAlign = TextAlign.Center,
                )
            }
        }
        cells.chunked(DayOfWeek.entries.size).forEach { week ->
            Row(modifier = Modifier.padding(top = 4.dp)) {
                week.forEach { date -> DayCell(date, selected, minDate, maxDate, onSelect) }
                repeat(DayOfWeek.entries.size - week.size) { Box(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    date: LocalDate?,
    selected: LocalDate?,
    minDate: LocalDate,
    maxDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val colors = AllRightTheme.colors
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        if (date == null) return@Box
        val enabled = date in minDate..maxDate
        val isSelected = date == selected
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isSelected) colors.main else Color.Transparent)
                .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(date) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${date.dayOfMonth}",
                style = if (isSelected) AllRightTheme.typography.bodyBold else AllRightTheme.typography.body,
                color = when {
                    isSelected -> colors.surface
                    enabled -> colors.text1
                    else -> colors.textDisabled
                },
            )
        }
    }
}

private val WEEKDAY_LABELS = listOf("일", "월", "화", "수", "목", "금", "토")
