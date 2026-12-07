package com.allright.app.testing

import com.allright.app.data.inventory.FakeInventoryRepository
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.data.salesorder.FakeSalesOrderRepository
import javax.inject.Provider

/** 서로를 부르는 재고·발주 목업을 이어서 만든다. 앱에서는 Hilt가 이어 준다. */
class FakeStockAndOrders {
    lateinit var salesOrders: FakeSalesOrderRepository
        private set

    val inventory = FakeInventoryRepository(Provider { salesOrders }, FakeItemRepository())

    init {
        salesOrders = FakeSalesOrderRepository(inventory)
    }
}
