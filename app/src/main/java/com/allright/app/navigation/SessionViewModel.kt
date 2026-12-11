package com.allright.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.network.ApiException
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 앱 전체의 로그인 상태. 로그인 뒤 화면에서 사용자가 없어지면 [AllRightApp]이 처음 화면으로 돌려보낸다. */
@HiltViewModel
class SessionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    /** 로그인한 사용자가 있으면 true. 로그아웃하거나 refresh 토큰까지 만료되면 false가 된다. */
    val isLoggedIn: StateFlow<Boolean> = authRepository.currentUser
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.currentUser.value != null)

    private var logoutJob: Job? = null

    /**
     * 서버 로그아웃이 실패해도 저장소가 기기에서는 로그아웃한다. 화면 이동은 [isLoggedIn]을 보고 한다.
     * 로그아웃 중에 다시 누르면 무시한다. 늦게 끝난 두 번째 로그아웃이 그 사이 다시 로그인한 세션을 지우지 않게 한다.
     */
    fun logout() {
        if (logoutJob?.isActive == true) return
        logoutJob = viewModelScope.launch {
            try {
                authRepository.logout()
            } catch (e: ApiException) {
                // 기기에서는 이미 로그아웃됐다.
            }
        }
    }
}
