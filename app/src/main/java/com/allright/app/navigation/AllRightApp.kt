package com.allright.app.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
fun AllRightApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = BottomTab.entries.firstOrNull { tab ->
        tab.route != null && backStackEntry?.destination?.hasRoute(tab.route::class) == true
    }
    var isScanSheetOpen by rememberSaveable { mutableStateOf(false) }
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
