package com.allright.app.core.model

/**
 * 창고. 서버 창고 응답과 같은 항목을 담는다.
 *
 * @property supplyWarehouseCode 지점 창고에 부품을 보내는 담당 본사 창고. 본사 창고면 null이다.
 */
data class Warehouse(
    val code: String,
    val name: String,
    val type: WarehouseType,
    val supplyWarehouseCode: String?,
    val active: Boolean,
)

/** 본사 창고(HQ)와 지점 창고(BRANCH). */
enum class WarehouseType {
    HQ,
    BRANCH,
}
