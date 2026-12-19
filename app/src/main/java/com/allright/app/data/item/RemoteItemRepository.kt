package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.model.Page
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.toPage
import javax.inject.Inject
import javax.inject.Singleton

/** 부품 코드 조회와 부품 검색을 서버에서 하는 [ItemRepository]. */
@Singleton
class RemoteItemRepository @Inject constructor(
    private val api: ItemApi,
) : ItemRepository {

    override suspend fun lookup(code: String): Item =
        apiCall { api.lookup(code).toModel() }

    /**
     * 발주 요청의 부품 추가에서 쓴다. 검색어가 비어 있으면 빼서 사용 중인 부품을 모두 준다.
     * 서버는 50자가 넘는 검색어를 거절해서 앞 50자로 찾는다.
     */
    override suspend fun searchItems(keyword: String, page: Int, size: Int): Page<Item> =
        apiCall {
            api.getItems(
                keyword = keyword.trim().take(MAX_KEYWORD_LENGTH).ifEmpty { null },
                active = true,
                page = page,
                size = size,
            ).toPage { it.toModel() }
        }

    private companion object {
        /** 서버 부품 검색어 최대 길이 */
        const val MAX_KEYWORD_LENGTH = 50
    }
}
