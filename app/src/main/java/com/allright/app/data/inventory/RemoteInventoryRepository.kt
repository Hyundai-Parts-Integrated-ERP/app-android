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
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.toPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버의 재고를 읽고 현장 출고를 보내는 [InventoryRepository].
 * 지점 창고로 거르는 일은 서버가 로그인한 사람의 소속으로 한다.
 * 앱 모델로 바꾸는 일도 `apiCall` 안에서 해서, 응답 값이 틀려 바꾸지 못해도 [com.allright.app.core.network.ApiException]이 된다.
 */
@Singleton
class RemoteInventoryRepository @Inject constructor(
    private val api: InventoryApi,
) : InventoryRepository {

    private val _stockChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val stockChanges: Flow<Unit> = _stockChanges.asSharedFlow()

    override fun notifyStockChanged() {
        _stockChanges.tryEmit(Unit)
    }

    override suspend fun getMobileSummary(): MobileSummary =
        apiCall { api.getMobileSummary().toModel() }

    override suspend fun getWarehouses(): List<Warehouse> =
        apiCall { api.getWarehouses().map { it.toModel() } }

    override suspend fun getStock(sku: String, warehouseCode: String): Stock =
        apiCall { api.getStock(sku, warehouseCode).toModel() }

    /**
     * 서버는 상태를 하나만 거를 수 있어서 [statuses]는 비어 있거나 하나여야 한다.
     * [keyword]는 서버가 부품명과 부품 코드로 찾는다.
     */
    override suspend fun getStocks(keyword: String, statuses: Set<StockStatus>, page: Int, size: Int): Page<Stock> {
        require(statuses.size <= 1) { "서버는 재고 상태를 하나만 거를 수 있습니다: $statuses" }
        return apiCall {
            api.getStocks(
                keyword = keyword.trim().ifEmpty { null },
                status = statuses.singleOrNull(),
                page = page,
                size = size,
                sort = SORT_BY_QUANTITY,
            ).toPage { it.toModel() }
        }
    }

    override suspend fun getStockSummary(): StockSummary =
        apiCall { api.getStockSummary().toModel() }

    override suspend fun getStockItemDetail(sku: String): StockItemDetail =
        apiCall { api.getStockItemDetail(sku).toModel() }

    /** 출고가 끝나면 [stockChanges]로 알려 홈처럼 재고를 보여 주는 화면이 다시 불러오게 한다. */
    override suspend fun fieldOutbound(request: FieldOutboundRequest, idempotencyKey: String): FieldOutboundResult {
        val result = apiCall { api.fieldOutbound(idempotencyKey, request.toBody()).toModel() }
        _stockChanges.tryEmit(Unit)
        return result
    }

    private companion object {
        /** 현재고가 적은 순. 같으면 서버가 부품 코드 순으로 잇는다. */
        const val SORT_BY_QUANTITY = "currentQuantity,asc"
    }
}
