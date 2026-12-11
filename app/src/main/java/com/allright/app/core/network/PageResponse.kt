package com.allright.app.core.network

import com.allright.app.core.model.Page
import kotlinx.serialization.Serializable

/** 서버 공통 페이지 응답. 화면에서는 [toPage]로 바꿔 [Page]로 쓴다. */
@Serializable
data class PageResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)

/** 줄마다 [transform]으로 바꿔 앱의 [Page]로 만든다. */
fun <T, R> PageResponse<T>.toPage(transform: (T) -> R): Page<R> =
    Page(
        content = content.map(transform),
        page = page,
        size = size,
        totalElements = totalElements,
        totalPages = totalPages,
    )
