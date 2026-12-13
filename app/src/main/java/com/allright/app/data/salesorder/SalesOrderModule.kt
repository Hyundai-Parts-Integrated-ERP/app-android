package com.allright.app.data.salesorder

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/** [SalesOrderRepository]를 요청하면 서버 저장소를 준다. 목업으로 돌아가려면 [FakeSalesOrderRepository]로 바꾼다. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SalesOrderModule {
    @Binds
    abstract fun bindSalesOrderRepository(repository: RemoteSalesOrderRepository): SalesOrderRepository

    companion object {
        @Provides
        fun provideSalesOrderApi(retrofit: Retrofit): SalesOrderApi = retrofit.create(SalesOrderApi::class.java)
    }
}
