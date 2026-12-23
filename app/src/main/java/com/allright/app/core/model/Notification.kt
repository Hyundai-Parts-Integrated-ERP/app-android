package com.allright.app.core.model

import java.time.OffsetDateTime

/**
 * 내 알림 한 건(M-NOTI). 제목과 본문은 서버가 만든 글을 그대로 쓴다.
 *
 * @param sourceNo 알림이 가리키는 업무 번호(발주 SO 번호 등). 이전 알림에는 없을 수 있다.
 * @param type 알림 종류. 카드 아이콘을 정한다(웹 알림과 같은 규칙).
 * @param priority 중요도. 긴급이면 카드와 제목을 코랄로, 중요면 제목 앞에 "중요"를 쓴다.
 */
data class Notification(
    val id: Long,
    val source: NotificationSource,
    val title: String,
    val body: String,
    val sourceNo: String?,
    val isRead: Boolean,
    val createdAt: OffsetDateTime,
    val type: NotificationType = NotificationType.UNKNOWN,
    val priority: NotificationPriority = NotificationPriority.NORMAL,
)

/** 알림 종류. 서버 `NotificationType`과 같은 이름이다. */
enum class NotificationType {
    /** 지점 발주 승인(서버 이름은 출고) */
    SO_SHIPPED,

    /** 지점 발주 요청(본사가 받음) */
    SO_REQUESTED,

    /** 지점이 승인 수량과 다르게 입고 */
    SO_RECEIVED_WITH_DISCREPANCY,

    /** 재고 부족 */
    STOCK_LOW,

    /** 구매 주문 확정(본사) */
    PO_APPROVED,

    /** 앱이 아직 모르는 종류 */
    UNKNOWN,
}

/** 알림 중요도. 서버 값과 같고, 모르는 값은 [NORMAL]로 본다. */
enum class NotificationPriority { NORMAL, HIGH, URGENT }

/** 알림이 어디에서 왔는지. 카드의 아이콘·종류 글자와 누르면 갈 화면을 정한다. */
enum class NotificationSource {
    /** 판매 발주(지점 발주). 서버 값 `SALES_ORDER` */
    SALES_ORDER,

    /** 구매 발주(본사가 공급사에 하는 발주). 서버 값 `PO` */
    PURCHASE_ORDER,

    /** 재고. 서버 값 `STOCK` */
    STOCK,

    /** 앱이 아직 모르는 값. 서버에 종류가 늘어도 목록이 깨지지 않게 둔다. */
    UNKNOWN,
}
