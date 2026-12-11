package com.allright.app.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

/**
 * 서버 호출을 감싸 실패를 모두 [ApiException]으로 바꾼다. 저장소는 Retrofit 함수를 이 안에서만 부른다.
 * 그래서 화면은 목업을 쓸 때와 똑같이 [ApiException.code]만 보면 된다.
 */
suspend fun <T> apiCall(block: suspend () -> T): T =
    try {
        block()
    } catch (e: HttpException) {
        throw e.toApiException()
    } catch (e: IOException) {
        throw ApiException(0, ErrorCode.NETWORK_ERROR, MESSAGE_NETWORK, cause = e)
    } catch (e: SerializationException) {
        // 성공 응답인데 본문이 약속한 모양이 아니다(필드 빠짐 등). 화면이 오류로 처리할 수 있게 바꾼다.
        throw ApiException(0, ErrorCode.UNKNOWN, MESSAGE_UNKNOWN, cause = e)
    }

/**
 * 서버 에러 본문을 읽는다. 본문이 없으면(예: Gateway가 토큰을 거절한 401) HTTP 상태로 코드를 정한다.
 * Retrofit은 실패 응답 본문을 메모리에 받아 두므로 여기서 읽어도 네트워크를 다시 타지 않는다.
 */
internal fun HttpException.toApiException(): ApiException {
    val status = code()
    val body = response()?.errorBody()?.string().orEmpty()
    val error = runCatching { errorJson.decodeFromString<ErrorResponse>(body) }.getOrNull()
        ?: return ApiException(status, codeOf(status), MESSAGE_UNKNOWN, cause = this)
    return ApiException(
        status = status,
        code = error.code,
        message = error.message,
        errors = error.errors.map { FieldError(it.field, it.reason) },
        cause = this,
    )
}

private fun codeOf(status: Int): String = when (status) {
    401 -> ErrorCode.UNAUTHENTICATED
    403 -> ErrorCode.FORBIDDEN
    503 -> ErrorCode.SERVICE_UNAVAILABLE
    else -> ErrorCode.UNKNOWN
}

/** 서버 공통 에러 응답. `traceId`는 서버 로그를 찾을 때 쓴다. */
@Serializable
private data class ErrorResponse(
    val code: String,
    val message: String,
    val traceId: String? = null,
    val errors: List<FieldViolation> = emptyList(),
)

@Serializable
private data class FieldViolation(
    val field: String,
    val reason: String,
)

private val errorJson = Json { ignoreUnknownKeys = true }

private const val MESSAGE_NETWORK = "서버에 연결할 수 없습니다."
private const val MESSAGE_UNKNOWN = "알 수 없는 오류가 발생했습니다."
