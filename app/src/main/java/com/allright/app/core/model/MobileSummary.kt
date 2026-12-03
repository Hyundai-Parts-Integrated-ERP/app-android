package com.allright.app.core.model

/**
 * 모바일 홈 요약. 홈에 필요한 값을 한 번에 받는다.
 *
 * @property awaitingReceiptCount 도착 대기 건수. 발주 서비스가 응답하지 않으면 null이다.
 * @property lowStockSkuCount 안전재고 미만 부품 수. 홈에는 아직 표시하지 않는다.
 * @property recentMovements 내 최근 재고 변동. 최신순이다.
 */
data class MobileSummary(
    val awaitingReceiptCount: Int?,
    val lowStockSkuCount: Int?,
    val recentMovements: List<StockMovement>,
)
