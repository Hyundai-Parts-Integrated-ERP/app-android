package com.allright.app.core.model

import java.time.OffsetDateTime

/**
 * 내 작업 이력 한 건. 로그인한 사람이 직접 처리한 재고 이동이다.
 * 홈·재고 상세의 [StockMovement]보다 창고, 출처, 사유, 메모를 더 담는다.
 */
data class WorkLogEntry(
    val id: Long,
    val occurredAt: OffsetDateTime,
    val type: StockMovementType,
    /** 늘면 양수, 줄면 음수. */
    val quantity: Int,
    val sku: String,
    val itemName: String,
    /** 부품 서비스에서 찾지 못하면 null */
    val unit: String?,
    val warehouseName: String,
    val source: MovementSource,
    /** 발주 번호(SO-…)나 현장 처리 번호(FO-…, FI-…). 없으면 null */
    val sourceNo: String?,
    /** 현장 출고의 사용 사유. 현장 출고가 아니면 null */
    val usageReason: UsageReason?,
    val memo: String?,
)

/** 재고 이동이 생긴 곳(서버 `sourceType`). */
enum class MovementSource {
    PURCHASE_ORDER,
    SALES_ORDER,
    ADJUSTMENT,
    FIELD_OUTBOUND,
    FIELD_INBOUND,
}
