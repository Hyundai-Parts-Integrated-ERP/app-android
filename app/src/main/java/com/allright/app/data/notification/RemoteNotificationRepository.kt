package com.allright.app.data.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.Page
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.toPage
import javax.inject.Inject
import javax.inject.Singleton

/** 서버의 알림을 읽고 읽음 처리하는 [NotificationRepository]. */
@Singleton
class RemoteNotificationRepository @Inject constructor(
    private val api: NotificationApi,
) : NotificationRepository {

    /** 서버는 Long으로 준다. 화면은 Int로 쓰므로 Int 범위를 넘으면 가장 큰 값으로 둔다. */
    override suspend fun getUnreadCount(): Int =
        apiCall {
            api.getUnreadCount().unreadCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }

    override suspend fun getNotifications(page: Int, size: Int): Page<Notification> =
        apiCall { api.getNotifications(page, size).toPage { it.toModel() } }

    override suspend fun markAsRead(id: Long) =
        apiCall { api.markAsRead(id) }

    override suspend fun markAllAsRead() =
        apiCall { api.markAllAsRead() }
}
