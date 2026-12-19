package com.allright.app.feature.notification

import androidx.compose.runtime.Immutable
import com.allright.app.core.model.Notification
import com.allright.app.core.model.NotificationSource
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * M-NOTI 화면 상태.
 *
 * @property isRefreshing 당겨서 새로고침 중이면 true. 목록은 그대로 두고 위쪽 표시만 돈다.
 * @property message 화면 아래에 한 번 띄울 안내(토스트). 띄운 뒤에는 null로 돌린다.
 */
data class NotificationUiState(
    val list: NotificationListState = NotificationListState.Loading,
    val isRefreshing: Boolean = false,
    val message: String? = null,
) {
    /**
     * 안 읽은 알림이 있을 수 있으면 true. 없으면 "모두 읽음"을 회색으로 둔다.
     * 불러온 알림에 안 읽은 것이 있거나, 아직 안 불러온 다음 페이지(이전 알림)가 남아 있으면 true다.
     */
    val hasUnread: Boolean
        get() {
            val list = list as? NotificationListState.Success ?: return false
            return list.hasNext || list.groups.any { group -> group.items.any { !it.isRead } }
        }
}

/** 알림 목록. 다음 페이지는 [Success] 안에서 이어 붙인다. */
sealed interface NotificationListState {
    data object Loading : NotificationListState
    data object Error : NotificationListState

    /**
     * @property groups 오늘·어제·이전으로 묶은 알림. 최신이 먼저다. 비어 있으면 "새 알림이 없습니다"를 보여 준다.
     * @property isLoadingMore 다음 페이지를 불러오는 중이면 true
     * @property isLoadMoreFailed 다음 페이지를 못 받았으면 true. 목록 끝에 "다시 시도"를 둔다.
     */
    @Immutable
    data class Success(
        val groups: List<NotificationGroup>,
        val hasNext: Boolean,
        val isLoadingMore: Boolean = false,
        val isLoadMoreFailed: Boolean = false,
    ) : NotificationListState
}

/** 날짜 묶음. [title]은 "오늘", "어제", "이전" 중 하나다. */
@Immutable
data class NotificationGroup(
    val title: String,
    val items: List<NotificationItem>,
)

/** 알림 카드 한 장에 그대로 쓰는 값. */
@Immutable
data class NotificationItem(
    val id: Long,
    val source: NotificationSource,
    val title: String,
    /** 문장마다 줄을 나눈 본문. 예: "SO-2026-0003이 출고되었습니다.\n도착 시 입고를 확인해 주세요." */
    val body: String,
    /** 예: "재고 · 09:20", "발주 · 12월 14일" */
    val metaText: String,
    val isRead: Boolean,
    /** 누르면 갈 화면. null이면 읽음 처리만 한다. */
    val destination: NotificationDestination?,
)

/** 알림을 눌렀을 때 갈 화면. */
sealed interface NotificationDestination {
    /** 발주 상세. 판매 발주 알림에 발주 번호가 있을 때 */
    data class Order(val soNumber: String) : NotificationDestination

    /** 재고 탭. 재고 알림의 출처 번호는 부품 코드라서, [sku]가 있으면 그 부품 상세를 연다. 이전 알림은 번호가 없을 수 있다. */
    data class Stock(val sku: String?) : NotificationDestination
}

/** 카드의 종류 글자. 서버에 새 종류가 생겨 앱이 모르면 "알림"이라고 쓴다. */
internal val NotificationSource.label: String
    get() = when (this) {
        NotificationSource.SALES_ORDER, NotificationSource.PURCHASE_ORDER -> "발주"
        NotificationSource.STOCK -> "재고"
        NotificationSource.UNKNOWN -> "알림"
    }

private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 서버 시각을 기기 시간대 날짜로 보고 오늘·어제·이전으로 묶는다. 서버가 최신순으로 주므로 순서는 그대로 둔다.
 * 다음 페이지를 이어 붙여도 같은 묶음이면 하나로 합쳐진다.
 */
internal fun List<Notification>.groupByDay(today: LocalDate, zone: ZoneId): List<NotificationGroup> =
    groupBy { it.dayGroup(today, zone) }
        .map { (group, notifications) ->
            NotificationGroup(
                title = group.title,
                items = notifications.map { it.toItem(group, today, zone) },
            )
        }

private enum class DayGroup(val title: String) {
    TODAY("오늘"),
    YESTERDAY("어제"),
    EARLIER("이전"),
}

private fun Notification.dayGroup(today: LocalDate, zone: ZoneId): DayGroup =
    when (createdAt.atZoneSameInstant(zone).toLocalDate()) {
        today -> DayGroup.TODAY
        today.minusDays(1) -> DayGroup.YESTERDAY
        else -> DayGroup.EARLIER
    }

/** 오늘·어제는 시각만, 이전은 날짜만 쓴다. 올해가 아니면 연도를 앞에 붙인다. */
private fun Notification.toItem(group: DayGroup, today: LocalDate, zone: ZoneId): NotificationItem {
    val time = createdAt.atZoneSameInstant(zone)
    val whenText = if (group == DayGroup.EARLIER) {
        val date = time.toLocalDate()
        if (date.year == today.year) "${date.monthValue}월 ${date.dayOfMonth}일" else "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일"
    } else {
        time.format(TimeFormatter)
    }
    return NotificationItem(
        id = id,
        source = source,
        title = title,
        body = body.toDisplayBody(),
        metaText = "${source.label} · $whenText",
        isRead = isRead,
        destination = destination,
    )
}

/** 구매 발주는 본사 업무라 앱에 화면이 없고, 모르는 종류도 갈 곳이 없다. */
private val Notification.destination: NotificationDestination?
    get() = when (source) {
        NotificationSource.SALES_ORDER -> sourceNo?.let { NotificationDestination.Order(it) }
        NotificationSource.STOCK -> NotificationDestination.Stock(sourceNo)
        NotificationSource.PURCHASE_ORDER, NotificationSource.UNKNOWN -> null
    }

/**
 * 서버 본문을 화면에 쓸 모양으로 바꾼다. 문장이 끝나는 "다." 뒤의 띄어쓰기는 줄바꿈으로 바꿔 한 줄에 한 문장씩 보이게 하고,
 * 서버가 넣은 줄바꿈은 그대로 둔다. 줄 앞뒤의 빈칸과 빈 줄은 지운다.
 */
internal fun String.toDisplayBody(): String =
    replace("\r\n", "\n")
        .replace(SentenceEnd, "$1\n")
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")

private val SentenceEnd = Regex("""(다\.)[ \t]+""")
