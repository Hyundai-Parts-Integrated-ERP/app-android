package com.allright.app.core.model

import java.time.OffsetDateTime

/** 재고 변동 한 건. 서버 재고 이력 응답과 같은 항목을 담는다. */
data class StockMovement(
    val id: Long,
    val occurredAt: OffsetDateTime,
    val type: StockMovementType,
    /** 늘면 양수, 줄면 음수. */
    val quantity: Int,
    val sku: String,
    val itemName: String,
    /** 수량 단위(EA, SET 등). 서버 명세에 아직 없어서 비어 있을 수 있다. */
    val unit: String? = null,
)

/** 재고 변동 종류. 입고, 출고, 조정, 창고 간 이동. */
enum class StockMovementType {
    INBOUND,
    OUTBOUND,
    ADJUST,
    TRANSFER,
}
