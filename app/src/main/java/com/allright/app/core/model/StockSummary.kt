package com.allright.app.core.model

/**
 * 재고 요약. 서버 재고 KPI 응답에서 앱이 쓰는 항목만 담는다.
 * 모두 행 수가 아니라 부품(SKU) 수다.
 */
data class StockSummary(
    val totalSku: Int,
    val lowStockCount: Int,
    val outOfStockCount: Int,
)
