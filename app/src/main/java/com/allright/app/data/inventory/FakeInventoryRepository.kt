package com.allright.app.data.inventory

import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import kotlinx.coroutines.delay
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 서버 없이 화면을 만들기 위한 목업 저장소. 시각은 지금을 기준으로 만든다. */
@Singleton
class FakeInventoryRepository @Inject constructor() : InventoryRepository {

    override suspend fun getMobileSummary(): MobileSummary {
        delay(FAKE_DELAY_MILLIS)
        val now = OffsetDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        return MobileSummary(
            awaitingReceiptCount = 2,
            lowStockSkuCount = 3,
            recentMovements = listOf(
                StockMovement(
                    id = 9907,
                    occurredAt = now.minusHours(1),
                    type = StockMovementType.INBOUND,
                    quantity = 60,
                    sku = "HMC-EN-10331",
                    itemName = "에어 클리너 카트리지",
                    unit = "EA",
                ),
                StockMovement(
                    id = 9906,
                    occurredAt = now.minusDays(1).withHour(17).withMinute(22),
                    type = StockMovementType.OUTBOUND,
                    quantity = -4,
                    sku = "HMC-EN-10042",
                    itemName = "엔진오일 필터",
                    unit = "EA",
                ),
                StockMovement(
                    id = 9905,
                    occurredAt = now.minusDays(3).withHour(11).withMinute(8),
                    type = StockMovementType.INBOUND,
                    quantity = 30,
                    sku = "HMC-BR-20817",
                    itemName = "브레이크 패드 (후륜)",
                    unit = "SET",
                ),
            ),
        )
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
    }
}
