package com.allright.app.data.notification

/** 알림. 실패하면 [ApiException]을 던진다. */
interface NotificationRepository {

    /** `GET /api/v1/notification/notifications/unread-count` (Notification 트래커 #3) */
    suspend fun getUnreadCount(): Int
}
