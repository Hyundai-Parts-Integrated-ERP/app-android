package com.allright.app.data.notification

import kotlinx.serialization.Serializable
import retrofit2.http.GET

/** server-notification의 내 알림 API. Gateway가 넣는 사번으로 로그인한 사람의 알림만 다룬다. */
interface NotificationApi {

    /** 트래커 #3. 읽지 않은 인앱 알림 수. */
    @GET("api/v1/notification/notifications/unread-count")
    suspend fun getUnreadCount(): UnreadCountResponse
}

@Serializable
data class UnreadCountResponse(
    val unreadCount: Long,
)
