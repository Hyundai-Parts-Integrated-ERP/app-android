package com.allright.app.data.user

import com.allright.app.core.model.ClientType
import com.allright.app.core.model.LoginHistory
import com.allright.app.core.model.MyProfile
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.delay
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업. 로그인한 사용자([AuthRepository.currentUser])를 바탕으로
 * 직책과 비밀번호를 바꾼 시각을 채우고, 로그인 기록 3건을 준다.
 */
@Singleton
class FakeProfileRepository @Inject constructor(
    private val authRepository: AuthRepository,
) : ProfileRepository {

    override suspend fun getMyProfile(): MyProfile {
        delay(FAKE_DELAY_MILLIS)
        val user = authRepository.currentUser.value
            ?: throw ApiException(401, ErrorCode.UNAUTHENTICATED, "인증이 필요합니다.")
        return MyProfile(
            employeeNumber = user.employeeNumber,
            name = user.name,
            role = user.role,
            tenancyCode = user.tenancyCode,
            tenancyName = user.tenancyName,
            position = "정비사",
            passwordChangedAt = OffsetDateTime.now().minusDays(6).truncatedTo(ChronoUnit.MINUTES),
        )
    }

    override suspend fun getLoginHistories(): List<LoginHistory> {
        delay(FAKE_DELAY_MILLIS)
        val now = OffsetDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        val tenancyName = authRepository.currentUser.value?.tenancyName
        return listOf(
            LoginHistory(now, ClientType.APP, "모바일 앱", tenancyName),
            LoginHistory(now.minusDays(1).withHour(18).withMinute(2), ClientType.WEB, "Chrome / macOS", tenancyName),
            LoginHistory(now.minusDays(3).withHour(8).withMinute(47), ClientType.APP, "모바일 앱", tenancyName),
        )
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
    }
}
