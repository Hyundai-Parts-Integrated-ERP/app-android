package com.allright.app.data.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.NotificationPriority
import com.allright.app.core.model.NotificationSource
import com.allright.app.core.model.NotificationType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * 알림 목록의 한 건. 앱이 쓰는 값만 받는다(채널·읽은 시각은 쓰지 않는다).
 * [type]·[priority]·[sourceType]은 서버에 값이 늘어도 읽을 수 있게 글자로 받아 [toModel]에서 바꾼다.
 */
@Serializable
data class NotificationResponse(
    val id: Long,
    val type: String? = null,
    val priority: String? = null,
    val title: String,
    val body: String,
    val sourceType: String,
    val sourceNo: String? = null,
    val read: Boolean,
    val createdAt: String,
)

fun NotificationResponse.toModel() = Notification(
    id = id,
    source = sourceType.toNotificationSource(),
    title = title,
    body = body,
    sourceNo = sourceNo?.takeIf { it.isNotBlank() },
    isRead = read,
    createdAt = parseTime(createdAt),
    type = type.toNotificationType(),
    priority = priority.toNotificationPriority(),
)

private fun String?.toNotificationType(): NotificationType =
    NotificationType.entries.firstOrNull { it.name == this && it != NotificationType.UNKNOWN } ?: NotificationType.UNKNOWN

private fun String?.toNotificationPriority(): NotificationPriority =
    NotificationPriority.entries.firstOrNull { it.name == this } ?: NotificationPriority.NORMAL

private fun String.toNotificationSource(): NotificationSource = when (this) {
    "SALES_ORDER" -> NotificationSource.SALES_ORDER
    "PO" -> NotificationSource.PURCHASE_ORDER
    "STOCK" -> NotificationSource.STOCK
    else -> NotificationSource.UNKNOWN
}

/**
 * 서버 시각(`2026-11-25T10:00:00+09:00`)을 읽는다. 읽을 수 없으면 응답 모양이 틀린 것으로 보고
 * [SerializationException]을 던져, `apiCall` 안에서 바꿀 때 다른 응답 오류처럼 처리되게 한다.
 */
private fun parseTime(value: String): OffsetDateTime =
    try {
        OffsetDateTime.parse(value)
    } catch (e: DateTimeParseException) {
        throw SerializationException("시각을 읽을 수 없습니다: $value", e)
    }
