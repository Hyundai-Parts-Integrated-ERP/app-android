package com.allright.app.feature.my

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.ClientType
import com.allright.app.core.model.LoginHistory
import com.allright.app.core.model.MyProfile
import com.allright.app.core.model.User
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.ui.toRelativeTimeText
import com.allright.app.feature.worklog.quantityText
import com.allright.app.feature.worklog.title
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * M-MY 화면 상태. 본인 정보는 로그인 때 받은 사용자로 먼저 채우고, 서버에서 내 정보를 받으면 직책과
 * 비밀번호를 바꾼 날을 더한다.
 *
 * @property roleLabel 이름 위 칩. 예: "지점 직원"
 * @property employeeText 예: "사번 BR002 · 정비사". 직책을 모르면 사번만
 * @property tenancyText 예: "서울 강남지점 · WH-BR-001"
 * @property passwordChangedText 비밀번호 변경 줄 아래 글자. 예: "마지막 변경: 2026-12-10". 불러오는 중이면 null,
 *   내 정보를 못 받았거나 서버에 날짜가 없으면 "마지막 변경: -"(화면 정의서 M-MY "일부 필드 누락")
 * @property isProfileError 내 정보를 못 받았으면 true. 본인 정보 아래에 안내와 "다시 시도"를 둔다.
 * @property isRefreshing 당겨서 새로고침 중이면 true
 * @property loginHistory null이면 최근 로그인 기록 시트가 닫혀 있다. 시트를 열 때 불러온다.
 * @property isLogoutDialogOpen 로그아웃 확인 창이 열려 있으면 true
 */
data class MyUiState(
    val name: String = "",
    val roleLabel: String = "",
    val employeeText: String = "",
    val tenancyText: String = "",
    val passwordChangedText: String? = null,
    val recentWork: RecentWorkState = RecentWorkState.Loading,
    val loginHistory: LoginHistoryState? = null,
    val isLogoutDialogOpen: Boolean = false,
    val isProfileError: Boolean = false,
    val isRefreshing: Boolean = false,
)

/** 내 작업 이력 최근 5건 카드. */
sealed interface RecentWorkState {
    data object Loading : RecentWorkState
    data object Error : RecentWorkState

    @Immutable
    data class Success(val items: List<RecentWorkItem>) : RecentWorkState
}

/** 최근 작업 한 줄에 그대로 쓰는 값. */
@Immutable
data class RecentWorkItem(
    val id: Long,
    /** 예: "배터리 12V 60Ah" */
    val itemName: String,
    /** 예: "발주 도착 입고 · BAT-12V-60" */
    val description: String,
    /** 예: "+10 EA" */
    val quantityText: String,
    /** true면 재고가 늘어난 이동(입고 등)이다. */
    val isIncrease: Boolean,
    /** 예: "오늘 14:02", "5/21 16:40" */
    val timeText: String,
)

/** 최근 로그인 기록 시트. */
sealed interface LoginHistoryState {
    data object Loading : LoginHistoryState
    data object Error : LoginHistoryState

    @Immutable
    data class Success(val items: List<LoginHistoryItem>) : LoginHistoryState
}

/** 로그인 기록 한 줄. */
@Immutable
data class LoginHistoryItem(
    /** 예: "모바일 앱", "Chrome / macOS" */
    val device: String,
    /** 예: "앱", "웹" */
    val clientLabel: String,
    /** 예: "오늘 09:14 · 서울 강남지점" */
    val caption: String,
)

private val DateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/** 로그인 때 받은 사용자로 먼저 보여 줄 값. 사용자가 없으면(로그아웃 중) 빈 화면이다. */
internal fun User?.toMyUiState(): MyUiState {
    if (this == null) return MyUiState()
    return MyUiState(
        name = name,
        roleLabel = role.label,
        employeeText = "사번 $employeeNumber",
        tenancyText = listOfNotNull(tenancyName.takeIf { it.isNotEmpty() }, tenancyCode).joinToString(" · "),
    )
}

/** 서버에서 받은 내 정보로 이름·소속·직책·비밀번호를 바꾼 날을 채운다. 날짜는 기기 시간대로 쓴다. */
internal fun MyUiState.withProfile(profile: MyProfile, zone: ZoneId): MyUiState = copy(
    name = profile.name,
    roleLabel = profile.role.label,
    employeeText = listOfNotNull("사번 ${profile.employeeNumber}", profile.position).joinToString(" · "),
    tenancyText = listOfNotNull(profile.tenancyName.takeIf { it.isNotEmpty() }, profile.tenancyCode)
        .joinToString(" · "),
    passwordChangedText = profile.passwordChangedAt?.let {
        "마지막 변경: ${it.atZoneSameInstant(zone).toLocalDate().format(DateFormatter)}"
    } ?: PASSWORD_CHANGED_UNKNOWN,
    isProfileError = false,
)

/** 비밀번호를 바꾼 날을 모를 때 */
internal const val PASSWORD_CHANGED_UNKNOWN = "마지막 변경: -"

internal fun WorkLogEntry.toRecentWorkItem(today: LocalDate, zone: ZoneId) = RecentWorkItem(
    id = id,
    itemName = itemName,
    description = "$title · $sku",
    quantityText = quantityText,
    isIncrease = quantity > 0,
    timeText = occurredAt.toRelativeTimeText(today, zone),
)

internal fun LoginHistory.toItem(today: LocalDate, zone: ZoneId) = LoginHistoryItem(
    device = device,
    clientLabel = when (clientType) {
        ClientType.APP -> "앱"
        ClientType.WEB -> "웹"
    },
    caption = listOfNotNull(loggedInAt.toRelativeTimeText(today, zone), tenancyName).joinToString(" · "),
)

/** 역할 이름. 서버 값 대신 화면에 쓰는 말이다. */
internal val UserRole.label: String
    get() = when (this) {
        UserRole.ADMIN -> "관리자"
        UserRole.HQ_MANAGER -> "본사 관리자"
        UserRole.HQ_STAFF -> "본사 직원"
        UserRole.BRANCH_MANAGER -> "지점장"
        UserRole.BRANCH_STAFF -> "지점 직원"
    }
