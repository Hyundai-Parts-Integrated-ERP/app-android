package com.allright.app.data.salesorder

import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.RejectReason
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.LocalDate
import java.time.format.DateTimeParseException

// 서버 발주 API의 요청·응답 모양과, 앱 모델로 바꾸는 방법.
// 단위·도착 수량·입고 정보는 서버가 주면 받고, 없으면 빈 값으로 둔다.

/** 목록 한 줄. [name]은 첫 줄 부품 이름이다. */
@Serializable
data class SalesOrderSummaryResponse(
    val soNumber: String,
    val name: String,
    val toWarehouseCode: String,
    val requestedBy: String,
    val status: SalesOrderStatus,
    val priority: SalesOrderPriority,
    val requestedAt: String,
    val desiredDate: String,
    val delayed: Boolean,
    val lineCount: Int,
    val totalQuantity: Long,
    val totalAmount: Long,
    /** 승인 전이면 null */
    val approvedAt: String? = null,
    /** 도착 확인 전이면 null */
    val receivedAt: String? = null,
)

/**
 * 상태별 발주 수. 진행 중([activeCount])은 승인 대기 + 입고 대기다.
 * 서버가 함께 주는 승인 대기·입고 대기·지연 건수는 탭에 쓰지 않아 받지 않는다.
 */
@Serializable
data class SalesOrderKpiResponse(
    val activeCount: Long,
    val receivedCount: Long,
    val canceledCount: Long,
    val rejectedCount: Long,
)

/** 발주 상세·요청 결과 */
@Serializable
data class SalesOrderResponse(
    val soNumber: String,
    val status: SalesOrderStatus,
    val priority: SalesOrderPriority,
    val requestedBy: String,
    val desiredDate: String,
    val fromWarehouseCode: String,
    val toWarehouseCode: String,
    val requestedAt: String,
    val totalAmount: Long,
    val note: String? = null,
    val lines: List<SalesOrderLineResponse> = emptyList(),
    val approvedBy: String? = null,
    val approvedAt: String? = null,
    val receivedAt: String? = null,
    /** MISSING·DAMAGED·OTHER. 모르는 값이면 사유 없이 보여 준다. */
    val discrepancyReasonCode: String? = null,
    val receiveMemo: String? = null,
    /** OUT_OF_STOCK·POLICY_VIOLATION·DUPLICATE_REQUEST·OTHER. 모르는 값이면 기타로 보여 준다. */
    val rejectReasonCode: String? = null,
    val rejectMemo: String? = null,
    /** 지점이 앱에서 취소하면 사유 없이 null이다. */
    val cancelReason: String? = null,
    /** 반려·취소한 사람의 사번과 날짜(Sales #84). 이력이 없는 예전 발주나 이 항목이 없는 서버면 null이다. */
    val rejectedBy: String? = null,
    val rejectedAt: String? = null,
    val canceledBy: String? = null,
    val canceledAt: String? = null,
)

@Serializable
data class SalesOrderLineResponse(
    val lineNo: Int,
    val sku: String,
    val name: String,
    val unitPrice: Long,
    val quantity: Int,
    val unit: String? = null,
    /** 도착 확인 전이면 null */
    val receivedQuantity: Int? = null,
)

/** 발주 요청 본문. 비고가 없으면 본문에서 뺀다. 희망일은 "2026-12-20" 모양이다. */
@Serializable
data class SalesOrderCreateBody(
    val note: String? = null,
    val desiredDate: String,
    val priority: SalesOrderPriority,
    val lines: List<SalesOrderCreateLineBody>,
)

@Serializable
data class SalesOrderCreateLineBody(
    val sku: String,
    val quantity: Int,
)

/**
 * 도착 입고 확인 본문. 승인된 모든 줄을 보낸다.
 * 수신 창고는 빼서 발주의 도착 창고(내 지점)로 받는다. 사유·메모는 없으면 빠진다.
 * 도착일도 뺀다. 서버는 첫 확정이면 오늘, 다시 확정이면 첫 확정 날짜로 받고, 다시 확정할 때 본문이 처음과 같은지 비교한다.
 * 날짜를 보내면 다음 날 다시 확정할 때 처음과 달라져 받지 않는다.
 */
