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

    /** 지금은 상태만 바꾼다. 토큰 저장(DataStore)을 만들 때 로그인 요청과 함께 쓴다. */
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
                val result = authRepository.login(state.employeeNumber.trim(), state.password)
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

    fun requestTemporaryPassword() {
        val state = _uiState.value
        if (state.isLoading) return
        val employeeNumber = state.employeeNumber.trim()
        if (employeeNumber.isEmpty()) {
            _uiState.update {
                it.copy(
                    employeeNumberError = MESSAGE_EMPLOYEE_NUMBER_REQUIRED
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isRequestingTemporaryPassword = true,
                employeeNumberError = null,
                passwordError = null,
            )
        }

        viewModelScope.launch {
            try {
                val maskedEmail = authRepository.requestTemporaryPassword(employeeNumber)
                _uiState.update {
                    it.copy(
                        isRequestingTemporaryPassword = false,
                        password = "",
                        dialog = LoginDialog.TemporaryPasswordSent(maskedEmail),
                    )
                }
            } catch (e: ApiException) {
                _uiState.update {
                    when (e.code) {
                        ErrorCode.USER_NOT_FOUND -> it.copy(
                            isRequestingTemporaryPassword = false,
                            employeeNumberError = MESSAGE_USER_NOT_FOUND,
                        )
                        ErrorCode.ALREADY_ACTIVE -> it.copy(
                            isRequestingTemporaryPassword = false,
                            employeeNumberError = MESSAGE_ALREADY_ACTIVE,
                        )
                        ErrorCode.ACCOUNT_SUSPENDED -> it.copy(
                            isRequestingTemporaryPassword = false,
                            dialog = LoginDialog.AccountSuspended,
                        )
                        else -> it.copy(
                            isRequestingTemporaryPassword = false,
                            snackbarMessage = MESSAGE_UNKNOWN,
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
        const val MESSAGE_UNKNOWN = "일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요."
        const val MESSAGE_EMPLOYEE_NUMBER_REQUIRED = "임시 비밀번호를 받으려면 사번을 입력해 주세요."
        const val MESSAGE_USER_NOT_FOUND = "등록되지 않은 사번입니다. 관리자에게 문의해 주세요."
        const val MESSAGE_ALREADY_ACTIVE = "이미 비밀번호를 변경한 계정입니다. 비밀번호를 잊었다면 관리자에게 문의해 주세요."
    }
}
