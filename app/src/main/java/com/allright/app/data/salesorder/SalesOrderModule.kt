package com.allright.app.data.salesorder

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/** [SalesOrderRepository]를 요청하면 무엇을 줄지 정한다. 서버 연동 때 이 한 줄만 바꾼다. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SalesOrderModule {
    @Binds
    abstract fun bindSalesOrderRepository(repository: FakeSalesOrderRepository): SalesOrderRepository

    companion object {
        @Provides
        fun provideSalesOrderApi(retrofit: Retrofit): SalesOrderApi = retrofit.create(SalesOrderApi::class.java)
    }
}
