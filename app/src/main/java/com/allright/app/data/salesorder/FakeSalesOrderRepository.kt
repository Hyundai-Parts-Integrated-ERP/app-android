package com.allright.app.data.salesorder

import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.Page
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.RejectReason
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.model.User
import com.allright.app.core.model.UserRole
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.FakeInventoryRepository
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.data.user.AuthRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 서울 강남지점(WH-BR-001) 발주를 메모리에 둔다.
 * 시드 발주 4건에 화면 확인용 반려·취소 발주를 더했다. 긴급도·도착 희망일·메모는 시드에 없어 목업 값이다.
 * 도착을 확정하면 재고 목업의 지점 재고를 늘린다. 앱을 다시 켜면 처음으로 돌아간다.
 *
 * | 발주 | 상태 | 요청자 | 부품 |
 * |---|---|---|---|
 * | SO-2026-0001 | 입고 완료 | 한미영 | 오일필터 50, 에어필터 30, 와이퍼 20 |
 * | SO-2026-0002 | 입고 대기 | 한미영 | 브레이크 패드 (후륜) 15 SET, 브레이크 액 10 EA |
 * | SO-2026-0003 | 입고 대기 | 정민수 | 배터리 60Ah 10 EA, 브레이크 패드 (전륜) 8 SET |
 * | SO-2026-0004 | 승인 대기, 긴급 | 한미영 | 엔진오일 5W-30 1L 30 EA |
 * | SO-2026-0007 | 반려 | 정민수 | 엔진오일 5W-30 1L 20 EA, 브레이크 디스크 (전륜) 10 EA |
 * | SO-2026-0008 | 취소 | 정민수 | 워셔액 2L 10 EA |
 *
 * 시드의 SO-2026-0005·0006은 다른 지점 발주라 넣지 않았다. 새 요청은 SO-2026-0009부터 번호를 붙인다.
 */
