package com.allright.app.feature.worklog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.Page
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.network.ApiException
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.inventory.WorkLogRepository
import com.allright.app.feature.inventory.StockDetailState
import com.allright.app.feature.inventory.toStockDetail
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
 * 내 작업 이력 화면이 받는 부품 코드의 이름. 화면 경로(`WorkLogRoute`)의 값 이름과 같아야
 * [SavedStateHandle]에서 꺼낼 수 있다.
 */
const val WORK_LOG_SKU_KEY = "sku"

/**
 * M-WORKLOG. 들어올 때 최근 30일 입고·출고 첫 페이지를 한 번 불러온다. 화면 회전에는 다시 부르지 않는다.
 * 재고 부품 상세에서 들어오면 그 부품 코드를 검색 칸에 넣고 부른다.
 * 검색어는 입력을 멈추고 300ms 뒤에, 구분 탭과 기간은 누르자마자 첫 페이지부터 다시 부른다.
 * "직접"은 기간 시트를 열고, 시트에서 시작일과 종료일을 고른 뒤에 부른다.
 * 카드를 누르면 작업 상세 시트를, 거기서 "이 부품 재고 보기"를 누르면 재고 부품 상세 시트를 이 화면 위에 연다.
 * 새로 부르면 이전 조회는 취소해서 늦게 끝난 결과가 화면을 덮지 않는다.
 */
