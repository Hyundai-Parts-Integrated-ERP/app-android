package com.allright.app.core.model

/** 창고 하나에 있는 부품 하나의 재고. 서버 재고 목록·단건 현재고 응답과 같은 항목을 담는다. */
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
    /** false면 사용이 중지된 부품이다. 남은 재고와 이력은 볼 수 있다. */
    val itemActive: Boolean = true,
) {
    /** 재고 상태. 수량이 바뀌어도 맞도록 저장하지 않고 계산한다. */
    val status: StockStatus
        get() = StockStatus.of(currentQuantity, safetyStock)
}

/** 재고 상태. 서버와 같이 현재고로 판단한다(가용 재고 아님). */
enum class StockStatus {
    NORMAL,
    /** 0 < 현재고 < 안전재고 */
    LOW,
    /** 현재고 0 */
    OUT;

    companion object {
        fun of(currentQuantity: Int, safetyStock: Int): StockStatus = when {
            currentQuantity <= 0 -> OUT
            currentQuantity < safetyStock -> LOW
            else -> NORMAL
        }
    }
}
