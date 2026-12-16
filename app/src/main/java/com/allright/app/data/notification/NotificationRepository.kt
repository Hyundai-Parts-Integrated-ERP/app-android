package com.allright.app.data.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.Page

/** 알림. 실패하면 [ApiException]을 던진다. */
interface NotificationRepository {

    /** `GET /api/v1/notification/notifications/unread-count` (Notification 트래커 #3) */
    suspend fun getUnreadCount(): Int

    /** `GET /api/v1/notification/notifications` (Notification 트래커 #2). 최신순, [page]는 0부터 센다. */
    suspend fun getNotifications(page: Int, size: Int): Page<Notification>

    /** `PATCH /api/v1/notification/notifications/{id}/read` (Notification 트래커 #4) */
    suspend fun markAsRead(id: Long)

    /** `PATCH /api/v1/notification/notifications/read-all` (Notification 트래커 #5) */
    suspend fun markAllAsRead()
}
