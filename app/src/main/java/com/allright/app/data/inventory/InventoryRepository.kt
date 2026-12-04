package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.Stock
import com.allright.app.core.model.Warehouse
import com.allright.app.core.network.ApiException
import kotlinx.coroutines.flow.Flow

/** 재고 조회와 현장 출고. 실패하면 [ApiException]을 던진다. */
interface InventoryRepository {

    /** 이 앱에서 재고를 바꾸면(출고 등) 한 번씩 알린다. 홈처럼 재고를 보여 주는 화면이 다시 불러올 때 쓴다. */
    val stockChanges: Flow<Unit>

    /** `GET /api/v1/inventory/mobile/summary` (Inventory 트래커 #23). 자기 지점 기준이다. */
    suspend fun getMobileSummary(): MobileSummary

    /** `GET /api/v1/inventory/warehouses` (Inventory 트래커 #4). 서버가 소속에 맞는 창고만 준다. */
    suspend fun getWarehouses(): List<Warehouse>

    /** `GET /api/v1/inventory/stocks/{sku}/{warehouseCode}` (Inventory 트래커 #12). 재고가 없으면 수량 0으로 온다. */
    suspend fun getStock(sku: String, warehouseCode: String): Stock

    /**
     * `POST /api/v1/inventory/field/outbound` (Inventory 트래커 #19).
     * 같은 [idempotencyKey]로 다시 보내면 서버가 처음 결과를 돌려줘서 두 번 빠지지 않는다.
     */
    suspend fun fieldOutbound(request: FieldOutboundRequest, idempotencyKey: String): FieldOutboundResult
}
