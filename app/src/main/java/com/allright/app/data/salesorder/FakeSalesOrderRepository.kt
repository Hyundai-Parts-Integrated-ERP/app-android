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
import com.allright.app.core.model.TenancyType
import com.allright.app.core.model.User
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 서울 강남지점(WH-BR-001) 발주를 메모리에 둔다.
 * 시드 발주 4건(값은 시드 그대로)에 화면 확인용 반려·취소 발주를 더했다.
 * 도착을 확정하면 재고 목업의 지점 재고를 늘린다. 앱을 다시 켜면 처음으로 돌아간다.
 *
 * | 발주 | 상태 | 요청자 | 긴급도 | 도착 희망일 | 부품 |
 * |---|---|---|---|---|---|
 * | SO-2026-0001 | 입고 완료 | BR003 | 일반 | 04-25 | 오일필터 50, 에어필터 30, 와이퍼 20 |
 * | SO-2026-0002 | 입고 대기 | BR003 | 일반 | 05-20 | 브레이크 패드 (후륜) 15 SET, 브레이크 액 10 EA |
 * | SO-2026-0003 | 입고 대기 | BR002 | 일반 | 05-26 | 배터리 60Ah 10 EA, 브레이크 패드 (전륜) 8 SET |
 * | SO-2026-0004 | 승인 대기 | BR003 | 긴급 | 06-01 | 엔진오일 5W-30 1L 30 EA |
 * | SO-2026-0007 | 반려 | BR002 | 긴급 | 05-26 | 엔진오일 5W-30 1L 20 EA, 브레이크 디스크 (전륜) 10 EA |
 * | SO-2026-0008 | 취소 | BR002 | 일반 | 05-28 | 워셔액 2L 10 EA |
 *
 * 긴급도와 도착 희망일은 시드에 없어 목업 값이다. 입고 대기 발주는 희망일이 지나 "지연"으로 보인다.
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
    private val orders = initialOrders().associateBy { it.soNumber }.toMutableMap()

    /** 처리한 요청 키 -> (요청 내용, 결과). 같은 키와 같은 내용이면 처음 결과를 돌려준다. */
    private val processedRequests = mutableMapOf<String, Pair<Any, SalesOrder>>()

    private var nextOrderNumber = 9

    private val _orderChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val orderChanges: Flow<Unit> = _orderChanges.asSharedFlow()

    /** 목업은 취소·입고 확인을 메모리에서 처리한다. */
    override val supportsCancel: Boolean = true
    override val supportsReceive: Boolean = true

    override suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary> {
        delay(FAKE_DELAY_MILLIS)
        return orders.values
            .filter { order -> order.status == SalesOrderStatus.ARRIVAL_WAITING && order.lines.any { it.sku == sku } }
            .sortedWith(compareBy<SalesOrder> { it.requestedAt }.thenBy { it.soNumber })
            .map { it.toSummary(LocalDate.now(clock)) }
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
                    order.soNumber.contains(word, ignoreCase = true) ||
                    order.lines.any { it.name.contains(word, ignoreCase = true) || it.sku.contains(word, ignoreCase = true) }
            }
            // 요청일은 날짜만 있어서 같은 날이면 나중 번호를 앞에 둔다.
            .sortedWith(compareByDescending<SalesOrder> { it.requestedAt }.thenByDescending { it.soNumber })
        return Page(
            content = matched.drop(page * size).take(size).map { it.toSummary(LocalDate.now(clock)) },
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

    override suspend fun getOrder(soNumber: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        return orders[soNumber] ?: throw orderNotFound()
    }

    override suspend fun createOrder(request: SalesOrderCreateRequest, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        previousResult(idempotencyKey, request)?.let { return it }

        val user = currentUser()
        if (user.tenancyType != TenancyType.BRANCH) {
            throw ApiException(403, ErrorCode.FORBIDDEN, "권한이 없습니다.")
        }
        val skus = request.lines.map { it.sku }
        val today = LocalDate.now(clock)
        // 서버는 빈 줄, 1보다 작은 수량, 200자 넘는 비고, 오늘~60일 뒤를 벗어난 희망일을 막는다.
        // 같은 부품 두 줄도 목업에서는 막는다.
        if (request.lines.isEmpty() || request.lines.any { it.quantity < 1 } ||
            (request.note?.length ?: 0) > MAX_NOTE_LENGTH || skus.toSet().size != skus.size ||
            request.desiredDate.isBefore(today) || request.desiredDate.isAfter(today.plusDays(MAX_DESIRED_DAYS))
        ) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }
        val lines = request.lines.mapIndexed { index, requested ->
            val item = items.find(requested.sku)
                ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
            SalesOrderLine(index + 1, item.sku, item.name, item.unit, item.unitPrice, requested.quantity, null)
        }

        val order = SalesOrder(
            soNumber = "SO-2026-%04d".format(nextOrderNumber++),
            status = SalesOrderStatus.REQUESTED,
            priority = request.priority,
            fromWarehouseCode = SUPPLY_WAREHOUSE_CODE,
            toWarehouseCode = BRANCH_WAREHOUSE_CODE,
            requestedAt = today,
            desiredDate = request.desiredDate,
            approvedAt = null,
            receivedAt = null,
            requestedBy = user.employeeNumber,
            approvedBy = null,
            totalAmount = lines.sumOf { it.unitPrice * it.quantity },
            note = request.note,
            lines = lines,
        )
        save(order, idempotencyKey, request)
        return order
    }

    override suspend fun cancelOrder(soNumber: String, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        previousResult(idempotencyKey, soNumber)?.let { return it }

        val user = currentUser()
        val order = orders[soNumber] ?: throw orderNotFound()
        // 서버와 같은 순서로 막는다. 지점은 직급과 관계없이 본인 요청만, 승인된 발주는 본사만 취소한다.
        if (order.requestedBy != user.employeeNumber || order.status == SalesOrderStatus.APPROVED) {
            throw ApiException(403, ErrorCode.FORBIDDEN, "권한이 없습니다.")
        }
        if (order.status != SalesOrderStatus.REQUESTED) {
            throw ApiException(409, ErrorCode.INVALID_STATUS_TRANSITION, "취소할 수 없는 상태입니다.")
        }
        val updated = order.copy(status = SalesOrderStatus.CANCELED)
        save(updated, idempotencyKey, soNumber)
        return updated
    }

    override suspend fun receive(soNumber: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder {
        delay(FAKE_DELAY_MILLIS)
        previousResult(idempotencyKey, request)?.let { return it }

        val order = orders[soNumber] ?: throw orderNotFound()
        if (order.status != SalesOrderStatus.ARRIVAL_WAITING) {
            throw ApiException(409, ErrorCode.INVALID_STATUS_TRANSITION, "입고할 수 없는 상태입니다.")
        }

        val received = request.lines.associate { it.lineNo to it.receivedQuantity }
        if (received.keys != order.lines.map { it.lineNo }.toSet() || received.values.any { it < 0 }) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }
        val lines = order.lines.map { line ->
            val quantity = received.getValue(line.lineNo)
            if (quantity > line.quantity) {
                throw ApiException(400, ErrorCode.QUANTITY_EXCEEDS_APPROVED, "도착 수량이 승인 수량보다 많습니다.")
            }
            line.copy(receivedQuantity = quantity)
        }
        val hasDiscrepancy = lines.any { it.receivedQuantity != it.quantity }
        if (hasDiscrepancy && request.discrepancyReason == null) {
            throw ApiException(400, ErrorCode.DISCREPANCY_REASON_REQUIRED, "차이 사유를 선택해 주세요.")
        }
        if (request.discrepancyReason == DiscrepancyReason.OTHER && request.memo.isNullOrBlank()) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }

        val updated = order.copy(
            status = SalesOrderStatus.RECEIVED,
            receivedAt = request.receivedDate,
            lines = lines,
        )
        save(updated, idempotencyKey, request)
        inventory.increaseByReceipt(lines)
        return updated
    }

    /** 입고 대기 발주 수. 재고 목업이 홈 요약의 도착 대기 건수로 쓴다. */
    fun arrivalWaitingCount(): Int = orders.values.count { it.status == SalesOrderStatus.ARRIVAL_WAITING }

    /** 같은 키로 처리한 요청이 있으면 그 결과. 키는 같은데 내용이 다르면 IDEMPOTENCY_KEY_REUSED. */
    private fun previousResult(idempotencyKey: String, request: Any): SalesOrder? {
        val (previousRequest, result) = processedRequests[idempotencyKey] ?: return null
        if (previousRequest != request) {
            throw ApiException(409, ErrorCode.IDEMPOTENCY_KEY_REUSED, "같은 요청 키로 다른 내용이 왔습니다.")
        }
        return result
    }

    private fun save(order: SalesOrder, idempotencyKey: String, request: Any) {
        orders[order.soNumber] = order
        processedRequests[idempotencyKey] = request to order
        _orderChanges.tryEmit(Unit)
    }

    private fun currentUser(): User = authRepository.currentUser.value
        ?: throw ApiException(401, ErrorCode.UNAUTHENTICATED, "로그인이 필요합니다.")

    private fun orderNotFound() =
        ApiException(404, ErrorCode.SALES_ORDER_NOT_FOUND, "발주를 찾을 수 없습니다.")

    private fun initialOrders(): List<SalesOrder> = listOf(
        order(
            soNumber = "SO-2026-0001",
            status = SalesOrderStatus.RECEIVED,
            requestedBy = "BR003",
            requestedAt = LocalDate.of(2026, 4, 20),
            desiredDate = LocalDate.of(2026, 4, 25),
            approvedAt = LocalDate.of(2026, 4, 21),
            receivedAt = LocalDate.of(2026, 4, 22),
            note = "정상 도착 완료",
            lines = listOf(
                line(1, "OIL-FLT-001", "오일필터", "EA", 3200, 50, received = 50),
                line(2, "AIR-FLT-002", "에어필터", "EA", 4500, 30, received = 30),
                line(3, "WPR-BLD-24", "와이퍼 블레이드 24인치", "EA", 12000, 20, received = 20),
            ),
        ),
        order(
            soNumber = "SO-2026-0002",
            status = SalesOrderStatus.APPROVED,
            requestedBy = "BR003",
            requestedAt = LocalDate.of(2026, 5, 15),
            desiredDate = LocalDate.of(2026, 5, 20),
            approvedAt = LocalDate.of(2026, 5, 16),
            note = "도착 확인 대기",
            lines = listOf(
                line(1, "BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", 35000, 15),
                line(2, "BRK-FLU-DOT4-1L", "브레이크 액 DOT4 1L", "EA", 6500, 10),
            ),
        ),
        order(
            soNumber = "SO-2026-0003",
            status = SalesOrderStatus.APPROVED,
            requestedBy = "BR002",
            requestedAt = LocalDate.of(2026, 5, 22),
            desiredDate = LocalDate.of(2026, 5, 26),
            approvedAt = LocalDate.of(2026, 5, 23),
            note = "정민수 정비사 모바일 등록 · 도착 확인 대기",
            lines = listOf(
                line(1, "BAT-12V-60", "배터리 12V 60Ah", "EA", 95000, 10),
                line(2, "BRK-PAD-FR-001", "브레이크 패드 (전륜)", "SET", 38500, 8),
            ),
        ),
        order(
            soNumber = "SO-2026-0004",
            status = SalesOrderStatus.REQUESTED,
            requestedBy = "BR003",
            requestedAt = LocalDate.of(2026, 5, 25),
            desiredDate = LocalDate.of(2026, 6, 1),
            priority = SalesOrderPriority.URGENT,
            note = "본사 검토 대기",
            lines = listOf(
                line(1, "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 8500, 30),
            ),
        ),
        order(
            soNumber = "SO-2026-0007",
            status = SalesOrderStatus.REJECTED,
            requestedBy = "BR002",
            requestedAt = LocalDate.of(2026, 5, 19),
            desiredDate = LocalDate.of(2026, 5, 26),
            priority = SalesOrderPriority.URGENT,
            note = null,
            lines = listOf(
                line(1, "ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 8500, 20),
                line(2, "BRK-DSC-FR-001", "브레이크 디스크 (전륜)", "EA", 68000, 10),
            ),
        ).copy(
            rejectReason = RejectReason.OUT_OF_STOCK,
            rejectMemo = "서울 창고 재고가 모자랍니다. 다음 주 입고 뒤 다시 요청해 주세요.",
        ),
        order(
            soNumber = "SO-2026-0008",
            status = SalesOrderStatus.CANCELED,
            requestedBy = "BR002",
            requestedAt = LocalDate.of(2026, 5, 21),
            desiredDate = LocalDate.of(2026, 5, 28),
            note = null,
            lines = listOf(
                line(1, "WSH-FLU-2L", "워셔액 2L", "EA", 4500, 10),
            ),
        ).copy(cancelReason = "부품 단종으로 취소합니다."),
    )

    /** 승인한 발주(승인·입고 완료)는 시드대로 본사 HQ001이 승인했다. 총액은 줄에서 계산한다. */
    private fun order(
        soNumber: String,
        status: SalesOrderStatus,
        requestedBy: String,
        requestedAt: LocalDate,
        desiredDate: LocalDate,
        note: String?,
        lines: List<SalesOrderLine>,
        priority: SalesOrderPriority = SalesOrderPriority.NORMAL,
        approvedAt: LocalDate? = null,
        receivedAt: LocalDate? = null,
    ) = SalesOrder(
        soNumber = soNumber,
        status = status,
        priority = priority,
        fromWarehouseCode = SUPPLY_WAREHOUSE_CODE,
        toWarehouseCode = BRANCH_WAREHOUSE_CODE,
        requestedAt = requestedAt,
        desiredDate = desiredDate,
        approvedAt = approvedAt,
        receivedAt = receivedAt,
        requestedBy = requestedBy,
        approvedBy = if (approvedAt != null) HQ_MANAGER else null,
        totalAmount = lines.sumOf { it.unitPrice * it.quantity },
        note = note,
        lines = lines,
    )

    private fun line(
        lineNo: Int,
        sku: String,
        name: String,
        unit: String,
        unitPrice: Long,
        quantity: Int,
        received: Int? = null,
    ) = SalesOrderLine(lineNo, sku, name, unit, unitPrice, quantity, received)

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
        const val BRANCH_WAREHOUSE_CODE = "WH-BR-001"

        /** 강남지점의 담당 본사 창고(서울 창고) */
        const val SUPPLY_WAREHOUSE_CODE = "WH-HQ-001"
        const val HQ_MANAGER = "HQ001"

        /** 서버 발주 비고: 200자까지 */
        const val MAX_NOTE_LENGTH = 200

        /** 서버 도착 희망일: 오늘부터 60일 뒤까지 */
        const val MAX_DESIRED_DAYS = 60L
    }
}

/**
 * 목록 한 줄로 줄인다. 서버 목록 응답과 같은 값이 되도록 상세에서 계산한다.
 * 서버처럼 입고 대기인데 도착 희망일이 [today]보다 앞이면 지연이다.
 */
internal fun SalesOrder.toSummary(today: LocalDate) = SalesOrderSummary(
    soNumber = soNumber,
    name = lines.firstOrNull()?.name.orEmpty(),
    status = status,
    priority = priority,
    requestedAt = requestedAt,
    desiredDate = desiredDate,
    approvedAt = approvedAt,
    receivedAt = receivedAt,
    delayed = status == SalesOrderStatus.ARRIVAL_WAITING && desiredDate.isBefore(today),
    requestedBy = requestedBy,
    lineCount = lines.size,
    totalQuantity = lines.sumOf { it.quantity },
    totalAmount = totalAmount,
)
