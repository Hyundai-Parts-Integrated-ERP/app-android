package com.allright.app.core.network

/** 서버 에러 코드. 문자열을 직접 쓰지 않고 이 상수로 비교한다. */
object ErrorCode {
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
    const val ACCOUNT_SUSPENDED = "ACCOUNT_SUSPENDED"
    const val USER_NOT_FOUND = "USER_NOT_FOUND"
    const val CURRENT_PASSWORD_MISMATCH = "CURRENT_PASSWORD_MISMATCH"
    const val PASSWORD_POLICY_VIOLATION = "PASSWORD_POLICY_VIOLATION"

    /** 임시 값. 임시 비밀번호 발급 API가 정해지면 서버 코드로 바꾼다. */
    const val ALREADY_ACTIVE = "ALREADY_ACTIVE"
}
