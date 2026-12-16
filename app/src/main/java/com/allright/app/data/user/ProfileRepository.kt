package com.allright.app.data.user

import com.allright.app.core.model.LoginHistory
import com.allright.app.core.model.MyProfile
import com.allright.app.core.network.ApiException

/** 마이 화면의 본인 정보와 로그인 기록. 실패하면 [ApiException]을 던진다. */
interface ProfileRepository {

    /** `GET /api/v1/user/users/me`. 직책과 비밀번호를 바꾼 시각까지 받으려고 화면에 들어올 때마다 다시 부른다. */
    suspend fun getMyProfile(): MyProfile

    /** `GET /api/v1/user/users/me/login-histories`. 최근 5건을 최신순으로 준다. 없으면 빈 목록이다. */
    suspend fun getLoginHistories(): List<LoginHistory>
}
