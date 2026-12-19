package com.allright.app.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.Page
import com.allright.app.core.model.Stock
import com.allright.app.core.model.User
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * M-INVENTORY. 들어올 때 요약과 첫 페이지를 한 번씩 불러온다. 탭 이동·화면 회전에는 다시 부르지 않는다.
 * 검색어는 입력을 멈추고 300ms 뒤에, 상태 탭은 누르자마자 첫 페이지부터 다시 부른다.
 * 새로 부르면 이전 조회는 취소해서 늦게 끝난 결과가 화면을 덮지 않는다.
 * 입고·출고로 재고가 바뀌면 요약과 목록을 다시 부른다.
 */
@HiltViewModel
class InventoryViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val inventoryRepository: InventoryRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        InventoryUiState(branchTitle = authRepository.currentUser.value.branchTitle()),
    )
    val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()

    private var summaryJob: Job? = null

    /** 목록 조회(첫 페이지, 다음 페이지). 한 번에 하나만 돈다. */
    private var listJob: Job? = null

    /** 검색어 입력 뒤 기다리는 중인 조회 */
    private var searchJob: Job? = null
    private var detailJob: Job? = null

    /** 다음에 부를 페이지 번호(0부터) */
    private var nextPage = 0

    /**
     * 다음 페이지를 불러도 되면 true. 목록을 다시 부르는 중이거나 검색어 입력을 기다리는 중이면
     * 곧 첫 페이지로 바뀔 목록이라, 지금 [nextPage]로 이어 붙이면 순서가 어긋난다.
     */
    private val canLoadNextPage: Boolean
        get() = listJob?.isActive != true && searchJob?.isActive != true

    init {
        loadSummary()
        loadFirstPage()
        viewModelScope.launch {
            inventoryRepository.stockChanges.collect {
                loadSummary()
                loadFirstPage(showLoading = false)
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

    fun onFilterSelect(filter: StockFilter) {
        if (filter == _uiState.value.filter) return
        _uiState.update { it.copy(filter = filter) }
        searchJob?.cancel()
        loadFirstPage()
    }

    /** 0건일 때 "필터 초기화". 검색어와 탭을 처음으로 돌린다. */
    fun onFilterClear() {
        searchJob?.cancel()
        _uiState.update { it.copy(keyword = "", filter = StockFilter.ALL) }
        loadFirstPage()
    }

    /** 목록을 못 받았을 때 "다시 시도". 요약도 못 받았으면 같이 부른다. */
    fun onRetry() {
        if (_uiState.value.summary == StockSummaryState.Error) loadSummary()
        loadFirstPage()
    }

    /** 당겨서 새로고침. 지금 목록은 두고 요약과 첫 페이지를 다시 부른다. */
    fun onRefresh() {
        if (_uiState.value.isRefreshing) return
        searchJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true) }
        loadSummary()
        loadFirstPage(showLoading = false)
    }

    /** 목록 끝에 닿으면 다음 페이지. 실패한 뒤에는 [onLoadMoreRetry]로만 다시 부른다. */
    fun onLoadMore() {
        val list = _uiState.value.list as? StockListState.Success ?: return
        if (!list.hasNext || list.isLoadingMore || list.isLoadMoreFailed || !canLoadNextPage) return
        loadNextPage()
    }

    fun onLoadMoreRetry() {
        val list = _uiState.value.list as? StockListState.Success ?: return
        if (!list.isLoadMoreFailed || !canLoadNextPage) return
        loadNextPage()
    }

    fun onStockClick(stock: Stock) {
        _uiState.update { it.copy(detail = StockDetailState.Loading(stock.sku, stock.itemName)) }
        loadDetail(stock.sku, stock.itemName)
    }

    /** 다른 화면이 정해 준 부품의 상세를 연다(재고 부족 알림). 이름을 모르니 불러오는 동안은 부품 코드를 제목으로 쓴다. */
    fun onStockRequest(sku: String) {
        _uiState.update { it.copy(detail = StockDetailState.Loading(sku, sku)) }
        loadDetail(sku, sku)
    }

    fun onDetailRetry() {
        val detail = _uiState.value.detail as? StockDetailState.Error ?: return
        _uiState.update { it.copy(detail = StockDetailState.Loading(detail.sku, detail.itemName)) }
        loadDetail(detail.sku, detail.itemName)
    }

    /** 시트를 닫으면 불러오던 상세도 취소해서 늦게 온 결과가 시트를 다시 열지 않게 한다. */
    fun onDetailDismiss() {
        detailJob?.cancel()
        detailJob = null
        _uiState.update { it.copy(detail = null) }
    }

    /** 요약은 다시 부르는 동안 이전 건수를 그대로 둔다. */
    private fun loadSummary() {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            val summary = try {
                StockSummaryState.Success(inventoryRepository.getStockSummary())
            } catch (e: ApiException) {
                StockSummaryState.Error
            }
            _uiState.update { it.copy(summary = summary) }
        }
    }

    /** @param showLoading false면 지금 목록을 둔 채로 바꿔 끼운다(새로고침, 재고 변경). */
    private fun loadFirstPage(showLoading: Boolean = true) {
        listJob?.cancel()
        if (showLoading) _uiState.update { it.copy(list = StockListState.Loading) }
        listJob = viewModelScope.launch {
            val list = try {
                val page = fetchPage(0)
                nextPage = 1
                StockListState.Success(stocks = page.content, hasNext = page.hasNext)
            } catch (e: ApiException) {
                StockListState.Error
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
                // 페이지 사이에 재고가 바뀌면 순서가 밀려 같은 재고가 또 올 수 있어 한 번만 남긴다.
                updateList { list ->
                    list.copy(
                        stocks = (list.stocks + page.content).distinctBy { it.sku to it.warehouseCode },
                        hasNext = page.hasNext,
                        isLoadingMore = false,
                    )
                }
            } catch (e: ApiException) {
                updateList { it.copy(isLoadingMore = false, isLoadMoreFailed = true) }
            }
        }
    }

    private suspend fun fetchPage(page: Int): Page<Stock> {
        val state = _uiState.value
        return inventoryRepository.getStocks(
            keyword = state.keyword.trim(),
            statuses = state.filter.statuses,
            page = page,
            size = PAGE_SIZE,
        )
    }

    private fun updateList(transform: (StockListState.Success) -> StockListState.Success) {
        _uiState.update { state ->
            val list = state.list as? StockListState.Success ?: return@update state
            state.copy(list = transform(list))
        }
    }

    private fun loadDetail(sku: String, itemName: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val detail = try {
                val result = inventoryRepository.getStockItemDetail(sku)
                StockDetailState.Success(result.toStockDetail(LocalDate.now(clock), clock.zone))
            } catch (e: ApiException) {
                StockDetailState.Error(sku, itemName)
            }
            _uiState.update { it.copy(detail = detail) }
        }
    }

    private companion object {
        /** 화면 정의서 M-INVENTORY: 한 번에 20행 */
        const val PAGE_SIZE = 20
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}

private fun User?.branchTitle(): String =
    if (this == null) "" else listOfNotNull(tenancyName, tenancyCode).joinToString(" · ")
