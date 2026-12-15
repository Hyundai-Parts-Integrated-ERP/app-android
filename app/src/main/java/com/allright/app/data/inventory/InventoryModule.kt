package com.allright.app.data.inventory

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/**
 * [InventoryRepository]와 [WorkLogRepository]를 요청하면 서버 저장소를 준다.
 * 목업으로 돌아가려면 [FakeInventoryRepository], [FakeWorkLogRepository]로 바꾼다.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class InventoryModule {
    @Binds
    abstract fun bindInventoryRepository(repository: RemoteInventoryRepository): InventoryRepository

    @Binds
    abstract fun bindWorkLogRepository(repository: RemoteWorkLogRepository): WorkLogRepository

    companion object {
        @Provides
        fun provideInventoryApi(retrofit: Retrofit): InventoryApi = retrofit.create(InventoryApi::class.java)
    }
}
