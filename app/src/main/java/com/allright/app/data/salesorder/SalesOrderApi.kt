package com.allright.app.data.salesorder

import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.network.PageResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.LocalDate

/**
 * server-sales의 발주 API(main 기준: 목록·상세·요청).
 * 지점 직원은 서버가 소속(Gateway가 넣는 `X-Tenancy-Code`) 지점 발주만 준다.
 * 응답 모양과 앱 모델로 바꾸는 방법은 `SalesOrderResponses.kt`에 있다.
 */
interface SalesOrderApi {

    /**
     * 트래커 #3. 요청일이 [from]부터 오늘까지인 발주를 준다. [from]을 빼면 최근 90일이고, 기간은 양 끝을 넣어 365일까지다.
     * [keyword]는 발주 번호(또는 지점 코드) 부분 일치, [statuses]를 빼면 취소·반려를 숨긴다.
     * [statuses]는 `statuses=A&statuses=B`로 여러 번 보낸다. [sort]를 빼면 요청일 최신순이다.
     * Kotlin `List`는 Java에서 `List<? extends ...>`가 되는데 Retrofit이 이를 받지 않아 `@JvmSuppressWildcards`를 붙인다.
     */
    @GET("api/v1/sales/sales-orders")
    suspend fun getOrders(
        @Query("keyword") keyword: String?,
        @Query("statuses") statuses: List<@JvmSuppressWildcards SalesOrderStatus>?,
        @Query("sku") sku: String?,
        @Query("from") from: LocalDate?,
        @Query("page") page: Int,
        @Query("size") size: Int,
        @Query("sort") sort: String?,
    ): PageResponse<SalesOrderSummaryResponse>

    /** 트래커 #6. 자기 지점 상태별 발주 수. 목록과 달리 기간 제한 없이 모든 발주를 센다. */
    @GET("api/v1/sales/sales-orders/summary")
    suspend fun getKpi(): SalesOrderKpiResponse

    /** 트래커 #2. 다른 지점 발주면 404 SALES_ORDER_NOT_FOUND. */
    @GET("api/v1/sales/sales-orders/{soNumber}")
    suspend fun getOrder(@Path("soNumber") soNumber: String): SalesOrderResponse

    /**
     * 트래커 #1. 지점 직원만 부를 수 있다. 같은 [idempotencyKey]와 같은 본문이면 처음 결과를 돌려주고,
     * 본문이 다르면 409 IDEMPOTENCY_KEY_REUSED다.
     */
    @POST("api/v1/sales/sales-orders")
    suspend fun createOrder(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: SalesOrderCreateBody,
    ): SalesOrderResponse

    /**
     * 트래커 #9. 지점은 본인이 요청한 승인 대기 발주만 취소할 수 있고 사유는 빼도 된다.
     * 승인된 발주는 403 FORBIDDEN, 이미 반려·입고·취소된 발주는 409 INVALID_STATUS_TRANSITION이다.
     * 작업 키를 받지 않지만, 이미 취소된 발주를 다시 취소하면 409라 두 번 취소되지는 않는다.
     */
    @POST("api/v1/sales/sales-orders/{soNumber}/cancel")
    suspend fun cancelOrder(
        @Path("soNumber") soNumber: String,
        @Body body: SalesOrderCancelBody,
    ): SalesOrderResponse

    /**
     * 도착 입고 확인 (Sales 트래커 #12). 승인된 발주만 되고, 다른 사람이 먼저 확인했으면 409 `ALREADY_RECEIVED`.
     * 작업 키는 받지 않는다. 서버가 첫 확정 내용을 저장하고 발주 번호로 재고를 한 번만 반영해서, 결과를 모르면 같은 본문으로 다시 보낸다.
     * 처음과 다른 본문이면 409 `STOCK_COMMAND_BUSY`다.
     */
    @POST("api/v1/sales/sales-orders/{soNumber}/receive")
    suspend fun receive(
        @Path("soNumber") soNumber: String,
        @Body body: SalesOrderReceiveBody,
    ): SalesOrderResponse
}
