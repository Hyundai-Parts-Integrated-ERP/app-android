package com.allright.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute

@Composable
fun AllRightNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = SplashRoute,
        modifier = modifier,
    ) {
        composable<SplashRoute> {
            PlaceholderScreen(
                screenId = "SPLASH",
                title = "스플래시",
                actions = listOf(
                    PlaceholderAction("로그인으로") {
                        navController.navigate(LoginRoute) {
                            popUpTo<SplashRoute> { inclusive = true }
                        }
                    },
                ),
            )
        }
        composable<LoginRoute> {
            PlaceholderScreen(
                screenId = "AU-01",
                title = "로그인",
                actions = listOf(
                    PlaceholderAction("로그인") { navController.navigateClearingBackStack(HomeRoute) },
                    PlaceholderAction("첫 로그인") {
                        navController.navigate(PasswordChangeRoute(isForced = true))
                    },
                ),
            )
        }
        composable<PasswordChangeRoute> { entry ->
            val route = entry.toRoute<PasswordChangeRoute>()
            PlaceholderScreen(
                screenId = "AU-02",
                title = "비밀번호 변경",
                onBackClick = if (route.isForced) null else ({ navController.popBackStack() }),
                actions = listOf(
                    PlaceholderAction("변경 완료") {
                        if (route.isForced) {
                            navController.navigateClearingBackStack(HomeRoute)
                        } else {
                            navController.popBackStack()
                        }
                    },
                ),
            )
        }
        composable<HomeRoute> {
            PlaceholderScreen(
                screenId = "M-HOME",
                title = "홈",
                actions = listOf(
                    PlaceholderAction("입고 스캔") { navController.navigate(ScanInRoute) },
                    PlaceholderAction("출고 스캔") { navController.navigate(ScanOutRoute) },
                    PlaceholderAction("내 작업 이력") { navController.navigate(WorkLogRoute) },
                    PlaceholderAction("알림") { navController.navigate(NotificationRoute) },
                ),
            )
        }
        composable<NotificationRoute> {
            PlaceholderScreen("M-NOTI", "알림", onBackClick = { navController.popBackStack() })
        }
        composable<ScanInRoute> {
            PlaceholderScreen("M-SCAN-IN", "입고 스캔", onBackClick = { navController.popBackStack() })
        }
        composable<ScanOutRoute> {
            PlaceholderScreen("M-SCAN-OUT", "출고 스캔", onBackClick = { navController.popBackStack() })
        }
        composable<InventoryRoute> {
            PlaceholderScreen(screenId = "M-INVENTORY", title = "재고")
        }
        composable<OrderListRoute> {
            PlaceholderScreen(
                screenId = "M-ORDER-LIST",
                title = "발주 현황",
                actions = listOf(
                    PlaceholderAction("발주 요청") { navController.navigate(OrderRequestRoute) },
                    PlaceholderAction("발주 상세") { navController.navigate(OrderDetailRoute(orderId = 1)) },
                ),
            )
        }
        composable<OrderRequestRoute> {
            PlaceholderScreen(
                screenId = "M-ORDER",
                title = "발주 요청",
                onBackClick = { navController.popBackStack() },
                actions = listOf(PlaceholderAction("요청 완료") { navController.popBackStack() }),
            )
        }
        composable<OrderDetailRoute> { entry ->
            val route = entry.toRoute<OrderDetailRoute>()
            PlaceholderScreen(
                screenId = "M-ORDER-DETAIL · ${route.orderId}",
                title = "발주 상세",
                onBackClick = { navController.popBackStack() },
            )
        }
        composable<WorkLogRoute> {
            PlaceholderScreen("M-WORKLOG", "내 작업 이력", onBackClick = { navController.popBackStack() })
        }
        composable<MyRoute> {
            PlaceholderScreen(
                screenId = "M-MY",
                title = "마이",
                actions = listOf(
                    PlaceholderAction("내 작업 이력") { navController.navigate(WorkLogRoute) },
                    PlaceholderAction("비밀번호 변경") {
                        navController.navigate(PasswordChangeRoute(isForced = false))
                    },
                    PlaceholderAction("로그아웃") { navController.navigateClearingBackStack(LoginRoute) },
                ),
            )
        }
    }
}
