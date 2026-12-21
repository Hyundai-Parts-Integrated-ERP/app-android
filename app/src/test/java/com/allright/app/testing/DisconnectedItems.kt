package com.allright.app.testing

import com.allright.app.core.model.Item
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.item.FakeItemRepository
import com.allright.app.data.item.ItemRepository

/** 부품을 찾으면 연결 오류를 낸다. 나머지는 목업 그대로다. */
class DisconnectedItems(
    private val fake: ItemRepository = FakeItemRepository(),
) : ItemRepository by fake {
    override suspend fun lookup(code: String): Item =
        throw ApiException(0, ErrorCode.NETWORK_ERROR, "서버에 연결할 수 없습니다.")
}
