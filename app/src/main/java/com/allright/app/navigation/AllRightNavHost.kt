package com.allright.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.allright.app.feature.auth.LoginScreen
import com.allright.app.feature.auth.PasswordChangeScreen

/**
 * 화면과 이동 경로.
 *
 * @param onShowMessage 화면을 옮긴 뒤에도 보여야 하는 완료 알림(토스트)을 띄운다.
 */
@Composable
fun AllRightNavHost(
    navController: NavHostController,
    onShowMessage: (String) -> Unit,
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
            LoginScreen(
                onLoginSuccess = { navController.navigateClearingBackStack(HomeRoute) },
                onPasswordChangeRequired = {
                    navController.navigateClearingBackStack(PasswordChangeRoute(isForced = true))
                },
            )
        }
        composable<PasswordChangeRoute> { entry ->
            val route = entry.toRoute<PasswordChangeRoute>()
            PasswordChangeScreen(
                isForced = route.isForced,
                onBackClick = { navController.popBackStack() },
                onPasswordChanged = {
                    if (route.isForced) {
                        navController.navigateClearingBackStack(HomeRoute)
                    } else {
                        navController.popBackStack()
                    }
                    onShowMessage("비밀번호를 변경했어요")
                },
                onNavigateToLogin = { navController.navigateClearingBackStack(LoginRoute) },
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
