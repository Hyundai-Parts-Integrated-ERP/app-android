package com.allright.app.feature.order

import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** 발주 상세의 처리 줄(승인·반려·취소). */
class OrderDetailTextTest {

    private fun order(status: SalesOrderStatus) = SalesOrder(
        soNumber = "SO-2026-0012",
        status = status,
        priority = SalesOrderPriority.NORMAL,
        fromWarehouseCode = "WH-HQ-001",
        toWarehouseCode = "WH-BR-001",
        requestedAt = LocalDate.of(2026, 12, 8),
        desiredDate = LocalDate.of(2026, 12, 15),
        approvedAt = null,
        receivedAt = null,
        requestedBy = "BR002",
        approvedBy = null,
        totalAmount = 1_258_000,
        note = null,
        lines = emptyList(),
    )

    @Test
    fun `승인 대기와 승인된 발주는 승인 줄을 둔다`() {
        assertEquals("승인" to "본사 검토 전", order(SalesOrderStatus.REQUESTED).processRow())
        val approved = order(SalesOrderStatus.APPROVED).copy(approvedBy = "HQ002", approvedAt = LocalDate.of(2026, 12, 9))
        assertEquals("승인" to "HQ002 · 12-09", approved.processRow())
        assertEquals("승인" to "승인 완료", order(SalesOrderStatus.RECEIVED).processRow())
    }

    @Test
    fun `반려·취소된 발주는 처리한 사람과 날짜를 보여 준다`() {
        val rejected = order(SalesOrderStatus.REJECTED).copy(rejectedBy = "HQ002", rejectedAt = LocalDate.of(2026, 12, 21))
        assertEquals("반려" to "HQ002 · 12-21", rejected.processRow())
        val canceled = order(SalesOrderStatus.CANCELED).copy(canceledBy = "BR002", canceledAt = LocalDate.of(2026, 12, 20))
        assertEquals("취소" to "BR002 · 12-20", canceled.processRow())
    }

    @Test
    fun `처리 정보가 없는 반려·취소 발주는 줄을 두지 않는다`() {
        assertNull(order(SalesOrderStatus.REJECTED).processRow())
        assertNull(order(SalesOrderStatus.CANCELED).processRow())
    }
}
