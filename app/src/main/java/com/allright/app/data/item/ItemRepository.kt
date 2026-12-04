package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.network.ApiException

/** 부품 조회. 실패하면 [ApiException]을 던진다. */
interface ItemRepository {

    /**
     * `GET /api/v1/item/items/lookup?code=` (Item 트래커 #9).
     * 스캔하거나 입력한 코드와 SKU, 바코드 순으로 정확히 같은 부품을 찾는다.
     * 없으면 ITEM_NOT_FOUND, 사용 중지 부품도 `active = false`로 돌려준다.
     */
    suspend fun lookup(code: String): Item
}
