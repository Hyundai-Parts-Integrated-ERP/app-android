package com.allright.app.core.network

/**
 * 서버 호출 실패. 서버 에러 응답 `{code, message, traceId, errors[]}`를 [apiCall]이 이 모양으로 바꾼다.
 * 화면은 HTTP 상태가 아니라 [code]로 분기한다(공통 에러 정책).
 *
 * @property status HTTP 상태. 서버에 닿지 못했거나 응답 본문을 읽지 못했으면 0이다.
 */
class ApiException (
    val status: Int,
    val code: String,
    message: String,
    val errors: List<FieldError> = emptyList(),
    cause: Throwable? = null,
) : Exception(message, cause)

/** 입력값 하나의 에러(`VALIDATION_ERROR`). 예: field가 newPassword, reason이 "크기가 8에서 64 사이여야 합니다". */
data class FieldError(
    val field: String,
    val reason: String,
)
