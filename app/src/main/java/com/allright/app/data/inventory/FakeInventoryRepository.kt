package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.Page
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockItemDetail
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.StockSummary
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseStock
import com.allright.app.core.model.WarehouseType
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.data.salesorder.FakeSalesOrderRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 지점 창고 하나와 그 담당 본사 창고, 지점 재고를 메모리에 둔다.
 * 출고하면 재고가 줄고, 발주 도착을 확정하면 재고가 는다. 둘 다 최근 활동 맨 앞에 쌓인다.
 * 앱을 다시 켜면 처음으로 돌아간다.
 *
 * 서버에서 재고 서비스는 홈 요약의 도착 대기 건수를 발주 서비스에 묻고, 발주 서비스는 도착 확정 때
 * 재고 서비스를 부른다. 목업도 서로를 부르므로 한쪽을 [Provider]로 받아 필요할 때 꺼낸다.
 * 부품 분류와 사용 여부는 서버처럼 부품 목업([FakeItemRepository])에서 가져온다.
 */
@Singleton
class FakeInventoryRepository @Inject constructor(
    private val salesOrders: Provider<FakeSalesOrderRepository>,
    private val items: FakeItemRepository,
) : InventoryRepository {

    private val warehouse = Warehouse("WH-BR-001", "서울 강남지점", WarehouseType.BRANCH, "WH-HQ-001", active = true)

    /** 강남지점의 담당 본사 창고. 서버처럼 창고 목록에 함께 준다. */
    private val supplyWarehouse = Warehouse("WH-HQ-001", "서울 창고", WarehouseType.HQ, null, active = true)

    /** 부품 코드 -> 재고. 시드 `WH-BR-001`의 9종에 확인용 부품 2종을 더했다. */
    private val stocks = mutableMapOf(
        "BRK-PAD-RR-001" to stock("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "SET", quantity = 12, safetyStock = 10),
        "HMC-EN-10042" to stock("HMC-EN-10042", "엔진오일 필터", "EA", quantity = 8, safetyStock = 5),
        "ENG-OIL-5W30-1L" to stock("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", quantity = 0, safetyStock = 20),
        "BRK-PAD-FR-001" to stock("BRK-PAD-FR-001", "브레이크 패드 (전륜)", "SET", quantity = 8, safetyStock = 10),
        "BRK-FLU-DOT4-1L" to stock("BRK-FLU-DOT4-1L", "브레이크 액 DOT4 1L", "EA", quantity = 22, safetyStock = 15),
        "BAT-12V-60" to stock("BAT-12V-60", "배터리 12V 60Ah", "EA", quantity = 5, safetyStock = 8),
        "OIL-FLT-001" to stock("OIL-FLT-001", "오일필터", "EA", quantity = 45, safetyStock = 25),
        "AIR-FLT-002" to stock("AIR-FLT-002", "에어필터", "EA", quantity = 28, safetyStock = 20),
        "WPR-BLD-24" to stock("WPR-BLD-24", "와이퍼 블레이드 24인치", "EA", quantity = 18, safetyStock = 15),
        "WSH-FLU-2L" to stock("WSH-FLU-2L", "워셔액 2L", "EA", quantity = 38, safetyStock = 20),
        // 사용이 중지됐지만 재고가 남은 부품. 시드에는 없고 비활성 표시를 확인하려고 둔다.
        "OIL-FLT-OLD-01" to stock("OIL-FLT-OLD-01", "구형 오일 필터", "EA", quantity = 2, safetyStock = 0),
    )

    /** 최신순 재고 변동 */
    private val movements = initialMovements().toMutableList()
    private var nextMovementId = 9908L

    /** 처리한 출고. 같은 키로 다시 오면 처음 결과를 돌려준다. */
    private val processedOutbounds = mutableMapOf<String, FieldOutboundResult>()

    private val _stockChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val stockChanges: Flow<Unit> = _stockChanges.asSharedFlow()

    override fun notifyStockChanged() {
        _stockChanges.tryEmit(Unit)
    }

    override suspend fun getMobileSummary(): MobileSummary {
        delay(FAKE_DELAY_MILLIS)
        return MobileSummary(
            awaitingReceiptCount = salesOrders.get().arrivalWaitingCount(),
            lowStockSkuCount = stocks.values.count { it.currentQuantity < it.safetyStock },
            recentMovements = movements.toList(),
        )
    }

    override suspend fun getWarehouses(): List<Warehouse> {
        delay(FAKE_DELAY_MILLIS)
        return listOf(warehouse, supplyWarehouse).sortedBy { it.code }
    }

    override suspend fun getStock(sku: String, warehouseCode: String): Stock {
        delay(FAKE_DELAY_MILLIS)
        if (warehouseCode != warehouse.code) throw warehouseNotFound()
        stocks[sku]?.let { return it.withItemActive() }
        // 서버처럼 재고 행이 없는 부품은 수량 0으로 준다. 안전재고는 부품 기본값을 쓴다.
        val item = items.find(sku) ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
        return stock(item.sku, item.name, item.unit, quantity = 0, safetyStock = item.safetyStock).withItemActive()
    }

    override suspend fun getStocks(
        keyword: String,
        statuses: Set<StockStatus>,
        page: Int,
        size: Int,
    ): Page<Stock> {
        delay(FAKE_DELAY_MILLIS)
        val word = keyword.trim()
        val matched = stocks.values
            .filter { word.isEmpty() || it.sku.contains(word, ignoreCase = true) || it.itemName.contains(word) }
            .filter { statuses.isEmpty() || it.status in statuses }
            .sortedWith(compareBy<Stock> { it.currentQuantity }.thenBy { it.sku })
            .map { it.withItemActive() }
        return matched.toPage(page, size)
    }

    override suspend fun getStockSummary(): StockSummary {
        delay(FAKE_DELAY_MILLIS)
        return StockSummary(
            totalSku = stocks.size,
            lowStockCount = stocks.values.count { it.status == StockStatus.LOW },
            outOfStockCount = stocks.values.count { it.status == StockStatus.OUT },
        )
    }

    override suspend fun getStockItemDetail(sku: String): StockItemDetail {
        delay(FAKE_DELAY_MILLIS)
        val item = items.find(sku) ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
        val stock = stocks[sku]
        return StockItemDetail(
            sku = item.sku,
            itemName = item.name,
            category = item.category,
            unit = item.unit,
            itemActive = item.active,
            warehouses = listOfNotNull(
                stock?.let {
                    WarehouseStock(
                        warehouseCode = it.warehouseCode,
                        warehouseName = it.warehouseName,
                        currentQuantity = it.currentQuantity,
                        availableQuantity = it.availableQuantity,
                        safetyStock = it.safetyStock,
                    )
                },
            ),
            recentMovements = movements.filter { it.sku == sku }.take(RECENT_MOVEMENT_COUNT),
        )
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
        if (items.find(request.sku)?.active == false) {
            throw ApiException(400, ErrorCode.INACTIVE_ITEM, "사용이 중지된 부품입니다.")
        }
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

    /**
     * 발주 도착 확정으로 지점 재고를 늘리고 줄마다 입고 기록을 남긴다.
     * 서버에서는 발주 서비스가 부르는 내부 API `POST /internal/stocks/increase` (Inventory 트래커 #1)다.
     */
    fun increaseByReceipt(lines: List<SalesOrderLine>) {
        val now = OffsetDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        val received = lines.filter { (it.receivedQuantity ?: 0) > 0 }
        val newMovements = received.map { line ->
            val quantity = line.receivedQuantity ?: 0
            val stock = stocks[line.sku] ?: stock(line.sku, line.name, line.unit, quantity = 0, safetyStock = 0)
            stocks[line.sku] = stock.copy(
                currentQuantity = stock.currentQuantity + quantity,
                availableQuantity = stock.availableQuantity + quantity,
                version = stock.version + 1,
            )
            StockMovement(
                id = nextMovementId++,
                occurredAt = now,
                type = StockMovementType.INBOUND,
                quantity = quantity,
                sku = line.sku,
                itemName = line.name,
                unit = line.unit,
            )
        }
        movements.addAll(0, newMovements)
        _stockChanges.tryEmit(Unit)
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

    /** 서버처럼 부품 사용 여부는 부품 목업에서 가져와 붙인다. */
    private fun Stock.withItemActive(): Stock = copy(itemActive = items.find(sku)?.active ?: true)

    /** 서버 페이지 응답처럼 [page]번째 묶음만 자른다. 범위를 벗어나면 빈 목록이다. */
    private fun <T> List<T>.toPage(page: Int, size: Int): Page<T> {
        val from = (page * size).coerceAtMost(this.size)
        val to = (from + size).coerceAtMost(this.size)
        return Page(
            content = subList(from, to),
            page = page,
            size = size,
            totalElements = this.size.toLong(),
            totalPages = (this.size + size - 1) / size,
        )
    }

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
                sku = "BRK-PAD-RR-001",
                itemName = "브레이크 패드 (후륜)",
                unit = "SET",
            ),
        )
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L

        /** 화면 정의서 M-INVENTORY: 부품 상세의 최근 이동 5건 */
        const val RECENT_MOVEMENT_COUNT = 5
    }
}
