package com.allright.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.user.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmployeeNumberChange(value: String) {
        _uiState.update {
            it.copy(
                employeeNumber = value.take(MAX_EMPLOYEE_NUMBER_LENGTH),
                employeeNumberError = null,
                passwordError = null,
            )
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                password = value.take(MAX_PASSWORD_LENGTH),
                passwordError = null,
            )
        }
    }

    /** 켜고 로그인하면 앱을 다시 켜도 로그인된 채로 시작한다. */
    fun onKeepLoggedInChange(checked: Boolean) {
        _uiState.update { it.copy(isKeepLoggedIn = checked) }
    }

    fun login() {
        val state = _uiState.value
        if (!state.isLoginEnabled) return
        _uiState.update {
            it.copy(
                isLoggingIn = true,
                employeeNumberError = null,
                passwordError = null,
            )
        }

        viewModelScope.launch {
            try {
                val result = authRepository.login(state.employeeNumber.trim(), state.password, state.isKeepLoggedIn)
                val destination = if (result.passwordChangeRequired) {
                    LoginDestination.PasswordChange
                } else {
                    LoginDestination.Home
                }
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        destination = destination,
                    )
                }
            } catch (e: ApiException) {
                _uiState.update {
                    when (e.code) {
                        ErrorCode.INVALID_CREDENTIALS ->
                            it.copy(
                                isLoggingIn = false,
                                passwordError = MESSAGE_INVALID_CREDENTIALS
                            )
                        ErrorCode.ACCOUNT_SUSPENDED ->
                            it.copy(
                                isLoggingIn = false,
                                dialog = LoginDialog.AccountSuspended
                            )
                        ErrorCode.NETWORK_ERROR ->
                            it.copy(
                                isLoggingIn = false,
                                snackbarMessage = MESSAGE_NETWORK
                            )
                        ErrorCode.MOBILE_NOT_ALLOWED ->
                            it.copy(
                                isLoggingIn = false,
                                snackbarMessage = MESSAGE_MOBILE_NOT_ALLOWED
                            )
                        else ->
                            it.copy(
                                isLoggingIn = false,
                                snackbarMessage = MESSAGE_UNKNOWN
                            )
                    }
                }
            }
        }
    }

    fun onDialogDismiss() {
        _uiState.update { it.copy(dialog = null) }
    }

    fun onSnackbarShown() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private companion object {
        /** 화면 정의서 AU-01: 사번 100자, 비밀번호 64자 */
        const val MAX_EMPLOYEE_NUMBER_LENGTH = 100
        const val MAX_PASSWORD_LENGTH = 64

        // 팀 공통 에러 정책의 문구. 표에 없는 문구는 같은 형식(상황 + 할 일, 마침표)으로 만들었다.
        const val MESSAGE_INVALID_CREDENTIALS = "사번 또는 비밀번호가 올바르지 않습니다."
        const val MESSAGE_NETWORK = "서버에 연결할 수 없습니다. 네트워크를 확인해 주세요."
        const val MESSAGE_MOBILE_NOT_ALLOWED = "지점 현장 정비사만 사용할 수 있습니다.\n웹에서 로그인해 주세요."
        const val MESSAGE_UNKNOWN = "일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요."
    }
}
