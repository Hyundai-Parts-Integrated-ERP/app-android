package com.allright.app.data.notification

import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/** 서버 없이 화면을 만들기 위한 목업 저장소. 안 읽은 알림은 3개로 둔다. */
@Singleton
class FakeNotificationRepository @Inject constructor() : NotificationRepository {

    override suspend fun getUnreadCount(): Int {
        delay(FAKE_DELAY_MILLIS)
        return 3
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
    }
}
