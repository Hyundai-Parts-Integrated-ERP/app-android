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
class PasswordChangeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PasswordChangeUiState())
    val uiState: StateFlow<PasswordChangeUiState> = _uiState.asStateFlow()

    fun onCurrentPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                currentPassword = value.take(MAX_PASSWORD_LENGTH),
                currentPasswordError = null,
                violatedRules = emptySet(),
            )
        }
    }

    fun onNewPasswordChange(value: String) {
        _uiState.update {
            it.copy(newPassword = value.take(MAX_PASSWORD_LENGTH), violatedRules = emptySet())
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update { it.copy(confirmPassword = value.take(MAX_PASSWORD_LENGTH)) }
    }

    fun changePassword() {
        val state = _uiState.value
        if (!state.isSubmitEnabled) return
        _uiState.update {
            it.copy(isSubmitting = true, currentPasswordError = null, violatedRules = emptySet())
        }

        viewModelScope.launch {
            try {
                authRepository.changePassword(state.currentPassword, state.newPassword)
                _uiState.update {
                    it.copy(isSubmitting = false, destination = PasswordChangeDestination.Changed)
                }
            } catch (e: ApiException) {
                _uiState.update { it.withError(e) }
            }
        }
    }

    /** 강제 모드의 로그아웃. 화면 정의서: 허용, 다음 로그인 때 다시 이 화면으로 온다. */
    fun logout() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoggingOut = true) }

        viewModelScope.launch {
            try {
                authRepository.logout()
            } catch (e: ApiException) {
                // 서버 로그아웃이 실패해도 기기에서는 로그아웃한다.
            }
            _uiState.update {
                it.copy(isLoggingOut = false, destination = PasswordChangeDestination.Login)
            }
        }
    }

    fun onSnackbarShown() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun PasswordChangeUiState.withError(e: ApiException): PasswordChangeUiState =
        when (e.code) {
            // 첫 로그인(초기 비밀번호 API)은 임시 비밀번호가 틀리면 INVALID_CREDENTIALS로 온다.
            ErrorCode.INVALID_CURRENT_PASSWORD, ErrorCode.INVALID_CREDENTIALS ->
                copy(isSubmitting = false, currentPasswordError = MESSAGE_CURRENT_PASSWORD_MISMATCH)
            // 그사이 웹 등에서 이미 바꾼 계정. 임시 비밀번호로는 더 바꿀 수 없다.
            ErrorCode.PASSWORD_CHANGE_NOT_REQUIRED ->
                copy(isSubmitting = false, snackbarMessage = MESSAGE_ALREADY_CHANGED)
            ErrorCode.ACCOUNT_SUSPENDED ->
                copy(isSubmitting = false, snackbarMessage = MESSAGE_SUSPENDED)
            ErrorCode.SAME_AS_CURRENT_PASSWORD ->
                copy(isSubmitting = false, violatedRules = setOf(PasswordRule.DifferentFromCurrent))
            // 서버의 길이 검사(8~64자). 앱이 먼저 막으므로 거의 오지 않는다.
            ErrorCode.VALIDATION_ERROR ->
                copy(isSubmitting = false, snackbarMessage = MESSAGE_POLICY_VIOLATION)
            // 화면 정의서: 토큰 만료(401)면 로그인으로 돌아간다.
            ErrorCode.UNAUTHENTICATED ->
                copy(isSubmitting = false, destination = PasswordChangeDestination.Login)
            ErrorCode.NETWORK_ERROR ->
                copy(isSubmitting = false, snackbarMessage = MESSAGE_NETWORK)
            else ->
                copy(isSubmitting = false, snackbarMessage = MESSAGE_UNKNOWN)
        }

    private companion object {
        const val MAX_PASSWORD_LENGTH = 64

        // 팀 공통 에러 정책의 문구 형식(상황 + 할 일, 마침표)
        const val MESSAGE_CURRENT_PASSWORD_MISMATCH = "현재 비밀번호가 일치하지 않습니다."
        const val MESSAGE_POLICY_VIOLATION = "비밀번호 규칙에 맞지 않습니다. 조건을 확인해 주세요."
        const val MESSAGE_ALREADY_CHANGED = "이미 비밀번호를 바꾼 계정입니다. 로그아웃한 뒤 새 비밀번호로 로그인해 주세요."
        const val MESSAGE_SUSPENDED = "정지된 계정입니다. 관리자에게 문의해 주세요."
        const val MESSAGE_NETWORK = "서버에 연결할 수 없습니다. 네트워크를 확인해 주세요."
        const val MESSAGE_UNKNOWN = "일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요."
    }
}
