package com.allright.app.feature.order

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.model.SalesOrderCreateLine
import com.allright.app.core.model.SalesOrderCreateRequest
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.InventoryRepository
import com.allright.app.data.item.ItemRepository
import com.allright.app.data.salesorder.SalesOrderRepository
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** 발주 요청 화면에 미리 담을 부품 코드. 화면 경로(`OrderRequestRoute`)의 값 이름과 같아야 한다. 예: 출고의 재고 없음 */
const val ORDER_REQUEST_SKU_KEY = "sku"

/** 같은 부품·수량으로 다시 요청할 발주 번호. 화면 경로의 값 이름과 같아야 한다. 예: 거절·취소된 발주의 "새로 요청" */
const val ORDER_REQUEST_COPY_FROM_KEY = "copyFrom"

/**
 * M-ORDER. 부품을 담고 수량·비고를 정해 바로 승인 대기로 요청한다(임시저장 없음).
 * 줄을 담으면 내 지점 재고와 그 부품의 진행 중인 발주를 따로 불러와 권장 수량(안전재고 − 현재고)을 채운다.
 * 부품 추가 시트의 검색은 입력을 멈추고 300ms 뒤에 하고, 새로 찾으면 이전 검색은 취소한다.
 */
@HiltViewModel
class OrderRequestViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    authRepository: AuthRepository,
    private val salesOrderRepository: SalesOrderRepository,
    private val inventoryRepository: InventoryRepository,
    private val itemRepository: ItemRepository,
    clock: Clock,
) : ViewModel() {

    /** 내 지점 창고 코드. 지점 사용자의 소속 코드가 곧 지점 창고 코드다. */
    private val branchCode: String = authRepository.currentUser.value?.tenancyCode.orEmpty()

    private val _uiState = MutableStateFlow(
        OrderRequestUiState(
            branchName = authRepository.currentUser.value
                ?.let { "${it.tenancyName} ($branchCode)" }
                .orEmpty(),
            desiredDate = LocalDate.now(clock).plusDays(DEFAULT_DESIRED_DAYS),
            minDesiredDate = LocalDate.now(clock),
            maxDesiredDate = LocalDate.now(clock).plusDays(MAX_DESIRED_DAYS),
        ),
    )
    val uiState: StateFlow<OrderRequestUiState> = _uiState.asStateFlow()

    /** 줄마다 재고·진행 중인 발주를 불러오는 일. 줄을 빼면 취소한다. */
    private val lineJobs = mutableMapOf<String, Job>()

    private var searchJob: Job? = null

    /** 마지막으로 보낸 요청과 그 키. 실패 뒤 같은 내용으로 다시 보내면 같은 키를 써서 두 번 요청되지 않게 한다. */
    private var lastRequest: Pair<SalesOrderCreateRequest, String>? = null

    init {
        loadShippingWarehouse()
        savedStateHandle.get<String>(ORDER_REQUEST_COPY_FROM_KEY)?.let(::copyFrom)
        savedStateHandle.get<String>(ORDER_REQUEST_SKU_KEY)?.let { sku -> addLine(sku, name = sku, unit = "") }
    }

    fun onNoteChange(note: String) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(note = note.take(MAX_NOTE_LENGTH)) }
    }

    fun onIncrease(sku: String) {
        changeQuantity(sku, delta = 1)
    }

    fun onDecrease(sku: String) {
        changeQuantity(sku, delta = -1)
    }

    /** 직접 입력한 수량. 범위를 벗어나도 그대로 담고, 안내([RequestLine.quantityError])를 보여 주며 요청을 막는다. */
    fun onQuantityChange(sku: String, quantity: Int) {
        if (_uiState.value.isSubmitting) return
        updateLine(sku) { it.copy(quantity = quantity, isQuantityEdited = true) }
    }

    fun onRemoveLine(sku: String) {
        if (_uiState.value.isSubmitting) return
        lineJobs.remove(sku)?.cancel()
        _uiState.update { state -> state.copy(lines = state.lines.filterNot { it.sku == sku }) }
    }

    /** "부품 추가". 시트를 열고 검색어 없이 사용 중인 부품을 불러온다. */
    fun onAddPartClick() {
        val state = _uiState.value
        if (state.isSubmitting) return
        if (state.lines.size >= MAX_LINES) {
            _uiState.update { it.copy(message = MESSAGE_TOO_MANY_LINES) }
            return
        }
        _uiState.update { it.copy(partSheet = PartSheetState()) }
        searchParts(debounce = false)
    }

    fun onPartKeywordChange(keyword: String) {
        val sheet = _uiState.value.partSheet ?: return
        if (keyword == sheet.keyword) return
        _uiState.update { it.copy(partSheet = sheet.copy(keyword = keyword)) }
        searchParts(debounce = true)
    }

    fun onPartRetry() {
        searchParts(debounce = false)
    }

    /** 시트를 닫으면 찾던 검색도 취소해서 늦게 온 결과가 시트를 다시 열지 않게 한다. */
    fun onPartSheetDismiss() {
        searchJob?.cancel()
        _uiState.update { it.copy(partSheet = null) }
    }

    fun onPartSelect(option: PartOption) {
        searchJob?.cancel()
        _uiState.update { it.copy(partSheet = null) }
        addLine(option.sku, option.name, option.unit)
    }

    /** "발주 요청하기". 부품이 있으면 확인 창을 연다. */
    fun onSubmitClick() {
        if (!_uiState.value.canSubmit) return
        _uiState.update { it.copy(isConfirmDialogOpen = true) }
    }

    /** "도착 희망일" 줄. 달력을 연다. 보내는 중에는 막는다. */
    fun onDesiredDateClick() {
        _uiState.update { if (it.isSubmitting) it else it.copy(isDateSheetOpen = true) }
    }

    /** 달력의 "선택". 고를 수 있는 범위 밖이면 무시한다(달력이 그런 날을 막지만 한 번 더 지킨다). */
    fun onDesiredDateSelect(date: LocalDate) {
        _uiState.update { state ->
            val min = state.minDesiredDate ?: return@update state
            val max = state.maxDesiredDate ?: return@update state
            if (state.isSubmitting || date !in min..max) state
            else state.copy(desiredDate = date, isDateSheetOpen = false)
        }
    }

    fun onDateSheetDismiss() {
        _uiState.update { it.copy(isDateSheetOpen = false) }
    }

    /** "긴급도"의 일반·긴급. 보내는 중에는 바꾸지 않는다. */
    fun onPriorityChange(priority: SalesOrderPriority) {
        _uiState.update { if (it.isSubmitting) it else it.copy(priority = priority) }
    }

    fun onConfirmDismiss() {
        _uiState.update { it.copy(isConfirmDialogOpen = false) }
    }

    /** 확인 창의 "요청" */
    fun onConfirm() {
        val state = _uiState.value
        if (!state.canSubmit) return
        // 보낸 수량이 화면에 그대로 남도록 수량을 확정한다. 늦게 온 재고가 권장 수량으로 바꾸지 못한다.
        _uiState.update { current ->
            current.copy(
                isConfirmDialogOpen = false,
                isSubmitting = true,
                lines = current.lines.map { it.copy(isQuantityEdited = true) },
            )
        }

        val request = SalesOrderCreateRequest(
            note = state.note.trim().ifEmpty { null },
            desiredDate = state.desiredDate ?: return,
            priority = state.priority,
            lines = state.lines.map { SalesOrderCreateLine(it.sku, it.quantity) },
        )
        val key = lastRequest?.takeIf { it.first == request }?.second ?: UUID.randomUUID().toString()
        lastRequest = request to key
        viewModelScope.launch {
            try {
                salesOrderRepository.createOrder(request, key)
                lastRequest = null
                _uiState.update { it.copy(isSubmitting = false, isDone = true) }
            } catch (e: ApiException) {
                val message = when (e.code) {
                    ErrorCode.ITEM_NOT_FOUND -> MESSAGE_ITEM_NOT_FOUND
                    ErrorCode.VALIDATION_ERROR -> MESSAGE_INVALID
                    ErrorCode.FORBIDDEN -> MESSAGE_FORBIDDEN
                    // 서버가 부품·재고 서버에 닿지 못해 발주를 만들지 않았다. 입력은 그대로 두고 같은 키로 다시 보낼 수 있다.
                    ErrorCode.UPSTREAM_UNAVAILABLE -> MESSAGE_RETRY_LATER
                    else -> MESSAGE_SUBMIT_FAILED
                }
                _uiState.update { it.copy(isSubmitting = false, message = message) }
            }
        }
    }

    /** 뒤로 가기. 입력한 것이 있으면 확인 창을 연다. 보내는 중에는 막는다. 나가도 되면 true */
    fun onLeaveRequest(): Boolean {
        val state = _uiState.value
        if (state.isSubmitting) return false
        if (!state.hasInput) return true
        _uiState.update { it.copy(isLeaveDialogOpen = true) }
        return false
    }

    fun onLeaveDismiss() {
        _uiState.update { it.copy(isLeaveDialogOpen = false) }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }

    /** 출고 창고 이름. 못 받아도 요청은 할 수 있어서 비워 둔다. */
    private fun loadShippingWarehouse() {
        viewModelScope.launch {
            val name = try {
                val warehouses = inventoryRepository.getWarehouses()
                val supplyCode = warehouses.firstOrNull { it.code == branchCode }?.supplyWarehouseCode
                warehouses.firstOrNull { it.code == supplyCode }?.name
            } catch (e: ApiException) {
                null
            }
            _uiState.update { it.copy(shippingWarehouseName = name.orEmpty()) }
        }
    }

    /** 거절·취소된 발주의 부품과 수량을 그대로 담는다. */
    private fun copyFrom(soNumber: String) {
        viewModelScope.launch {
            try {
                val order = salesOrderRepository.getOrder(soNumber)
                order.lines.forEach { line ->
                    addLine(line.sku, line.name, line.unit, quantity = line.quantity, isQuantityEdited = true)
                }
            } catch (e: ApiException) {
                _uiState.update { it.copy(message = MESSAGE_COPY_FAILED) }
            }
        }
    }

    /** 줄을 담고 재고·진행 중인 발주를 불러온다. 같은 부품은 두 번 담지 않는다. */
    private fun addLine(
        sku: String,
        name: String,
        unit: String,
        quantity: Int = 1,
        isQuantityEdited: Boolean = false,
    ) {
        val state = _uiState.value
        if (state.lines.any { it.sku == sku }) return
        if (state.lines.size >= MAX_LINES) {
            _uiState.update { it.copy(message = MESSAGE_TOO_MANY_LINES) }
            return
        }
        val line = RequestLine(sku, name, unit, quantity, isQuantityEdited)
        _uiState.update { it.copy(lines = it.lines + line) }
        lineJobs[sku] = viewModelScope.launch { loadLineInfo(sku) }
    }

    /**
     * 내 지점 재고와 이 부품의 진행 중인 발주를 함께 불러온다.
     * 목록 응답에는 줄 수량이 없어서 발주마다 상세를 본다(최대 [MAX_OPEN_ORDERS]건).
     */
    private suspend fun loadLineInfo(sku: String) {
        try {
            coroutineScope {
                val stock = async { inventoryRepository.getStock(sku, branchCode) }
                val openOrders = async {
                    salesOrderRepository.getOrders(
                        keyword = "",
                        statuses = OPEN_STATUSES,
                        sku = sku,
                        page = 0,
                        size = MAX_OPEN_ORDERS,
                    ).content.map { summary ->
                        async {
                            val order = salesOrderRepository.getOrder(summary.soNumber)
                            OpenOrder(order.soNumber, order.status, order.lines.filter { it.sku == sku }.sumOf { it.quantity })
                        }
                    }.awaitAll()
                }
                val result = stock.await()
                val info = LineInfo.Loaded(result.currentQuantity, result.safetyStock, openOrders.await())
                updateLine(sku) { line ->
                    line.copy(
                        name = result.itemName,
                        unit = result.unit,
                        quantity = if (line.isQuantityEdited) line.quantity else recommendedQuantity(info),
                        info = info,
                    )
                }
            }
        } catch (e: ApiException) {
            updateLine(sku) { it.copy(info = LineInfo.Error) }
        }
    }

    /** 안전재고까지 채우는 수량. 이미 안전재고 이상이면 1이다. */
    private fun recommendedQuantity(info: LineInfo.Loaded): Int =
        (info.safetyStock - info.currentQuantity).coerceIn(1, MAX_REQUEST_QUANTITY)

    /**
     * 검색어로 사용 중인 부품을 찾는다. 이미 담은 부품은 빼고, 내 지점 현재고를 붙인다.
     * 현재고는 같은 검색어로 재고 목록을 함께 불러 붙인다. 지점 재고 전체의 앞쪽 일부만 받으면 그 밖의 부품이 0으로 보인다.
     * 검색어는 부품 검색처럼 앞 [MAX_KEYWORD_LENGTH]자만 써서 두 검색의 기준을 맞춘다.
     */
    private fun searchParts(debounce: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)
            updateSheet { it.copy(results = null, isError = false) }
            try {
                val keyword = _uiState.value.partSheet?.keyword.orEmpty().trim().take(MAX_KEYWORD_LENGTH)
                val (items, stocks) = coroutineScope {
                    val items = async { itemRepository.searchItems(keyword, page = 0, size = SEARCH_SIZE).content }
                    val stocks = async { loadBranchStocks(keyword) }
                    items.await() to stocks.await()
                }
                val added = _uiState.value.lines.map { it.sku }.toSet()
                val options = items
                    .filterNot { it.sku in added }
                    .map { item -> PartOption(item.sku, item.name, item.unit, stocks?.quantityOf(item.sku)) }
                updateSheet { it.copy(results = options) }
            } catch (e: ApiException) {
                updateSheet { it.copy(isError = true) }
            }
        }
    }

    /**
     * [keyword]와 맞는 내 지점 재고. 부품 검색과 같은 부품명·부품 코드 검색이라 보통 검색 결과 부품의 재고가 모두 들어온다.
     * 못 받으면 null을 두고 시트에는 현재고를 비워 둔다.
     */
    private suspend fun loadBranchStocks(keyword: String): BranchStocks? = try {
        val page = inventoryRepository.getStocks(keyword = keyword, statuses = emptySet(), page = 0, size = BRANCH_STOCK_SIZE)
        BranchStocks(
            quantities = page.content.associate { it.sku to it.currentQuantity },
            isComplete = !page.hasNext,
        )
    } catch (e: ApiException) {
        null
    }

    /**
     * 시트에 붙일 내 지점 재고 한 페이지.
     *
     * @property isComplete 검색어에 맞는 재고를 다 받았으면 true. 그때만 목록에 없는 부품을 재고 행이 없는 것(0)으로 본다.
     */
    private class BranchStocks(val quantities: Map<String, Int>, val isComplete: Boolean) {
        /** 현재고. 목록에 없으면 다 받았을 때는 0, 다음 페이지가 남았으면 모르므로 null이다. */
        fun quantityOf(sku: String): Int? = quantities[sku] ?: if (isComplete) 0 else null
    }

    /** 수량을 1과 [MAX_REQUEST_QUANTITY] 사이에서 바꾼다. 보내는 중에는 바꾸지 않는다(보낸 내용과 화면이 달라지지 않게). */
    private fun changeQuantity(sku: String, delta: Int) {
        if (_uiState.value.isSubmitting) return
        updateLine(sku) { line ->
            line.copy(quantity = (line.quantity + delta).coerceIn(1, MAX_REQUEST_QUANTITY), isQuantityEdited = true)
        }
    }

    private fun updateLine(sku: String, transform: (RequestLine) -> RequestLine) {
        _uiState.update { state ->
            state.copy(lines = state.lines.map { if (it.sku == sku) transform(it) else it })
        }
    }

    private fun updateSheet(transform: (PartSheetState) -> PartSheetState) {
        _uiState.update { state -> state.partSheet?.let { state.copy(partSheet = transform(it)) } ?: state }
    }

    private companion object {
        /** 화면 정의서 SO-05: 한 발주에 50줄까지 */
        const val MAX_LINES = 50

        /** 서버 발주 비고: 200자까지 */
        const val MAX_NOTE_LENGTH = 200

        /** 도착 희망일 기본값: 오늘부터 7일 뒤 */
        const val DEFAULT_DESIRED_DAYS = 7L

        /** 서버 도착 희망일: 오늘부터 60일 뒤까지 */
        const val MAX_DESIRED_DAYS = 60L

        const val MAX_OPEN_ORDERS = 3
        const val SEARCH_SIZE = 20

        /** 부품 검색어 최대 길이. 서버 부품 검색과 같다. */
        const val MAX_KEYWORD_LENGTH = 50

        /** 재고 목록 한 번에 받는 최대 수(서버 최대값) */
        const val BRANCH_STOCK_SIZE = 100

        const val SEARCH_DEBOUNCE_MILLIS = 300L
        val OPEN_STATUSES = setOf(SalesOrderStatus.REQUESTED, SalesOrderStatus.APPROVED)

        const val MESSAGE_TOO_MANY_LINES = "한 번에 부품 50개까지 요청할 수 있습니다"
        const val MESSAGE_COPY_FAILED = "이전 발주의 부품을 불러오지 못했습니다"
        const val MESSAGE_ITEM_NOT_FOUND = "등록되지 않은 부품이 있습니다. 부품을 다시 확인해 주세요"
        const val MESSAGE_INVALID = "입력 내용을 다시 확인해 주세요"
        const val MESSAGE_FORBIDDEN = "발주를 요청할 권한이 없습니다"
        const val MESSAGE_RETRY_LATER = "요청을 처리하지 못했습니다. 잠시 뒤 다시 시도해 주세요"
        const val MESSAGE_SUBMIT_FAILED = "발주를 요청하지 못했습니다. 다시 시도해 주세요"
    }
}
