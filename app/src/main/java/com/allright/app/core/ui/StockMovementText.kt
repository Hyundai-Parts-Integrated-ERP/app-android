package com.allright.app.core.ui

import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.UsageReason
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// 재고 이동을 화면 글자로 바꾼다. 홈 최근 활동, 재고 부품 상세, 현장 출고, 내 작업 이력이 함께 쓴다.

/** 이동 종류 이름. 예: "입고" */
internal val StockMovementType.label: String
    get() = when (this) {
        StockMovementType.INBOUND -> "입고"
        StockMovementType.OUTBOUND -> "출고"
        StockMovementType.ADJUST -> "조정"
        StockMovementType.TRANSFER -> "이동"
    }

/** 현장 출고 사용 사유 이름. 예: "수리" */
internal val UsageReason.label: String
    get() = when (this) {
        UsageReason.REPAIR -> "수리"
        UsageReason.REPLACEMENT -> "교환"
        UsageReason.INSPECTION -> "검사"
        UsageReason.OTHER -> "기타"
    }

/** 부호를 붙인 수량과 단위. 예: "+60 EA", "-4 SET". 단위를 모르면 숫자만 쓴다. */
internal fun StockMovement.quantityText(): String =
    listOfNotNull("%+d".format(quantity), unit).joinToString(" ")

private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DateTimeFormatterShort = DateTimeFormatter.ofPattern("M/d HH:mm")

/** 서버 시각을 기기 시간대로 바꾸고, 오늘·어제는 날짜 대신 글자로 쓴다. 예: "오늘 09:14", "5/19 11:08" */
internal fun OffsetDateTime.toRelativeTimeText(today: LocalDate, zone: ZoneId): String {
    val localTime = atZoneSameInstant(zone).toLocalDateTime()
    return when (localTime.toLocalDate()) {
        today -> "오늘 ${localTime.format(TimeFormatter)}"
        today.minusDays(1) -> "어제 ${localTime.format(TimeFormatter)}"
        else -> localTime.format(DateTimeFormatterShort)
    }
}
