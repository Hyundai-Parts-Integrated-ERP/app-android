package com.allright.app.feature.scan

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.DiscrepancyReason
import com.allright.app.core.model.SalesOrder
import com.allright.app.core.model.SalesOrderLine
import com.allright.app.core.model.SalesOrderSummary
import com.allright.app.core.model.Warehouse
import java.time.LocalDate

/** 입고 화면의 단계. 화면 하나 안에서 단계만 바꾼다. */
enum class ScanInStep { Scan, SelectOrder, Confirm, Done }

/**
 * M-SCAN-IN 화면 상태.
 *
 * @property orderOptions 스캔한 부품이 든 입고 대기 발주. 두 건 이상일 때 발주 선택 단계에서 보여 준다.
 * @property order 도착을 확인하는 발주. 발주를 고른 뒤부터 있다.
 * @property warehouse 부품을 받을 자기 지점 창고
 * @property receivedQuantities 줄(lineNo)별 도착 수량. 처음에는 승인 수량이다.
 * @property checkedLineNos 스캔으로 확인한 줄
 * @property message 한 번 보여 주고 지우는 안내(토스트)
 * @property isOpenedFromOrder 발주 화면에서 발주 번호로 열었으면 true. 도착 확인에서 뒤로 가면 스캔 대신 화면을 닫는다.
 * @property isInputLocked 결과를 모르는 실패 뒤 true. 서버가 첫 확정 내용을 저장했을 수 있어, 같은 내용으로만 다시 확정하도록
 * 도착 수량·차이 사유·메모를 바꾸지 못하게 한다.
 */
@Immutable
data class ScanInUiState(
    val step: ScanInStep = ScanInStep.Scan,
    val isCodeInputOpen: Boolean = false,
    val code: String = "",
    val codeError: String? = null,
    val isLookingUp: Boolean = false,
    val orderOptions: List<SalesOrderSummary> = emptyList(),
    val order: SalesOrder? = null,
    val warehouse: Warehouse? = null,
    val receivedDate: LocalDate? = null,
    val receivedQuantities: Map<Int, Int> = emptyMap(),
    val checkedLineNos: Set<Int> = emptySet(),
    val discrepancyReason: DiscrepancyReason? = null,
    val reasonError: String? = null,
    val memo: String = "",
    val memoError: String? = null,
    val isConfirmDialogOpen: Boolean = false,
    val isLeaveDialogOpen: Boolean = false,
    val isSubmitting: Boolean = false,
    val isInputLocked: Boolean = false,
    val result: SalesOrder? = null,
    val message: String? = null,
    val isOpenedFromOrder: Boolean = false,
    /** false면 서버에 입고 확인 API가 없어 "도착 확정"을 막고 안내를 붙인다. */
    val canReceive: Boolean = true,
) {
    val lines: List<SalesOrderLine> get() = order?.lines.orEmpty()

    /** 도착 수량이 승인 수량과 다른 줄 수. 하나라도 있으면 차이 사유가 필요하다. */
    val discrepancyCount: Int get() = lines.count { receivedQuantityOf(it) != it.quantity }

    val hasDiscrepancy: Boolean get() = discrepancyCount > 0

    /** 아직 스캔으로 확인하지 않은 줄 수 */
    val uncheckedCount: Int get() = lines.count { it.lineNo !in checkedLineNos }

    /** 승인 수량 합. 본사는 수량을 고치지 않아서 요청 수량과 같다. */
    val totalApproved: Int get() = lines.sumOf { it.quantity }

    val totalReceived: Int get() = lines.sumOf { receivedQuantityOf(it) }

    val canSubmit: Boolean
        get() = order != null && warehouse != null && canReceive && !isSubmitting && lines.none { quantityErrorOf(it) != null }

    /** 도착 수량·차이 사유·메모를 바꿀 수 있으면 true. 확정 중이거나 첫 확정 내용으로만 다시 확정해야 하면 막는다. */
    val canEdit: Boolean get() = !isSubmitting && !isInputLocked

    /** 도착 확인에서 고친 것이 있으면 true. 나갈 때 확인 창을 띄운다. 차이 사유는 수량을 고쳐야 고를 수 있어 따로 보지 않는다. */
    val hasInput: Boolean get() = hasDiscrepancy || memo.isNotBlank()

    fun receivedQuantityOf(line: SalesOrderLine): Int = receivedQuantities[line.lineNo] ?: line.quantity

    /** 직접 입력한 도착 수량이 승인 수량보다 많을 때의 안내. 있으면 확정할 수 없다. 하나도 오지 않았으면 0을 넣는다. */
    fun quantityErrorOf(line: SalesOrderLine): String? =
        if (receivedQuantityOf(line) > line.quantity) "승인 수량 ${line.quantity} ${line.unit}까지 입력할 수 있습니다" else null
}

/** 차이 사유를 화면에 쓰는 글자로 바꾼다. */
internal val DiscrepancyReason.label: String get() = when (this) {
    DiscrepancyReason.MISSING -> "배송 누락"
    DiscrepancyReason.DAMAGED -> "파손"
    DiscrepancyReason.OTHER -> "기타"
}
