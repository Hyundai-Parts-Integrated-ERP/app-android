package com.allright.app.core.model

import java.time.OffsetDateTime

/**
 * 마이 화면의 본인 정보. 로그인 때 받은 [User]에는 없는 직책과 비밀번호를 바꾼 시각을 더 담는다.
 *
 * @property position 직책. 예: "정비사". 없으면 null
 * @property passwordChangedAt 비밀번호를 마지막으로 바꾼 시각. 서버가 비워 보내면 null
 */
data class MyProfile(
    val employeeNumber: String,
    val name: String,
    val role: UserRole,
    val tenancyCode: String?,
    val tenancyName: String,
    val position: String?,
    val passwordChangedAt: OffsetDateTime?,
)

/**
 * 로그인 기록 한 건.
 *
 * @property device 접속 환경. 예: "모바일 앱", "Chrome / macOS"
 * @property tenancyName 로그인할 때의 소속. 그 뒤 소속이 바뀌어도 그대로다.
 */
data class LoginHistory(
    val loggedInAt: OffsetDateTime,
    val clientType: ClientType,
    val device: String,
    val tenancyName: String?,
)

/** 어디서 로그인했는지. 서버 `clientType` 값과 같다. */
enum class ClientType { WEB, APP }
