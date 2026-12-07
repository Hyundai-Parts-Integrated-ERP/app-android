package com.allright.app.core.model

/** 부품 하나의 창고별 재고와 최근 이동. 서버 부품별 창고 재고 응답과 같은 항목을 담는다. */
data class StockItemDetail(
    val sku: String,
    val itemName: String,
    val category: String,
    val unit: String,
    /** false면 사용이 중지된 부품이다. */
    val itemActive: Boolean,
    /** 볼 수 있는 창고의 재고. 지점 직원에게는 자기 지점 창고만 온다. 재고가 없으면 비어 있다. */
    val warehouses: List<WarehouseStock>,
    /** 최신순 최대 5건. 다른 직원이 처리한 이동도 들어 있다. */
    val recentMovements: List<StockMovement>,
)

/** 창고 하나의 재고. */
data class WarehouseStock(
    val warehouseCode: String,
    val warehouseName: String,
    val currentQuantity: Int,
    val availableQuantity: Int,
    val safetyStock: Int,
) {
    val status: StockStatus
        get() = StockStatus.of(currentQuantity, safetyStock)
}