@Singleton
class FakeSalesOrderRepository @Inject constructor(
    private val inventory: FakeInventoryRepository,
    private val items: FakeItemRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
) : SalesOrderRepository {

    /** 발주 번호 -> 발주 */
    private val orders = initialOrders().associateBy { it.soNo }.toMutableMap()

    /** 처리한 요청(요청·취소·도착 확인). 같은 키로 다시 오면 처음 결과를 돌려준다. */
    private val processedRequests = mutableMapOf<String, SalesOrder>()

    private var nextOrderNumber = 9
    private var nextLineId = 9001L

    private val _orderChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val orderChanges: Flow<Unit> = _orderChanges.asSharedFlow()

    override suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary> {
        delay(FAKE_DELAY_MILLIS)
        return orders.values
            .filter { order -> order.status == SalesOrderStatus.ARRIVAL_WAITING && order.lines.any { it.sku == sku } }
            .sortedBy { it.requestedAt }
            .map { it.toSummary() }
    }

    override suspend fun getOrders(
        keyword: String,
        statuses: Set<SalesOrderStatus>,
        sku: String?,
        page: Int,
        size: Int,
    ): Page<SalesOrderSummary> {
        delay(FAKE_DELAY_MILLIS)
        val word = keyword.trim()
        val matched = orders.values
            .filter { it.status in statuses }
            .filter { order -> sku == null || order.lines.any { it.sku == sku } }
            .filter { order ->
                word.isEmpty() ||
                    order.soNo.contains(word, ignoreCase = true) ||
                    order.lines.any { it.itemName.contains(word, ignoreCase = true) || it.sku.contains(word, ignoreCase = true) }
            }
            .sortedByDescending { it.requestedAt }
        return Page(
            content = matched.drop(page * size).take(size).map { it.toSummary() },
            page = page,
            size = size,
            totalElements = matched.size.toLong(),
            totalPages = (matched.size + size - 1) / size,
        )
    }

    override suspend fun getOrderCounts(): SalesOrderCounts {
        delay(FAKE_DELAY_MILLIS)
        val statuses = orders.values.map { it.status }
        return SalesOrderCounts(
            totalCount = statuses.size,
            activeCount = statuses.count { it == SalesOrderStatus.REQUESTED || it == SalesOrderStatus.APPROVED },
            receivedCount = statuses.count { it == SalesOrderStatus.RECEIVED },
            closedCount = statuses.count { it == SalesOrderStatus.CANCELED || it == SalesOrderStatus.REJECTED },
        )
    }

    override suspend fun getOrder(soNo: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        return orders[soNo] ?: throw orderNotFound()
    }

    override suspend fun createOrder(request: SalesOrderCreateRequest, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        processedRequests[idempotencyKey]?.let { return it }

        val user = currentUser()
        if (request.receivingWarehouseCode != BRANCH_WAREHOUSE_CODE) {
            throw ApiException(404, ErrorCode.WAREHOUSE_NOT_FOUND, "창고를 찾을 수 없습니다.")
        }
        if (request.lines.size !in 1..MAX_LINES || request.lines.any { it.quantity < 1 }) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }
        if (request.lines.map { it.sku }.toSet().size != request.lines.size) {
            throw ApiException(400, ErrorCode.DUPLICATE_LINE_ITEM, "같은 부품이 두 번 들어 있습니다.")
        }
        val lines = request.lines.map { requested ->
            val item = items.find(requested.sku)
                ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
            if (!item.active) throw ApiException(400, ErrorCode.INACTIVE_ITEM, "사용이 중지된 부품입니다.")
            SalesOrderLine(nextLineId++, item.sku, item.name, item.unit, requested.quantity, null, null)
        }

        val order = SalesOrder(
            soNo = "SO-2026-%04d".format(nextOrderNumber++),
            status = SalesOrderStatus.REQUESTED,
            priority = request.priority,
            desiredDate = request.desiredDate,
            receivingWarehouseCode = request.receivingWarehouseCode,
            shippingWarehouseCode = null,
            shippingWarehouseName = null,
            memo = request.memo,
            requestedBy = user.employeeNumber,
            requestedByName = user.name,
            requestedAt = OffsetDateTime.now(clock),
            approvedByName = null,
            approvedAt = null,
            rejectedByName = null,
            rejectedAt = null,
            rejectReason = null,
            rejectMemo = null,
            canceledByName = null,
            canceledAt = null,
            receivedByName = null,
            receivedDate = null,
            discrepancyReason = null,
            lines = lines,
            version = 1,
        )
        save(order, idempotencyKey)
        return order
    }

    override suspend fun cancelOrder(soNo: String, version: Long, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        processedRequests[idempotencyKey]?.let { return it }

        val user = currentUser()
        val order = orders[soNo] ?: throw orderNotFound()
        if (order.status != SalesOrderStatus.REQUESTED) {
            throw ApiException(409, ErrorCode.INVALID_STATE_TRANSITION, "취소할 수 없는 상태입니다.")
        }
        if (user.role != UserRole.BRANCH_MANAGER && order.requestedBy != user.employeeNumber) {
            throw ApiException(403, ErrorCode.FORBIDDEN, "권한이 없습니다.")
        }
        if (order.version != version) {
            throw ApiException(409, ErrorCode.CONCURRENT_MODIFICATION, "다른 사용자가 먼저 바꿨습니다.")
        }
        val updated = order.copy(
            status = SalesOrderStatus.CANCELED,
            canceledByName = user.name,
            canceledAt = OffsetDateTime.now(clock),
            version = order.version + 1,
        )
        save(updated, idempotencyKey)
        return updated
    }

    override suspend fun receive(soNo: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        processedRequests[idempotencyKey]?.let { return it }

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
            receivedByName = authRepository.currentUser.value?.name,
            receivedDate = request.receivedDate,
            discrepancyReason = if (hasDiscrepancy) request.discrepancyReason else null,
            lines = lines,
            version = order.version + 1,
        )
        save(updated, idempotencyKey)
        inventory.increaseByReceipt(lines)
        return updated
    }

    /** 입고 대기 발주 수. 재고 목업이 홈 요약의 도착 대기 건수로 쓴다. */
    fun arrivalWaitingCount(): Int = orders.values.count { it.status == SalesOrderStatus.ARRIVAL_WAITING }

    private fun save(order: SalesOrder, idempotencyKey: String) {
        orders[order.soNo] = order
        processedRequests[idempotencyKey] = order
        _orderChanges.tryEmit(Unit)
    }

    private fun currentUser(): User = authRepository.currentUser.value
        ?: throw ApiException(401, ErrorCode.UNAUTHORIZED, "로그인이 필요합니다.")

    private fun orderNotFound() =
        ApiException(404, ErrorCode.SALES_ORDER_NOT_FOUND, "발주를 찾을 수 없습니다.")

    private fun initialOrders(): List<SalesOrder> = listOf(
        order(
            soNo = "SO-2026-0001",
            status = SalesOrderStatus.RECEIVED,
            requester = SEED_HAN,
            requestedOn = LocalDate.of(2026, 4, 20),
            desiredDate = LocalDate.of(2026, 4, 23),
            processedOn = LocalDate.of(2026, 4, 21),
            lines = listOf(
                line(1001, "OIL-FLT-001", "오일필터", "EA", 50, received = 50),
                line(1002, "AIR-FLT-002", "에어필터", "EA", 30, received = 30),
                line(1003, "WPR-BLD-24", "와이퍼 블레이드 24인치", "EA", 20, received = 20),
            ),
        ),
        order(
            soNo = "SO-2026-0002",
            status = SalesOrderStatus.APPROVED,
            requester = SEED_HAN,
            requestedOn = LocalDate.of(2026, 5, 15),
            desiredDate = LocalDate.of(2026, 5, 19),
            processedOn = LocalDate.of(2026, 5, 16),
            lines = listOf(
                line(2001, "BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", 15),
                line(2002, "BRK-FLU-DOT4-1L", "브레이크 액 DOT4 1L", "EA", 10),
            ),
        ),
        order(
            soNo = "SO-2026-0003",
            status = SalesOrderStatus.APPROVED,
            requester = SEED_JUNG,
            requestedOn = LocalDate.of(2026, 5, 22),
            desiredDate = LocalDate.of(2026, 5, 26),
            processedOn = LocalDate.of(2026, 5, 23),
            lines = listOf(
                line(3001, "BAT-12V-60", "배터리 12V 60Ah", "EA", 10),
                line(3002, "BRK-PAD-FR-001", "브레이크 패드 (전륜)", "SET", 8),
            ),
        ),
        order(
            soNo = "SO-2026-0004",
            status = SalesOrderStatus.REQUESTED,
            requester = SEED_HAN,
            requestedOn = LocalDate.of(2026, 5, 25),
            desiredDate = LocalDate.of(2026, 5, 28),
            processedOn = null,
            priority = SalesOrderPriority.URGENT,
            memo = "정비 예약이 몰려 있습니다",
            lines = listOf(
                line(4001, "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 30, approved = false),
            ),
        ),
        order(
            soNo = "SO-2026-0007",
            status = SalesOrderStatus.REJECTED,
            requester = SEED_JUNG,
            requestedOn = LocalDate.of(2026, 5, 19),
            desiredDate = LocalDate.of(2026, 5, 24),
            processedOn = LocalDate.of(2026, 5, 20),
            lines = listOf(
                line(7001, "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 20, approved = false),
                line(7002, "BRK-DSC-FR-001", "브레이크 디스크 (전륜)", "EA", 10, approved = false),
            ),
        ),
        order(
            soNo = "SO-2026-0008",
            status = SalesOrderStatus.CANCELED,
            requester = SEED_JUNG,
            requestedOn = LocalDate.of(2026, 5, 21),
            desiredDate = null,
            processedOn = LocalDate.of(2026, 5, 21),
            lines = listOf(
                line(8001, "WSH-FLU-2L", "워셔액 2L", "EA", 10, approved = false),
            ),
        ),
    )

    /**
     * 날짜는 시드 값을 그대로 쓰고, 시각은 오전 10시로 둔다.
     * [processedOn]은 상태에 따라 승인일(승인·입고 완료), 반려일, 취소일이다. 입고일은 승인 다음 날이다.
     */
    private fun order(
        soNo: String,
        status: SalesOrderStatus,
        requester: Pair<String, String>,
        requestedOn: LocalDate,
        desiredDate: LocalDate?,
        processedOn: LocalDate?,
        lines: List<SalesOrderLine>,
        priority: SalesOrderPriority = SalesOrderPriority.NORMAL,
        memo: String? = null,
    ): SalesOrder {
        val processedAt = processedOn?.let(::atSeoulMorning)
        val approved = status == SalesOrderStatus.APPROVED || status == SalesOrderStatus.RECEIVED
        return SalesOrder(
            soNo = soNo,
            status = status,
            priority = priority,
            desiredDate = desiredDate,
            receivingWarehouseCode = BRANCH_WAREHOUSE_CODE,
            shippingWarehouseCode = if (approved) "WH-HQ-001" else null,
            shippingWarehouseName = if (approved) "서울 창고" else null,
            memo = memo,
            requestedBy = requester.first,
            requestedByName = requester.second,
            requestedAt = atSeoulMorning(requestedOn),
            approvedByName = if (approved) HQ_MANAGER_NAME else null,
            approvedAt = if (approved) processedAt else null,
            rejectedByName = if (status == SalesOrderStatus.REJECTED) HQ_MANAGER_NAME else null,
            rejectedAt = if (status == SalesOrderStatus.REJECTED) processedAt else null,
            rejectReason = if (status == SalesOrderStatus.REJECTED) RejectReason.OUT_OF_STOCK else null,
            rejectMemo = if (status == SalesOrderStatus.REJECTED) "서울 창고 재고가 부족합니다." else null,
            canceledByName = if (status == SalesOrderStatus.CANCELED) requester.second else null,
            canceledAt = if (status == SalesOrderStatus.CANCELED) processedAt else null,
            receivedByName = if (status == SalesOrderStatus.RECEIVED) requester.second else null,
            receivedDate = if (status == SalesOrderStatus.RECEIVED) processedOn?.plusDays(1) else null,
            discrepancyReason = null,
            lines = lines,
            version = if (status == SalesOrderStatus.REQUESTED) 1 else 2,
        )
    }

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
        const val BRANCH_WAREHOUSE_CODE = "WH-BR-001"

        /** 화면 정의서 SO-05: 한 발주에 50줄까지 */
        const val MAX_LINES = 50

        /** 시드 사용자(사번 to 이름) */
        val SEED_HAN = "BR003" to "한미영"
        val SEED_JUNG = "BR002" to "정민수"
        const val HQ_MANAGER_NAME = "김영희"

        val SEOUL_OFFSET: ZoneOffset = ZoneOffset.ofHours(9)
    }
}

/** 목록 한 줄로 줄인다. 서버 목록 응답과 같은 값이 되도록 상세에서 계산한다. */
internal fun SalesOrder.toSummary() = SalesOrderSummary(
    soNo = soNo,
    status = status,
    priority = priority,
    requestedByName = requestedByName,
    requestedAt = requestedAt,
    desiredDate = desiredDate,
    representativeItemName = lines.firstOrNull()?.itemName.orEmpty(),
    lineCount = lines.size,
    totalQuantity = lines.sumOf { it.requestedQuantity },
    statusChangedAt = when (status) {
        SalesOrderStatus.REQUESTED -> null
        SalesOrderStatus.APPROVED -> approvedAt
        SalesOrderStatus.REJECTED -> rejectedAt
        SalesOrderStatus.CANCELED -> canceledAt
        SalesOrderStatus.RECEIVED -> receivedDate?.atStartOfDay()?.atOffset(requestedAt.offset)
    },
)
