package com.allright.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.User
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.WorkContext
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.notification.NotificationRepository
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * M-HOME. 화면에 처음 들어올 때 요약과 알림 수를 한 번씩 불러온다.
 * ViewModel이 탭 이동·화면 회전에도 남아 있어서 다시 부르지 않는다.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val inventoryRepository: InventoryRepository,
    private val notificationRepository: NotificationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(authRepository.currentUser.value.toHomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        loadSummary()
        loadUnreadNotificationCount()
    }

    /** 요약을 다시 불러온다. 불러오지 못했을 때 "다시 시도"에서 쓴다. */
    fun retrySummary() {
        loadSummary()
    }

    private fun loadSummary() {
        _uiState.update { it.copy(summary = HomeSummaryState.Loading) }
        viewModelScope.launch {
            val summaryState = try {
                val summary = inventoryRepository.getMobileSummary()
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                HomeSummaryState.Success(
                    awaitingReceiptCount = summary.awaitingReceiptCount,
                    recentActivities = summary.recentMovements
                        .take(RECENT_ACTIVITY_COUNT)
                        .map { it.toRecentActivity(today, zone) },
                )
            } catch (e: ApiException) {
                HomeSummaryState.Error
            }
            _uiState.update { it.copy(summary = summaryState) }
        }
    }

    /** 알림 수는 못 불러와도 홈을 막지 않는다. 배지만 숨긴 채로 둔다. */
    private fun loadUnreadNotificationCount() {
        viewModelScope.launch {
            try {
                val count = notificationRepository.getUnreadCount()
                _uiState.update { it.copy(unreadNotificationCount = count) }
            } catch (e: ApiException) {
                _uiState.update { it.copy(unreadNotificationCount = 0) }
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
    workContext == WorkContext.FIELD -> "정비사"
    else -> "지점 직원"
}
