package com.allright.app.data.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.Page
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.toPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 서버의 알림을 읽고 읽음 처리하는 [NotificationRepository]. */
@Singleton
class RemoteNotificationRepository @Inject constructor(
    private val api: NotificationApi,
) : NotificationRepository {

    private val _readChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val readChanges: Flow<Unit> = _readChanges.asSharedFlow()

    /** 서버는 Long으로 준다. 화면은 Int로 쓰므로 Int 범위를 넘으면 가장 큰 값으로 둔다. */
    override suspend fun getUnreadCount(): Int =
        apiCall {
            api.getUnreadCount().unreadCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }

    override suspend fun getNotifications(page: Int, size: Int): Page<Notification> =
        apiCall { api.getNotifications(page, size).toPage { it.toModel() } }

    /** 읽음 처리가 성공했을 때만 [readChanges]로 알린다. 실패하면 [apiCall]이 던져 알리지 않는다. */
    override suspend fun markAsRead(id: Long) {
        apiCall { api.markAsRead(id) }
        _readChanges.tryEmit(Unit)
    }

    override suspend fun markAllAsRead() {
        apiCall { api.markAllAsRead() }
        _readChanges.tryEmit(Unit)
    }
}
