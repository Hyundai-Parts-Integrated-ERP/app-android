package com.allright.app.core.model

/** 창고 하나에 있는 부품 하나의 재고. 서버 단건 현재고 응답과 같은 항목을 담는다. */
data class Stock(
    val sku: String,
    val itemName: String,
    val unit: String,
    val warehouseCode: String,
    val warehouseName: String,
    val currentQuantity: Int,
    /** 예약을 뺀 지금 꺼내 쓸 수 있는 수량. 출고는 이 수량까지만 된다. */
    val availableQuantity: Int,
    val safetyStock: Int,
    /** 같은 재고를 여러 사람이 동시에 바꾸는지 서버가 확인할 때 쓰는 번호 */
    val version: Long,
)
