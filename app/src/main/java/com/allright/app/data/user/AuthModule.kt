package com.allright.app.data.user

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/**
 * [AuthRepository]·[ProfileRepository]를 요청하면 무엇을 줄지 정한다. 둘 다 서버(server-user)를 쓴다.
 * 서버 없이 화면만 볼 때는 [FakeAuthRepository]·[FakeProfileRepository]로 바꾸면 된다.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {

    @Binds
    abstract fun bindAuthRepository(repository: RemoteAuthRepository): AuthRepository

    @Binds
    abstract fun bindProfileRepository(repository: RemoteProfileRepository): ProfileRepository

    companion object {
        @Provides
        fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)
    }
}
