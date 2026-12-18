package com.allright.app.data.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.NotificationSource
import com.allright.app.core.model.Page
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 처음 만들 때 지금 시각을 기준으로 알림 6개를 두고(안 읽음 3개),
 * 읽음 처리하면 서버처럼 안 읽은 수도 줄어든다.
 */
@Singleton
class FakeNotificationRepository @Inject constructor(
    clock: Clock,
) : NotificationRepository {

    private val mutex = Mutex()
    private val _readChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val readChanges: Flow<Unit> = _readChanges.asSharedFlow()
    private val notifications = seed(OffsetDateTime.now(clock)).toMutableList()

    override suspend fun getUnreadCount(): Int {
        delay(FAKE_DELAY_MILLIS)
        return mutex.withLock { notifications.count { !it.isRead } }
    }

    override suspend fun getNotifications(page: Int, size: Int): Page<Notification> {
        delay(FAKE_DELAY_MILLIS)
        return mutex.withLock {
            val sorted = notifications.sortedWith(compareByDescending<Notification> { it.createdAt }.thenByDescending { it.id })
            Page(
                content = sorted.drop(page * size).take(size),
                page = page,
                size = size,
                totalElements = sorted.size.toLong(),
                totalPages = (sorted.size + size - 1) / size,
            )
        }
    }

    override suspend fun markAsRead(id: Long) {
        delay(FAKE_DELAY_MILLIS)
        mutex.withLock {
            val index = notifications.indexOfFirst { it.id == id }
            if (index < 0) throw ApiException(404, ErrorCode.NOTIFICATION_NOT_FOUND, "알림을 찾을 수 없습니다.")
            notifications[index] = notifications[index].copy(isRead = true)
        }
        _readChanges.tryEmit(Unit)
    }

    override suspend fun markAllAsRead() {
        delay(FAKE_DELAY_MILLIS)
        mutex.withLock { notifications.replaceAll { it.copy(isRead = true) } }
        _readChanges.tryEmit(Unit)
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L

        /** 재고 부족은 "부품 이름\n현재 · 안전재고" 모양으로 둔다(서버에 요청할 형식). */
        fun seed(now: OffsetDateTime) = listOf(
            notification(6, NotificationSource.STOCK, "재고 부족", "배터리 12V 60Ah\n현재 5 EA · 안전재고 8 EA", "BAT-12V-60", false, now.minusMinutes(20)),
            notification(5, NotificationSource.SALES_ORDER, "발주 출고", "SO-2026-0009가 출고되었습니다. 도착 시 입고를 확인해 주세요.", "SO-2026-0009", false, now.minusHours(3)),
            notification(4, NotificationSource.STOCK, "재고 부족", "엔진오일 5W-30 4L\n현재 12 EA · 안전재고 20 EA", "ENG-OIL-5W30", false, now.minusDays(1)),
            notification(3, NotificationSource.SALES_ORDER, "발주 출고", "SO-2026-0003이 출고되었습니다. 도착 시 입고를 확인해 주세요.", "SO-2026-0003", true, now.minusDays(2)),
            notification(2, NotificationSource.SALES_ORDER, "발주 출고", "SO-2026-0002가 출고되었습니다. 도착 시 입고를 확인해 주세요.", "SO-2026-0002", true, now.minusDays(6)),
            notification(1, NotificationSource.STOCK, "재고 부족", "브레이크 패드 앞\n현재 2 SET · 안전재고 4 SET", "BRK-PAD-FR-001", true, now.minus(Duration.ofDays(9))),
        )

        fun notification(
            id: Long,
            source: NotificationSource,
            title: String,
            body: String,
            sourceNo: String,
            isRead: Boolean,
            createdAt: OffsetDateTime,
        ) = Notification(id, source, title, body, sourceNo, isRead, createdAt)
    }
}
