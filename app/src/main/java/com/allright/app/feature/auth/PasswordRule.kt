package com.allright.app.feature.auth

/**
 * 새 비밀번호 규칙(화면 정의서 AU-02). 화면의 체크리스트가 입력할 때마다 이 규칙으로 갱신된다.
 * 클라이언트 검사는 안내용이고, 최종 판단은 서버가 한다.
 *
 * @param serverReason 서버가 규칙 위반을 알릴 때 쓰는 `errors[].reason` 값
 */
enum class PasswordRule(val label: String, val serverReason: String) {
    MinLength("8자 이상", "LENGTH"),
    Letter("영문 포함", "LETTER"),
    Digit("숫자 포함", "DIGIT"),
    DifferentFromCurrent("현재 비밀번호와 다르게", "SAME_AS_CURRENT"),
    ;

    fun isSatisfiedBy(currentPassword: String, newPassword: String): Boolean = when (this) {
        MinLength -> newPassword.length >= MIN_LENGTH
        Letter -> newPassword.any { it in 'a'..'z' || it in 'A'..'Z' }
        Digit -> newPassword.any { it in '0'..'9' }
        DifferentFromCurrent -> newPassword.isNotEmpty() && newPassword != currentPassword
    }

    companion object {
        const val MIN_LENGTH = 8

        fun fromServerReason(reason: String): PasswordRule? =
            entries.firstOrNull { it.serverReason == reason }
    }
}
