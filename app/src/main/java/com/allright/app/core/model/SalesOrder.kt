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
        /** 지점이 도착을 확인할 상태. 팀이 출고(SHIPPED) 없는 3단계로 정해서 승인이 곧 입고 대기다. */
        val ARRIVAL_WAITING = APPROVED
    }
}

/** 발주 긴급도. 발주 하나에 하나를 정한다. */
enum class SalesOrderPriority { NORMAL, URGENT }

/** 본사가 발주를 반려한 사유. 서버 `rejectReasonCode`(Sales 트래커 #8)와 같다. 기타(OTHER)면 본사 메모가 있다. */
enum class RejectReason { OUT_OF_STOCK, POLICY_VIOLATION, DUPLICATE_REQUEST, OTHER }

/**
 * 발주 목록 한 줄. 서버 발주 목록 응답에서 앱이 쓰는 항목만 담는다.
 *
 * @property representativeItemName 첫 줄 부품 이름. 카드 제목 "배터리 12V 60Ah 외 1건"에 쓴다.
 * @property statusChangedAt 승인·반려·취소·입고된 때. 요청 상태면 null이다.
 */
data class SalesOrderSummary(
    val soNo: String,
    val status: SalesOrderStatus,
    val priority: SalesOrderPriority,
    val requestedByName: String,
    val requestedAt: OffsetDateTime,
    val desiredDate: LocalDate?,
    val representativeItemName: String,
    val lineCount: Int,
    val totalQuantity: Int,
    val statusChangedAt: OffsetDateTime?,
)

/**
 * 탭에 붙이는 상태별 발주 수. 자기 지점 기준이다.
 *
 * @property activeCount 진행 중(승인 대기 + 입고 대기)
 * @property closedCount 취소 + 반려
 */
data class SalesOrderCounts(
    val totalCount: Int,
    val activeCount: Int,
    val receivedCount: Int,
    val closedCount: Int,
)

/** 발주 상세. 서버 발주 상세 응답에서 앱이 쓰는 항목만 담는다. 이름은 화면에 바로 보여 주는 값이다. */
data class SalesOrder(
    val soNo: String,
    val status: SalesOrderStatus,
    val priority: SalesOrderPriority,
    /** 도착 희망일. 요청할 때 고르지 않았으면 null */
    val desiredDate: LocalDate?,
    /** 부품을 받을 지점 창고 */
    val receivingWarehouseCode: String,
    /** 부품을 보내는 본사 창고. 승인하면 요청 지점의 담당 창고로 정해지고, 그 전에는 null이다. */
    val shippingWarehouseCode: String?,
    val shippingWarehouseName: String?,
    /** 지점이 본사에 남긴 말 */
    val memo: String?,
    /** 요청자 사번. 직원은 본인 요청만 취소할 수 있어서 비교에 쓴다. */
    val requestedBy: String,
    val requestedByName: String,
    val requestedAt: OffsetDateTime,
    val approvedByName: String?,
    val approvedAt: OffsetDateTime?,
    val rejectedByName: String?,
    val rejectedAt: OffsetDateTime?,
    val rejectReason: RejectReason?,
    /** 본사가 반려하면서 남긴 말 */
    val rejectMemo: String?,
    val canceledByName: String?,
    val canceledAt: OffsetDateTime?,
    val receivedByName: String?,
    val receivedDate: LocalDate?,
    /** 도착 수량이 승인 수량과 달랐던 사유 */
    val discrepancyReason: DiscrepancyReason?,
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
    /** 승인 수량. 본사는 수량을 고치지 않아서 요청 수량과 같다. 승인 전이면 null */
    val approvedQuantity: Int?,
    /** 도착 확인 전이면 null */
    val receivedQuantity: Int?,
)

/** 발주 요청. 요청 지점과 요청자는 서버가 로그인 정보로 채운다. */
data class SalesOrderCreateRequest(
    val receivingWarehouseCode: String,
    val desiredDate: LocalDate?,
    val priority: SalesOrderPriority,
    val memo: String?,
    val lines: List<SalesOrderCreateLine>,
)

/** 요청할 부품 한 줄. */
data class SalesOrderCreateLine(
    val sku: String,
    val quantity: Int,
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
