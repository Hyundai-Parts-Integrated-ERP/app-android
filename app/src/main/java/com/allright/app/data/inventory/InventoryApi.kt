package com.allright.app.data.inventory

import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.StockStatus
import com.allright.app.core.network.PageResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.LocalDate

/**
 * server-inventory의 재고 API. 지점 직원은 서버가 소속(Gateway가 넣는 `X-Tenancy-Code`) 지점 창고로 걸러서 준다.
 * 응답 모양과 앱 모델로 바꾸는 방법은 `InventoryResponses.kt`에 있다.
 */
interface InventoryApi {

    /** 트래커 #23. 지점 직원만 부를 수 있다. */
    @GET("api/v1/inventory/mobile/summary")
    suspend fun getMobileSummary(): MobileSummaryResponse

    /** 트래커 #4. 소속과 관계없이 창고 전체를 준다. */
    @GET("api/v1/inventory/warehouses")
    suspend fun getWarehouses(): List<WarehouseResponse>

    /** 트래커 #12. 재고 행이 없으면 수량 0, version 0으로 온다. */
    @GET("api/v1/inventory/stocks/{sku}/{warehouseCode}")
    suspend fun getStock(
        @Path("sku") sku: String,
        @Path("warehouseCode") warehouseCode: String,
    ): StockResponse

    /**
     * 트래커 #3. [keyword]는 SKU 부분 일치만 된다(부품명 검색은 서버가 아직 지원하지 않음).
     * [status]는 한 값만 받는다. null이면 모든 상태다.
     */
    @GET("api/v1/inventory/stocks")
    suspend fun getStocks(
        @Query("keyword") keyword: String?,
        @Query("status") status: StockStatus?,
        @Query("page") page: Int,
        @Query("size") size: Int,
        @Query("sort") sort: String,
    ): PageResponse<StockResponse>

    /** 트래커 #10 */
    @GET("api/v1/inventory/stocks/summary")
    suspend fun getStockSummary(): StockSummaryResponse

    /** 트래커 #11. 없는 부품이면 404 ITEM_NOT_FOUND. */
    @GET("api/v1/inventory/stocks/items/{sku}")
    suspend fun getStockItemDetail(@Path("sku") sku: String): StockItemDetailResponse

    /** 트래커 #19. [idempotencyKey]는 UUID여야 하고, 같은 작업을 다시 보낼 때는 같은 값을 쓴다. */
    @POST("api/v1/inventory/field/outbound")
    suspend fun fieldOutbound(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: FieldOutboundBody,
    ): FieldStockResponse

    /**
     * 내 작업 이력. 지점 직원만 부를 수 있고, 서버가 로그인한 사람이 처리한 자기 지점 이력만 최신순으로 준다.
     * [types]는 `types=A&types=B`로 여러 번 보내고, 비어 있으면 보내지 않아 모든 종류가 온다.
     * [from]과 [to]는 `2026-12-15` 모양으로 보낸다.
     */
    @GET("api/v1/inventory/stock-movements/me")
    suspend fun getMyMovements(
        @Query("keyword") keyword: String?,
        @Query("types") types: List<@JvmSuppressWildcards StockMovementType>,
        @Query("from") from: LocalDate,
        @Query("to") to: LocalDate,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): PageResponse<MyMovementResponse>
}
