package com.allright.app.feature.order

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.Page
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.network.ApiException
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 다른 화면이 발주 현황을 열면서 고를 탭. 발주 현황 화면 기록의 [SavedStateHandle]에
 * [OrderFilter] 이름을 넣으면 그 탭으로 바꾼다. 예: 홈 "도착 대기" → 진행 중
 */
const val ORDER_LIST_FILTER_KEY = "orderListFilter"

/**
 * M-ORDER-LIST. 들어올 때 건수와 첫 페이지를 한 번씩 불러온다. 탭 이동·화면 회전에는 다시 부르지 않는다.
 * 검색어는 입력을 멈추고 300ms 뒤에, 상태 탭은 누르자마자 첫 페이지부터 다시 부른다.
 * 새로 부르면 이전 조회는 취소해서 늦게 끝난 결과가 화면을 덮지 않는다.
 * 발주를 요청·취소하거나 도착을 확정하면 건수와 목록을 다시 부른다.
 */
@HiltViewModel
class OrderListViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val salesOrderRepository: SalesOrderRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OrderListUiState(branchName = authRepository.currentUser.value?.tenancyName.orEmpty()),
    )
    val uiState: StateFlow<OrderListUiState> = _uiState.asStateFlow()

    private var countsJob: Job? = null

    /** 목록 조회(첫 페이지, 다음 페이지). 한 번에 하나만 돈다. */
    private var listJob: Job? = null

    /** 검색어 입력 뒤 기다리는 중인 조회 */
    private var searchJob: Job? = null

    /** 다음에 부를 페이지 번호(0부터) */
    private var nextPage = 0

    /** 목록을 다시 부르는 중이거나 검색어 입력을 기다리는 중이면 곧 첫 페이지로 바뀔 목록이라 이어 붙이지 않는다. */
    private val canLoadNextPage: Boolean
        get() = listJob?.isActive != true && searchJob?.isActive != true

    init {
        savedStateHandle.get<String>(ORDER_LIST_FILTER_KEY)?.let { name ->
            _uiState.update { it.copy(filter = OrderFilter.valueOf(name)) }
            savedStateHandle[ORDER_LIST_FILTER_KEY] = null
        }
        loadCounts()
        loadFirstPage()
        viewModelScope.launch {
            salesOrderRepository.orderChanges.collect {
                loadCounts()
                loadFirstPage(showLoading = false)
            }
        }
        // 화면이 이미 있을 때(탭 상태를 되살린 경우) 다른 화면이 넣은 탭을 받는다.
        viewModelScope.launch {
            savedStateHandle.getStateFlow<String?>(ORDER_LIST_FILTER_KEY, null).filterNotNull().collect { name ->
                savedStateHandle[ORDER_LIST_FILTER_KEY] = null
                _uiState.update { it.copy(keyword = "") }
                onFilterSelect(OrderFilter.valueOf(name))
            }
        }
    }

    fun onKeywordChange(keyword: String) {
        if (keyword == _uiState.value.keyword) return
        _uiState.update { it.copy(keyword = keyword) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            loadFirstPage()
        }
    }

    fun onFilterSelect(filter: OrderFilter) {
        if (filter == _uiState.value.filter) return
        _uiState.update { it.copy(filter = filter) }
        searchJob?.cancel()
        loadFirstPage()
    }

    /** 0건일 때 "필터 초기화". 검색어와 탭을 처음으로 돌린다. */
    fun onFilterClear() {
        searchJob?.cancel()
        _uiState.update { it.copy(keyword = "", filter = OrderFilter.ALL) }
        loadFirstPage()
    }

    /** 목록을 못 받았을 때 "다시 시도". 건수도 못 받았으면 같이 부른다. */
    fun onRetry() {
        if (_uiState.value.counts == OrderCountsState.Error) loadCounts()
        loadFirstPage()
    }

    /** 당겨서 새로고침. 지금 목록은 두고 건수와 첫 페이지를 다시 부른다. */
    fun onRefresh() {
        if (_uiState.value.isRefreshing) return
        searchJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true) }
        loadCounts()
        loadFirstPage(showLoading = false)
    }

    /** 목록 끝에 닿으면 다음 페이지. 실패한 뒤에는 [onLoadMoreRetry]로만 다시 부른다. */
    fun onLoadMore() {
        val list = _uiState.value.list as? OrderListState.Success ?: return
        if (!list.hasNext || list.isLoadingMore || list.isLoadMoreFailed || !canLoadNextPage) return
        loadNextPage()
    }

    fun onLoadMoreRetry() {
        val list = _uiState.value.list as? OrderListState.Success ?: return
        if (!list.isLoadMoreFailed || !canLoadNextPage) return
        loadNextPage()
    }

    /** 건수는 다시 부르는 동안 이전 값을 그대로 둔다. */
    private fun loadCounts() {
        countsJob?.cancel()
        countsJob = viewModelScope.launch {
            val counts = try {
                OrderCountsState.Success(salesOrderRepository.getOrderCounts())
            } catch (e: ApiException) {
                OrderCountsState.Error
            }
            _uiState.update { it.copy(counts = counts) }
        }
    }

    /** @param showLoading false면 지금 목록을 둔 채로 바꿔 끼운다(새로고침, 발주 변경). */
    private fun loadFirstPage(showLoading: Boolean = true) {
        listJob?.cancel()
        if (showLoading) _uiState.update { it.copy(list = OrderListState.Loading) }
        listJob = viewModelScope.launch {
            val list = try {
                val page = fetchPage(0)
                nextPage = 1
                OrderListState.Success(orders = page.content, hasNext = page.hasNext)
            } catch (e: ApiException) {
                OrderListState.Error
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
                // 페이지 사이에 새 발주가 생기면 순서가 밀려 같은 발주가 또 올 수 있어 한 번만 남긴다.
                updateList { list ->
                    list.copy(
                        orders = (list.orders + page.content).distinctBy { it.soNumber },
                        hasNext = page.hasNext,
                        isLoadingMore = false,
                    )
                }
            } catch (e: ApiException) {
                updateList { it.copy(isLoadingMore = false, isLoadMoreFailed = true) }
            }
        }
    }

    private suspend fun fetchPage(page: Int): Page<SalesOrderSummary> {
        val state = _uiState.value
        return salesOrderRepository.getOrders(
            keyword = state.keyword.trim(),
            statuses = state.filter.statuses,
            page = page,
            size = PAGE_SIZE,
        )
    }

    private fun updateList(transform: (OrderListState.Success) -> OrderListState.Success) {
        _uiState.update { state ->
            val list = state.list as? OrderListState.Success ?: return@update state
            state.copy(list = transform(list))
        }
    }

    private companion object {
        /** 화면 정의서 SO-04: 한 번에 20행 */
        const val PAGE_SIZE = 20
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
