package com.allright.app.data.salesorder

import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException

/** 지점 발주 조회와 도착 입고 확인. 실패하면 [ApiException]을 던진다. */
interface SalesOrderRepository {

    /**
     * `GET /api/v1/sales/sales-orders?statuses={입고 대기}&sku=` (Sales 트래커 #3).
     * [sku] 부품이 든 자기 지점 입고 대기 발주. 오래된 발주부터 준다.
     */
    suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary>

    /** `GET /api/v1/sales/sales-orders/{soNo}` (Sales 트래커 #2). 다른 지점 발주면 SALES_ORDER_NOT_FOUND. */
    suspend fun getOrder(soNo: String): SalesOrder

    /**
     * `POST /api/v1/sales/sales-orders/{soNo}/receive` (Sales 트래커 #12).
     * 같은 [idempotencyKey]로 다시 보내면 서버가 처음 결과를 돌려줘서 두 번 입고되지 않는다.
     */
    suspend fun receive(soNo: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder
}