@HiltViewModel
class WorkLogViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val workLogRepository: WorkLogRepository,
    private val inventoryRepository: InventoryRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LocalDate.now(clock).let { today ->
            WorkLogUiState(
                keyword = savedStateHandle.get<String>(WORK_LOG_SKU_KEY).orEmpty(),
                today = today,
                from = WorkLogPeriod.MONTH.startDate(today),
                to = today,
            )
        },
    )
    val uiState: StateFlow<WorkLogUiState> = _uiState.asStateFlow()

    /** 불러온 이력. 다음 페이지를 이어 붙인 뒤 날짜별로 다시 묶는다. */
    private var entries: List<WorkLogEntry> = emptyList()

    /** 목록 조회(첫 페이지, 다음 페이지). 한 번에 하나만 돈다. */
    private var listJob: Job? = null

    /** 검색어 입력 뒤 기다리는 중인 조회 */
    private var searchJob: Job? = null

    /** 재고 부품 상세 조회 */
    private var stockDetailJob: Job? = null

    /** 다음에 부를 페이지 번호(0부터) */
    private var nextPage = 0

    /**
     * 다음 페이지를 불러도 되면 true. 목록을 다시 부르는 중이거나 검색어 입력을 기다리는 중이면
     * 곧 첫 페이지로 바뀔 목록이라, 지금 [nextPage]로 이어 붙이면 순서가 어긋난다.
     */
    private val canLoadNextPage: Boolean
        get() = listJob?.isActive != true && searchJob?.isActive != true

    init {
        loadFirstPage()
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

    fun onTypeSelect(type: WorkLogType) {
        if (type == _uiState.value.type) return
        _uiState.update { it.copy(type = type) }
        searchJob?.cancel()
        loadFirstPage()
    }

    /**
     * 기간을 고르면 오늘을 끝 날로 다시 정한다. "직접"은 시트만 열고, 고른 뒤에 [onCustomPeriodSelect]로 바뀐다.
     * 같은 기간을 다시 눌러도 그사이 날짜가 바뀌었으면 오늘 기준으로 다시 부른다.
     */
    fun onPeriodSelect(period: WorkLogPeriod) {
        if (period == WorkLogPeriod.CUSTOM) {
            onPeriodSheetOpen()
            return
        }
        val today = LocalDate.now(clock)
        if (period == _uiState.value.period && today == _uiState.value.today) return
        _uiState.update { it.copy(period = period, today = today, from = period.startDate(today), to = today) }
        searchJob?.cancel()
        loadFirstPage()
    }

    /** "직접"을 누르거나 기간 칸을 누르면 기간 시트를 연다. 자정을 넘겨 열 수도 있어 오늘을 다시 잰다. */
    fun onPeriodSheetOpen() {
        _uiState.update { it.copy(today = LocalDate.now(clock), isPeriodSheetOpen = true) }
    }

    /** 기간 시트를 고르지 않고 닫으면 기간은 그대로다. */
    fun onPeriodSheetDismiss() {
        _uiState.update { it.copy(isPeriodSheetOpen = false) }
    }

    /** 기간 시트에서 고른 기간으로 첫 페이지부터 다시 부른다. 고를 수 있는 날은 시트가 막는다. */
    fun onCustomPeriodSelect(from: LocalDate, to: LocalDate) {
        _uiState.update {
            it.copy(period = WorkLogPeriod.CUSTOM, from = from, to = to, isPeriodSheetOpen = false)
        }
        searchJob?.cancel()
        loadFirstPage()
    }

    /** 0건일 때 "필터 초기화". 검색어, 구분, 기간을 처음으로 돌린다. */
    fun onFilterClear() {
        searchJob?.cancel()
        val today = LocalDate.now(clock)
        _uiState.update {
            it.copy(
                keyword = "",
                type = WorkLogType.ALL,
                period = WorkLogPeriod.MONTH,
                today = today,
                from = WorkLogPeriod.MONTH.startDate(today),
                to = today,
            )
        }
        loadFirstPage()
    }

    /** 카드를 누르면 받아 둔 이력으로 작업 상세 시트를 연다. 서버에 다시 묻지 않는다. */
    fun onItemClick(id: Long) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        _uiState.update { it.copy(detail = entry.toDetail(LocalDate.now(clock), clock.zone)) }
    }

    fun onDetailDismiss() {
        _uiState.update { it.copy(detail = null) }
    }

    /** 작업 상세의 "이 부품 재고 보기". 작업 상세를 닫고 그 부품의 재고 상세 시트를 연다. */
    fun onStockClick() {
        val detail = _uiState.value.detail ?: return
        _uiState.update {
            it.copy(detail = null, stockDetail = StockDetailState.Loading(detail.sku, detail.itemName))
        }
        loadStockDetail(detail.sku, detail.itemName)
    }

    fun onStockDetailRetry() {
        val stockDetail = _uiState.value.stockDetail as? StockDetailState.Error ?: return
        _uiState.update { it.copy(stockDetail = StockDetailState.Loading(stockDetail.sku, stockDetail.itemName)) }
        loadStockDetail(stockDetail.sku, stockDetail.itemName)
    }

    /** 시트를 닫으면 불러오던 재고 상세도 취소해서 늦게 온 결과가 시트를 다시 열지 않게 한다. */
    fun onStockDetailDismiss() {
        stockDetailJob?.cancel()
        stockDetailJob = null
        _uiState.update { it.copy(stockDetail = null) }
    }

    /** 재고 상세의 "내 작업 이력에서 보기". 이미 이 화면이라 시트를 닫고 그 부품 코드로 거른다. */
    fun onStockDetailWorkLogClick(sku: String) {
        onStockDetailDismiss()
        if (sku == _uiState.value.keyword) return
        _uiState.update { it.copy(keyword = sku) }
        searchJob?.cancel()
        loadFirstPage()
    }

    /** 목록을 못 받았을 때 "다시 시도" */
    fun onRetry() {
        loadFirstPage()
    }

    /**
     * 당겨서 새로고침. 지금 목록은 두고 첫 페이지를 다시 부른다.
     * 화면을 켜 둔 채 날짜가 바뀌었으면 기간 버튼(오늘·7일·30일)의 날짜를 오늘 기준으로 다시 정한다. 직접 고른 기간은 그대로다.
     */
    fun onRefresh() {
        if (_uiState.value.isRefreshing) return
        searchJob?.cancel()
        val today = LocalDate.now(clock)
        _uiState.update {
            val dated = if (it.period == WorkLogPeriod.CUSTOM) {
                it.copy(today = today)
            } else {
                it.copy(today = today, from = it.period.startDate(today), to = today)
            }
            dated.copy(isRefreshing = true)
        }
        loadFirstPage(showLoading = false)
    }

    /** 목록 끝에 닿으면 다음 페이지. 실패한 뒤에는 [onLoadMoreRetry]로만 다시 부른다. */
    fun onLoadMore() {
        val list = _uiState.value.list as? WorkLogListState.Success ?: return
        if (!list.hasNext || list.isLoadingMore || list.isLoadMoreFailed || !canLoadNextPage) return
        loadNextPage()
    }

    fun onLoadMoreRetry() {
        val list = _uiState.value.list as? WorkLogListState.Success ?: return
        if (!list.isLoadMoreFailed || !canLoadNextPage) return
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

    private fun loadStockDetail(sku: String, itemName: String) {
        stockDetailJob?.cancel()
        stockDetailJob = viewModelScope.launch {
            val detail = try {
                val result = inventoryRepository.getStockItemDetail(sku)
                StockDetailState.Success(result.toStockDetail(LocalDate.now(clock), clock.zone))
            } catch (e: ApiException) {
                StockDetailState.Error(sku, itemName)
            }
            _uiState.update { it.copy(stockDetail = detail) }
        }
    }

    private suspend fun fetchPage(page: Int): Page<WorkLogEntry> {
        val state = _uiState.value
        return workLogRepository.getMyWorkLogs(
            keyword = state.keyword.trim(),
            types = state.type.types,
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
        const val PAGE_SIZE = 20
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}

/** 오늘을 포함해 [WorkLogPeriod.days]일이 되는 시작일. 예: 30일이면 29일 전. 직접 고른 기간에는 쓰지 않는다. */
private fun WorkLogPeriod.startDate(today: LocalDate): LocalDate =
    today.minusDays(requireNotNull(days) { "직접 고른 기간은 시작일을 시트에서 정합니다." } - 1)
