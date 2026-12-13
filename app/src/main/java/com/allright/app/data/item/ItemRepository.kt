package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.model.Page
import com.allright.app.core.network.ApiException

/** 부품 조회. 실패하면 [ApiException]을 던진다. */
interface ItemRepository {

    /**
     * `GET /api/v1/item/items/lookup?code=` (Item 트래커 #9).
     * 스캔하거나 입력한 코드와 바코드, SKU 순으로 정확히 같은 부품을 찾는다(대소문자도 같아야 함).
     * 없으면 ITEM_NOT_FOUND, 사용 중지 부품도 `active = false`로 돌려준다.
     */
    suspend fun lookup(code: String): Item

    /**
     * 발주에 담을 부품을 찾는다. [keyword]는 부품명·부품 코드 부분 일치이고, 사용 중지 부품은 빼고 부품 코드 순으로 준다.
     * 서버 부품 목록(`GET /api/v1/item/items`, Item 트래커 #2)에 검색어 조건이 없어 지금은 목업 부품에서 찾는다.
     */
    suspend fun searchItems(keyword: String, page: Int, size: Int): Page<Item>
}
