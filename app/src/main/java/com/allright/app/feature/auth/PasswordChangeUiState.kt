package com.allright.app.feature.auth

/** 비밀번호 변경 화면(AU-02)의 상태. 강제·자율 모드가 같은 상태를 쓴다. */
data class PasswordChangeUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val currentPasswordError: String? = null,
    /** 서버가 위반이라고 알려 준 규칙. 새 비밀번호를 고치면 지운다. */
    val violatedRules: Set<PasswordRule> = emptySet(),
    val isSubmitting: Boolean = false,
    val isLoggingOut: Boolean = false,
    val snackbarMessage: String? = null,
    val destination: PasswordChangeDestination? = null,
) {
    val satisfiedRules: Set<PasswordRule>
        get() = PasswordRule.entries.filter { it.isSatisfiedBy(currentPassword, newPassword) }.toSet()

    /** 확인 칸에 입력을 시작했고 새 비밀번호와 다르면 `true`. */
    val isConfirmMismatch: Boolean
        get() = confirmPassword.isNotEmpty() && confirmPassword != newPassword

    val isLoading: Boolean
        get() = isSubmitting || isLoggingOut

    /** 세 칸이 모두 채워지고, 규칙을 모두 지키고, 확인 칸이 같아야 변경 버튼이 켜진다. */
    val isSubmitEnabled: Boolean
        get() = currentPassword.isNotEmpty() &&
            satisfiedRules.size == PasswordRule.entries.size &&
            confirmPassword == newPassword &&
            !isLoading
}

/** 비밀번호 변경 화면을 떠나는 이유. */
enum class PasswordChangeDestination { Changed, Login }
