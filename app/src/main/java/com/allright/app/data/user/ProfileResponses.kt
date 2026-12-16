package com.allright.app.data.user

import com.allright.app.core.model.ClientType
import com.allright.app.core.model.LoginHistory
import com.allright.app.core.model.MyProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

// 마이 화면에 쓰는 server-user 응답과 앱 모델로 바꾸는 방법. 내 정보 응답은 [MyInfoResponse]를 같이 쓴다.

/** 로그인 기록 한 건. 서버는 로그인에 성공한 기록만 남긴다. */
@Serializable
data class LoginHistoryResponse(
    val tenancyCode: String? = null,
    val tenancyName: String? = null,
    val clientType: ClientType,
    val device: String? = null,
    val loggedInAt: String,
)

/** 소속 이름이 없으면 빈 글자로 둔다. */
fun MyInfoResponse.toProfile() = MyProfile(
    employeeNumber = employeeNumber,
    name = name,
    role = role,
    tenancyCode = tenancyCode,
    tenancyName = tenancyName.orEmpty(),
    position = position?.takeIf { it.isNotBlank() },
    passwordChangedAt = passwordChangedAt?.let(::parseTime),
)

/** 접속 환경이 없으면 서버가 알 수 없을 때 쓰는 말과 같게 "알 수 없음"으로 둔다. */
fun LoginHistoryResponse.toModel() = LoginHistory(
    loggedInAt = parseTime(loggedInAt),
    clientType = clientType,
    device = device?.takeIf { it.isNotBlank() } ?: "알 수 없음",
    tenancyName = tenancyName,
)

/**
 * 서버 시각(`2026-12-10T13:53:46.129715Z`)을 읽는다.
 * 읽을 수 없으면 응답 모양이 틀린 것으로 보고 [SerializationException]을 던져,
 * `apiCall` 안에서 바꿀 때 다른 응답 오류처럼 처리되게 한다.
 */
private fun parseTime(value: String): OffsetDateTime =
    try {
        OffsetDateTime.parse(value)
    } catch (e: DateTimeParseException) {
        throw SerializationException("시각을 읽을 수 없습니다: $value", e)
    }
