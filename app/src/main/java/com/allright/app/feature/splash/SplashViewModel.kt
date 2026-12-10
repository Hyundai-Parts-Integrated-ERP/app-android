package com.allright.app.feature.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 스플래시 다음에 갈 화면 */
enum class SplashDestination { Login, PasswordChange, Home }

/** 앱을 켜면 저장해 둔 세션을 되살려 보고 어디로 갈지 정한다. */
@HiltViewModel
class SplashViewModel @Inject constructor(
    authRepository: AuthRepository,
) : ViewModel() {

    private val _destination = MutableStateFlow<SplashDestination?>(null)

    /** 정해지기 전에는 null이다. */
    val destination: StateFlow<SplashDestination?> = _destination.asStateFlow()

    init {
        viewModelScope.launch {
            val session = authRepository.restoreSession()
            _destination.value = when {
                session == null -> SplashDestination.Login
                session.passwordChangeRequired -> SplashDestination.PasswordChange
                else -> SplashDestination.Home
            }
        }
    }
}
