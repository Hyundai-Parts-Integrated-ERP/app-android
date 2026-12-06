package com.allright.app.core.model

/** 창고. 지점 직원에게는 서버가 자기 지점 창고만 준다. */
data class Warehouse(
    val code: String,
    val name: String,
    val type: WarehouseType,
    val active: Boolean,
)

/** 본사 창고(HQ)와 지점 창고(BRANCH). */
enum class WarehouseType {
    HQ,
    BRANCH,
}
