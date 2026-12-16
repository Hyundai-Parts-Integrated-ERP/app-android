package com.allright.app.data.inventory

import com.allright.app.core.model.StockMovementType
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FakeWorkLogRepositoryTest {

    private val repository = FakeWorkLogRepository()
    private val today = LocalDate.now(ZoneId.of("Asia/Seoul"))

    @Test
    fun `최근 30일 이력을 최신순으로 준다`() = runTest {
        val page = repository.getMyWorkLogs("", emptySet(), today.minusDays(29), today, page = 0, size = 20)

        val times = page.content.map { it.occurredAt }
        assertEquals(times.sortedDescending(), times)
        assertTrue(page.content.all { !it.occurredAt.toLocalDate().isBefore(today.minusDays(29)) })
    }

    @Test
    fun `종류와 부품 코드로 거른다`() = runTest {
        val page = repository.getMyWorkLogs(
            keyword = "brk-pad",
            types = setOf(StockMovementType.OUTBOUND),
            from = today.minusDays(364),
            to = today,
            page = 0,
            size = 20,
        )

        assertTrue(page.content.isNotEmpty())
        assertTrue(page.content.all { it.type == StockMovementType.OUTBOUND && it.sku.startsWith("BRK-PAD") })
    }

    @Test
    fun `기간이 365일을 넘으면 PERIOD_TOO_LONG을 던진다`() = runTest {
        try {
            repository.getMyWorkLogs("", emptySet(), today.minusDays(365), today, page = 0, size = 20)
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(ErrorCode.PERIOD_TOO_LONG, e.code)
        }
    }
}
