package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.model.Page
import com.allright.app.core.network.apiCall
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 부품 코드 조회는 서버에서 하는 [ItemRepository].
 * 부품 검색은 서버 부품 목록에 검색어 조건이 없어서 아직 목업 부품([catalog])에서 찾는다.
 */
@Singleton
class RemoteItemRepository @Inject constructor(
    private val api: ItemApi,
    private val catalog: FakeItemRepository,
) : ItemRepository {

    override suspend fun lookup(code: String): Item =
        apiCall { api.lookup(code).toModel() }

    /** 발주 요청의 부품 추가에서 쓴다. 발주 서버 연동 때 서버 목록으로 바꾼다. */
    override suspend fun searchItems(keyword: String, page: Int, size: Int): Page<Item> =
        catalog.searchItems(keyword, page, size)
}
