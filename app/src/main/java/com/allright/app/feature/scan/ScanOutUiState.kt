package com.allright.app.feature.scan

import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.Item
import com.allright.app.core.model.Stock
import com.allright.app.core.model.UsageReason

/** 출고 화면의 단계. 화면 하나 안에서 단계만 바꾼다. */
enum class ScanOutStep { Scan, Confirm, Done }

/**
 * M-SCAN-OUT 화면 상태.
 *
 * @property code 직접 입력한 부품 코드나 바코드
 * @property stock 출고 창고의 현재고. 출고 확인 단계부터 있다.
 * @property message 한 번 보여 주고 지우는 안내(토스트)
 * @property isInputLocked 결과를 모르는 실패 뒤 true.
 * 서버가 이미 출고했을 수 있어, 같은 작업 키로 같은 내용만 다시 등록하도록 수량·사용 사유·작업번호·메모를 바꾸지 못하게 한다.
 */
data class ScanOutUiState(
    val step: ScanOutStep = ScanOutStep.Scan,
    val isCodeInputOpen: Boolean = false,
    val code: String = "",
    val codeError: String? = null,
    val isLookingUp: Boolean = false,
    val item: Item? = null,
    val stock: Stock? = null,
    val quantity: Int = 1,
    val reason: UsageReason? = null,
    val reasonError: String? = null,
    val workOrderNo: String = "",
    val memo: String = "",
    val memoError: String? = null,
    val isConfirmDialogOpen: Boolean = false,
    val isLeaveDialogOpen: Boolean = false,
    val isSubmitting: Boolean = false,
    val isInputLocked: Boolean = false,
    val result: FieldOutboundResult? = null,
    val message: String? = null,
) {
    /** 지금 꺼내 쓸 수 있는 수량. 수량 스테퍼의 최댓값이다. */
    val availableQuantity: Int get() = stock?.availableQuantity ?: 0

    val isOutOfStock: Boolean get() = stock != null && availableQuantity == 0

    val quantityAfter: Int get() = (stock?.currentQuantity ?: 0) - quantity

    /** 출고 확인에서 처음 값과 다르게 고친 것이 있으면 true. 나갈 때 확인 창을 띄운다. */
    val hasInput: Boolean get() = quantity != 1 || reason != null || workOrderNo.isNotBlank() || memo.isNotBlank()

    /** 수량·사용 사유·작업번호·메모를 바꿀 수 있으면 true. 등록 중이거나 처음 등록한 내용으로만 다시 등록해야 하면 막는다. */
    val canEdit: Boolean get() = !isSubmitting && !isInputLocked

    val canDecrease: Boolean get() = quantity > 1 && canEdit

    val canIncrease: Boolean get() = quantity < availableQuantity && canEdit

    /** 직접 입력한 수량이 1과 [availableQuantity] 사이를 벗어났을 때의 안내. 있으면 등록할 수 없다. */
    val quantityError: String? get() = when {
        stock == null || isOutOfStock -> null
        quantity < 1 -> "1 ${stock.unit} 이상 입력해 주세요"
        quantity > availableQuantity -> "최대 $availableQuantity ${stock.unit}까지 출고할 수 있습니다"
        else -> null
    }

    val canSubmit: Boolean get() = stock != null && !isOutOfStock && quantityError == null && !isSubmitting
}
