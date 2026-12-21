package com.allright.app.feature.order

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.SalesOrderPriority
import com.allright.app.core.model.SalesOrderStatus
import java.time.LocalDate
import java.util.Locale

/** 화면 정의서 SO-05: 부품 한 줄의 최대 요청 수량 */
internal const val MAX_REQUEST_QUANTITY = 9_999

/**
 * M-ORDER 발주 요청 화면 상태(화면 정의서 SO-05).
 *
 * @property branchName 받는 지점. 예: "서울 강남지점 (WH-BR-001)"
 * @property shippingWarehouseName 출고 창고(지점의 담당 본사 창고). 창고 목록을 못 받으면 비어 있다.
 * @property desiredDate 도착 희망일. 서버가 꼭 받아서 화면을 열 때 7일 뒤로 채운다. null이면 요청할 수 없다.
 * @property priority 긴급도. 처음은 일반이다.
 * @property minDesiredDate 고를 수 있는 가장 이른 희망일(오늘). 서버 규칙과 같다.
 * @property maxDesiredDate 고를 수 있는 가장 늦은 희망일(오늘부터 60일 뒤)
 * @property isDateSheetOpen 도착 희망일 달력이 열려 있으면 true
 * @property note 본사에 남길 비고. 서버가 200자까지 받는다.
 * @property partSheet null이면 부품 추가 시트가 닫혀 있다.
 * @property isSubmitting 요청을 보내는 중이면 true. 입력과 버튼을 잠근다.
 * @property isDone 요청을 마쳤으면 true. 화면이 발주 현황으로 돌아간다.
 * @property message 한 번 보여 주고 지우는 안내(토스트)
 */
data class OrderRequestUiState(
    val branchName: String = "",
    val shippingWarehouseName: String = "",
    val desiredDate: LocalDate? = null,
    val priority: SalesOrderPriority = SalesOrderPriority.NORMAL,
    val minDesiredDate: LocalDate? = null,
    val maxDesiredDate: LocalDate? = null,
    val isDateSheetOpen: Boolean = false,
    val lines: List<RequestLine> = emptyList(),
    val note: String = "",
    val partSheet: PartSheetState? = null,
    val isConfirmDialogOpen: Boolean = false,
    val isLeaveDialogOpen: Boolean = false,
    val isSubmitting: Boolean = false,
    val isDone: Boolean = false,
    val message: String? = null,
) {
    /** 직접 입력한 수량이 범위를 벗어난 줄이 있으면 true */
    val hasInvalidQuantity: Boolean
        get() = lines.any { it.quantityError != null }

    /** 도착 희망일이 있고 부품이 한 줄 이상이며 수량이 모두 맞고 보내는 중이 아니면 true */
    val canSubmit: Boolean
        get() = desiredDate != null && lines.isNotEmpty() && !hasInvalidQuantity && !isSubmitting

    /** 무엇이든 입력했으면 true. 나갈 때 확인 창을 띄운다. */
    val hasInput: Boolean
        get() = lines.isNotEmpty() || note.isNotBlank()

    /** 진행 중인 발주가 있는 부품이 하나라도 있으면 true. 중복 발주 안내를 띄운다. */
    val hasOpenOrders: Boolean
        get() = lines.any { line -> (line.info as? LineInfo.Loaded)?.openOrders?.isNotEmpty() == true }

    val totalQuantity: Int
        get() = lines.sumOf { it.quantity }
}

/**
 * 요청할 부품 한 줄.
 *
 * @property isQuantityEdited 직접 수량을 바꿨으면 true. 재고를 불러온 뒤 권장 수량으로 덮어쓰지 않는다.
 */
@Immutable
data class RequestLine(
    val sku: String,
    val name: String,
    val unit: String,
    val quantity: Int,
    val isQuantityEdited: Boolean = false,
    val info: LineInfo = LineInfo.Loading,
) {
    /** 직접 입력한 수량이 1과 [MAX_REQUEST_QUANTITY] 사이를 벗어났을 때의 안내. 있으면 요청할 수 없다. */
    val quantityError: String?
        get() = when {
            quantity < 1 -> "1 $unit 이상 입력해 주세요"
            quantity > MAX_REQUEST_QUANTITY -> "최대 ${"%,d".format(Locale.KOREA, MAX_REQUEST_QUANTITY)} ${unit}까지 요청할 수 있습니다"
            else -> null
        }
}

/** 줄 아래 안내에 쓰는 내 지점 재고와 진행 중인 발주. 줄을 담은 뒤 따로 불러온다. */
sealed interface LineInfo {
    data object Loading : LineInfo
    data object Error : LineInfo

    @Immutable
    data class Loaded(
        val currentQuantity: Int,
        val safetyStock: Int,
        val openOrders: List<OpenOrder>,
    ) : LineInfo {
        /** 현재고가 안전재고보다 적으면 true. 빨간 글자로 보여 준다. */
        val isBelowSafety: Boolean
            get() = currentQuantity < safetyStock
    }
}

/** 이 부품이 든 진행 중인 발주(승인 대기·입고 대기)와 그 줄의 수량. */
data class OpenOrder(
    val soNumber: String,
    val status: SalesOrderStatus,
    val quantity: Int,
)

/**
 * 부품 추가 시트(피그마 14). 검색어로 사용 중인 부품을 찾는다. 이미 담은 부품은 목록에서 뺀다.
 *
 * @property results null이면 불러오는 중이다.
 */
data class PartSheetState(
    val keyword: String = "",
    val results: List<PartOption>? = null,
    val isError: Boolean = false,
)

/**
 * 시트의 부품 한 줄. 오른쪽에 내 지점 현재고를 보여 준다.
 *
 * @property currentQuantity 내 지점 재고 목록을 못 받았으면 null
 */
data class PartOption(
    val sku: String,
    val name: String,
    val unit: String,
    val currentQuantity: Int?,
)
