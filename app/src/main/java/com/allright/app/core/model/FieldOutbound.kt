package com.allright.app.core.model

/** 현장 사용 출고 사유. 기타(OTHER)면 메모가 필요하다. */
enum class UsageReason {
    REPAIR,
    REPLACEMENT,
    INSPECTION,
    OTHER
}

/** 현장 사용 출고 요청. */
data class FieldOutboundRequest (
    val sku: String,
    val warehouseCode: String,
    val quantity: Int,
    val usageReason: UsageReason,
    /** 차량번호나 작업지시 번호. 없으면 null. */
    val workOrderNo: String?,
    val memo: String?,
)

/** 출고 결과. 줄어든 뒤의 재고와 새로 생긴 재고 변동을 함께 받는다. */
data class FieldOutboundResult (
    val stock: Stock,
    val movement: StockMovement,
)
