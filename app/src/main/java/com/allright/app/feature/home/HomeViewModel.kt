package com.allright.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.User
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.WorkContext
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.NetworkMonitor
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.notification.NotificationRepository
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * M-HOME. 화면에 처음 들어올 때 요약과 알림 수를 한 번씩 불러온다.
 * ViewModel이 탭 이동·화면 회전에도 남아 있어서 요약은 다시 부르지 않는다. 재고가 바뀌었을 때만 다시 부른다.
 * 알림 수는 홈이 다시 보일 때마다 다시 받는다(알림 화면에서 읽고 돌아오거나 그사이 새 알림이 왔을 수 있다).
 * 이 앱에서 알림을 읽음으로 바꾸면 그 요청이 끝났을 때도 다시 받는다(홈의 조회가 읽음 요청보다 먼저 끝날 수 있다).
 * 날짜가 바뀌면 API를 다시 부르지 않고 최근 활동의 "오늘·어제" 글자만 다시 만든다.
 * 인터넷 연결이 끊기면 스캔 카드를 막고, 다시 연결되면 요약과 알림 수를 다시 받는다.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val inventoryRepository: InventoryRepository,
    private val notificationRepository: NotificationRepository,
    networkMonitor: NetworkMonitor,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(authRepository.currentUser.value.toHomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** 마지막으로 받은 최근 활동 원본. 날짜가 바뀌면 이것으로 글자를 다시 만든다. */
    private var recentMovements: List<StockMovement> = emptyList()

    /** 최근 활동 글자를 만든 날짜. */
    private var formattedDate: LocalDate? = null

    /** 처음 화면이 보일 때는 init에서 알림 수를 이미 불렀으니 다시 부르지 않는다. */
    private var hasResumed = false

    private var unreadCountJob: Job? = null

    init {
        loadSummary()
        loadUnreadNotificationCount()
        // 출고 등으로 재고가 바뀌면 요약(도착 대기·최근 활동)을 다시 불러온다.
        viewModelScope.launch {
            inventoryRepository.stockChanges.collect { loadSummary() }
        }
        viewModelScope.launch {
            notificationRepository.readChanges.collect { loadUnreadNotificationCount() }
        }
        viewModelScope.launch {
            var wasOffline = false
            networkMonitor.isOnline.collect { isOnline ->
                _uiState.update { it.copy(isOffline = !isOnline) }
                // 끊긴 동안 실패했을 조회를 연결되자마자 다시 받는다.
                if (isOnline && wasOffline) {
                    loadSummary()
                    loadUnreadNotificationCount()
                }
                wasOffline = !isOnline
            }
        }
    }

    /** 요약을 다시 불러온다. 불러오지 못했을 때 "다시 시도"에서 쓴다. */
    fun retrySummary() {
        loadSummary()
    }

    /** 홈이 보일 때마다(알림 화면에서 돌아옴, 앱으로 돌아옴, 홈 탭) 부른다. 처음 한 번은 알림 수를 넘긴다. */
    fun onResume() {
        refreshRelativeDates()
        if (!hasResumed) {
            hasResumed = true
            return
        }
        loadUnreadNotificationCount()
    }

    /** 화면에 돌아올 때 부른다. 날짜가 바뀌었을 때만 "오늘·어제" 글자를 다시 만든다. */
    fun refreshRelativeDates() {
        val summary = _uiState.value.summary as? HomeSummaryState.Success ?: return
        if (formattedDate == LocalDate.now(clock)) return
        _uiState.update { it.copy(summary = summary.copy(recentActivities = formatRecentActivities())) }
    }

    private fun loadSummary() {
        _uiState.update { it.copy(summary = HomeSummaryState.Loading) }
        viewModelScope.launch {
            val summaryState = try {
                val summary = inventoryRepository.getMobileSummary()
                recentMovements = summary.recentMovements.take(RECENT_ACTIVITY_COUNT)
                HomeSummaryState.Success(
                    awaitingReceiptCount = summary.awaitingReceiptCount,
                    recentActivities = formatRecentActivities(),
                )
            } catch (e: ApiException) {
                HomeSummaryState.Error
            }
            _uiState.update { it.copy(summary = summaryState) }
        }
    }

    /** [recentMovements]를 오늘 날짜 기준 글자로 바꾸고, 바꾼 날짜를 기억한다. */
    private fun formatRecentActivities(): List<RecentActivity> {
        val today = LocalDate.now(clock)
        formattedDate = today
        return recentMovements.map { it.toRecentActivity(today, clock.zone) }
    }

    /**
     * 알림 수는 못 불러와도 홈을 막지 않는다. 배지는 마지막으로 받은 수 그대로 두고(처음이면 숨김),
     * 다음에 홈이 보일 때 다시 받는다. 새로 부르면 이전 조회는 취소해 늦게 온 수가 덮지 않게 한다.
     */
    private fun loadUnreadNotificationCount() {
        unreadCountJob?.cancel()
        unreadCountJob = viewModelScope.launch {
            try {
                val count = notificationRepository.getUnreadCount()
                _uiState.update { it.copy(unreadNotificationCount = count) }
            } catch (e: ApiException) {
                // 배지는 그대로 둔다.
            }
        }
    }

    private companion object {
        /** 화면 정의서 M-HOME: 최근 활동 3행 */
        const val RECENT_ACTIVITY_COUNT = 3
    }
}

private fun User?.toHomeUiState(): HomeUiState {
    if (this == null) return HomeUiState()
    return HomeUiState(
        branchTitle = listOfNotNull(tenancyName, tenancyCode).joinToString(" · "),
        userName = name,
        jobLabel = jobLabel(),
    )
}

private fun User.jobLabel(): String = when {
    role == UserRole.BRANCH_MANAGER -> "지점장"
    workContext == WorkContext.MOBILE -> "정비사"
    else -> "지점 직원"
}
