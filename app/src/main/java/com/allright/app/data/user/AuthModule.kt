package com.allright.app.data.user

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/** [AuthRepository]를 요청하면 무엇을 줄지 정한다. 서버 연동 때 이 한 줄만 바꾼다. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {

    @Binds
    abstract fun bindAuthRepository(repository: FakeAuthRepository): AuthRepository

    companion object {
        @Provides
        fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)
    }
}
