package com.allright.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.allright.app.feature.auth.LoginScreen
import com.allright.app.feature.auth.PasswordChangeScreen
import com.allright.app.feature.home.HomeScreen
import com.allright.app.feature.inventory.InventoryScreen
import com.allright.app.feature.order.OrderDetailScreen
import com.allright.app.feature.order.OrderFilter
import com.allright.app.feature.order.OrderListScreen
import com.allright.app.feature.order.OrderRequestScreen
import com.allright.app.feature.scan.ScanInScreen
import com.allright.app.feature.scan.ScanOutScreen
import com.allright.app.feature.splash.SplashDestination
import com.allright.app.feature.splash.SplashScreen

/**
 * 화면과 이동 경로.
 *
 * @param onShowMessage 화면을 옮긴 뒤에도 보여야 하는 완료 알림(토스트)을 띄운다.
 * @param onLogout 로그아웃한다. 로그인 화면으로는 [AllRightApp]이 보낸다.
 */
@Composable
fun AllRightNavHost(
    navController: NavHostController,
    onShowMessage: (String) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = SplashRoute,
        modifier = modifier,
    ) {
        composable<SplashRoute> {
            SplashScreen(
                onNavigate = { destination ->
                    navController.navigateClearingBackStack(
                        when (destination) {
                            SplashDestination.Login -> LoginRoute
                            SplashDestination.PasswordChange -> PasswordChangeRoute(isForced = true)
                            SplashDestination.Home -> HomeRoute
                        },
                    )
                },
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
                    onShowMessage("비밀번호를 변경했습니다")
                },
                onNavigateToLogin = { navController.navigateClearingBackStack(LoginRoute) },
            )
        }
        composable<HomeRoute> {
            HomeScreen(
                onNotificationClick = { navController.navigate(NotificationRoute) },
                onAwaitingReceiptClick = { navController.navigateToOrderList(OrderFilter.ACTIVE) },
                onScanInClick = { navController.navigate(ScanInRoute()) },
                onScanOutClick = { navController.navigate(ScanOutRoute) },
                onInventoryClick = { navController.navigateToTab(InventoryRoute) },
                onWorkLogClick = { navController.navigate(WorkLogRoute()) },
            )
        }
        composable<NotificationRoute> {
            PlaceholderScreen("M-NOTI", "알림", onBackClick = { navController.popBackStack() })
        }
        composable<ScanInRoute> {
            ScanInScreen(
                onClose = { navController.popBackStack() },
                onHomeClick = { navController.popBackStack<HomeRoute>(inclusive = false) },
                onShowMessage = onShowMessage,
            )
        }
        composable<ScanOutRoute> {
            ScanOutScreen(
                onClose = { navController.popBackStack() },
                onHomeClick = { navController.popBackStack<HomeRoute>(inclusive = false) },
                onOrderRequestClick = { sku -> navController.navigate(OrderRequestRoute(sku = sku)) },
                onShowMessage = onShowMessage,
            )
        }
        composable<InventoryRoute> {
            InventoryScreen(onWorkLogClick = { sku -> navController.navigate(WorkLogRoute(sku)) })
        }
        composable<OrderListRoute> { entry ->
            // 화면 기록의 savedStateHandle은 ViewModel이 받는 것과 달라서, 여기서 꺼내 화면에 넘긴다.
            val requestedFilter by entry.savedStateHandle
                .getStateFlow<String?>(ORDER_LIST_FILTER_KEY, null)
                .collectAsStateWithLifecycle()
            OrderListScreen(
                onOrderClick = { soNumber -> navController.navigate(OrderDetailRoute(soNumber)) },
                onReceiveClick = { soNumber -> navController.navigate(ScanInRoute(soNumber)) },
                onRequestClick = { navController.navigate(OrderRequestRoute()) },
                requestedFilter = requestedFilter?.let(OrderFilter::valueOf),
                onRequestedFilterHandled = { entry.savedStateHandle[ORDER_LIST_FILTER_KEY] = null },
            )
        }
        composable<OrderRequestRoute> {
            OrderRequestScreen(
                onBackClick = { navController.popBackStack() },
                onDone = {
                    navController.navigateToOrderList()
                    onShowMessage("발주를 요청했습니다")
                },
                onShowMessage = onShowMessage,
            )
        }
        composable<OrderDetailRoute> {
            OrderDetailScreen(
                onBackClick = { navController.popBackStack() },
                onReceiveClick = { soNumber -> navController.navigate(ScanInRoute(soNumber)) },
                onRequestAgainClick = { soNumber -> navController.navigate(OrderRequestRoute(copyFrom = soNumber)) },
                onShowMessage = onShowMessage,
            )
        }
        composable<WorkLogRoute> { entry ->
            val route = entry.toRoute<WorkLogRoute>()
            PlaceholderScreen(
                screenId = listOfNotNull("M-WORKLOG", route.sku).joinToString(" · "),
                title = "내 작업 이력",
                onBackClick = { navController.popBackStack() },
            )
        }
        composable<MyRoute> {
            PlaceholderScreen(
                screenId = "M-MY",
                title = "마이",
                actions = listOf(
                    PlaceholderAction("내 작업 이력") { navController.navigate(WorkLogRoute()) },
                    PlaceholderAction("비밀번호 변경") {
                        navController.navigate(PasswordChangeRoute(isForced = false))
                    },
                    PlaceholderAction("로그아웃", onLogout),
                ),
            )
        }
    }
}
