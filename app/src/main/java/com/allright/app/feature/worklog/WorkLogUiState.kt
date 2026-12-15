package com.allright.app.feature.worklog

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.MovementSource
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.ui.label
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * M-WORKLOG 화면 상태.
 *
 * @property keyword 검색 칸 글자(부품 코드). 조회는 입력을 멈추고 잠시 뒤에 한다.
 * @property today 화면을 연 날. 기간 버튼의 끝 날이고, 기간 시트에서 이 날 뒤는 고를 수 없다.
 * @property from 조회 시작일(포함). [period]를 고르면 오늘 기준으로 정하고, 직접 고르면 시트에서 정한다.
 * @property to 조회 끝 날(포함)
 * @property isPeriodSheetOpen 기간 시트가 열려 있으면 true
 * @property isRefreshing 당겨서 새로고침 중이면 true. 목록은 그대로 두고 위쪽 표시만 돈다.
 */
data class WorkLogUiState(
    val keyword: String = "",
    val type: WorkLogType = WorkLogType.ALL,
    val period: WorkLogPeriod = WorkLogPeriod.MONTH,
    val today: LocalDate,
    val from: LocalDate,
    val to: LocalDate,
    val isPeriodSheetOpen: Boolean = false,
    val list: WorkLogListState = WorkLogListState.Loading,
    val isRefreshing: Boolean = false,
) {
    /** 목록 위 줄. 예: "2026-11-16 ~ 2026-12-15 · 총 4건". 건수를 모르면 기간만 쓴다. */
    val summaryText: String
        get() {
            val period = "$from ~ $to"
            val list = list as? WorkLogListState.Success ?: return period
            return "$period · 총 ${list.totalCount}건"
        }

    /** 검색어, 구분, 기간 중 하나라도 처음과 다르면 true. 0건일 때 "필터 초기화"를 보여 준다. */
    val isFiltered: Boolean
        get() = keyword.isNotBlank() || type != WorkLogType.ALL || period != WorkLogPeriod.MONTH
}

/** 구분 탭. 조정은 본사 업무라 탭이 없고, 전체도 입고·출고만 부른다. */
enum class WorkLogType(val label: String, val types: Set<StockMovementType>) {
    ALL("전체", setOf(StockMovementType.INBOUND, StockMovementType.OUTBOUND)),
    INBOUND("입고", setOf(StockMovementType.INBOUND)),
    OUTBOUND("출고", setOf(StockMovementType.OUTBOUND)),
}

/**
 * 기간 버튼. [days]는 오늘을 포함한 날 수다. 기본은 최근 30일이다.
 * [CUSTOM]은 기간 시트에서 시작일과 종료일을 고른 것이라 [days]가 없다.
 */
enum class WorkLogPeriod(val label: String, val days: Long?) {
    TODAY("오늘", 1),
    WEEK("7일", 7),
    MONTH("30일", 30),
    CUSTOM("직접", null),
}

/** 한 번에 볼 수 있는 가장 긴 기간(양 끝 날 포함). 서버도 넘으면 PERIOD_TOO_LONG으로 막는다. */
internal const val MAX_PERIOD_DAYS = 365L

/**
 * 기간 시트에서 [date]를 눌렀을 때의 새 (시작일, 종료일).
 * 시작일만 있으면 종료일을 채우고, 시작일보다 앞선 날이면 그날을 새 시작일로 한다.
 * 아직 아무것도 없거나 둘 다 골랐으면 그날부터 다시 고른다. 같은 날을 두 번 누르면 하루다.
 */
internal fun pickPeriod(start: LocalDate?, end: LocalDate?, date: LocalDate): Pair<LocalDate, LocalDate?> = when {
    start == null || end != null -> date to null
    date < start -> date to null
    else -> start to date
}

/** 작업 이력 목록. 다음 페이지는 [Success] 안에서 이어 붙인다. */
sealed interface WorkLogListState {
    data object Loading : WorkLogListState
    data object Error : WorkLogListState

    /**
     * @property days 날짜별로 묶은 이력. 최신 날짜가 먼저다.
     * @property totalCount 조건에 맞는 전체 건수(서버 `totalElements`)
     * @property isLoadingMore 다음 페이지를 불러오는 중이면 true
     * @property isLoadMoreFailed 다음 페이지를 못 받았으면 true. 목록 끝에 "다시 시도"를 둔다.
     */
    @Immutable
    data class Success(
        val days: List<WorkLogDay>,
        val totalCount: Long,
        val hasNext: Boolean,
        val isLoadingMore: Boolean = false,
        val isLoadMoreFailed: Boolean = false,
    ) : WorkLogListState
}

/** 하루치 이력. [title]은 날짜 머리글이다. 예: "12월 15일 (월) · 오늘" */
@Immutable
data class WorkLogDay(
    val date: LocalDate,
    val title: String,
    val items: List<WorkLogItem>,
)

/** 이력 카드 한 장에 그대로 쓰는 값. */
@Immutable
data class WorkLogItem(
    val id: Long,
    /** 예: "발주 도착 입고", "출고 · 수리" */
    val title: String,
    /** 예: "+10 EA", "-4 SET" */
    val quantityText: String,
    /** true면 재고가 늘어난 이동(입고 등)이다. */
    val isIncrease: Boolean,
    /** 예: "브레이크 패드 (후륜) · BRK-PAD-RR-001" */
    val itemText: String,
    /** 예: "14:02" */
    val timeText: String,
)

private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 서버 시각을 기기 시간대 날짜로 묶는다. 서버가 최신순으로 주므로 순서는 그대로 둔다.
 * 다음 페이지를 이어 붙여도 같은 날이면 한 묶음이 된다.
 */
internal fun List<WorkLogEntry>.groupByDay(today: LocalDate, zone: ZoneId): List<WorkLogDay> =
    groupBy { it.occurredAt.atZoneSameInstant(zone).toLocalDate() }
        .map { (date, entries) ->
            WorkLogDay(
                date = date,
                title = date.dayTitle(today),
                items = entries.map { it.toItem(zone) },
            )
        }

/** 예: "12월 15일 (월) · 오늘", "12월 13일 (일)". 올해가 아니면 연도를 앞에 붙인다. */
private fun LocalDate.dayTitle(today: LocalDate): String {
    val weekday = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)
    val date = if (year == today.year) "${monthValue}월 ${dayOfMonth}일" else "${year}년 ${monthValue}월 ${dayOfMonth}일"
    val relative = when (this) {
        today -> " · 오늘"
        today.minusDays(1) -> " · 어제"
        else -> ""
    }
    return "$date ($weekday)$relative"
}

private fun WorkLogEntry.toItem(zone: ZoneId) = WorkLogItem(
    id = id,
    title = title,
    quantityText = listOfNotNull("%+d".format(quantity), unit).joinToString(" "),
    isIncrease = quantity > 0,
    itemText = "$itemName · $sku",
    timeText = occurredAt.atZoneSameInstant(zone).format(TimeFormatter),
)

/** 카드 제목. 발주로 들어온 입고는 "발주 도착 입고", 현장 출고는 사용 사유를 붙인다. */
internal val WorkLogEntry.title: String
    get() = when {
        type == StockMovementType.INBOUND && (source == MovementSource.SALES_ORDER || source == MovementSource.PURCHASE_ORDER) -> "발주 도착 입고"
        source == MovementSource.FIELD_INBOUND -> "현장 입고"
        type == StockMovementType.ADJUST -> "재고 조정"
        else -> listOfNotNull(type.label, usageReason?.label).joinToString(" · ")
    }
