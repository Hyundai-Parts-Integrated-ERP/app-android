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

/**
 * 모바일 앱을 쓸 수 있는 사용자인지. 앱은 지점 현장 정비사용이다(화면 정의서 M-HOME 접근 권한).
 * 본사·관리자와 지점 카운터 직원(DESK)은 웹 전용이다. 서버의 앱 로그인은 역할을 보지 않아 앱이 막는다.
 * 근무 환경을 모르는 경우(임시 비밀번호 로그인 응답에는 없다)는 지점 소속인지만 보고, 비밀번호를 바꾼 뒤
 * 다시 로그인할 때 내 정보로 한 번 더 확인한다.
 */
fun User.canUseMobileApp(): Boolean =
    tenancyType == TenancyType.BRANCH && (workContext == null || workContext == WorkContext.MOBILE)
