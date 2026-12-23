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
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * 내 작업 이력 기간 시트. 공용 [AllRightCalendar] 하나에서 시작일과 종료일을 차례로 고른다([pickPeriod]).
 * 지금 기간을 먼저 띄워 두고, 오늘 뒤와 시작일부터 [MAX_PERIOD_DAYS]일을 넘는 날은 고를 수 없다.
 * 날을 눌러도 바로 닫지 않고, 종료일까지 고른 뒤 "선택"을 눌러야 [onSelect]로 넘긴다.
 *
 * @param from 지금 조회 시작일
 * @param to 지금 조회 끝 날
 * @param today 고를 수 있는 마지막 날
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkLogPeriodSheet(
    from: LocalDate,
    to: LocalDate,
    today: LocalDate,
    onSelect: (from: LocalDate, to: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var start by rememberSaveable { mutableStateOf<LocalDate?>(from) }
    var end by rememberSaveable { mutableStateOf<LocalDate?>(to) }
    val pickedStart = start
    val pickedEnd = end
    val isPickingEnd = pickedStart != null && pickedEnd == null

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
                    text = "조회 기간을\n선택해 주세요",
                    modifier = Modifier.padding(end = 40.dp),
                    style = AllRightTheme.typography.title,
                    color = AllRightTheme.colors.text1,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeriodBox(
                        label = "시작일",
                        date = pickedStart,
                        isWaiting = false,
                        modifier = Modifier.weight(1f),
                    )
                    PeriodBox(
                        label = "종료일",
                        date = pickedEnd,
                        isWaiting = isPickingEnd,
                        modifier = Modifier.weight(1f),
                    )
                }
                AllRightCalendar(
                    start = pickedStart,
                    end = pickedEnd,
                    minDate = today.minusYears(EARLIEST_YEARS),
                    // 종료일을 고르는 동안에는 시작일부터 365일까지만 누를 수 있다.
                    maxDate = if (pickedStart != null && isPickingEnd) {
                        minOf(today, pickedStart.plusDays(MAX_PERIOD_DAYS - 1))
                    } else {
                        today
                    },
                    onDayClick = { date ->
                        val (newStart, newEnd) = pickPeriod(start, end, date)
                        start = newStart
                        end = newEnd
                    },
                )
                Text(
                    text = if (pickedStart != null && pickedEnd != null) {
                        "${ChronoUnit.DAYS.between(pickedStart, pickedEnd) + 1}일 · 최대 ${MAX_PERIOD_DAYS}일까지 고를 수 있습니다"
                    } else {
                        "종료일을 선택해 주세요"
                    },
                    style = AllRightTheme.typography.label,
                    color = AllRightTheme.colors.text3,
                )
                AllRightButton(
                    text = "선택",
                    onClick = { if (pickedStart != null && pickedEnd != null) onSelect(pickedStart, pickedEnd) },
                    enabled = pickedStart != null && pickedEnd != null,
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
                    tint = AllRightTheme.colors.text1,
                )
            }
        }
    }
}

/**
 * "시작일 / 2026-12-01" 칸(웹 DatePicker의 채움형). 회색 면에 테두리가 없고,
 * 날짜를 고르고 있는 칸([isWaiting])은 한 단계 진한 면이다.
 */
@Composable
private fun PeriodBox(
    label: String,
    date: LocalDate?,
    isWaiting: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = AllRightTheme.colors
    Column(
        modifier = modifier
            .background(if (isWaiting) colors.secondary else colors.tile, AllRightShapes.small)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = AllRightTheme.typography.caption, color = colors.text3)
        Text(
            text = date?.format(DayFormatter) ?: "-",
            style = AllRightTheme.typography.bodyMedium,
            color = colors.text1,
        )
    }
}

/** 웹과 같은 날짜 표기(예: 2026-12-01, 요일 없이) */
private val DayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/** 달력을 몇 년 전까지 넘길 수 있는지. 그 전 이력은 지점 업무에서 볼 일이 드물다. */
private const val EARLIEST_YEARS = 2L
