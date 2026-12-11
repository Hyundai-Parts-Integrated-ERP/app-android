package com.allright.app.core.model

/** 부품 마스터. 서버 부품 조회 응답과 같은 항목을 담는다. */
data class Item(
    val sku: String,
    val name: String,
    val category: String,
    /** 수량 단위(EA, SET 등) */
    val unit: String,
    /** 단가(원). 발주 요청 때 줄 단가로 저장된다. */
    val unitPrice: Long,
    val safetyStock: Int,
    val barcode: String?,
    /** false면 사용이 중지된 부품이라 출고할 수 없다. */
    val active: Boolean,
)
