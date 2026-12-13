package com.allright.app.data.item

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/**
 * [ItemRepository]를 요청하면 서버 저장소를 준다.
 * 목업으로 돌아가려면 [FakeItemRepository]로 바꾼다.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ItemModule {
    @Binds
    abstract fun bindItemRepository(repository: RemoteItemRepository): ItemRepository

    companion object {
        @Provides
        fun provideItemApi(retrofit: Retrofit): ItemApi = retrofit.create(ItemApi::class.java)
    }
}
