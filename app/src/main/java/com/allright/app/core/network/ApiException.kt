package com.allright.app.core.network

/**
 * 서버가 돌려준 에러. 팀 공통 ErrorResponse `{status, code, message, errors[]}`와 같은 모양이다.
 * 화면은 HTTP 상태가 아니라 [code]로 분기한다(공통 에러 정책).
 */
class ApiException (
    val status: Int,
    val code: String,
    message: String,
    val errors: List<FieldError> = emptyList(),
) : Exception(message)

/** 입력값 하나의 에러. 예: 비밀번호 규칙 위반이면 reason이 LENGTH, LETTER, DIGIT, SAME_AS_CURRENT. */
data class FieldError(
    val field: String,
    val reason: String,
)
