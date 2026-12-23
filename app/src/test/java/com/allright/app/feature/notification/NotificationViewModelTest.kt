package com.allright.app.feature.notification

import com.allright.app.core.model.Notification
import com.allright.app.core.model.NotificationPriority
import com.allright.app.core.model.NotificationSource
import com.allright.app.core.model.NotificationType
import com.allright.app.core.model.Page
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.notification.NotificationRepository
import com.allright.app.testing.MainDispatcherRule
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** 2026-12-17 (목) 14:00 (서울). 날짜가 바뀌는 경우를 보려고 시각을 옮길 수 있다. */
    private val clock = MutableClock(Instant.parse("2026-12-17T05:00:00Z"), ZoneId.of("Asia/Seoul"))

    private val repository = ScriptedNotificationRepository()

    private lateinit var viewModel: NotificationViewModel
    private val state get() = viewModel.uiState.value
    private val list get() = state.list as NotificationListState.Success

    private fun createViewModel() {
        viewModel = NotificationViewModel(repository, clock)
    }

    @Test
    fun `들어오면 첫 페이지를 불러 오늘·어제·이전으로 묶는다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            stockLow(6, "2026-12-17T09:20+09:00", read = false),
            shipped(5, "2026-12-16T16:40+09:00", read = false),
            shipped(4, "2026-12-14T10:00+09:00", read = true),
            shipped(3, "2025-12-30T10:00+09:00", read = true),
        )

        createViewModel()

        assertEquals(listOf(0), repository.calls)
        assertEquals(listOf("오늘", "어제", "이전"), list.groups.map { it.title })
        val (today, yesterday, earlier) = list.groups
        assertEquals("재고 · 09:20", today.items.single().metaText)
        assertEquals("발주 · 16:40", yesterday.items.single().metaText)
        assertEquals(listOf("발주 · 12월 14일", "발주 · 2025년 12월 30일"), earlier.items.map { it.metaText })
        assertFalse(today.items.single().isRead)
        assertTrue(earlier.items.first().isRead)
        assertFalse(list.hasNext)
    }

    @Test
    fun `본문은 문장마다 줄을 나누고 서버 줄바꿈은 그대로 둔다`() {
        assertEquals(
            "SO-2026-0003이 출고되었습니다.\n도착 시 입고를 확인해 주세요.",
            "SO-2026-0003이 출고되었습니다. 도착 시 입고를 확인해 주세요.".toDisplayBody(),
        )
        assertEquals(
            "배터리 12V 60Ah\n현재 5 EA · 안전재고 8 EA",
            " 배터리 12V 60Ah \r\n\n현재 5 EA · 안전재고 8 EA".toDisplayBody(),
        )
        // 문장 끝("다.")이 아닌 마침표에서는 나누지 않는다.
        assertEquals("엔진오일 0.5L 남음", "엔진오일 0.5L 남음".toDisplayBody())
    }

    @Test
    fun `목록 끝에서 다음 페이지를 이어 붙이고 겹친 알림은 한 번만 둔다`() = runTest {
        repository.pages += page(0, totalPages = 2, shipped(5, "2026-12-16T16:40+09:00"), shipped(4, "2026-12-10T10:00+09:00"))
        // 첫 페이지 뒤에 새 알림이 와서 4번이 다음 페이지에도 온다.
        repository.pages += page(1, totalPages = 2, shipped(4, "2026-12-10T10:00+09:00"), shipped(2, "2026-12-01T10:00+09:00"))
        createViewModel()
        assertTrue(list.hasNext)

        viewModel.onLoadMore()

        assertEquals(listOf(0, 1), repository.calls)
        assertEquals(listOf("어제", "이전"), list.groups.map { it.title })
        assertEquals(listOf(4L, 2L), list.groups[1].items.map { it.id })
        assertFalse(list.hasNext)

        viewModel.onLoadMore()
        assertEquals("다음 페이지가 없으면 부르지 않는다", listOf(0, 1), repository.calls)
    }

    @Test
    fun `첫 페이지를 못 받으면 오류를 보여 주고 다시 시도로 다시 부른다`() = runTest {
        repository.pages += null
        createViewModel()
        assertEquals(NotificationListState.Error, state.list)

        repository.pages += page(0, totalPages = 1, shipped(5, "2026-12-16T16:40+09:00"))
        viewModel.onRetry()

        assertEquals(listOf(0, 0), repository.calls)
        assertEquals(1, list.groups.single().items.size)
    }

    @Test
    fun `다음 페이지를 못 받으면 목록은 두고 끝에 다시 시도를 둔다`() = runTest {
        repository.pages += page(0, totalPages = 2, shipped(5, "2026-12-16T16:40+09:00"))
        repository.pages += null
        createViewModel()

        viewModel.onLoadMore()
        assertTrue(list.isLoadMoreFailed)
        assertEquals(1, list.groups.single().items.size)

        viewModel.onLoadMore()
        assertEquals("실패한 뒤에는 스크롤로 다시 부르지 않는다", listOf(0, 1), repository.calls)

        repository.pages += page(1, totalPages = 2, shipped(4, "2026-12-10T10:00+09:00"))
        viewModel.onLoadMoreRetry()

        assertFalse(list.isLoadMoreFailed)
        assertEquals(listOf(0, 1, 1), repository.calls)
        assertEquals(listOf("어제", "이전"), list.groups.map { it.title })
    }

    @Test
    fun `알림이 없으면 빈 목록이다`() = runTest {
        createViewModel()

        assertTrue(list.groups.isEmpty())
    }

    @Test
    fun `자정을 넘겨 새로고침하면 오늘·어제 묶음을 다시 정한다`() = runTest {
        repository.pages += page(0, totalPages = 1, stockLow(6, "2026-12-17T09:20+09:00"))
        createViewModel()
        assertEquals("오늘", list.groups.single().title)

        clock.now = Instant.parse("2026-12-17T15:30:00Z") // 12-18 00:30 (서울)
        repository.pages += page(0, totalPages = 1, stockLow(6, "2026-12-17T09:20+09:00"))
        viewModel.onRefresh()

        assertFalse(state.isRefreshing)
        assertEquals("어제", list.groups.single().title)
    }

    @Test
    fun `알림을 누르면 바로 읽음으로 바꾸고 서버에 알린다`() = runTest {
        repository.pages += page(0, totalPages = 1, shipped(5, "2026-12-16T16:40+09:00"), stockLow(4, "2026-12-16T10:00+09:00"))
        createViewModel()
        assertTrue(state.hasUnread)

        viewModel.onItemClick(5)

        assertEquals(listOf(5L), repository.readIds)
        val items = list.groups.single().items
        assertTrue(items.first { it.id == 5L }.isRead)
        assertFalse(items.first { it.id == 4L }.isRead)
        assertTrue(state.hasUnread)

        viewModel.onItemClick(5)
        assertEquals("이미 읽은 알림은 다시 알리지 않는다", listOf(5L), repository.readIds)
    }

    @Test
    fun `읽음 처리가 실패하면 안 읽음으로 되돌린다`() = runTest {
        repository.pages += page(0, totalPages = 1, shipped(5, "2026-12-16T16:40+09:00"))
        repository.failRead = true
        createViewModel()

        viewModel.onItemClick(5)

        assertFalse(list.groups.single().items.single().isRead)
        assertEquals(null, state.message)
    }

    @Test
    fun `모두 읽음은 불러온 알림을 모두 읽음으로 바꾼다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            shipped(5, "2026-12-16T16:40+09:00"),
            stockLow(4, "2026-12-16T10:00+09:00"),
            shipped(3, "2026-12-10T10:00+09:00", read = true),
        )
        createViewModel()

        viewModel.onReadAllClick()

        assertEquals(1, repository.readAllCount)
        assertTrue(list.groups.flatMap { it.items }.all { it.isRead })
        assertFalse(state.hasUnread)

        viewModel.onReadAllClick()
        assertEquals("안 읽은 알림이 없으면 부르지 않는다", 1, repository.readAllCount)
    }

    @Test
    fun `모두 읽음이 실패하면 바꾼 알림만 되돌리고 안내한다`() = runTest {
        repository.pages += page(0, totalPages = 1, shipped(5, "2026-12-16T16:40+09:00"), shipped(3, "2026-12-10T10:00+09:00", read = true))
        repository.failReadAll = true
        createViewModel()

        viewModel.onReadAllClick()

        val items = list.groups.flatMap { it.items }
        assertFalse(items.first { it.id == 5L }.isRead)
        assertTrue("원래 읽은 알림은 그대로", items.first { it.id == 3L }.isRead)
        assertEquals("모두 읽음으로 바꾸지 못했습니다", state.message)

        viewModel.onMessageShown()
        assertEquals(null, state.message)
    }

    @Test
    fun `재고 알림을 누르고 바로 화면이 닫혀도 읽음 요청은 끝까지 보낸다`() = runTest {
        repository.pages += page(0, totalPages = 1, stockLow(6, "2026-12-17T09:20+09:00"))
        repository.gate = CompletableDeferred()
        createViewModel()

        viewModel.onItemClick(6)
        // 재고 탭으로 가면서 알림 화면이 닫히면 ViewModel의 범위가 취소된다.
        viewModel.viewModelScope.cancel()
        repository.gate!!.complete(Unit)

        assertEquals(listOf(6L), repository.completedReadIds)
    }

    @Test
    fun `모두 읽음을 누르고 바로 화면을 떠나도 끝까지 보낸다`() = runTest {
        repository.pages += page(0, totalPages = 1, shipped(5, "2026-12-16T16:40+09:00"))
        repository.gate = CompletableDeferred()
        createViewModel()

        viewModel.onReadAllClick()
        viewModel.viewModelScope.cancel()
        repository.gate!!.complete(Unit)

        assertEquals(1, repository.completedReadAllCount)
    }

    @Test
    fun `다음 페이지가 남아 있으면 불러온 알림을 다 읽었어도 모두 읽음을 누를 수 있다`() = runTest {
        // 최신 20개는 읽었지만 아직 안 불러온 이전 알림에 안 읽은 것이 있을 수 있다.
        repository.pages += page(0, totalPages = 2, shipped(5, "2026-12-16T16:40+09:00", read = true))
        createViewModel()

        assertTrue(state.hasUnread)
        viewModel.onReadAllClick()

        assertEquals(1, repository.readAllCount)
    }

    @Test
    fun `누르면 갈 곳은 종류와 출처 번호로 정한다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            shipped(5, "2026-12-17T10:00+09:00"),
            shipped(4, "2026-12-17T09:00+09:00").copy(sourceNo = null),
            stockLow(3, "2026-12-17T08:00+09:00"),
            stockLow(1, "2026-12-17T06:00+09:00").copy(sourceNo = null),
            shipped(2, "2026-12-17T07:00+09:00").copy(source = NotificationSource.PURCHASE_ORDER, sourceNo = "PO-2026-0001"),
        )
        createViewModel()

        val destinations = list.groups.single().items.associate { it.id to it.destination }
        assertEquals(NotificationDestination.Order("SO-2026-0003"), destinations[5])
        assertEquals(null, destinations[4])
        assertEquals(NotificationDestination.Stock("BAT-12V-60"), destinations[3])
        assertEquals("부품 코드가 없는 이전 알림은 재고 탭만", NotificationDestination.Stock(null), destinations[1])
        assertEquals("구매 발주는 앱에 화면이 없다", null, destinations[2])
    }

    @Test
    fun `아이콘은 웹처럼 종류로 고르고 긴급과 수량 차이 입고는 경고로 바꾼다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            shipped(6, "2026-12-17T10:00+09:00").copy(type = NotificationType.SO_SHIPPED),
            stockLow(5, "2026-12-17T09:00+09:00").copy(type = NotificationType.STOCK_LOW),
            shipped(4, "2026-12-17T08:00+09:00").copy(type = NotificationType.SO_RECEIVED_WITH_DISCREPANCY),
            stockLow(3, "2026-12-17T07:00+09:00").copy(type = NotificationType.STOCK_LOW, priority = NotificationPriority.URGENT),
            shipped(2, "2026-12-17T06:00+09:00").copy(source = NotificationSource.PURCHASE_ORDER, type = NotificationType.PO_APPROVED),
            shipped(1, "2026-12-17T05:00+09:00").copy(source = NotificationSource.UNKNOWN),
        )
        createViewModel()

        val icons = list.groups.single().items.associate { it.id to it.icon }
        assertEquals(NotificationIcon.CLIPBOARD, icons[6])
        assertEquals(NotificationIcon.BOX, icons[5])
        assertEquals(NotificationIcon.WARNING, icons[4])
        assertEquals("긴급은 종류와 상관없이 경고", NotificationIcon.WARNING, icons[3])
        assertEquals(NotificationIcon.CART, icons[2])
        assertEquals("종류를 모르면 출처로, 출처도 모르면 종", NotificationIcon.NOTICE, icons[1])
    }

    @Test
    fun `종류가 없는 이전 알림은 출처로 아이콘을 고른다`() = runTest {
        repository.pages += page(0, totalPages = 1, shipped(2, "2026-12-17T10:00+09:00"), stockLow(1, "2026-12-17T09:00+09:00"))
        createViewModel()

        val icons = list.groups.single().items.associate { it.id to it.icon }
        assertEquals(NotificationIcon.CLIPBOARD, icons[2])
        assertEquals(NotificationIcon.BOX, icons[1])
    }

    @Test
    fun `긴급은 긴급 표시를, 중요는 제목 앞 중요 글자를 단다`() = runTest {
        repository.pages += page(
            0,
            totalPages = 1,
            shipped(3, "2026-12-17T10:00+09:00").copy(priority = NotificationPriority.URGENT),
            shipped(2, "2026-12-17T09:00+09:00").copy(priority = NotificationPriority.HIGH),
            shipped(1, "2026-12-17T08:00+09:00"),
        )
        createViewModel()

        val items = list.groups.single().items.associateBy { it.id }
        assertTrue(items.getValue(3).isUrgent)
        assertNull(items.getValue(3).priorityLabel)
        assertFalse(items.getValue(2).isUrgent)
        assertEquals("중요", items.getValue(2).priorityLabel)
        assertFalse(items.getValue(1).isUrgent)
        assertNull(items.getValue(1).priorityLabel)
    }

    private class MutableClock(var now: Instant, private val zone: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
        override fun instant(): Instant = now
    }

    /** 부를 때마다 [pages]에서 하나씩 꺼낸다. null이면 서버 오류, 비어 있으면 빈 페이지다. */
    private class ScriptedNotificationRepository : NotificationRepository {
        override val readChanges = MutableSharedFlow<Unit>()
        val calls = mutableListOf<Int>()
        val pages = ArrayDeque<Page<Notification>?>()
        val readIds = mutableListOf<Long>()
        var readAllCount = 0
        var failRead = false
        var failReadAll = false

        /** 주면 읽음 요청이 이것을 기다린다. 기다린 뒤 끝난 요청만 아래에 남는다. */
        var gate: CompletableDeferred<Unit>? = null
        val completedReadIds = mutableListOf<Long>()
        var completedReadAllCount = 0

        override suspend fun getNotifications(page: Int, size: Int): Page<Notification> {
            calls += page
            if (pages.isEmpty()) return page(page, totalPages = 0)
            return pages.removeFirst() ?: throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
        }

        override suspend fun getUnreadCount(): Int = error("사용하지 않음")

        override suspend fun markAsRead(id: Long) {
            readIds += id
            gate?.await()
            if (failRead) throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
            completedReadIds += id
        }

        override suspend fun markAllAsRead() {
            readAllCount++
            gate?.await()
            if (failReadAll) throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
            completedReadAllCount++
        }
    }

    private companion object {
        fun page(page: Int, totalPages: Int, vararg notifications: Notification) = Page(
            content = notifications.toList(),
            page = page,
            size = 20,
            totalElements = notifications.size.toLong(),
            totalPages = totalPages,
        )

        fun shipped(id: Long, time: String, read: Boolean = false) = Notification(
            id = id,
            source = NotificationSource.SALES_ORDER,
            title = "발주 출고",
            body = "SO-2026-0003이 출고되었습니다. 도착 시 입고를 확인해 주세요.",
            sourceNo = "SO-2026-0003",
            isRead = read,
            createdAt = OffsetDateTime.parse(time),
        )

        fun stockLow(id: Long, time: String, read: Boolean = false) = Notification(
            id = id,
            source = NotificationSource.STOCK,
            title = "재고 부족",
            body = "배터리 12V 60Ah\n현재 5 EA · 안전재고 8 EA",
            sourceNo = "BAT-12V-60",
            isRead = read,
            createdAt = OffsetDateTime.parse(time),
        )
    }
}
