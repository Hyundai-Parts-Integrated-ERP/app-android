package com.allright.app.testing

import com.allright.app.data.inventory.FakeInventoryRepository
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.data.salesorder.FakeSalesOrderRepository
import com.allright.app.data.user.AuthRepository
import java.time.Clock
import javax.inject.Provider

/**
 * 서로를 부르는 재고·발주 목업을 이어서 만든다. 앱에서는 Hilt가 이어 준다.
 * 발주 요청·취소는 [auth]의 로그인 사용자로 처리한다.
 */
class FakeStockAndOrders(
    auth: AuthRepository = StubAuthRepository(),
    clock: Clock = Clock.systemDefaultZone(),
) {
    lateinit var salesOrders: FakeSalesOrderRepository
        private set

    val items = FakeItemRepository()
    val inventory = FakeInventoryRepository(Provider { salesOrders }, items)

    init {
        salesOrders = FakeSalesOrderRepository(inventory, items, auth, clock)
    }
}
