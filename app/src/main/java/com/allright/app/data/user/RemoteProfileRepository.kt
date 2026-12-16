package com.allright.app.data.user

import com.allright.app.core.model.LoginHistory
import com.allright.app.core.model.MyProfile
import com.allright.app.core.network.apiCall
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버(server-user)의 내 정보와 로그인 기록을 읽는 [ProfileRepository].
 * 앱 모델로 바꾸는 일도 `apiCall` 안에서 해서, 시각을 읽지 못해도 [com.allright.app.core.network.ApiException]이 된다.
 */
@Singleton
class RemoteProfileRepository @Inject constructor(
    private val api: AuthApi,
) : ProfileRepository {

    override suspend fun getMyProfile(): MyProfile =
        apiCall { api.me().toProfile() }

    override suspend fun getLoginHistories(): List<LoginHistory> =
        apiCall { api.loginHistories().map { it.toModel() } }
}
