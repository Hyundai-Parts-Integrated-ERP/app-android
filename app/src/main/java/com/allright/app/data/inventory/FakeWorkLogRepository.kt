package com.allright.app.data.inventory

import com.allright.app.core.model.MovementSource
import com.allright.app.core.model.Page
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 내 작업 이력 목업. 오늘부터 40일 전까지 이력 몇 건을 메모리에 둔다.
 * 재고 목업([FakeInventoryRepository])에서 출고해도 여기에는 쌓이지 않는다.
 */
@Singleton
class FakeWorkLogRepository @Inject constructor() : WorkLogRepository {

    private val entries = initialEntries()

    override suspend fun getMyWorkLogs(
        keyword: String,
        types: Set<StockMovementType>,
        from: LocalDate,
        to: LocalDate,
        page: Int,
        size: Int,
    ): Page<WorkLogEntry> {
        delay(FAKE_DELAY_MILLIS)
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_PERIOD_DAYS) {
            throw ApiException(400, ErrorCode.PERIOD_TOO_LONG, "조회 기간은 최대 365일입니다.")
        }
        val word = keyword.trim()
        val matched = entries
            .filter { word.isEmpty() || it.sku.contains(word, ignoreCase = true) }
            .filter { types.isEmpty() || it.type in types }
            .filter { it.occurredAt.atZoneSameInstant(SEOUL).toLocalDate() in from..to }
            .sortedByDescending { it.occurredAt }
        val start = (page * size).coerceAtMost(matched.size)
        val end = (start + size).coerceAtMost(matched.size)
        return Page(
            content = matched.subList(start, end),
            page = page,
            size = size,
            totalElements = matched.size.toLong(),
            totalPages = (matched.size + size - 1) / size,
        )
    }

    private fun initialEntries(): List<WorkLogEntry> {
        val now = OffsetDateTime.now(SEOUL).truncatedTo(ChronoUnit.MINUTES)
        return listOf(
            receipt(1, now.minusHours(1), "BAT-12V-60", "배터리 12V 60Ah", "EA", 10, "SO-2026-0002"),
            outbound(2, now.minusHours(3), "BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", 4, UsageReason.REPAIR, "후륜 패드 마모 교체"),
            outbound(3, now.minusDays(2).withHour(15).withMinute(27), "BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", 1, UsageReason.REPLACEMENT, null),
            receipt(4, now.minusDays(5).withHour(9).withMinute(40), "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 20, "SO-2026-0001"),
            outbound(5, now.minusDays(12).withHour(16).withMinute(40), "BAT-12V-60", "배터리 12V 60Ah", "EA", 1, UsageReason.OTHER, "시연 차량 배터리 교체"),
            receipt(6, now.minusDays(40).withHour(15).withMinute(10), "OIL-FLT-001", "오일필터", "EA", 50, "SO-2025-0031"),
        )
    }

    private fun receipt(
        id: Long,
        occurredAt: OffsetDateTime,
        sku: String,
        itemName: String,
        unit: String,
        quantity: Int,
        soNumber: String,
    ) = WorkLogEntry(
        id = id,
        occurredAt = occurredAt,
        type = StockMovementType.INBOUND,
        quantity = quantity,
        sku = sku,
        itemName = itemName,
        unit = unit,
        warehouseName = WAREHOUSE_NAME,
        source = MovementSource.SALES_ORDER,
        sourceNo = soNumber,
        usageReason = null,
        memo = null,
    )

    private fun outbound(
        id: Long,
        occurredAt: OffsetDateTime,
        sku: String,
        itemName: String,
        unit: String,
        quantity: Int,
        reason: UsageReason,
        memo: String?,
    ) = WorkLogEntry(
        id = id,
        occurredAt = occurredAt,
        type = StockMovementType.OUTBOUND,
        quantity = -quantity,
        sku = sku,
        itemName = itemName,
        unit = unit,
        warehouseName = WAREHOUSE_NAME,
        source = MovementSource.FIELD_OUTBOUND,
        sourceNo = "FO-2026-%04d".format(id),
        usageReason = reason,
        memo = memo,
    )

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
        const val MAX_PERIOD_DAYS = 365
        const val WAREHOUSE_NAME = "서울 강남지점"

        /** 서버는 기간을 한국 시간으로 자른다. */
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
