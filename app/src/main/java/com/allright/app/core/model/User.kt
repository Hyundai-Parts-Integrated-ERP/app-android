package com.allright.app.core.model

/** 로그인한 사용자. 서버 로그인 응답의 `user`와 같은 항목을 담는다. */
data class User(
    val employeeNumber: String,
    val name: String,
    val role: UserRole,
    val tenancyType: TenancyType,
    val tenancyCode: String?,
    val tenancyName: String,
    val workContext: WorkContext?,
    val status: UserStatus,
)

/** 권한 5종. */
enum class UserRole { ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF }

/** 소속 구분. 지점(BRANCH)이면 [User.tenancyCode]에 지점 코드가 있다. */
enum class TenancyType { HQ, BRANCH }

/** 업무 구분. DESK는 사무(카운터), MOBILE은 현장 정비. 서버 `workContext` 값과 같다. */
enum class WorkContext { DESK, MOBILE }

/** 계정 상태. PENDING은 임시 비밀번호 상태라 비밀번호를 바꿔야 쓸 수 있다. */
enum class UserStatus { PENDING, ACTIVE, SUSPENDED }
