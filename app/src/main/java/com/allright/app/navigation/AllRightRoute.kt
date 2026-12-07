package com.allright.app.navigation

import kotlinx.serialization.Serializable

// 화면 하나에 경로 하나. 넘길 값이 있으면 data class, 없으면 data object.

@Serializable data object SplashRoute

/** AU-01 */
@Serializable data object LoginRoute

/** AU-02. 첫 로그인이면 `isForced = true`(뒤로 가기 없음). */
@Serializable data class PasswordChangeRoute(val isForced: Boolean)

/** M-HOME */
@Serializable data object HomeRoute

/** M-NOTI */
@Serializable data object NotificationRoute

/** M-SCAN-IN */
@Serializable data object ScanInRoute

/** M-SCAN-OUT */
@Serializable data object ScanOutRoute

/** M-INVENTORY */
@Serializable data object InventoryRoute

/** M-ORDER-LIST */
@Serializable data object OrderListRoute

/** M-ORDER */
@Serializable data object OrderRequestRoute

/** M-ORDER-DETAIL */
@Serializable data class OrderDetailRoute(val orderId: Long)

/** M-WORKLOG. 재고 부품 상세에서 오면 [sku]로 그 부품만 본다. */
@Serializable data class WorkLogRoute(val sku: String? = null)

/** M-MY */
@Serializable data object MyRoute
