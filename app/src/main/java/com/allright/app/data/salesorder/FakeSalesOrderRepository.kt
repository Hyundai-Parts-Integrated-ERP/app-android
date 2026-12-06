package com.allright.app.data.salesorder

import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.FakeInventoryRepository
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 시드의 서울 강남지점(WH-BR-001) 발주 4건을 메모리에 둔다.
 * 도착을 확정하면 재고 목업의 지점 재고를 늘린다.
 *
 * | 발주 | 상태 | 부품 |
 * |---|---|---|
 * | SO-2026-0001 | 입고 완료 | 오일필터 50, 에어필터 30, 와이퍼 20 |
 * | SO-2026-0002 | 입고 대기 | 브레이크 패드 (후륜) 15 SET, 브레이크 액 10 EA |
 * | SO-2026-0003 | 입고 대기 | 배터리 60Ah 10 EA, 브레이크 패드 (전륜) 8 SET |
 * | SO-2026-0004 | 요청 | 엔진오일 5W-30 1L 30 EA |
 */
@Singleton
class FakeSalesOrderRepository @Inject constructor(
    private val inventory: FakeInventoryRepository,
) : SalesOrderRepository {

    /** 발주 번호 → 발주 */
    private val orders = initialOrders().associateBy { it.soNo }.toMutableMap()

    /** 처리한 도착 확인. 같은 키로 다시 오면 처음 결과를 돌려준다. */
    private val processedReceipts = mutableMapOf<String, SalesOrder>()

    override suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary> {
        delay(FAKE_DELAY_MILLIS)
        return orders.values
            .filter { order -> order.status == SalesOrderStatus.ARRIVAL_WAITING && order.lines.any { it.sku == sku } }
            .sortedBy { it.requestedAt }
            .map { it.toSummary() }
    }

    override suspend fun getOrder(soNo: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        return orders[soNo] ?: throw orderNotFound()
    }

    override suspend fun receive(soNo: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        processedReceipts[idempotencyKey]?.let { return it }

        val order = orders[soNo] ?: throw orderNotFound()
        if (order.status == SalesOrderStatus.RECEIVED) {
            throw ApiException(409, ErrorCode.ALREADY_RECEIVED, "이미 입고 확인된 발주입니다.")
        }
        if (order.status != SalesOrderStatus.ARRIVAL_WAITING) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입고할 수 없는 상태입니다.")
        }
        if (request.receivingWarehouseCode != order.receivingWarehouseCode) {
            throw ApiException(404, ErrorCode.WAREHOUSE_NOT_FOUND, "창고를 찾을 수 없습니다.")
        }

        val received = request.lines.associate { it.lineId to it.receivedQuantity }
        if (received.keys != order.lines.map { it.lineId }.toSet() || received.values.any { it < 0 }) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }
        val lines = order.lines.map { line ->
            val quantity = received.getValue(line.lineId)
            if (quantity > (line.approvedQuantity ?: 0)) {
                throw ApiException(400, ErrorCode.QUANTITY_EXCEEDS_SHIPPED, "도착 수량이 승인 수량보다 많습니다.")
            }
            line.copy(receivedQuantity = quantity)
        }
        val hasDiscrepancy = lines.any { it.receivedQuantity != it.approvedQuantity }
        if (hasDiscrepancy && request.discrepancyReason == null) {
            throw ApiException(400, ErrorCode.DISCREPANCY_REASON_REQUIRED, "차이 사유를 선택해 주세요.")
        }
        if (request.discrepancyReason == DiscrepancyReason.OTHER && request.memo.isNullOrBlank()) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }

        val updated = order.copy(
            status = SalesOrderStatus.RECEIVED,
            receivedDate = request.receivedDate,
            lines = lines,
            version = order.version + 1,
        )
        orders[soNo] = updated
        processedReceipts[idempotencyKey] = updated
        inventory.increaseByReceipt(lines)
        return updated
    }

    /** 입고 대기 발주 수. 재고 목업이 홈 요약의 도착 대기 건수로 쓴다. */
    fun arrivalWaitingCount(): Int = orders.values.count { it.status == SalesOrderStatus.ARRIVAL_WAITING }

    private fun SalesOrder.toSummary() = SalesOrderSummary(
        soNo = soNo,
        status = status,
        requestedAt = requestedAt,
        lineCount = lines.size,
        totalQuantity = lines.sumOf { it.requestedQuantity },
    )

    private fun orderNotFound() =
        ApiException(404, ErrorCode.SALES_ORDER_NOT_FOUND, "발주를 찾을 수 없습니다.")

    private fun initialOrders(): List<SalesOrder> = listOf(
        order(
            soNo = "SO-2026-0001",
            status = SalesOrderStatus.RECEIVED,
            requestedOn = LocalDate.of(2026, 4, 20),
            approvedOn = LocalDate.of(2026, 4, 21),
            lines = listOf(
                line(1001, "OIL-FLT-001", "오일필터", "EA", 50, received = 50),
                line(1002, "AIR-FLT-002", "에어필터", "EA", 30, received = 30),
                line(1003, "WPR-BLD-24", "와이퍼 블레이드 24인치", "EA", 20, received = 20),
            ),
        ),
        order(
            soNo = "SO-2026-0002",
            status = SalesOrderStatus.APPROVED,
            requestedOn = LocalDate.of(2026, 5, 15),
            approvedOn = LocalDate.of(2026, 5, 16),
            lines = listOf(
                line(2001, "BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", 15),
                line(2002, "BRK-FLU-DOT4-1L", "브레이크 액 DOT4 1L", "EA", 10),
            ),
        ),
        order(
            soNo = "SO-2026-0003",
            status = SalesOrderStatus.APPROVED,
            requestedOn = LocalDate.of(2026, 5, 22),
            approvedOn = LocalDate.of(2026, 5, 23),
            lines = listOf(
                line(3001, "BAT-12V-60", "배터리 12V 60Ah", "EA", 10),
                line(3002, "BRK-PAD-FR-001", "브레이크 패드 (전륜)", "SET", 8),
            ),
        ),
        order(
            soNo = "SO-2026-0004",
            status = SalesOrderStatus.REQUESTED,
            requestedOn = LocalDate.of(2026, 5, 25),
            approvedOn = null,
            lines = listOf(
                line(4001, "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 30, approved = false),
            ),
        ),
    )

    /** 날짜는 시드 값을 그대로 쓰고, 시각은 오전 10시로 둔다. */
    private fun order(
        soNo: String,
        status: SalesOrderStatus,
        requestedOn: LocalDate,
        approvedOn: LocalDate?,
        lines: List<SalesOrderLine>,
    ) = SalesOrder(
        soNo = soNo,
        status = status,
        receivingWarehouseCode = "WH-BR-001",
        shippingWarehouseCode = "WH-HQ-001",
        requestedAt = atSeoulMorning(requestedOn),
        approvedAt = approvedOn?.let(::atSeoulMorning),
        receivedDate = if (status == SalesOrderStatus.RECEIVED) approvedOn?.plusDays(1) else null,
        lines = lines,
        version = if (status == SalesOrderStatus.REQUESTED) 1 else 2,
    )

    private fun line(
        lineId: Long,
        sku: String,
        itemName: String,
        unit: String,
        quantity: Int,
        approved: Boolean = true,
        received: Int? = null,
    ) = SalesOrderLine(
        lineId = lineId,
        sku = sku,
        itemName = itemName,
        unit = unit,
        requestedQuantity = quantity,
        approvedQuantity = if (approved) quantity else null,
        receivedQuantity = received,
    )

    private fun atSeoulMorning(date: LocalDate): OffsetDateTime =
        date.atTime(10, 0).atOffset(SEOUL_OFFSET)

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
        val SEOUL_OFFSET: ZoneOffset = ZoneOffset.ofHours(9)
    }
}
