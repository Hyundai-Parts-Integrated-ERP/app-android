package com.allright.app.core.model

/** 서버 공통 페이지 응답. [page]는 0부터 센다. */
data class Page<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
) {
    /** 다음 페이지가 있으면 true */
    val hasNext: Boolean
        get() = page + 1 < totalPages
}
