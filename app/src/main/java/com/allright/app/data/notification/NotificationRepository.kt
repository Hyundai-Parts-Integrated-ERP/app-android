package com.allright.app.data.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.Page
import kotlinx.coroutines.flow.Flow

/** 알림. 실패하면 [ApiException]을 던진다. */
interface NotificationRepository {

    /**
     * 이 앱에서 알림을 읽음으로 바꾸면(한 건, 모두) 성공할 때마다 한 번씩 알린다.
     * 홈 배지처럼 안 읽은 수를 보여 주는 화면이 다시 받을 때 쓴다. 알림 화면을 떠난 뒤 끝난 요청도 알린다.
     */
    val readChanges: Flow<Unit>

    /** `GET /api/v1/notification/notifications/unread-count` (Notification 트래커 #3) */
    suspend fun getUnreadCount(): Int

    /** `GET /api/v1/notification/notifications` (Notification 트래커 #2). 최신순, [page]는 0부터 센다. */
    suspend fun getNotifications(page: Int, size: Int): Page<Notification>

    /** `PATCH /api/v1/notification/notifications/{id}/read` (Notification 트래커 #4) */
    suspend fun markAsRead(id: Long)

    /** `PATCH /api/v1/notification/notifications/read-all` (Notification 트래커 #5) */
    suspend fun markAllAsRead()
}
