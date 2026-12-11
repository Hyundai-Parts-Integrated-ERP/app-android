package com.allright.app.data.inventory

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/** [InventoryRepository]를 요청하면 무엇을 줄지 정한다. 서버 연동 때 이 한 줄만 바꾼다. */
@Module
@InstallIn(SingletonComponent::class)
abstract class InventoryModule {
    @Binds
    abstract fun bindInventoryRepository(repository: FakeInventoryRepository): InventoryRepository

    companion object {
        @Provides
        fun provideInventoryApi(retrofit: Retrofit): InventoryApi = retrofit.create(InventoryApi::class.java)
    }
}
