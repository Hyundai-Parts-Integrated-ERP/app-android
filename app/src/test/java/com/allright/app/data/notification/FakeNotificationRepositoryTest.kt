package com.allright.app.data.notification

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class FakeNotificationRepositoryTest {

    private val repository = FakeNotificationRepository(
        Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), ZoneId.of("Asia/Seoul")),
    )

    @Test
    fun `목록은 최신순이고 페이지로 나뉜다`() = runTest {
        val first = repository.getNotifications(page = 0, size = 4)
        val second = repository.getNotifications(page = 1, size = 4)

        assertEquals(listOf(6L, 5L, 4L, 3L), first.content.map { it.id })
        assertTrue(first.hasNext)
        assertEquals(listOf(2L, 1L), second.content.map { it.id })
    }

    @Test
    fun `읽음 처리하면 안 읽은 수가 줄어든다`() = runTest {
        assertEquals(3, repository.getUnreadCount())

        repository.markAsRead(6)
        assertEquals(2, repository.getUnreadCount())

        repository.markAllAsRead()
        assertEquals(0, repository.getUnreadCount())
    }
}
