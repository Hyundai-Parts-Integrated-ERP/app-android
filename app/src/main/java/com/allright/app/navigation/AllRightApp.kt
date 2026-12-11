package com.allright.app.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.allright.app.core.designsystem.component.AllRightNavigationBar
import com.allright.app.core.designsystem.component.AllRightNavigationBarItem
import com.allright.app.core.designsystem.component.AllRightToast
import com.allright.app.feature.scan.ScanType
import com.allright.app.feature.scan.ScanTypeSheet
import kotlinx.coroutines.launch

/** 앱의 뼈대: 하단 탭, 스캔 종류 선택 시트, 완료 토스트, 화면 영역(NavHost). */
@Composable
fun AllRightApp(sessionViewModel: SessionViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val isLoggedIn by sessionViewModel.isLoggedIn.collectAsStateWithLifecycle()
    val destination = backStackEntry?.destination
    var isScanSheetOpen by rememberSaveable { mutableStateOf(false) }

    // 로그인 뒤 화면인데 사용자가 없으면(로그아웃, 세션 만료, 앱이 정리됐다가 다시 열림) 스플래시로 돌아간다.
    // 스플래시가 저장해 둔 세션을 되살려 보고 홈이나 로그인으로 보낸다. 로그인 뒤에만 쓰는 스캔 시트도 닫는다.
    LaunchedEffect(isLoggedIn, destination) {
        if (!isLoggedIn) isScanSheetOpen = false
        val isBeforeLogin = destination == null ||
            destination.hasRoute(SplashRoute::class) ||
            destination.hasRoute(LoginRoute::class)
        if (!isLoggedIn && !isBeforeLogin) navController.navigateClearingBackStack(SplashRoute)
    }
    val currentTab = BottomTab.entries.firstOrNull { tab ->
        tab.route != null && backStackEntry?.destination?.hasRoute(tab.route::class) == true
    }
    val toastHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        bottomBar = {
            if (currentTab != null) {
                AllRightNavigationBar {
                    BottomTab.entries.forEach { tab ->
                        AllRightNavigationBarItem(
                            selected = tab == currentTab,
                            onClick = {
                                if (tab.route == null) {
                                    isScanSheetOpen = true
                                } else {
                                    navController.navigateToTab(tab.route)
                                }
                            },
                            label = tab.label,
                            icon = tab.icon,
                            selectedIcon = tab.selectedIcon,
                        )
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = toastHostState) { data ->
                AllRightToast(
                    message = data.visuals.message,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        AllRightNavHost(
            navController = navController,
            onShowMessage = { message ->
                scope.launch { toastHostState.showSnackbar(message) }
            },
            onLogout = sessionViewModel::logout,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        )
    }

    if (isScanSheetOpen) {
        ScanTypeSheet(
            onDismiss = { isScanSheetOpen = false },
            onSelect = { type ->
                isScanSheetOpen = false
                navController.navigate(
                    when (type) {
                        ScanType.In -> ScanInRoute()
                        ScanType.Out -> ScanOutRoute
                    },
                )
            },
        )
    }
}
