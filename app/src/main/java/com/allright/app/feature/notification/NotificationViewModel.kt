package com.allright.app.feature.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.Notification
import com.allright.app.core.model.Page
import com.allright.app.core.network.ApiException
import com.allright.app.data.notification.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * M-NOTI. 들어올 때 내 알림 첫 페이지를 한 번 불러온다. 화면 회전에는 다시 부르지 않는다.
 * 목록 끝에 닿으면 다음 페이지를 이어 붙이고, 당겨서 새로고침하면 첫 페이지부터 다시 받는다.
 * 새로 부르면 이전 조회는 취소해서 늦게 끝난 결과가 화면을 덮지 않는다.
 * 읽음 처리는 화면부터 바꾸고 서버에 알린다. 서버가 실패하면 바꾼 알림만 안 읽음으로 되돌린다.
 * 읽음 요청은 화면을 바로 떠나도(재고 탭으로 이동, 뒤로 가기) 끝까지 보낸다([NonCancellable]).
 */
@HiltViewModel
class NotificationViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationUiState())
    val uiState: StateFlow<NotificationUiState> = _uiState.asStateFlow()

    /** 불러온 알림. 다음 페이지를 이어 붙인 뒤 날짜별로 다시 묶는다. */
    private var notifications: List<Notification> = emptyList()

    /** 목록 조회(첫 페이지, 다음 페이지). 한 번에 하나만 돈다. */
    private var listJob: Job? = null

    /** 다음에 부를 페이지 번호(0부터) */
    private var nextPage = 0

    init {
        loadFirstPage()
    }

    /**
     * 알림을 누르면 읽음으로 바꾼다. 갈 화면이 있으면 화면이 이동은 따로 한다(읽음 결과를 기다리지 않는다).
     * 재고 알림은 이동하면서 이 화면을 닫으므로, 요청이 취소되지 않게 끝까지 보낸다.
     * 이미 읽은 알림은 서버에 다시 알리지 않는다.
     */
    fun onItemClick(id: Long) {
        val notification = notifications.firstOrNull { it.id == id } ?: return
        if (notification.isRead) return
        setRead(setOf(id), isRead = true)
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { notificationRepository.markAsRead(id) }
            } catch (e: ApiException) {
                setRead(setOf(id), isRead = false)
            }
        }
    }

    /**
     * 상단바 "모두 읽음". 불러온 안 읽은 알림을 모두 읽음으로 바꾸고, 실패하면 되돌리고 안내한다.
     * 서버는 아직 안 불러온 이전 알림까지 모두 읽음으로 바꾸므로, 다음 페이지가 남아 있으면 불러온 알림을 다 읽었어도 보낸다.
     */
    fun onReadAllClick() {
        if (!_uiState.value.hasUnread) return
        val unreadIds = notifications.filterNot { it.isRead }.map { it.id }.toSet()
        setRead(unreadIds, isRead = true)
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { notificationRepository.markAllAsRead() }
            } catch (e: ApiException) {
                setRead(unreadIds, isRead = false)
                _uiState.update { it.copy(message = "모두 읽음으로 바꾸지 못했습니다") }
            }
        }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }

    /** 목록을 못 받았을 때 "다시 시도" */
    fun onRetry() {
        loadFirstPage()
    }

    /** 당겨서 새로고침. 지금 목록은 두고 첫 페이지를 다시 부른다. 날짜가 바뀌었으면 오늘·어제 묶음도 다시 정해진다. */
    fun onRefresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true) }
        loadFirstPage(showLoading = false)
    }

    /** 목록 끝에 닿으면 다음 페이지. 실패한 뒤에는 [onLoadMoreRetry]로만 다시 부른다. */
    fun onLoadMore() {
        val list = _uiState.value.list as? NotificationListState.Success ?: return
        if (!list.hasNext || list.isLoadingMore || list.isLoadMoreFailed || listJob?.isActive == true) return
        loadNextPage()
    }

    fun onLoadMoreRetry() {
        val list = _uiState.value.list as? NotificationListState.Success ?: return
        if (!list.isLoadMoreFailed || listJob?.isActive == true) return
        loadNextPage()
    }

    /** @param showLoading false면 지금 목록을 둔 채로 바꿔 끼운다(새로고침). */
    private fun loadFirstPage(showLoading: Boolean = true) {
        listJob?.cancel()
        if (showLoading) _uiState.update { it.copy(list = NotificationListState.Loading) }
        listJob = viewModelScope.launch {
            val list = try {
                val page = notificationRepository.getNotifications(page = 0, size = PAGE_SIZE)
                nextPage = 1
                notifications = page.content
                success(page)
            } catch (e: ApiException) {
                NotificationListState.Error
            }
            _uiState.update { it.copy(list = list, isRefreshing = false) }
        }
    }

    private fun loadNextPage() {
        updateList { it.copy(isLoadingMore = true, isLoadMoreFailed = false) }
        listJob = viewModelScope.launch {
            try {
                val page = notificationRepository.getNotifications(page = nextPage, size = PAGE_SIZE)
                nextPage = page.page + 1
                // 페이지 사이에 새 알림이 오면 순서가 밀려 같은 알림이 또 올 수 있어 한 번만 남긴다.
                notifications = (notifications + page.content).distinctBy { it.id }
                _uiState.update { it.copy(list = success(page)) }
            } catch (e: ApiException) {
                updateList { it.copy(isLoadingMore = false, isLoadMoreFailed = true) }
            }
        }
    }

    /** 지금까지 받은 [notifications]를 날짜별로 묶고 [page]의 다음 페이지 여부를 쓴다. */
    private fun success(page: Page<Notification>) = NotificationListState.Success(
        groups = notifications.groupByDay(LocalDate.now(clock), clock.zone),
        hasNext = page.hasNext,
    )

    /** [ids] 알림의 읽음 여부를 바꾸고 목록을 다시 묶는다. 목록이 아직 없으면 화면은 그대로다. */
    private fun setRead(ids: Set<Long>, isRead: Boolean) {
        notifications = notifications.map { if (it.id in ids) it.copy(isRead = isRead) else it }
        val groups = notifications.groupByDay(LocalDate.now(clock), clock.zone)
        updateList { it.copy(groups = groups) }
    }

    private fun updateList(transform: (NotificationListState.Success) -> NotificationListState.Success) {
        _uiState.update { state ->
            val list = state.list as? NotificationListState.Success ?: return@update state
            state.copy(list = transform(list))
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
