package com.allright.app.core.model

import java.time.LocalDate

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

/** 발주 긴급도. 서버는 요청에서 빼면 일반(NORMAL)으로 저장한다. */
enum class SalesOrderPriority {
    NORMAL,
    URGENT,
}

/**
 * 발주 목록 한 줄. 서버 목록 응답과 같은 항목이다.
 *
 * @property name 첫 줄 부품 이름. 카드 제목에 쓴다.
 * @property requestedBy 요청자 사번
 * @property desiredDate 도착 희망일
 * @property approvedAt 승인일. 승인 전이면 null
 * @property receivedAt 입고일. 도착 확인 전이면 null
 * @property delayed 입고 대기인데 도착 희망일이 지났으면 true
 * @property lineCount 부품 줄 수(종류 수)
 * @property totalAmount 줄마다 단가 × 수량을 더한 값(원)
 */
data class SalesOrderSummary(
    val soNumber: String,
    val name: String,
    val status: SalesOrderStatus,
    val priority: SalesOrderPriority,
    val requestedAt: LocalDate,
    val desiredDate: LocalDate,
    val approvedAt: LocalDate?,
    val receivedAt: LocalDate?,
    val delayed: Boolean,
    val requestedBy: String,
    val lineCount: Int,
    val totalQuantity: Int,
    val totalAmount: Long,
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

/**
 * 발주. 서버 발주 응답과 같은 항목을 담는다. 열은 시드 `sales_orders.csv`와 같다.
 *
 * @property fromWarehouseCode 부품을 보내는 본사 창고. 요청 지점의 담당 창고로 요청할 때 정해진다.
 * @property toWarehouseCode 부품을 받을 지점 창고(요청 지점)
 * @property requestedBy 요청자 사번. 직원은 본인 요청만 취소할 수 있어서 비교에 쓴다.
 * @property approvedBy 승인한 본사 사번. 승인 전이면 null
 * @property desiredDate 도착 희망일
 * @property totalAmount 줄마다 단가 × 수량을 더한 값(원)
 * @property note 지점이 본사에 남긴 비고
 * @property discrepancyReason 도착 수량이 승인 수량과 달랐을 때의 사유. 차이가 없거나 입고 전이면 null
 * @property receiveMemo 도착 확인 때 남긴 메모
 * @property rejectReason 본사가 반려한 사유. 반려되지 않았으면 null
 * @property rejectMemo 반려할 때 본사가 남긴 메모. 없으면 null
 * @property cancelReason 취소 사유. 취소되지 않았거나 지점이 사유 없이 취소했으면 null
 * @property rejectedBy 반려한 본사 사번. 반려 이력이 없는 예전 발주나 이 항목을 주지 않는 서버면 null
 * @property rejectedAt 반려일
 * @property canceledBy 취소한 사람의 사번. 지점 직원이 직접 취소했으면 그 사람이다.
 * @property canceledAt 취소일
 */
data class SalesOrder(
    val soNumber: String,
    val status: SalesOrderStatus,
    val priority: SalesOrderPriority,
    val fromWarehouseCode: String,
    val toWarehouseCode: String,
    val requestedAt: LocalDate,
    val desiredDate: LocalDate,
    val approvedAt: LocalDate?,
    val receivedAt: LocalDate?,
    val requestedBy: String,
    val approvedBy: String?,
    val totalAmount: Long,
    val note: String?,
    val lines: List<SalesOrderLine>,
    val discrepancyReason: DiscrepancyReason? = null,
    val receiveMemo: String? = null,
    val rejectReason: RejectReason? = null,
    val rejectMemo: String? = null,
    val cancelReason: String? = null,
    val rejectedBy: String? = null,
    val rejectedAt: LocalDate? = null,
    val canceledBy: String? = null,
    val canceledAt: LocalDate? = null,
)

/**
 * 발주 부품 한 줄. 열은 시드 `sales_order_lines.csv`와 같다.
 * 본사는 수량을 고치지 않고 승인해서 [quantity]가 곧 승인 수량이다.
 *
 * @property name 요청할 때의 부품 이름
 * @property unit 수량 단위. 서버가 주지 않으면 빈 값
 * @property unitPrice 요청할 때의 단가(원)
 * @property receivedQuantity 도착 확인한 수량(시드 `fulfilled_quantity`). 도착 확인 전이면 null
 */
data class SalesOrderLine(
    val lineNo: Int,
    val sku: String,
    val name: String,
    val unit: String,
    val unitPrice: Long,
    val quantity: Int,
    val receivedQuantity: Int?,
)

/** 발주 요청. 요청 지점·요청자·창고는 서버가 로그인 정보로 채운다. */
data class SalesOrderCreateRequest(
    /** 200자까지 */
    val note: String?,
    /** 오늘부터 60일 뒤까지 */
    val desiredDate: LocalDate,
    val priority: SalesOrderPriority,
    val lines: List<SalesOrderCreateLine>,
)

/** 요청할 부품 한 줄. */
data class SalesOrderCreateLine(
    val sku: String,
    val quantity: Int,
)

/** 본사가 발주를 반려한 사유. 기타(OTHER)면 본사가 메모를 꼭 남긴다. */
enum class RejectReason {
    OUT_OF_STOCK,
    POLICY_VIOLATION,
    DUPLICATE_REQUEST,
    OTHER,
}

/** 도착 수량이 요청 수량과 다를 때의 사유. 기타(OTHER)면 메모가 필요하다. */
enum class DiscrepancyReason {
    MISSING,
    DAMAGED,
    OTHER,
}

/**
 * 도착 입고 확인 요청. 발주의 모든 줄을 한 번에 보낸다.
 * 화면 정의서 SO-06 항목(도착 일자, 차이 사유, 메모)이다. 도착 일자는 항상 오늘이라 서버 본문에는 넣지 않는다.
 */
data class ReceiveRequest(
    val receivedDate: LocalDate,
    /** 도착 수량이 다른 줄이 하나라도 있으면 필요하다. */
    val discrepancyReason: DiscrepancyReason?,
    val memo: String?,
    val lines: List<ReceiveLine>,
)

/** 줄별 도착 수량. */
data class ReceiveLine(
    val lineNo: Int,
    val receivedQuantity: Int,
)
