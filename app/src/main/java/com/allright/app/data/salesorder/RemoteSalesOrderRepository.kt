package com.allright.app.data.salesorder

import com.allright.app.core.model.Page
import com.allright.app.core.model.ReceiveRequest
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderCounts
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.toPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버의 발주를 읽고 발주를 요청하는 [SalesOrderRepository].
 * 지점 발주로 거르는 일은 서버가 로그인한 사람의 소속으로 한다.
 * 목록은 최근 1년을 부른다. 서버 기본값(90일)으로 두면 기간 없이 세는 탭 건수보다 목록이 적게 나온다.
 */
@Singleton
class RemoteSalesOrderRepository @Inject constructor(
    private val api: SalesOrderApi,
    private val clock: Clock,
) : SalesOrderRepository {

    private val _orderChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val orderChanges: Flow<Unit> = _orderChanges.asSharedFlow()

    override val supportsCancel: Boolean = true
    override val supportsReceive: Boolean = true

    /** 한 부품이 든 입고 대기 발주. 지점에 그런 발주가 한 페이지(최대 100건)를 넘을 일은 없다고 본다. */
    override suspend fun getArrivalWaitingOrders(sku: String): List<SalesOrderSummary> =
        apiCall {
            api.getOrders(
                keyword = null,
                statuses = listOf(SalesOrderStatus.ARRIVAL_WAITING),
                sku = sku,
                from = listFrom(),
                page = 0,
                size = MAX_PAGE_SIZE,
                sort = SORT_OLDEST_FIRST,
            ).content.map { it.toModel() }
        }

    override suspend fun getOrders(
        keyword: String,
        statuses: Set<SalesOrderStatus>,
        sku: String?,
        page: Int,
        size: Int,
    ): Page<SalesOrderSummary> =
        apiCall {
            api.getOrders(
                keyword = keyword.trim().ifEmpty { null },
                statuses = statuses.toList().ifEmpty { null },
                sku = sku,
                from = listFrom(),
                page = page,
                size = size,
                sort = null,
            ).toPage { it.toModel() }
        }

    /** 서버 KPI 한 번으로 네 탭의 건수를 모두 받는다. */
    override suspend fun getOrderCounts(): SalesOrderCounts =
        apiCall { api.getKpi().toModel() }

    override suspend fun getOrder(soNumber: String): SalesOrder =
        apiCall { api.getOrder(soNumber).toModel() }

    /** 요청이 끝나면 [orderChanges]로 알려 발주 현황이 다시 불러오게 한다. */
    override suspend fun createOrder(request: SalesOrderCreateRequest, idempotencyKey: String): SalesOrder {
        val order = apiCall { api.createOrder(idempotencyKey, request.toBody()).toModel() }
        _orderChanges.tryEmit(Unit)
        return order
    }

    /**
     * 서버 취소 API는 작업 키를 받지 않아 [idempotencyKey]는 쓰지 않는다. 취소가 끝나면 [orderChanges]로 알린다.
     */
    override suspend fun cancelOrder(soNumber: String, idempotencyKey: String): SalesOrder {
        val order = apiCall { api.cancelOrder(soNumber, SalesOrderCancelBody()).toModel() }
        _orderChanges.tryEmit(Unit)
        return order
    }

    /**
     * 서버 입고 API는 작업 키를 받지 않아 [idempotencyKey]는 쓰지 않는다. 같은 본문으로 다시 보내도 재고는 한 번만 반영된다.
     * 입고가 끝나거나 이미 입고된 발주면(다른 직원이 먼저 확인, 응답을 못 받은 내 요청) [orderChanges]로 알린다.
     */
    override suspend fun receive(soNumber: String, request: ReceiveRequest, idempotencyKey: String): SalesOrder {
        val order = try {
            apiCall { api.receive(soNumber, request.toBody()).toModel() }
        } catch (e: ApiException) {
            // 열려 있는 상세·목록이 입고 완료로 다시 불러오게 한다.
            if (e.code == ErrorCode.ALREADY_RECEIVED) _orderChanges.tryEmit(Unit)
            throw e
        }
        _orderChanges.tryEmit(Unit)
        return order
    }

    /** 목록 시작일. 요청일이 이날부터 오늘까지인 발주를 받는다. */
    private fun listFrom(): LocalDate = LocalDate.now(clock).minusDays(LIST_FROM_DAYS_AGO)

    private companion object {
        /**
         * 목록 시작일: 오늘부터 363일 전. 서버는 서버의 오늘까지 양 끝을 넣어 365일까지 받는다.
         * 꽉 채우면 기기 날짜가 서버보다 하루 늦을 때 366일이 되어 거절되므로 하루를 남긴다.
         */
        const val LIST_FROM_DAYS_AGO = 363L

        /** 서버 페이지 크기 최대값 */
        const val MAX_PAGE_SIZE = 100

        /** 요청일이 오래된 순. 같은 날이면 서버가 발주 id 순으로 잇는다. */
        const val SORT_OLDEST_FIRST = "requestedAt,asc"
    }
}
