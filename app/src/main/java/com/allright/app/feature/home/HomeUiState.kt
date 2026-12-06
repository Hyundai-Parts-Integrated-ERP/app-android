package com.allright.app.feature.home

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * M-HOME 화면 상태.
 *
 * @property branchTitle 상단바 제목. 예: "서울 강남지점 · WH-BR-001"
 * @property jobLabel 이름 위 칩. 예: "정비사"
 * @property unreadNotificationCount 0이면 종 배지를 숨긴다.
 */
data class HomeUiState(
    val branchTitle: String = "",
    val userName: String = "",
    val jobLabel: String = "",
    val unreadNotificationCount: Int = 0,
    val summary: HomeSummaryState = HomeSummaryState.Loading,
)

/** 요약 API 결과. 도착 대기와 최근 활동이 한 번에 와서 상태도 하나로 둔다. */
sealed interface HomeSummaryState {
    data object Loading : HomeSummaryState
    data object Error : HomeSummaryState

    /**
     * @property awaitingReceiptCount null이면 발주 서비스 장애로 건수를 모른다("—건").
     * @property recentActivities 최대 3건.
     */
    @Immutable
    data class Success (
        val awaitingReceiptCount: Int?,
        val recentActivities: List<RecentActivity>,
    ) : HomeSummaryState
}

/** 최근 활동 한 줄. 화면에 그대로 쓰는 글자로 바꿔 둔다. */
data class RecentActivity(
    val id: Long,
    val itemName: String,
    /** 예: "입고 · HMC-EN-10331" */
    val description: String,
    /** 예: "+60 EA" */
    val quantityText: String,
    /** true면 재고가 늘어난 변동(입고 등)이다. */
    val isIncrease: Boolean,
    /** 예: "오늘 09:14", "어제 17:22", "5/19 11:08" */
    val timeText: String,
)

private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DateTimeFormatterShort = DateTimeFormatter.ofPattern("M/d HH:mm")

/** 서버 시각을 기기 시간대로 바꾸고, 오늘·어제는 날짜 대신 글자로 쓴다. */
internal fun StockMovement.toRecentActivity(today: LocalDate, zone: ZoneId): RecentActivity {
    val localTime = occurredAt.atZoneSameInstant(zone).toLocalDateTime()
    val timeText = when (localTime.toLocalDate()) {
        today -> "오늘 ${localTime.format(TimeFormatter)}"
        today.minusDays(1) -> "어제 ${localTime.format(TimeFormatter)}"
        else -> localTime.format(DateTimeFormatterShort)
    }
    return RecentActivity(
        id = id,
        itemName = itemName,
        description = "${type.label} · $sku",
        quantityText = listOfNotNull("%+d".format(quantity), unit).joinToString(" "),
        isIncrease = quantity > 0,
        timeText = timeText,
    )
}

private val StockMovementType.label: String
    get() = when (this) {
        StockMovementType.INBOUND -> "입고"
        StockMovementType.OUTBOUND -> "출고"
        StockMovementType.ADJUST -> "조정"
        StockMovementType.TRANSFER -> "이동"
    }
