package com.allright.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightNavigationBar
import com.allright.app.core.designsystem.component.AllRightNavigationBarItem
import com.allright.app.core.designsystem.component.AllRightToast
import com.allright.app.core.designsystem.theme.AllRightTheme
import kotlinx.coroutines.launch

/** 앱의 뼈대: 하단 탭, 스캔 선택 시트, 완료 토스트, 화면 영역(NavHost). */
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
        ScanSelectSheet(
            onDismiss = { isScanSheetOpen = false },
            onSelect = { route ->
                isScanSheetOpen = false
                navController.navigate(route)
            },
        )
    }
}

/** 임시 스캔 선택 시트. 스캔 화면 작업 때 디자인대로 바꾼다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSelectSheet(
    onDismiss: () -> Unit,
    onSelect: (Any) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AllRightTheme.colors.sheet,
    ) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "무엇을 스캔할까요?", style = AllRightTheme.typography.title)
            AllRightButton(text = "입고 스캔", onClick = { onSelect(ScanInRoute) })
            AllRightButton(
                text = "출고 스캔",
                onClick = { onSelect(ScanOutRoute) },
                style = AllRightButtonStyle.Secondary,
            )
        }
    }
}
