package com.allright.app.navigation

import androidx.navigation.NavController
import com.allright.app.feature.order.OrderFilter

/**
 * 하단 탭 이동. 홈 위의 화면을 정리하되 각 탭의 상태는 저장했다가 돌아오면 되살린다.
 * 로그인 뒤에는 홈이 맨 아래 화면이라 홈까지 정리한다.
 */
fun NavController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * 탭이 아닌 화면(알림 등)에서 하단 탭으로 갈 때. 홈 위의 화면을 저장하지 않고 닫은 뒤, 홈에서 탭을 누른 것처럼 간다.
 * [navigateToTab]만 쓰면 지금 화면이 홈 아래에 저장돼, 나중에 홈 탭을 눌렀을 때 홈 위에 되살아난다.
 * 홈에서 탭을 누른 것과 같은 순서로 가야, 나중에 홈 탭을 눌렀을 때 홈이 그대로 열린다. 가는 탭의 저장 상태는 되살린다.
 */
fun NavController.navigateToTabClosingCurrent(route: Any) {
    popBackStack<HomeRoute>(inclusive = false)
    navigateToTab(route)
}

/**
 * 지금까지의 화면을 모두 지우고 이동한다. 로그인·로그아웃처럼 뒤로 돌아가면 안 될 때 쓴다.
 * 탭을 옮길 때 저장해 둔 화면 상태도 함께 지운다. 남겨 두면 세션이 끝난 뒤 다른 사람이 로그인해 탭을 눌렀을 때 이전 사용자의 화면(ViewModel)이 되살아난다.
 */
fun NavController.navigateClearingBackStack(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
    }
    clearSavedStates()
}

/**
 * [navigateToTab]이 저장해 둔 화면 상태를 모두 지운다. 화면 기록을 지우는 것(`popUpTo`)만으로는 저장 상태가 남는다.
 * 저장 상태는 그 맨 아래 화면의 경로로 찾아 되살린 뒤 저장하지 않고 닫아야 지워진다(`clearBackStack`).
 * 홈 경로로만 묶인 상태는 되살린 화면이 그대로 남으므로 마지막에 지금 화면 위를 모두 닫는다.
 */
private fun NavController.clearSavedStates() {
    val current = currentDestination ?: return
    graph.filter { it.id != current.id }.forEach { clearBackStack(it.id) }
    popBackStack(current.id, inclusive = false)
}

/**
 * 다른 화면이 재고 탭을 열면서 상세를 띄울 부품 코드. 재고 탭 화면 기록의 `savedStateHandle`에 넣으면
 * 화면 연결(`AllRightNavHost`)이 꺼내 재고 화면에 넘긴다. 예: 재고 부족 알림 → 그 부품 상세
 */
const val INVENTORY_DETAIL_SKU_KEY = "inventoryDetailSku"

/**
 * 탭이 아닌 화면(알림)에서 재고 탭으로 간다. 지금 화면은 저장하지 않고 닫는다([navigateToTabClosingCurrent]).
 * [detailSku]를 주면 재고 탭에서 그 부품 상세 시트를 연다.
 */
fun NavController.navigateToInventory(detailSku: String? = null) {
    navigateToTabClosingCurrent(InventoryRoute)
    if (detailSku != null) currentBackStackEntry?.savedStateHandle?.set(INVENTORY_DETAIL_SKU_KEY, detailSku)
}

/**
 * 다른 화면이 발주 현황을 열면서 고를 탭. 발주 현황 화면 기록의 `savedStateHandle`에 [OrderFilter] 이름을 넣으면
 * 화면 연결(`AllRightNavHost`)이 꺼내 발주 현황에 넘긴다. 예: 홈 "도착 대기" → 진행 중
 */
const val ORDER_LIST_FILTER_KEY = "orderListFilter"

/**
 * 발주 현황으로 간다. 이미 화면 기록에 있으면 그 위의 화면을 닫고, 없으면 지금 화면을 닫은 뒤 하단 탭으로 연다.
 * [navigateToTab]으로 열면 끝난 발주 요청 화면이 홈 아래에 저장돼, 홈 탭을 눌렀을 때 다시 열리고 요청 완료를 또 알린다.
 * [filter]를 주면 그 탭을 골라 둔다.
 */
fun NavController.navigateToOrderList(filter: OrderFilter? = null) {
    if (!popBackStack<OrderListRoute>(inclusive = false)) navigateToTabClosingCurrent(OrderListRoute)
    if (filter != null) currentBackStackEntry?.savedStateHandle?.set(ORDER_LIST_FILTER_KEY, filter.name)
}
