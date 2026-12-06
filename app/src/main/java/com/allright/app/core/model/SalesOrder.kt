package com.allright.app.core.model

import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * 지점 발주 상태. 출고 단계 없이 요청 -> 승인 -> 입고 완료로 간다.
 * 승인된 발주가 지점에서 도착을 기다리는 "입고 대기"다.
 */
enum class SalesOrderStatus {
    REQUESTED,
    APPROVED,
    REJECTED,
    RECEIVED,
    CANCELED;

    companion object {
        /** 지점이 도착을 확인할 상태. 팀 API 예시는 SHIPPED라 서버 연결 때 이 값만 확인한다. */
        val ARRIVAL_WAITING = APPROVED
    }
}

/** 발주 목록 한 줄. 서버 발주 목록 응답에서 앱이 쓰는 항목만 담는다. */
data class SalesOrderSummary(
    val soNo: String,
    val status: SalesOrderStatus,
    val requestedAt: OffsetDateTime,
    val lineCount: Int,
    val totalQuantity: Int,
)

/** 발주 상세. 서버 발주 상세 응답에서 앱이 쓰는 항목만 담는다. */
data class SalesOrder(
    val soNo: String,
    val status: SalesOrderStatus,
    /** 부품을 받을 지점 창고 */
    val receivingWarehouseCode: String,
    /** 부품을 보내는 본사 창고 */
    val shippingWarehouseCode: String,
    val requestedAt: OffsetDateTime,
    val approvedAt: OffsetDateTime?,
    val receivedDate: LocalDate?,
    val lines: List<SalesOrderLine>,
    /** 같은 발주를 여러 사람이 동시에 바꾸는지 서버가 확인할 때 쓰는 번호 */
    val version: Long,
)

/** 발주 부품 한 줄. */
data class SalesOrderLine(
    val lineId: Long,
    val sku: String,
    val itemName: String,
    val unit: String,
    val requestedQuantity: Int,
    /** 승인 전이면 null */
    val approvedQuantity: Int?,
    /** 도착 확인 전이면 null */
    val receivedQuantity: Int?,
)

/** 도착 수량이 승인 수량과 다를 때의 사유. 기타(OTHER)면 메모가 필요하다. */
enum class DiscrepancyReason {
    MISSING,
    DAMAGED,
    OTHER,
}

/** 도착 입고 확인 요청. 발주의 모든 줄을 한 번에 보낸다. */
data class ReceiveRequest(
    val receivingWarehouseCode: String,
    val receivedDate: LocalDate,
    /** 도착 수량이 다른 줄이 하나라도 있으면 필요하다. */
    val discrepancyReason: DiscrepancyReason?,
    val memo: String?,
    val lines: List<ReceiveLine>,
    val version: Long,
)

/** 줄별 도착 수량. */
data class ReceiveLine(
    val lineId: Long,
    val receivedQuantity: Int,
)
