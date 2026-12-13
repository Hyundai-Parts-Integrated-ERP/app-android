package com.allright.app.feature.inventory

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockItemDetail
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.StockSummary
import com.allright.app.core.model.WarehouseStock
import com.allright.app.core.ui.label
import com.allright.app.core.ui.quantityText
import com.allright.app.core.ui.toRelativeTimeText
import java.time.LocalDate
import java.time.ZoneId

/**
 * M-INVENTORY 화면 상태.
 *
 * @property branchTitle 검색 칸 위 소속. 예: "서울 강남지점 · WH-BR-001"
 * @property keyword 검색 칸 글자. 조회는 입력을 멈추고 잠시 뒤에 한다.
 * @property isRefreshing 당겨서 새로고침 중이면 true. 목록은 그대로 두고 위쪽 표시만 돈다.
 * @property detail null이면 부품 상세 시트가 닫혀 있다.
 */
data class InventoryUiState(
    val branchTitle: String = "",
    val keyword: String = "",
    val filter: StockFilter = StockFilter.ALL,
    val summary: StockSummaryState = StockSummaryState.Loading,
    val list: StockListState = StockListState.Loading,
    val isRefreshing: Boolean = false,
    val detail: StockDetailState? = null,
) {
    /** 검색어나 탭을 바꿨으면 true. 0건일 때 "필터 초기화"를 보여 준다. */
    val isFiltered: Boolean
        get() = keyword.isNotBlank() || filter != StockFilter.ALL
}

/**
 * 상태 탭. 서버가 상태를 하나만 거를 수 있어서 정상 탭은 정상만 보여 준다.
 * 과잉(본사가 과잉 기준을 정한 부품)은 전체 탭에서만 보인다.
 */
enum class StockFilter(val statuses: Set<StockStatus>) {
    ALL(emptySet()),
    LOW(setOf(StockStatus.LOW)),
    OUT(setOf(StockStatus.OUT)),
    NORMAL(setOf(StockStatus.NORMAL)),
}

internal val StockFilter.label: String
    get() = when (this) {
        StockFilter.ALL -> "전체"
        StockFilter.LOW -> "부족"
        StockFilter.OUT -> "없음"
        StockFilter.NORMAL -> "정상"
    }

/** 탭 건수를 만드는 요약. 실패해도 목록은 그대로 보여 준다. */
sealed interface StockSummaryState {
    data object Loading : StockSummaryState
    data object Error : StockSummaryState
    data class Success(val summary: StockSummary) : StockSummaryState
}

/** 탭 글자. 예: "부족 2". 요약을 못 받았으면 "부족 -", 불러오는 중이면 이름만 쓴다. */
internal fun StockSummaryState.tabLabel(filter: StockFilter): String = when (this) {
    StockSummaryState.Loading -> filter.label
    StockSummaryState.Error -> "${filter.label} -"
    is StockSummaryState.Success -> "${filter.label} ${summary.count(filter)}"
}

/** 정상은 따로 오지 않아서 전체에서 부족과 없음을 뺀다. 과잉이 있으면 그만큼 목록보다 많다. */
private fun StockSummary.count(filter: StockFilter): Int = when (filter) {
    StockFilter.ALL -> totalSku
    StockFilter.LOW -> lowStockCount
    StockFilter.OUT -> outOfStockCount
    StockFilter.NORMAL -> totalSku - lowStockCount - outOfStockCount
}

/** 재고 목록. 다음 페이지는 [Success] 안에서 이어 붙인다. */
sealed interface StockListState {
    data object Loading : StockListState
    data object Error : StockListState

    /**
     * @property isLoadingMore 다음 페이지를 불러오는 중이면 true
     * @property isLoadMoreFailed 다음 페이지를 못 받았으면 true. 목록 끝에 "다시 시도"를 둔다.
     */
    @Immutable
    data class Success(
        val stocks: List<Stock>,
        val hasNext: Boolean,
        val isLoadingMore: Boolean = false,
        val isLoadMoreFailed: Boolean = false,
    ) : StockListState
}

/** 부품 상세 시트. 불러오는 동안에도 누른 카드의 이름은 먼저 보여 준다. */
sealed interface StockDetailState {
    val sku: String
    val itemName: String

    data class Loading(override val sku: String, override val itemName: String) : StockDetailState
    data class Error(override val sku: String, override val itemName: String) : StockDetailState
    data class Success(val detail: StockDetail) : StockDetailState {
        override val sku: String get() = detail.sku
        override val itemName: String get() = detail.itemName
    }
}

/**
 * 부품 상세 시트에 그대로 쓰는 값.
 *
 * @property description 이름 아래 줄. 예: "BRK-PAD-FR-001 · 제동"
 * @property warehouse 지점 창고가 하나라 첫 창고만 보여 준다. 재고 행이 없으면 null이다.
 */
@Immutable
data class StockDetail(
    val sku: String,
    val itemName: String,
    val description: String,
    val unit: String,
    val itemActive: Boolean,
    val warehouse: WarehouseStock?,
    val movements: List<MovementItem>,
)

/** 최근 이동 한 줄. */
data class MovementItem(
    val id: Long,
    /** 예: "출고" */
    val typeLabel: String,
    /** 예: "-2 SET" */
    val quantityText: String,
    /** true면 재고가 늘어난 이동(입고 등)이다. */
    val isIncrease: Boolean,
    /** 예: "오늘 09:14", "5/19 11:08" */
    val timeText: String,
)

/** 서버 이동 기록에는 단위가 없어서 부품 단위로 채운다. */
internal fun StockItemDetail.toStockDetail(today: LocalDate, zone: ZoneId): StockDetail = StockDetail(
    sku = sku,
    itemName = itemName,
    description = "$sku · $category",
    unit = unit,
    itemActive = itemActive,
    warehouse = warehouses.firstOrNull(),
    movements = recentMovements.map { movement ->
        MovementItem(
            id = movement.id,
            typeLabel = movement.type.label,
            quantityText = movement.copy(unit = movement.unit ?: unit).quantityText(),
            isIncrease = movement.quantity > 0,
            timeText = movement.occurredAt.toRelativeTimeText(today, zone),
        )
    },
)
