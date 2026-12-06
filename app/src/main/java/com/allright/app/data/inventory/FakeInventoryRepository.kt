package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseType
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 지점 창고 하나와 재고를 메모리에 둔다.
 * 출고하면 재고가 줄고 최근 활동 맨 앞에 쌓인다. 앱을 다시 켜면 처음으로 돌아간다.
 */
@Singleton
class FakeInventoryRepository @Inject constructor() : InventoryRepository {

    private val warehouse = Warehouse("WH-BR-001", "서울 강남지점", WarehouseType.BRANCH, active = true)

    /** 부품 코드 → 재고 */
    private val stocks = mutableMapOf(
        "BRK-PAD-RR-001" to stock("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", quantity = 12, safetyStock = 10),
        "HMC-EN-10042" to stock("HMC-EN-10042", "엔진오일 필터", "EA", quantity = 8, safetyStock = 5),
        "ENG-OIL-5W30-1L" to stock("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", quantity = 0, safetyStock = 50),
    )

    /** 최신순 재고 변동 */
    private val movements = initialMovements().toMutableList()
    private var nextMovementId = 9908L

    /** 처리한 출고. 같은 키로 다시 오면 처음 결과를 돌려준다. */
    private val processedOutbounds = mutableMapOf<String, FieldOutboundResult>()

    private val _stockChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val stockChanges: Flow<Unit> = _stockChanges.asSharedFlow()

    override suspend fun getMobileSummary(): MobileSummary {
        delay(FAKE_DELAY_MILLIS)
        return MobileSummary(
            awaitingReceiptCount = 2,
            lowStockSkuCount = stocks.values.count { it.currentQuantity < it.safetyStock },
            recentMovements = movements.toList(),
        )
    }

    override suspend fun getWarehouses(): List<Warehouse> {
        delay(FAKE_DELAY_MILLIS)
        return listOf(warehouse)
    }

    override suspend fun getStock(sku: String, warehouseCode: String): Stock {
        delay(FAKE_DELAY_MILLIS)
        if (warehouseCode != warehouse.code) throw warehouseNotFound()
        return stocks[sku] ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
    }

    override suspend fun fieldOutbound(
        request: FieldOutboundRequest,
        idempotencyKey: String,
    ): FieldOutboundResult {
        delay(FAKE_DELAY_MILLIS)
        processedOutbounds[idempotencyKey]?.let { return it }

        if (request.warehouseCode != warehouse.code) throw warehouseNotFound()
        val stock = stocks[request.sku]
            ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
        if (request.quantity < 1 || (request.usageReason == UsageReason.OTHER && request.memo.isNullOrBlank())) {
            throw ApiException(400, ErrorCode.VALIDATION_ERROR, "입력값을 확인해 주세요.")
        }
        if (request.quantity > stock.availableQuantity) {
            throw ApiException(409, ErrorCode.INSUFFICIENT_STOCK, "재고가 부족합니다.")
        }

        val updated = stock.copy(
            currentQuantity = stock.currentQuantity - request.quantity,
            availableQuantity = stock.availableQuantity - request.quantity,
            version = stock.version + 1,
        )
        stocks[request.sku] = updated
        val movement = StockMovement(
            id = nextMovementId++,
            occurredAt = OffsetDateTime.now().truncatedTo(ChronoUnit.MINUTES),
            type = StockMovementType.OUTBOUND,
            quantity = -request.quantity,
            sku = request.sku,
            itemName = stock.itemName,
            unit = stock.unit,
        )
        movements.add(0, movement)

        val result = FieldOutboundResult(stock = updated, movement = movement)
        processedOutbounds[idempotencyKey] = result
        _stockChanges.tryEmit(Unit)
        return result
    }

    private fun stock(sku: String, itemName: String, unit: String, quantity: Int, safetyStock: Int) = Stock(
        sku = sku,
        itemName = itemName,
        unit = unit,
        warehouseCode = warehouse.code,
        warehouseName = warehouse.name,
        currentQuantity = quantity,
        availableQuantity = quantity,
        safetyStock = safetyStock,
        version = 0,
    )

    private fun warehouseNotFound() =
        ApiException(404, ErrorCode.WAREHOUSE_NOT_FOUND, "창고를 찾을 수 없습니다.")

    private fun initialMovements(): List<StockMovement> {
        val now = OffsetDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        return listOf(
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
        )
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
    }
}