@Serializable
data class SalesOrderReceiveBody(
    val discrepancyReasonCode: String? = null,
    val memo: String? = null,
    val lines: List<SalesOrderReceiveLineBody>,
)

@Serializable
data class SalesOrderReceiveLineBody(
    val lineNo: Int,
    val receivedQuantity: Int,
)

/** 발주 취소 본문. 지점은 사유를 빼도 되어 앱은 빈 본문(`{}`)을 보낸다. */
@Serializable
data class SalesOrderCancelBody(
    val reason: String? = null,
)

fun SalesOrderSummaryResponse.toModel() = SalesOrderSummary(
    soNumber = soNumber,
    name = name,
    status = status,
    priority = priority,
    requestedAt = parseDate(requestedAt),
    desiredDate = parseDate(desiredDate),
    approvedAt = approvedAt?.let(::parseDate),
    receivedAt = receivedAt?.let(::parseDate),
    delayed = delayed,
    requestedBy = requestedBy,
    lineCount = lineCount,
    totalQuantity = totalQuantity.toInt(),
    totalAmount = totalAmount,
)

/** 전체는 네 건수를 더한 값이고, 취소·반려 탭은 두 건수를 더한다. */
fun SalesOrderKpiResponse.toModel() = SalesOrderCounts(
    totalCount = (activeCount + receivedCount + canceledCount + rejectedCount).toInt(),
    activeCount = activeCount.toInt(),
    receivedCount = receivedCount.toInt(),
    closedCount = (canceledCount + rejectedCount).toInt(),
)

fun SalesOrderResponse.toModel() = SalesOrder(
    soNumber = soNumber,
    status = status,
    priority = priority,
    fromWarehouseCode = fromWarehouseCode,
    toWarehouseCode = toWarehouseCode,
    requestedAt = parseDate(requestedAt),
    desiredDate = parseDate(desiredDate),
    approvedAt = approvedAt?.let(::parseDate),
    receivedAt = receivedAt?.let(::parseDate),
    requestedBy = requestedBy,
    approvedBy = approvedBy,
    totalAmount = totalAmount,
    note = note,
    lines = lines.map { line ->
        SalesOrderLine(
            lineNo = line.lineNo,
            sku = line.sku,
            name = line.name,
            unit = line.unit.orEmpty(),
            unitPrice = line.unitPrice,
            quantity = line.quantity,
            receivedQuantity = line.receivedQuantity,
        )
    },
    discrepancyReason = DiscrepancyReason.entries.firstOrNull { it.name == discrepancyReasonCode },
    receiveMemo = receiveMemo?.takeIf { it.isNotBlank() },
    rejectReason = rejectReasonCode?.let { code -> RejectReason.entries.firstOrNull { it.name == code } ?: RejectReason.OTHER },
    rejectMemo = rejectMemo?.takeIf { it.isNotBlank() },
    cancelReason = cancelReason?.takeIf { it.isNotBlank() },
    rejectedBy = rejectedBy,
    rejectedAt = rejectedAt?.let(::parseDate),
    canceledBy = canceledBy,
    canceledAt = canceledAt?.let(::parseDate),
)

/** 앱의 도착 일자는 항상 오늘이라 본문에는 넣지 않는다([SalesOrderReceiveBody]). */
fun ReceiveRequest.toBody() = SalesOrderReceiveBody(
    discrepancyReasonCode = discrepancyReason?.name,
    memo = memo,
    lines = lines.map { SalesOrderReceiveLineBody(it.lineNo, it.receivedQuantity) },
)

fun SalesOrderCreateRequest.toBody() = SalesOrderCreateBody(
    note = note,
    desiredDate = desiredDate.toString(),
    priority = priority,
    lines = lines.map { SalesOrderCreateLineBody(it.sku, it.quantity) },
)

/**
 * 서버 날짜("2026-12-13")를 읽는다. 읽을 수 없으면 응답 모양이 틀린 것으로 보고
 * [SerializationException]을 던져, `apiCall` 안에서 바꿀 때 다른 응답 오류처럼 처리되게 한다.
 */
private fun parseDate(value: String): LocalDate =
    try {
        LocalDate.parse(value)
    } catch (e: DateTimeParseException) {
        throw SerializationException("날짜를 읽을 수 없습니다: $value", e)
    }
