package com.allright.app.data.notification

import com.allright.app.core.network.PageResponse
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query

/** server-notification의 내 알림 API. Gateway가 넣는 사번으로 로그인한 사람의 알림만 다룬다. */
interface NotificationApi {

    /** 트래커 #3. 읽지 않은 인앱 알림 수. */
    @GET("api/v1/notification/notifications/unread-count")
    suspend fun getUnreadCount(): UnreadCountResponse

    /** 트래커 #2. 내 인앱 알림. 최신순이고 [size]는 1–100이다. */
    @GET("api/v1/notification/notifications")
    suspend fun getNotifications(
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): PageResponse<NotificationResponse>

    /** 트래커 #4. 한 건 읽음. 이미 읽은 알림은 처음 읽은 시각을 그대로 둔다. 남의 알림이나 없는 알림은 404 `NOTIFICATION_NOT_FOUND`. */
    @PATCH("api/v1/notification/notifications/{id}/read")
    suspend fun markAsRead(@Path("id") id: Long)

    /** 트래커 #5. 안 읽은 인앱 알림을 모두 읽음으로 바꾼다. 응답(바꾼 개수)은 쓰지 않는다. */
    @PATCH("api/v1/notification/notifications/read-all")
    suspend fun markAllAsRead()
}

@Serializable
data class UnreadCountResponse(
    val unreadCount: Long,
)
