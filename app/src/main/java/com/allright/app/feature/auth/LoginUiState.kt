package com.allright.app.feature.auth

/** 로그인 화면(AU-01)의 상태. 화면은 이 값만 보고 그린다. */
data class LoginUiState(
    val employeeNumber: String = "",
    val password: String = "",
    val isKeepLoggedIn: Boolean = false,
    val employeeNumberError: String? = null,
    val passwordError: String? = null,
    val isLoggingIn: Boolean = false,
    val isRequestingTemporaryPassword: Boolean = false,
    val dialog: LoginDialog? = null,
    val snackbarMessage: String? = null,
    val destination: LoginDestination? = null,
) {
    val isLoading: Boolean
        get() = isLoggingIn || isRequestingTemporaryPassword

    /** 피그마: 두 칸이 모두 채워져야 로그인 버튼이 켜진다. */
    val isLoginEnabled: Boolean
        get() = employeeNumber.isNotBlank() && password.isNotEmpty() && !isLoading
}

/** 로그인 화면에 띄우는 다이얼로그. */
sealed interface LoginDialog {
    data class TemporaryPasswordSent(val maskedEmail: String) : LoginDialog
    data object AccountSuspended : LoginDialog
}

/** 로그인에 성공한 뒤 갈 곳. */
enum class LoginDestination { Home, PasswordChange }
