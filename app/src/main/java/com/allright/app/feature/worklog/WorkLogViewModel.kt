package com.allright.app.feature.worklog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.Page
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.WorkLogRepository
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
 * M-WORKLOG. 들어올 때 최근 30일 입고·출고 첫 페이지를 한 번 불러온다. 화면 회전에는 다시 부르지 않는다.
 * 조정은 본사 업무라 부르지 않는다.
 * 새로 부르면 이전 조회는 취소해서 늦게 끝난 결과가 화면을 덮지 않는다.
 */
@HiltViewModel
class WorkLogViewModel @Inject constructor(
    private val workLogRepository: WorkLogRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LocalDate.now(clock).let { today ->
            WorkLogUiState(from = today.minusDays(DEFAULT_PERIOD_DAYS - 1), to = today)
        },
    )
    val uiState: StateFlow<WorkLogUiState> = _uiState.asStateFlow()

    /** 불러온 이력. 다음 페이지를 이어 붙인 뒤 날짜별로 다시 묶는다. */
    private var entries: List<WorkLogEntry> = emptyList()

    /** 목록 조회(첫 페이지, 다음 페이지). 한 번에 하나만 돈다. */
    private var listJob: Job? = null

    /** 다음에 부를 페이지 번호(0부터) */
    private var nextPage = 0

    init {
        loadFirstPage()
    }

    /** 목록을 못 받았을 때 "다시 시도" */
    fun onRetry() {
        loadFirstPage()
    }

    /** 당겨서 새로고침. 지금 목록은 두고 첫 페이지를 다시 부른다. */
    fun onRefresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true) }
        loadFirstPage(showLoading = false)
    }

    /** 목록 끝에 닿으면 다음 페이지. 실패한 뒤에는 [onLoadMoreRetry]로만 다시 부른다. */
    fun onLoadMore() {
        val list = _uiState.value.list as? WorkLogListState.Success ?: return
        if (!list.hasNext || list.isLoadingMore || list.isLoadMoreFailed || listJob?.isActive == true) return
        loadNextPage()
    }

    fun onLoadMoreRetry() {
        val list = _uiState.value.list as? WorkLogListState.Success ?: return
        if (!list.isLoadMoreFailed || listJob?.isActive == true) return
        loadNextPage()
    }

    /** @param showLoading false면 지금 목록을 둔 채로 바꿔 끼운다(새로고침). */
    private fun loadFirstPage(showLoading: Boolean = true) {
        listJob?.cancel()
        if (showLoading) _uiState.update { it.copy(list = WorkLogListState.Loading) }
        listJob = viewModelScope.launch {
            val list = try {
                val page = fetchPage(0)
                nextPage = 1
                entries = page.content
                success(page)
            } catch (e: ApiException) {
                WorkLogListState.Error
            }
            _uiState.update { it.copy(list = list, isRefreshing = false) }
        }
    }

    private fun loadNextPage() {
        updateList { it.copy(isLoadingMore = true, isLoadMoreFailed = false) }
        listJob = viewModelScope.launch {
            try {
                val page = fetchPage(nextPage)
                nextPage = page.page + 1
                // 페이지 사이에 새 이력이 생기면 순서가 밀려 같은 이력이 또 올 수 있어 한 번만 남긴다.
                entries = (entries + page.content).distinctBy { it.id }
                _uiState.update { it.copy(list = success(page)) }
            } catch (e: ApiException) {
                updateList { it.copy(isLoadingMore = false, isLoadMoreFailed = true) }
            }
        }
    }

    private suspend fun fetchPage(page: Int): Page<WorkLogEntry> {
        val state = _uiState.value
        return workLogRepository.getMyWorkLogs(
            keyword = "",
            types = TYPES,
            from = state.from,
            to = state.to,
            page = page,
            size = PAGE_SIZE,
        )
    }

    /** 지금까지 받은 [entries]를 날짜별로 묶고 [page]의 건수와 다음 페이지 여부를 쓴다. */
    private fun success(page: Page<WorkLogEntry>) = WorkLogListState.Success(
        days = entries.groupByDay(LocalDate.now(clock), clock.zone),
        totalCount = page.totalElements,
        hasNext = page.hasNext,
    )

    private fun updateList(transform: (WorkLogListState.Success) -> WorkLogListState.Success) {
        _uiState.update { state ->
            val list = state.list as? WorkLogListState.Success ?: return@update state
            state.copy(list = transform(list))
        }
    }

    private companion object {
        /** 화면 정의서 M-WORKLOG: 기본 기간 최근 30일(오늘 포함) */
        const val DEFAULT_PERIOD_DAYS = 30L
        const val PAGE_SIZE = 20

        /** 지점 직원이 하는 입고·출고만 본다. */
        val TYPES = setOf(StockMovementType.INBOUND, StockMovementType.OUTBOUND)
    }
}
