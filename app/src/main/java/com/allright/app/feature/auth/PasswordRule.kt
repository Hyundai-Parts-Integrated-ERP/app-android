package com.allright.app.feature.auth

/**
 * 새 비밀번호 규칙(화면 정의서 AU-02). 화면의 체크리스트가 입력할 때마다 이 규칙으로 갱신된다.
 * 서버는 길이(8~64자)와 현재 비밀번호와 같은지만 검사한다. 영문·숫자 포함은 앱이 막는다.
 */
enum class PasswordRule(val label: String) {
    MinLength("8자 이상"),
    Letter("영문 포함"),
    Digit("숫자 포함"),
    DifferentFromCurrent("현재 비밀번호와 다르게"),
    ;

    fun isSatisfiedBy(currentPassword: String, newPassword: String): Boolean = when (this) {
        MinLength -> newPassword.length >= MIN_LENGTH
        Letter -> newPassword.any { it in 'a'..'z' || it in 'A'..'Z' }
        Digit -> newPassword.any { it in '0'..'9' }
        DifferentFromCurrent -> newPassword.isNotEmpty() && newPassword != currentPassword
    }

    companion object {
        const val MIN_LENGTH = 8
    }
}
