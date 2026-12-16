package com.allright.app.feature.my

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.inventory.WorkLogRepository
import com.allright.app.data.user.AuthRepository
import com.allright.app.data.user.ProfileRepository
import com.allright.app.feature.worklog.MAX_PERIOD_DAYS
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
 * M-MY. 들어올 때 내 정보와 내 작업 이력 최근 5건을 한 번씩 불러온다. 화면 회전에는 다시 부르지 않는다.
 * 다른 화면에서 돌아오면 내 정보만 다시 받는다(비밀번호를 바꾸고 오면 마지막 변경일이 달라진다).
 * 이 앱에서 재고가 바뀌면(출고 등) 최근 작업을 다시 부른다.
 * 최근 로그인 기록은 시트를 열 때, 로그아웃은 확인 창을 거쳐서 한다.
 */
@HiltViewModel
class MyViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val workLogRepository: WorkLogRepository,
    inventoryRepository: InventoryRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(authRepository.currentUser.value.toMyUiState())
    val uiState: StateFlow<MyUiState> = _uiState.asStateFlow()

    private var profileJob: Job? = null
    private var recentWorkJob: Job? = null
    private var loginHistoryJob: Job? = null

    /** 처음 화면이 보일 때는 init에서 이미 불렀으니 다시 부르지 않는다. */
    private var hasResumed = false

    init {
        loadProfile()
        loadRecentWork()
        viewModelScope.launch {
            inventoryRepository.stockChanges.collect { loadRecentWork(showLoading = false) }
        }
    }

    /** 화면이 다시 보일 때. 처음 한 번은 넘기고, 그다음부터 내 정보를 다시 받는다. */
    fun onResume() {
        if (!hasResumed) {
            hasResumed = true
            return
        }
        loadProfile()
    }

    /** 최근 작업을 못 받았을 때 "다시 시도" */
    fun onRecentWorkRetry() {
        loadRecentWork()
    }

    /** 계정의 "최근 로그인 기록". 시트를 열고 그때 불러온다(열 때마다 새로 받는다). */
    fun onLoginHistoryClick() {
        loadLoginHistory()
    }

    fun onLoginHistoryRetry() {
        loadLoginHistory()
    }

    /** 시트를 닫으면 불러오던 기록도 취소해서 늦게 온 결과가 시트를 다시 열지 않게 한다. */
    fun onLoginHistoryDismiss() {
        loginHistoryJob?.cancel()
        loginHistoryJob = null
        _uiState.update { it.copy(loginHistory = null) }
    }

    /** "로그아웃"을 누르면 바로 로그아웃하지 않고 확인 창을 연다. 확인하면 화면이 로그아웃을 부른다. */
    fun onLogoutClick() {
        _uiState.update { it.copy(isLogoutDialogOpen = true) }
    }

    fun onLogoutDismiss() {
        _uiState.update { it.copy(isLogoutDialogOpen = false) }
    }

    /** 내 정보를 못 받으면 로그인 때 받은 정보를 그대로 둔다. 직책과 마지막 변경일만 빠진다. */
    private fun loadProfile() {
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            try {
                val profile = profileRepository.getMyProfile()
                _uiState.update { it.withProfile(profile, clock.zone) }
            } catch (e: ApiException) {
                // 기본 정보는 이미 보이고 있다.
            }
        }
    }

    /** 최근 5건은 기간과 관계없이 보여 주려고 서버가 허용하는 가장 긴 기간(365일)으로 부른다. */
    private fun loadRecentWork(showLoading: Boolean = true) {
        recentWorkJob?.cancel()
        if (showLoading) _uiState.update { it.copy(recentWork = RecentWorkState.Loading) }
        recentWorkJob = viewModelScope.launch {
            val recentWork = try {
                val today = LocalDate.now(clock)
                val page = workLogRepository.getMyWorkLogs(
                    keyword = "",
                    types = RECENT_WORK_TYPES,
                    from = today.minusDays(MAX_PERIOD_DAYS - 1),
                    to = today,
                    page = 0,
                    size = RECENT_WORK_SIZE,
                )
                RecentWorkState.Success(page.content.map { it.toRecentWorkItem(today, clock.zone) })
            } catch (e: ApiException) {
                RecentWorkState.Error
            }
            _uiState.update { it.copy(recentWork = recentWork) }
        }
    }

    private fun loadLoginHistory() {
        loginHistoryJob?.cancel()
        _uiState.update { it.copy(loginHistory = LoginHistoryState.Loading) }
        loginHistoryJob = viewModelScope.launch {
            val loginHistory = try {
                val today = LocalDate.now(clock)
                LoginHistoryState.Success(
                    profileRepository.getLoginHistories().map { it.toItem(today, clock.zone) },
                )
            } catch (e: ApiException) {
                LoginHistoryState.Error
            }
            _uiState.update { it.copy(loginHistory = loginHistory) }
        }
    }

    private companion object {
        /** 화면 정의서 M-MY: 내 작업 이력 최근 5건 */
        const val RECENT_WORK_SIZE = 5

        /** 내 작업 이력 화면처럼 입고·출고만 본다. */
        val RECENT_WORK_TYPES = setOf(StockMovementType.INBOUND, StockMovementType.OUTBOUND)
    }
}
