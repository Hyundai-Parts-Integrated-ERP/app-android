package com.allright.app.data.inventory

import com.allright.app.core.model.MobileSummary
import com.allright.app.core.network.ApiException

/** 재고 조회. 실패하면 [ApiException]을 던진다. */
interface InventoryRepository {

    /** `GET /api/v1/inventory/mobile/summary` (Inventory 트래커 #23). 자기 지점 기준이다. */
    suspend fun getMobileSummary(): MobileSummary
}
