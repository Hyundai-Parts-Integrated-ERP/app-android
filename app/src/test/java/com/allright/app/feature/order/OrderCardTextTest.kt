package com.allright.app.feature.order

import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** 발주 카드의 제목·날짜·총액 글자. */
class OrderCardTextTest {

    private fun summary(
        status: SalesOrderStatus = SalesOrderStatus.REQUESTED,
        lineCount: Int = 2,
        approvedAt: LocalDate? = null,
        receivedAt: LocalDate? = null,
    ) = SalesOrderSummary(
        soNumber = "SO-2026-0012",
        name = "배터리 12V 60Ah",
        status = status,
        priority = SalesOrderPriority.NORMAL,
        requestedAt = LocalDate.of(2026, 12, 8),
        desiredDate = LocalDate.of(2026, 12, 15),
        approvedAt = approvedAt,
        receivedAt = receivedAt,
        delayed = false,
        requestedBy = "BR002",
        lineCount = lineCount,
        totalQuantity = 15,
        totalAmount = 1_258_000,
    )

    @Test
    fun `제목은 첫 부품 이름이고 부품이 여러 개면 나머지 수를 붙인다`() {
        assertEquals("배터리 12V 60Ah 외 1건", summary(lineCount = 2).title)
        assertEquals("배터리 12V 60Ah 외 4건", summary(lineCount = 5).title)
        assertEquals("배터리 12V 60Ah", summary(lineCount = 1).title)
    }

    @Test
    fun `승인 대기는 요청일과 도착 희망일을 쓴다`() {
        assertEquals("12-08 요청 · 12-15 도착 희망", summary(SalesOrderStatus.REQUESTED).dateText)
    }

    @Test
    fun `입고 대기는 승인일과 도착 희망일을 쓰고 승인일이 없으면 요청일을 쓴다`() {
        val approved = summary(SalesOrderStatus.APPROVED, approvedAt = LocalDate.of(2026, 12, 9))

        assertEquals("12-09 승인 · 12-15 도착 희망", approved.dateText)
        assertEquals("12-08 요청 · 12-15 도착 희망", summary(SalesOrderStatus.APPROVED).dateText)
    }

    @Test
    fun `입고 완료는 요청일과 입고일을 쓰고 입고일이 없으면 요청일만 쓴다`() {
        val received = summary(
            SalesOrderStatus.RECEIVED,
            approvedAt = LocalDate.of(2026, 12, 9),
            receivedAt = LocalDate.of(2026, 12, 12),
        )

        assertEquals("12-08 요청 · 12-12 입고", received.dateText)
        assertEquals("12-08 요청", summary(SalesOrderStatus.RECEIVED).dateText)
    }

    @Test
    fun `반려와 취소는 요청일만 쓴다`() {
        assertEquals("12-08 요청", summary(SalesOrderStatus.REJECTED).dateText)
        assertEquals("12-08 요청", summary(SalesOrderStatus.CANCELED).dateText)
    }

    @Test
    fun `총액은 쉼표로 끊고 원을 붙인다`() {
        assertEquals("1,258,000원", 1_258_000L.toWonText())
        assertEquals("0원", 0L.toWonText())
    }
}
