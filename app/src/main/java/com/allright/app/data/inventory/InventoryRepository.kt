package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.Page
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockItemDetail
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.StockSummary
import com.allright.app.core.model.Warehouse
import com.allright.app.core.network.ApiException
import kotlinx.coroutines.flow.Flow

/** 재고 조회와 현장 출고. 실패하면 [ApiException]을 던진다. */
interface InventoryRepository {

    /** 이 앱에서 재고를 바꾸면(출고 등) 한 번씩 알린다. 홈처럼 재고를 보여 주는 화면이 다시 불러올 때 쓴다. */
    val stockChanges: Flow<Unit>

    /** 다른 서버를 거쳐 재고가 바뀌었을 때(Sales 도착 입고) 부른다. [stockChanges]로 한 번 알린다. */
    fun notifyStockChanged()

    /** `GET /api/v1/inventory/mobile/summary` (Inventory 트래커 #23). 자기 지점 기준이다. */
    suspend fun getMobileSummary(): MobileSummary

    /**
     * `GET /api/v1/inventory/warehouses` (Inventory 트래커 #4). 서버는 소속과 관계없이 창고 전체를 코드 순으로 준다.
     * 본사 창고 이름(발주의 출고 창고 등)도 여기서 찾는다.
     */
    suspend fun getWarehouses(): List<Warehouse>

    /** `GET /api/v1/inventory/stocks/{sku}/{warehouseCode}` (Inventory 트래커 #12). 재고가 없으면 수량 0으로 온다. */
    suspend fun getStock(sku: String, warehouseCode: String): Stock

    /**
     * `GET /api/v1/inventory/stocks` (Inventory 트래커 #3). 서버가 자기 지점 창고 재고만 준다.
     * [keyword]는 부품 코드 부분 일치다(서버가 부품명 검색을 아직 지원하지 않음. 목업은 부품명도 찾는다).
     * [statuses]가 비어 있으면 모든 상태고, 서버는 상태를 하나만 거를 수 있다.
     * 현재고가 적은 순(`sort=currentQuantity,asc`)이고 [page]는 0부터 센다.
     */
    suspend fun getStocks(keyword: String, statuses: Set<StockStatus>, page: Int, size: Int): Page<Stock>

    /** `GET /api/v1/inventory/stocks/summary` (Inventory 트래커 #10). 자기 지점 기준 부족·없음 부품 수. */
    suspend fun getStockSummary(): StockSummary

    /**
     * `GET /api/v1/inventory/stocks/items/{sku}` (Inventory 트래커 #11).
     * 창고별 재고와 최근 이동 5건. 없는 부품이면 ITEM_NOT_FOUND.
     */
    suspend fun getStockItemDetail(sku: String): StockItemDetail

    /**
     * `POST /api/v1/inventory/field/outbound` (Inventory 트래커 #19).
     * 같은 [idempotencyKey]로 다시 보내면 서버가 처음 결과를 돌려줘서 두 번 빠지지 않는다.
     */
    suspend fun fieldOutbound(request: FieldOutboundRequest, idempotencyKey: String): FieldOutboundResult
}
