package com.allright.app.data.salesorder

import com.allright.app.core.model.Page
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException
import kotlinx.coroutines.flow.Flow

/**
 * 지점 발주 요청·조회·취소와 도착 입고 확인. 실패하면 [ApiException]을 던진다.
 * 서버(server-sales main)에는 목록·상세·요청·취소가 있고, 입고는 팀 노션 Sales 명세의 경로로 둔다.
 */
interface SalesOrderRepository {

    /** 요청 취소를 할 수 있으면 true. false면 화면이 "요청 취소"를 막는다. */
    val supportsCancel: Boolean

    /** 도착 입고 확인을 할 수 있으면 true. 서버에 아직 API가 없어 false면 화면이 "입고 확인"·"도착 확정"을 막는다. */
    val supportsReceive: Boolean

    /** 이 앱에서 발주를 바꾸면(요청, 취소, 도착 확정) 한 번씩 알린다. 발주 목록·상세가 다시 불러올 때 쓴다. */
    val orderChanges: Flow<Unit>

    /**
     * `GET /api/v1/sales/sales-orders?statuses=APPROVED&sku=` (Sales 트래커 #3).
     * [sku] 부품이 든 자기 지점 입고 대기 발주. 오래된 발주부터 준다.
     */
    suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary>

    /**
     * `GET /api/v1/sales/sales-orders?keyword=&statuses=&sku=&page=&size=` (Sales 트래커 #3).
     * 서버가 자기 지점 발주만 준다. 기간은 서버 기본값(최근 90일)이고 요청일 최신순이다.
     * [keyword]는 발주 번호·부품명 부분 일치, [sku]가 있으면 그 부품이 든 발주만 준다.
     * 서버는 상태를 빼면 취소·반려를 숨겨서 [statuses]는 항상 채워 보낸다. [page]는 0부터 센다.
     */
    suspend fun getOrders(
        keyword: String,
        statuses: Set<SalesOrderStatus>,
        sku: String? = null,
        page: Int,
        size: Int,
    ): Page<SalesOrderSummary>

    /**
     * `GET /api/v1/sales/sales-orders/summary` (Sales 트래커 #6). 자기 지점 상태별 발주 수.
     * 팀 명세에는 진행 중·승인 대기·입고 대기·지연 건수만 있어 전체·완료·취소·반려 건수는 서버에 요청한다.
     */
    suspend fun getOrderCounts(): SalesOrderCounts

    /** `GET /api/v1/sales/sales-orders/{soNumber}` (Sales 트래커 #2). 다른 지점 발주면 SALES_ORDER_NOT_FOUND. */
    suspend fun getOrder(soNumber: String): SalesOrder

    /**
     * `POST /api/v1/sales/sales-orders` (Sales 트래커 #1). 임시저장 없이 바로 승인 대기(REQUESTED)가 된다.
     * 도착 창고는 로그인 지점, 출고 창고는 그 지점의 담당 창고로 서버가 정한다.
     * 같은 [idempotencyKey]와 같은 내용으로 다시 보내면 서버가 처음 결과를 돌려줘서 두 번 요청되지 않는다.
     */
    suspend fun createOrder(request: SalesOrderCreateRequest, idempotencyKey: String): SalesOrder

    /**
     * `POST /api/v1/sales/sales-orders/{soNumber}/cancel` (Sales 트래커 #9).
     * 승인 전 요청만 취소되고, 직원은 본인 요청만 취소할 수 있다.
     */
    suspend fun cancelOrder(soNumber: String, idempotencyKey: String): SalesOrder

    /**
     * `POST /api/v1/sales/sales-orders/{soNumber}/receive` (Sales 트래커 #12).
     * 같은 [idempotencyKey]로 다시 보내면 서버가 처음 결과를 돌려줘서 두 번 입고되지 않는다.
     */
    suspend fun receive(soNumber: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder
}
