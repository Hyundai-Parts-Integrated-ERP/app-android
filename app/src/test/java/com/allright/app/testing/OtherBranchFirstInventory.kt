package com.allright.app.testing

import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseType
import com.allright.app.data.inventory.InventoryRepository

/**
 * 창고 목록 맨 앞에 다른 지점 창고를 끼워 넣는다. 나머지는 [inventory]가 처리한다.
 * 서버는 소속과 관계없이 창고 전체를 코드 순으로 주므로, 내 지점 창고가 첫 지점 창고가 아닐 수 있다.
 */
class OtherBranchFirstInventory(private val inventory: InventoryRepository) : InventoryRepository by inventory {
    override suspend fun getWarehouses(): List<Warehouse> =
        listOf(Warehouse("WH-BR-000", "다른 지점", WarehouseType.BRANCH, "WH-HQ-001", active = true)) +
            inventory.getWarehouses()
}
