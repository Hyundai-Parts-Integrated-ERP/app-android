package com.allright.app.feature.home

import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class RecentActivityTest {

    private val seoul = ZoneId.of("Asia/Seoul")
    private val today = LocalDate.of(2026, 12, 3)

    private fun movement(
        occurredAt: OffsetDateTime,
        type: StockMovementType = StockMovementType.INBOUND,
        quantity: Int = 60,
        unit: String? = "EA",
    ) = StockMovement(
        id = 1,
        occurredAt = occurredAt,
        type = type,
        quantity = quantity,
        sku = "HMC-EN-10331",
        itemName = "에어 클리너 카트리지",
        unit = unit,
    )

    private fun seoulTime(month: Int, day: Int, hour: Int, minute: Int) =
        OffsetDateTime.of(2026, month, day, hour, minute, 0, 0, ZoneOffset.ofHours(9))

    @Test
    fun `오늘과 어제는 글자로, 그 전은 월과 일로 쓴다`() {
        assertEquals("오늘 09:14", movement(seoulTime(12, 3, 9, 14)).toRecentActivity(today, seoul).timeText)
        assertEquals("어제 17:22", movement(seoulTime(12, 2, 17, 22)).toRecentActivity(today, seoul).timeText)
        assertEquals("11/19 11:08", movement(seoulTime(11, 19, 11, 8)).toRecentActivity(today, seoul).timeText)
    }

    @Test
    fun `서버 시각은 기기 시간대로 바꿔서 날짜를 정한다`() {
        val utc = OffsetDateTime.of(2026, 12, 2, 16, 30, 0, 0, ZoneOffset.UTC)

        assertEquals("오늘 01:30", movement(utc).toRecentActivity(today, seoul).timeText)
    }

    @Test
    fun `입고는 부호와 단위를 붙이고 늘어난 변동으로 표시한다`() {
        val activity = movement(seoulTime(12, 3, 9, 14)).toRecentActivity(today, seoul)

        assertEquals("+60 EA", activity.quantityText)
        assertEquals("입고 · HMC-EN-10331", activity.description)
        assertTrue(activity.isIncrease)
    }

    @Test
    fun `출고는 음수로 쓰고 단위가 없으면 숫자만 쓴다`() {
        val activity = movement(
            occurredAt = seoulTime(12, 3, 9, 14),
            type = StockMovementType.OUTBOUND,
            quantity = -4,
            unit = null,
        ).toRecentActivity(today, seoul)

        assertEquals("-4", activity.quantityText)
        assertEquals("출고 · HMC-EN-10331", activity.description)
        assertFalse(activity.isIncrease)
    }
}
