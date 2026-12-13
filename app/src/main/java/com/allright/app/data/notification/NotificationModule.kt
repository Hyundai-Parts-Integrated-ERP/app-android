package com.allright.app.data.notification

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit

/**
 * [NotificationRepository]를 요청하면 서버 저장소를 준다.
 * 목업으로 돌아가려면 [FakeNotificationRepository]로 바꾼다.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationModule {
    @Binds
    abstract fun bindNotificationRepository(repository: RemoteNotificationRepository): NotificationRepository

    companion object {
        @Provides
        fun provideNotificationApi(retrofit: Retrofit): NotificationApi = retrofit.create(NotificationApi::class.java)
    }
}
