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

/** M-SCAN-IN. 발주 화면에서 오면 [soNumber] 발주의 도착 확인부터 연다. */
@Serializable data class ScanInRoute(val soNumber: String? = null)

/** M-SCAN-OUT */
@Serializable data object ScanOutRoute

/** M-INVENTORY */
@Serializable data object InventoryRoute

/** M-INVENTORY 검색의 부품 스캔. 찾은 부품은 재고 화면의 상세 시트로 연다. */
@Serializable data object PartScanRoute

/** M-ORDER-LIST */
@Serializable data object OrderListRoute

/**
 * M-ORDER. 출고의 재고 없음에서 오면 [sku] 부품을, 반려·취소 상세의 "새로 요청"이면 [copyFrom] 발주의 부품을 담아 연다.
 */
@Serializable data class OrderRequestRoute(val sku: String? = null, val copyFrom: String? = null)

/** M-ORDER-DETAIL */
@Serializable data class OrderDetailRoute(val soNumber: String)

/** M-WORKLOG. 재고 부품 상세에서 오면 [sku]로 그 부품만 본다. */
@Serializable data class WorkLogRoute(val sku: String? = null)

/** M-MY */
@Serializable data object MyRoute
