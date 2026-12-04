package com.allright.app.data.item

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** [ItemRepository]를 요청하면 무엇을 줄지 정한다. 서버 연동 때 이 한 줄만 바꾼다. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ItemModule {
    @Binds
    abstract fun bindItemRepository(repository: FakeItemRepository): ItemRepository
}
